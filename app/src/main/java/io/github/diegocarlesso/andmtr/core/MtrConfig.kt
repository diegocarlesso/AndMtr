package io.github.diegocarlesso.andmtr.core

/** How probes are sent. ICMP echo is what WinMTR uses; UDP is the classic traceroute fallback. */
enum class ProbeMode(val nativeValue: Int, val label: String) {
    ICMP(0, "ICMP"),
    UDP(1, "UDP"),
}

enum class IpVersion(val label: String) {
    AUTO("Auto"),
    V4("IPv4"),
    V6("IPv6"),
}

data class MtrConfig(
    val intervalMs: Int = 1000,
    val pingSizeBytes: Int = 64,
    val maxHops: Int = 30,
    val timeoutMs: Int = 3000,
    val resolveNames: Boolean = true,
    /** Whether the details window may query public registries for a hop address. */
    val onlineLookups: Boolean = true,
    val mode: ProbeMode = ProbeMode.ICMP,
    val ipVersion: IpVersion = IpVersion.AUTO,
    val maxLru: Int = 10,
) {
    fun sanitized(): MtrConfig = copy(
        intervalMs = intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS),
        pingSizeBytes = pingSizeBytes.coerceIn(MIN_PING_SIZE, MAX_PING_SIZE),
        maxHops = maxHops.coerceIn(MIN_HOPS, MAX_HOPS),
        timeoutMs = timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS),
        maxLru = maxLru.coerceIn(1, 100),
    )

    companion object {
        const val MIN_INTERVAL_MS = 200
        const val MAX_INTERVAL_MS = 60_000
        const val MIN_PING_SIZE = 0
        const val MAX_PING_SIZE = 1400
        const val MIN_HOPS = 1
        const val MAX_HOPS = 64
        const val MIN_TIMEOUT_MS = 200
        const val MAX_TIMEOUT_MS = 30_000
    }
}
