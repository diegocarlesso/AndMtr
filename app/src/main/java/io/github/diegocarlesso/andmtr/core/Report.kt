package io.github.diegocarlesso.andmtr.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Report writers. The plain-text layout is the WinMTR box report, column for column, so an
 * exported trace can be pasted into a support ticket and read exactly like the desktop one.
 */
object Report {

    private const val HOST_WIDTH = 48
    private const val NUM_WIDTH = 6
    private const val TOTAL_WIDTH = HOST_WIDTH + NUM_WIDTH * 6 + 6

    private val timestampFormat get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun asText(snapshot: MtrSnapshot, version: String): String = buildString {
        appendLine("|" + "-".repeat(TOTAL_WIDTH) + "|")
        appendLine("|" + center("AndMTR statistics", TOTAL_WIDTH) + "|")
        appendLine("|" + hostHeader() + "| Sent | Recv | Best | Avrg | Wrst | Last |")
        appendLine("|" + "-".repeat(HOST_WIDTH) + "|" + "------|".repeat(6))
        snapshot.hops.forEach { hop ->
            appendLine(
                "|" + String.format(
                    Locale.US, "%41s -%4d ", trim(hop.displayName(), 41), hop.lossPercent,
                ) + String.format(
                    Locale.US, "|%5d |%5d |%5d |%5d |%5d |%5d |",
                    hop.sent, hop.received, hop.best, hop.average, hop.worst, hop.last,
                ),
            )
        }
        appendLine("|" + "_".repeat(HOST_WIDTH) + "|" + "______|".repeat(6))
        appendLine("   " + footer(snapshot, version))
    }

    fun asHtml(snapshot: MtrSnapshot, version: String): String = buildString {
        appendLine("<!DOCTYPE html>")
        appendLine("<html><head><meta charset=\"utf-8\">")
        appendLine("<title>AndMTR - ${escape(snapshot.targetLabel)}</title>")
        appendLine("<style>")
        appendLine("body{font-family:Segoe UI,Tahoma,Arial,sans-serif;font-size:13px;color:#000;background:#fff}")
        appendLine("table{border-collapse:collapse}")
        appendLine("th,td{border:1px solid #999;padding:2px 8px;text-align:right;white-space:nowrap}")
        appendLine("th{background:#f0f0f0}")
        appendLine("td.host,th.host{text-align:left}")
        appendLine("p.footer{color:#555;font-size:11px}")
        appendLine("</style></head><body>")
        appendLine("<h3>AndMTR statistics</h3>")
        appendLine("<table>")
        appendLine(
            "<tr><th class=\"host\">Hostname</th><th>Nr</th><th>Loss %</th><th>Sent</th>" +
                "<th>Recv</th><th>Best</th><th>Avrg</th><th>Worst</th><th>Last</th></tr>",
        )
        snapshot.hops.forEach { hop ->
            appendLine(
                "<tr><td class=\"host\">${escape(hop.displayName())}</td><td>${hop.index}</td>" +
                    "<td>${hop.lossPercent}</td><td>${hop.sent}</td><td>${hop.received}</td>" +
                    "<td>${hop.best}</td><td>${hop.average}</td><td>${hop.worst}</td>" +
                    "<td>${hop.last}</td></tr>",
            )
        }
        appendLine("</table>")
        appendLine("<p class=\"footer\">${escape(footer(snapshot, version))}</p>")
        appendLine("</body></html>")
    }

    fun fileName(snapshot: MtrSnapshot, extension: String): String {
        val host = snapshot.targetLabel.ifBlank { "trace" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "AndMTR_${host}_$stamp.$extension"
    }

    private fun footer(snapshot: MtrSnapshot, version: String): String {
        val started = if (snapshot.startedAtMillis > 0) {
            timestampFormat.format(Date(snapshot.startedAtMillis))
        } else {
            timestampFormat.format(Date())
        }
        val target = if (snapshot.targetAddress.isNotBlank() &&
            snapshot.targetAddress != snapshot.targetLabel
        ) {
            "${snapshot.targetLabel} [${snapshot.targetAddress}]"
        } else {
            snapshot.targetLabel
        }
        return "AndMTR $version - $target - $started - ${duration(snapshot.elapsedMillis)}"
    }

    fun duration(millis: Long): String {
        val totalSeconds = millis / 1000
        return String.format(
            Locale.US, "%02d:%02d:%02d",
            totalSeconds / 3600, (totalSeconds / 60) % 60, totalSeconds % 60,
        )
    }

    private fun hostHeader(): String {
        val tail = "-   %  "
        val head = "Host"
        val leading = 23
        val middle = HOST_WIDTH - leading - head.length - tail.length
        return " ".repeat(leading) + head + " ".repeat(middle) + tail
    }

    private fun center(text: String, width: Int): String {
        if (text.length >= width) return text.substring(0, width)
        val left = (width - text.length) / 2
        return " ".repeat(left) + text + " ".repeat(width - text.length - left)
    }

    private fun trim(text: String, width: Int): String =
        if (text.length <= width) text else text.substring(text.length - width)

    private fun escape(text: String): String = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

/** Plain-text rendering of the details window, for the clipboard. */
object DetailsReport {

    fun asText(details: IpDetails, hop: HopStat?): String = buildString {
        appendLine("AndMTR - IP details")
        appendLine()
        appendLine("Address:      ${details.ip}")
        details.reverseName?.let { appendLine("Reverse DNS:  $it") }
        hop?.let {
            appendLine(
                "Hop:          ${it.index}  loss ${it.lossPercent}%  " +
                    "best ${it.best} ms  avg ${it.average} ms  worst ${it.worst} ms",
            )
        }
        details.special?.let { appendLine("Range:        ${it.label} (${it.reference})") }

        details.network?.let { network ->
            appendLine()
            appendLine("Network" + (network.registry?.let { " ($it)" } ?: ""))
            line("Holder", network.holder)
            line("Name", network.name)
            line("Range", network.range)
            line("CIDR", network.cidr)
            line("Type", network.type)
            line("Country", network.country)
            line("Abuse", network.abuseContact)
            line("Registered", network.registered)
            line("Last change", network.lastChanged)
        }

        details.asn?.let { asn ->
            appendLine()
            appendLine("Autonomous system")
            line("ASN", "AS${asn.number}")
            line("Holder", asn.holder)
            line("Prefix", asn.prefix)
            if (!asn.announced) line("Announced", "no")
        }

        if (details.routes.isNotEmpty()) {
            appendLine()
            appendLine("Routing registry")
            details.routes.forEach { route ->
                appendLine(
                    "  " + listOfNotNull(
                        route.prefix,
                        route.origin,
                        route.source,
                        route.description,
                    ).joinToString("  "),
                )
            }
        }

        details.geo?.let { geo ->
            appendLine()
            appendLine("Location")
            line("Place", geo.place)
            if (geo.latitude != null && geo.longitude != null) {
                line("Coordinates", "${geo.latitude}, ${geo.longitude}")
            }
            line("ISP", geo.isp)
            line("Organisation", geo.organisation)
        }

        if (details.failures.isNotEmpty()) {
            appendLine()
            appendLine("Unavailable: " + details.failures.joinToString(", "))
        }
    }

    private fun StringBuilder.line(label: String, value: String?) {
        if (value.isNullOrBlank()) return
        appendLine(label.padEnd(13) + " " + value)
    }
}
