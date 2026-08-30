package io.github.diegocarlesso.andmtr.core

/** Everything the details window can show about one hop address. */
data class IpDetails(
    val ip: String,
    val reverseName: String? = null,
    val special: IpScope.Special? = null,
    val network: NetworkInfo? = null,
    val asn: AsnInfo? = null,
    val routes: List<RouteObject> = emptyList(),
    val geo: GeoInfo? = null,
    /** Per-source failures, so a dead service degrades one block instead of the window. */
    val failures: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = network == null && asn == null && routes.isEmpty() && geo == null
}

/** Registry allocation, from RDAP - the one source every RIR implements, LACNIC included. */
data class NetworkInfo(
    val holder: String? = null,
    val name: String? = null,
    val range: String? = null,
    val cidr: String? = null,
    val type: String? = null,
    val country: String? = null,
    val registry: String? = null,
    val abuseContact: String? = null,
    val registered: String? = null,
    val lastChanged: String? = null,
)

data class AsnInfo(
    val number: Int,
    val holder: String? = null,
    val prefix: String? = null,
    val announced: Boolean = true,
)

/** An IRR route object - RADB and the RIR-hosted registries. */
data class RouteObject(
    val prefix: String,
    val origin: String? = null,
    val description: String? = null,
    val source: String? = null,
    val lastModified: String? = null,
)

data class GeoInfo(
    val country: String? = null,
    val countryCode: String? = null,
    val region: String? = null,
    val city: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isp: String? = null,
    val organisation: String? = null,
) {
    val place: String?
        get() = listOfNotNull(city, region, country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { null }

    val mapsUri: String?
        get() = if (latitude != null && longitude != null) "geo:$latitude,$longitude?q=$latitude,$longitude" else null
}
