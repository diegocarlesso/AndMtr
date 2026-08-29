package io.github.diegocarlesso.andmtr

import io.github.diegocarlesso.andmtr.core.HopStat
import io.github.diegocarlesso.andmtr.core.MtrSnapshot
import io.github.diegocarlesso.andmtr.core.Report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {

    private val snapshot = MtrSnapshot(
        hops = listOf(
            HopStat(
                index = 1,
                address = "192.168.0.1",
                hostname = "router.lan",
                sent = 10,
                received = 10,
                bestMicros = 900,
                worstMicros = 4_100,
                lastMicros = 1_200,
                totalMicros = 12_000,
            ),
            HopStat(index = 2, sent = 10, received = 0),
            HopStat(
                index = 3,
                address = "8.8.8.8",
                sent = 10,
                received = 9,
                bestMicros = 11_000,
                worstMicros = 40_000,
                lastMicros = 12_000,
                totalMicros = 135_000,
                isTarget = true,
            ),
        ),
        targetLabel = "dns.google",
        targetAddress = "8.8.8.8",
        startedAtMillis = 1_700_000_000_000L,
        elapsedMillis = 65_000L,
    )

    @Test
    fun `every box line of the text report has the same width`() {
        val lines = Report.asText(snapshot, "1.0.0").trim().lines()
        val boxLines = lines.filter { it.startsWith("|") }
        // top border, title, column header, rule, three hop rows and the closing rule
        assertEquals(8, boxLines.size)
        val widths = boxLines.map { it.length }.distinct()
        assertEquals("box lines must align: $widths", 1, widths.size)
    }

    @Test
    fun `the text report carries the numbers of every hop`() {
        val text = Report.asText(snapshot, "1.0.0")
        assertTrue(text.contains("router.lan"))
        assertTrue(text.contains(HopStat.NO_RESPONSE))
        assertTrue(text.contains("AndMTR statistics"))
        // hop 3: 10 sent, 9 received, best 11, avg 15, worst 40, last 12
        val row = text.lines().first { it.contains("8.8.8.8") }
        assertEquals(listOf(10, 9, 11, 15, 40, 12), row.split("|").drop(2).mapNotNull {
            it.trim().toIntOrNull()
        })
    }

    @Test
    fun `the footer names the target and the elapsed time`() {
        val text = Report.asText(snapshot, "9.9.9")
        assertTrue(text.contains("AndMTR 9.9.9"))
        assertTrue(text.contains("dns.google [8.8.8.8]"))
        assertTrue(text.contains("00:01:05"))
    }

    @Test
    fun `html output escapes host names and keeps one row per hop`() {
        val html = Report.asHtml(snapshot.copy(targetLabel = "a<b>&c"), "1.0.0")
        assertTrue(html.contains("a&lt;b&gt;&amp;c"))
        assertEquals(4, html.lines().count { it.startsWith("<tr>") }) // header + 3 hops
    }

    @Test
    fun `durations are formatted as hours minutes seconds`() {
        assertEquals("00:00:00", Report.duration(0))
        assertEquals("00:01:05", Report.duration(65_000))
        assertEquals("01:00:00", Report.duration(3_600_000))
    }

    @Test
    fun `exported file names are safe for any filesystem`() {
        val name = Report.fileName(snapshot.copy(targetLabel = "my host/../x"), "txt")
        assertTrue(name.startsWith("AndMTR_my_host_.._x_"))
        assertTrue(name.endsWith(".txt"))
    }
}
