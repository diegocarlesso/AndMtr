package io.github.diegocarlesso.andmtr

import io.github.diegocarlesso.andmtr.core.HopStat
import org.junit.Assert.assertEquals
import org.junit.Test

class HopStatTest {

    @Test
    fun `loss is derived from sent and received`() {
        val hop = HopStat(index = 1, sent = 10, received = 7)
        assertEquals(30, hop.lossPercent)
    }

    @Test
    fun `loss of a hop that never answered is total`() {
        assertEquals(100, HopStat(index = 2, sent = 4, received = 0).lossPercent)
    }

    @Test
    fun `loss before the first probe is zero, not a division by zero`() {
        assertEquals(0, HopStat(index = 3).lossPercent)
    }

    @Test
    fun `timings are reported in whole milliseconds, rounded`() {
        val hop = HopStat(
            index = 1,
            sent = 3,
            received = 3,
            bestMicros = 1_400,
            worstMicros = 12_600,
            lastMicros = 2_500,
            totalMicros = 16_500,
        )
        assertEquals(1, hop.best)
        assertEquals(13, hop.worst)
        assertEquals(3, hop.last)
        assertEquals(6, hop.average)
    }

    @Test
    fun `average is zero while nothing has answered`() {
        assertEquals(0, HopStat(index = 1, sent = 5, totalMicros = 0).average)
    }

    @Test
    fun `hostname falls back to the address and then to the WinMTR wording`() {
        assertEquals("gw.example.net", HopStat(1, "10.0.0.1", "gw.example.net").displayName())
        assertEquals("10.0.0.1", HopStat(1, "10.0.0.1").displayName())
        assertEquals(HopStat.NO_RESPONSE, HopStat(1).displayName())
    }
}
