package io.github.diegocarlesso.andmtr.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Whether an address is worth asking the internet about. A first hop is almost always a private
 * range, and no registry knows anything about it - naming the range is the useful answer there.
 */
object IpScope {

    data class Special(val label: String, val reference: String)

    fun specialRange(address: InetAddress): Special? = when (address) {
        is Inet4Address -> ipv4Special(address.address)
        is Inet6Address -> ipv6Special(address)
        else -> null
    }

    private fun ipv4Special(bytes: ByteArray): Special? {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        return when {
            a == 10 -> Special("Private network", "RFC 1918")
            a == 172 && b in 16..31 -> Special("Private network", "RFC 1918")
            a == 192 && b == 168 -> Special("Private network", "RFC 1918")
            a == 100 && b in 64..127 -> Special("Carrier-grade NAT", "RFC 6598")
            a == 127 -> Special("Loopback", "RFC 1122")
            a == 169 && b == 254 -> Special("Link-local", "RFC 3927")
            a == 192 && b == 0 && (bytes[2].toInt() and 0xFF) == 2 -> Special("Documentation", "RFC 5737")
            a == 198 && b in 18..19 -> Special("Benchmarking", "RFC 2544")
            a == 198 && b == 51 -> Special("Documentation", "RFC 5737")
            a == 203 && b == 0 -> Special("Documentation", "RFC 5737")
            a in 224..239 -> Special("Multicast", "RFC 5771")
            a >= 240 -> Special("Reserved", "RFC 1112")
            a == 0 -> Special("This network", "RFC 1122")
            else -> null
        }
    }

    private fun ipv6Special(address: Inet6Address): Special? {
        val bytes = address.address
        val first = bytes[0].toInt() and 0xFF
        return when {
            address.isLoopbackAddress -> Special("Loopback", "RFC 4291")
            address.isLinkLocalAddress -> Special("Link-local", "RFC 4291")
            first and 0xFE == 0xFC -> Special("Unique local", "RFC 4193")
            address.isMulticastAddress -> Special("Multicast", "RFC 4291")
            bytes[0].toInt() == 0x20 && bytes[1].toInt() == 0x01 &&
                (bytes[2].toInt() and 0xFF) == 0x0D && (bytes[3].toInt() and 0xFF) == 0xB8 ->
                Special("Documentation", "RFC 3849")
            else -> null
        }
    }

    /** External lookup sites, for when the built-in answers are not enough. */
    fun referenceLinks(ip: String): List<Pair<String, String>> = listOf(
        "bgp.he.net" to "https://bgp.he.net/ip/$ip",
        "RADB" to "https://www.radb.net/query?keywords=$ip",
        "RIPEstat" to "https://stat.ripe.net/app/launchpad/S1_$ip",
        "RDAP" to "https://rdap.org/ip/$ip",
        "ipinfo.io" to "https://ipinfo.io/$ip",
    )
}
