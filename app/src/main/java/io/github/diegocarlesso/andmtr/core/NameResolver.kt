package io.github.diegocarlesso.andmtr.core

import java.net.InetAddress
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor

/**
 * Reverse lookups, off the probing threads. Answers are cached forever for the life of the
 * session; a hop whose PTR is missing simply keeps showing its address, like WinMTR does.
 */
class NameResolver(private val enabled: Boolean) {

    private val names = ConcurrentHashMap<String, String>()
    // Not ConcurrentHashMap.newKeySet(): that one only exists from API 24.
    private val inFlight: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val executor: ThreadPoolExecutor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "andmtr-dns").apply { isDaemon = true }
    } as ThreadPoolExecutor

    /** Returns the cached name, or null while (or because) it is unavailable. */
    fun nameFor(address: String): String? {
        if (!enabled) return null
        names[address]?.let { return it.takeIf { name -> name != address } }
        if (!inFlight.add(address)) return null
        runCatching {
            executor.execute {
                val resolved = runCatching {
                    InetAddress.getByName(address).canonicalHostName
                }.getOrDefault(address)
                names[address] = resolved
                inFlight.remove(address)
            }
        }.onFailure { inFlight.remove(address) }
        return null
    }

    fun shutdown() {
        executor.shutdownNow()
    }
}
