package io.github.diegocarlesso.andmtr.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

/**
 * Who owns a hop address, which AS announces it, what the routing registries say, and roughly
 * where it is. Four independent public sources, queried in parallel and only when the user opens
 * the details window - one of them being down costs that block, not the window.
 *
 *  - RDAP (rdap.org bootstrap) for the registry allocation. Every RIR implements it, including
 *    LACNIC and registro.br, which bulk whois mirrors do not cover.
 *  - RIPEstat prefix-overview for the origin AS.
 *  - RIPEstat whois for IRR route objects (RADB and the RIR-hosted registries).
 *  - ipwho.is for geolocation and the ISP name.
 */
class IpLookup(private val userAgent: String = DEFAULT_USER_AGENT) {

    suspend fun lookup(address: InetAddress, resolveName: Boolean): IpDetails {
        val ip = address.hostAddress ?: return IpDetails(ip = "")
        val special = IpScope.specialRange(address)

        val reverse = if (resolveName) {
            withContext(Dispatchers.IO) {
                runCatching { address.canonicalHostName.takeIf { it != ip } }.getOrNull()
            }
        } else {
            null
        }

        // Registries know nothing about private space, and asking would leak the query for nothing.
        if (special != null) {
            return IpDetails(ip = ip, reverseName = reverse, special = special)
        }

        val failures = mutableListOf<String>()
        return coroutineScope {
            val network = async(Dispatchers.IO) { runOrNote("RDAP", failures) { rdap(ip) } }
            val asn = async(Dispatchers.IO) { runOrNote("RIPEstat", failures) { prefixOverview(ip) } }
            val routes = async(Dispatchers.IO) { runOrNote("RIPEstat whois", failures) { irr(ip) } }
            val geo = async(Dispatchers.IO) { runOrNote("ipwho.is", failures) { geo(ip) } }

            IpDetails(
                ip = ip,
                reverseName = reverse,
                network = network.await(),
                asn = asn.await(),
                routes = routes.await().orEmpty(),
                geo = geo.await(),
                failures = failures.toList(),
            )
        }
    }

    private inline fun <T> runOrNote(source: String, failures: MutableList<String>, body: () -> T?): T? =
        runCatching(body).getOrElse {
            synchronized(failures) { failures.add(source) }
            null
        }

    // ------------------------------------------------------------------ sources

    private fun rdap(ip: String): NetworkInfo? {
        val response = fetch("https://rdap.org/ip/$ip") ?: return null
        return parseRdap(response.body, registryOf(response.finalUrl))
    }

    internal fun parseRdap(body: String, registry: String?): NetworkInfo? {
        val json = JSONObject(body)

        val cidr = json.optJSONArray("cidr0_cidrs")?.optJSONObject(0)?.let { block ->
            val prefix = block.optString("v4prefix").ifBlank { block.optString("v6prefix") }
            val length = block.opt("length")?.toString()
            if (prefix.isNotBlank() && length != null) "$prefix/$length" else null
        }
        val range = listOfNotNull(
            json.optString("startAddress").takeIf { it.isNotBlank() },
            json.optString("endAddress").takeIf { it.isNotBlank() },
        ).takeIf { it.size == 2 }?.joinToString(" - ")

        return NetworkInfo(
            holder = entityName(json, "registrant") ?: entityName(json, "administrative"),
            name = json.optString("name").takeIf { it.isNotBlank() },
            range = range,
            cidr = cidr,
            type = json.optString("type").takeIf { it.isNotBlank() },
            country = json.optString("country").takeIf { it.isNotBlank() },
            registry = registry,
            abuseContact = entityEmail(json, "abuse"),
            registered = eventDate(json, "registration"),
            lastChanged = eventDate(json, "last changed"),
        ).takeIf { info ->
            listOf(info.holder, info.name, info.cidr, info.range, info.country).any { it != null }
        }
    }

    private fun prefixOverview(ip: String): AsnInfo? {
        val response = fetch(ripestat("prefix-overview", ip)) ?: return null
        return parsePrefixOverview(response.body)
    }

    internal fun parsePrefixOverview(body: String): AsnInfo? {
        val data = JSONObject(body).optJSONObject("data") ?: return null
        val first = data.optJSONArray("asns")?.optJSONObject(0) ?: return null
        val number = first.optInt("asn", -1).takeIf { it >= 0 } ?: return null
        return AsnInfo(
            number = number,
            holder = first.optString("holder").takeIf { it.isNotBlank() },
            prefix = data.optString("resource").takeIf { it.isNotBlank() },
            announced = data.optBoolean("announced", true),
        )
    }

    private fun irr(ip: String): List<RouteObject> {
        val response = fetch(ripestat("whois", ip)) ?: return emptyList()
        return parseIrr(response.body)
    }

    internal fun parseIrr(body: String): List<RouteObject> {
        val records = JSONObject(body).optJSONObject("data")
            ?.optJSONArray("irr_records") ?: return emptyList()

        return (0 until records.length()).mapNotNull { index ->
            val fields = records.optJSONArray(index)?.let(::flatten) ?: return@mapNotNull null
            val prefix = fields["route"] ?: fields["route6"] ?: return@mapNotNull null
            RouteObject(
                prefix = prefix,
                origin = fields["origin"]?.let { if (it.startsWith("AS")) it else "AS$it" },
                description = fields["descr"],
                source = fields["source"],
                lastModified = fields["last-modified"],
            )
        }
    }

    private fun geo(ip: String): GeoInfo? {
        val response = fetch("https://ipwho.is/$ip") ?: return null
        return parseGeo(response.body)
    }

    internal fun parseGeo(body: String): GeoInfo? {
        val json = JSONObject(body)
        if (!json.optBoolean("success", false)) return null
        val connection = json.optJSONObject("connection")
        return GeoInfo(
            country = json.optString("country").takeIf { it.isNotBlank() },
            countryCode = json.optString("country_code").takeIf { it.isNotBlank() },
            region = json.optString("region").takeIf { it.isNotBlank() },
            city = json.optString("city").takeIf { it.isNotBlank() },
            latitude = json.optDouble("latitude").takeIf { !it.isNaN() },
            longitude = json.optDouble("longitude").takeIf { !it.isNaN() },
            isp = connection?.optString("isp")?.takeIf { it.isNotBlank() },
            organisation = connection?.optString("org")?.takeIf { it.isNotBlank() },
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun ripestat(call: String, ip: String): String {
        val resource = URLEncoder.encode(ip, "UTF-8")
        return "https://stat.ripe.net/data/$call/data.json?resource=$resource&sourceapp=andmtr"
    }

    private class Response(val body: String, val finalUrl: URL)

    private fun fetch(url: String): Response? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json, application/rdap+json")
            setRequestProperty("User-Agent", userAgent)
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            Response(
                body = connection.inputStream.bufferedReader().use { it.readText() },
                finalUrl = connection.url,
            )
        } finally {
            connection.disconnect()
        }
    }

    /** RDAP bootstrap redirects to the responsible registry, so the final host names it. */
    private fun registryOf(url: URL): String? {
        val host = url.host.lowercase()
        return when {
            host.contains("arin") -> "ARIN"
            host.contains("ripe") -> "RIPE NCC"
            host.contains("apnic") -> "APNIC"
            host.contains("registro.br") -> "NIC.br (LACNIC)"
            host.contains("lacnic") -> "LACNIC"
            host.contains("afrinic") -> "AFRINIC"
            host.contains("rdap.org") -> null
            else -> host
        }
    }

    private fun flatten(fields: JSONArray): Map<String, String> = buildMap {
        for (index in 0 until fields.length()) {
            val entry = fields.optJSONObject(index) ?: continue
            val key = entry.optString("key").lowercase()
            val value = entry.optString("value")
            if (key.isNotBlank() && value.isNotBlank() && !containsKey(key)) put(key, value)
        }
    }

    private fun entityFor(json: JSONObject, role: String): JSONObject? {
        val entities = json.optJSONArray("entities") ?: return null
        for (index in 0 until entities.length()) {
            val entity = entities.optJSONObject(index) ?: continue
            val roles = entity.optJSONArray("roles") ?: continue
            for (roleIndex in 0 until roles.length()) {
                if (roles.optString(roleIndex).equals(role, ignoreCase = true)) return entity
            }
        }
        return null
    }

    private fun entityName(json: JSONObject, role: String): String? =
        entityFor(json, role)?.let { vcard(it, "fn") }

    private fun entityEmail(json: JSONObject, role: String): String? =
        entityFor(json, role)?.let { vcard(it, "email") }

    /** Digs one property out of the jCard array RDAP wraps contact data in. */
    private fun vcard(entity: JSONObject, property: String): String? {
        val properties = entity.optJSONArray("vcardArray")?.optJSONArray(1) ?: return null
        for (index in 0 until properties.length()) {
            val item = properties.optJSONArray(index) ?: continue
            if (!item.optString(0).equals(property, ignoreCase = true)) continue
            val value = item.opt(3)
            val text = if (value is JSONArray) value.optString(0) else value?.toString()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun eventDate(json: JSONObject, action: String): String? {
        val events = json.optJSONArray("events") ?: return null
        for (index in 0 until events.length()) {
            val event = events.optJSONObject(index) ?: continue
            if (event.optString("eventAction").equals(action, ignoreCase = true)) {
                return event.optString("eventDate").takeIf { it.isNotBlank() }?.take(10)
            }
        }
        return null
    }

    companion object {
        const val DEFAULT_USER_AGENT = "AndMTR (+https://github.com/diegocarlesso/AndMtr)"
        private const val CONNECT_TIMEOUT_MS = 6_000
        private const val READ_TIMEOUT_MS = 10_000
    }
}
