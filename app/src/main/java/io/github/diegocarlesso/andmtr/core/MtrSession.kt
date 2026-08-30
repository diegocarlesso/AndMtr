package io.github.diegocarlesso.andmtr.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

/**
 * A running trace: one worker per TTL, each sending its own probe every interval, exactly like
 * WinMTR spawns one ping thread per hop. The workers only touch their own accumulator; the UI
 * reads consistent snapshots rebuilt on a timer.
 */
class MtrSession(
    val target: InetAddress,
    val targetLabel: String,
    val config: MtrConfig,
    private val socketErrorTemplate: String = DEFAULT_SOCKET_ERROR,
    private val modeFallbackTemplate: String = DEFAULT_MODE_FALLBACK,
) {

    private class Accumulator(val index: Int) {
        var sent = 0
        var received = 0
        var best = 0
        var worst = 0
        var last = 0
        var total = 0L
        var note: String? = null
        var isTarget = false
        val addresses = LinkedHashSet<String>()

        fun reset() {
            sent = 0; received = 0; best = 0; worst = 0; last = 0; total = 0L
            note = null; isTarget = false; addresses.clear()
        }
    }

    private val resolver = NameResolver(config.resolveNames)
    private val hops = Array(config.maxHops) { Accumulator(it + 1) }
    private val finalHop = AtomicInteger(0)
    private val highestAnswered = AtomicInteger(0)
    private val targetBytes = target.address
    private val targetText = target.hostAddress ?: targetLabel

    private val _snapshot = MutableStateFlow(
        MtrSnapshot(targetLabel = targetLabel, targetAddress = targetText),
    )
    val snapshot: StateFlow<MtrSnapshot> = _snapshot.asStateFlow()

    private var job: Job? = null
    private var startedAt = 0L

    /** The mode actually in use: [chooseMode] may fall back when the configured one is blocked. */
    @Volatile
    private var probeMode = config.mode
    private var startupMessage: String? = null

    fun start(parent: CoroutineScope) {
        if (job != null) return
        startedAt = System.currentTimeMillis()
        chooseMode()
        val sessionJob = SupervisorJob(parent.coroutineContext[Job])
        val scope = CoroutineScope(parent.coroutineContext + sessionJob + Dispatchers.IO)
        job = sessionJob

        for (ttl in 1..config.maxHops) {
            scope.launch { runHop(ttl) }
        }
        scope.launch { publishLoop() }
    }

    /**
     * Opens one throwaway socket up front. A device or network that refuses ICMP should still
     * produce a trace, so the other probe type is tried before giving up on the run.
     */
    private fun chooseMode() {
        probeMode = config.mode
        startupMessage = null

        ProbeSocket.open(target, config.mode)?.let { probe ->
            probe.close()
            return
        }
        val errno = ProbeSocket.lastErrno
        val fallback = if (config.mode == ProbeMode.ICMP) ProbeMode.UDP else ProbeMode.ICMP
        ProbeSocket.open(target, fallback)?.let { probe ->
            probe.close()
            probeMode = fallback
            startupMessage = String.format(
                Locale.getDefault(), modeFallbackTemplate, config.mode.label, fallback.label,
            )
            return
        }
        startupMessage =
            String.format(Locale.getDefault(), socketErrorTemplate, config.mode.label, errno)
    }

    suspend fun stop() {
        job?.cancelAndJoin()
        job = null
        resolver.shutdown()
        publish(running = false)
    }

    /** Wipes the counters but keeps the trace running, like restarting the statistics window. */
    fun resetCounters() {
        hops.forEach { hop -> synchronized(hop) { hop.reset() } }
        finalHop.set(0)
        highestAnswered.set(0)
        startedAt = System.currentTimeMillis()
    }

    // -------------------------------------------------------------------- probing

    private suspend fun runHop(ttl: Int) {
        val socket = ProbeSocket.open(target, probeMode)
        if (socket == null) {
            if (ttl == 1) {
                publish(
                    running = true,
                    message = String.format(
                        Locale.getDefault(), socketErrorTemplate, probeMode.label,
                        ProbeSocket.lastErrno,
                    ),
                )
            }
            return
        }

        socket.use {
            var seq = (ttl * 977) and 0xFFFF
            while (coroutineContext.isActive) {
                val cap = finalHop.get()
                if (cap in 1 until ttl) return          // the path already ended before this hop

                val probeStart = System.nanoTime()
                val outcome = socket.probe(
                    dest = targetBytes,
                    ttl = ttl,
                    seq = seq,
                    payloadSize = config.pingSizeBytes,
                    timeoutMs = config.timeoutMs,
                )
                seq = (seq + 1) and 0xFFFF
                record(ttl, outcome)

                val elapsedMs = (System.nanoTime() - probeStart) / 1_000_000
                val wait = config.intervalMs - elapsedMs
                if (wait > 0) delay(wait)
            }
        }
    }

    private fun record(ttl: Int, outcome: ProbeOutcome) {
        val hop = hops[ttl - 1]
        synchronized(hop) {
            hop.sent++
            if (outcome.answered) {
                hop.received++
                val rtt = max(outcome.rttMicros, 0)
                hop.last = rtt
                hop.total += rtt
                if (hop.best == 0 || rtt < hop.best) hop.best = rtt
                if (rtt > hop.worst) hop.worst = rtt
                outcome.address?.hostAddress?.let { hop.addresses.add(it) }
                hop.note = when (outcome.status) {
                    NativeProbe.ST_UNREACHABLE -> unreachableTag(outcome)
                    else -> null
                }
            } else if (outcome.status == NativeProbe.ST_LOCAL_ERROR && hop.note == null) {
                hop.note = "!X"
            }
        }

        if (outcome.answered) {
            highestAnswered.raiseTo(ttl)
        }
        if (outcome.status == NativeProbe.ST_REPLY) {
            synchronized(hop) { hop.isTarget = true }
            val newFinal = finalHop.lowerTo(ttl)
            if (newFinal == ttl) {
                // Hops past the destination were answering only because their TTL overshot it.
                for (index in ttl until hops.size) {
                    synchronized(hops[index]) { hops[index].reset() }
                }
            }
        }
    }

    /**
     * Lock-free max/min updates. AtomicInteger.accumulateAndGet would say this in one line but
     * only exists from API 24, and this app still runs on Android 6.
     */
    private fun AtomicInteger.raiseTo(value: Int) {
        while (true) {
            val current = get()
            if (current >= value || compareAndSet(current, value)) return
        }
    }

    /** Lowers towards [value], treating 0 as "not known yet". Returns the resulting value. */
    private fun AtomicInteger.lowerTo(value: Int): Int {
        while (true) {
            val current = get()
            val next = if (current == 0) value else min(current, value)
            if (next == current || compareAndSet(current, next)) return next
        }
    }

    /** The one-letter markers MTR prints next to a hop that answered with an ICMP error. */
    private fun unreachableTag(outcome: ProbeOutcome): String {
        if (target is Inet6Address) return "!" + outcome.icmpCode
        return when (outcome.icmpCode) {
            0 -> "!N"                 // network unreachable
            1 -> "!H"                 // host unreachable
            2 -> "!P"                 // protocol unreachable
            9, 10, 13 -> "!A"         // administratively prohibited
            else -> "!" + outcome.icmpCode
        }
    }

    // ------------------------------------------------------------------ snapshots

    private suspend fun publishLoop() {
        while (coroutineContext.isActive) {
            publish(running = true)
            delay(REFRESH_MS)
        }
    }

    private fun publish(running: Boolean, message: String? = startupMessage) {
        val end = finalHop.get().takeIf { it > 0 }
            ?: min(config.maxHops, highestAnswered.get() + LOOKAHEAD).coerceAtLeast(1)

        val rows = ArrayList<HopStat>(end)
        for (index in 0 until end) {
            val hop = hops[index]
            val stat = synchronized(hop) {
                val addresses = hop.addresses.toList()
                HopStat(
                    index = hop.index,
                    address = addresses.firstOrNull(),
                    hostname = addresses.firstOrNull()?.let(resolver::nameFor),
                    otherAddresses = addresses.drop(1),
                    sent = hop.sent,
                    received = hop.received,
                    bestMicros = hop.best,
                    worstMicros = hop.worst,
                    lastMicros = hop.last,
                    totalMicros = hop.total,
                    isTarget = hop.isTarget,
                    note = hop.note,
                )
            }
            rows.add(stat)
        }

        _snapshot.value = MtrSnapshot(
            hops = rows,
            running = running,
            targetLabel = targetLabel,
            targetAddress = targetText,
            roundsCompleted = synchronized(hops[0]) { hops[0].sent },
            startedAtMillis = startedAt,
            elapsedMillis = if (startedAt == 0L) 0L else System.currentTimeMillis() - startedAt,
            finalHop = finalHop.get(),
            probeMode = probeMode.label,
            message = message,
        )
    }

    private companion object {
        const val DEFAULT_SOCKET_ERROR =
            "Could not open a %1${'$'}s socket (errno %2${'$'}d). Try the other probe type in Options."
        const val DEFAULT_MODE_FALLBACK =
            "%1${'$'}s probes are unavailable here, so this trace is using %2${'$'}s."
        const val REFRESH_MS = 250L

        /** How many silent hops past the last responder stay visible while the path is unknown. */
        const val LOOKAHEAD = 3
    }
}
