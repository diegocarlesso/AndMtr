package io.github.diegocarlesso.andmtr

import io.github.diegocarlesso.andmtr.core.MtrConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class MtrConfigTest {

    @Test
    fun `out of range options are clamped instead of breaking the run`() {
        val clamped = MtrConfig(
            intervalMs = 1,
            pingSizeBytes = 100_000,
            maxHops = 0,
            timeoutMs = 10,
            maxLru = 0,
        ).sanitized()

        assertEquals(MtrConfig.MIN_INTERVAL_MS, clamped.intervalMs)
        assertEquals(MtrConfig.MAX_PING_SIZE, clamped.pingSizeBytes)
        assertEquals(MtrConfig.MIN_HOPS, clamped.maxHops)
        assertEquals(MtrConfig.MIN_TIMEOUT_MS, clamped.timeoutMs)
        assertEquals(1, clamped.maxLru)
    }

    @Test
    fun `WinMTR defaults survive sanitising`() {
        val defaults = MtrConfig()
        assertEquals(defaults, defaults.sanitized())
        assertEquals(1000, defaults.intervalMs)
        assertEquals(64, defaults.pingSizeBytes)
        assertEquals(30, defaults.maxHops)
    }
}
