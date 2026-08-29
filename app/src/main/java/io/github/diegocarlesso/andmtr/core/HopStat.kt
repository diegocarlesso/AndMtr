package io.github.diegocarlesso.andmtr.core

import kotlin.math.roundToInt

/** One row of the report: what a single TTL along the path has answered so far. */
data class HopStat(
    val index: Int,
    val address: String? = null,
    val hostname: String? = null,
    val otherAddresses: List<String> = emptyList(),
    val sent: Int = 0,
    val received: Int = 0,
    val bestMicros: Int = 0,
    val worstMicros: Int = 0,
    val lastMicros: Int = 0,
    val totalMicros: Long = 0L,
    val isTarget: Boolean = false,
    val note: String? = null,
) {
    val lossPercent: Int
        get() = if (sent == 0) 0 else ((sent - received).toLong() * 100 / sent).toInt()

    val best: Int get() = msOf(bestMicros)
    val worst: Int get() = msOf(worstMicros)
    val last: Int get() = msOf(lastMicros)
    val average: Int get() = if (received == 0) 0 else msOf((totalMicros / received).toInt())

    /** What goes in the "Hostname" column - WinMTR spells out the empty case exactly like this. */
    fun displayName(noResponseLabel: String = NO_RESPONSE): String =
        hostname ?: address ?: noResponseLabel

    private fun msOf(micros: Int): Int = if (micros <= 0) 0 else (micros / 1000.0).roundToInt()

    companion object {
        const val NO_RESPONSE = "No response from host"
    }
}

/** A consistent view of the whole run, rebuilt a few times per second for the table. */
data class MtrSnapshot(
    val hops: List<HopStat> = emptyList(),
    val running: Boolean = false,
    val targetLabel: String = "",
    val targetAddress: String = "",
    val roundsCompleted: Int = 0,
    val startedAtMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val finalHop: Int = 0,
    val probeMode: String = "",
    val message: String? = null,
)
