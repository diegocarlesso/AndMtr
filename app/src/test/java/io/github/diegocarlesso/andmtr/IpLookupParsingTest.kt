package io.github.diegocarlesso.andmtr

import io.github.diegocarlesso.andmtr.core.IpLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Parsing is checked against the shape the real services answer with, including a LACNIC address
 * served by registro.br - the case a whois mirror does not cover.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34]) // Robolectric has no image for the SDK this app targets
class IpLookupParsingTest {

    private val lookup = IpLookup()

    @Test
    fun `RDAP gives the holder, range and contacts of a Brazilian allocation`() {
        val network = lookup.parseRdap(RDAP_BR, "NIC.br (LACNIC)")

        requireNotNull(network)
        assertEquals("Núcleo de Inf. e Coord. do Ponto BR - NIC.BR", network.holder)
        assertEquals("200.160.0.0 - 200.160.15.255", network.range)
        assertEquals("200.160.0.0/20", network.cidr)
        assertEquals("BR", network.country)
        assertEquals("ASSIGNED", network.type)
        assertEquals("NIC.br (LACNIC)", network.registry)
        assertEquals("abuse@nic.br", network.abuseContact)
        assertEquals("2001-10-16", network.registered)
    }

    @Test
    fun `an RDAP answer with nothing usable is treated as no answer`() {
        assertNull(lookup.parseRdap("""{"objectClassName":"ip network"}""", null))
    }

    @Test
    fun `the origin AS comes out of the prefix overview`() {
        val asn = lookup.parsePrefixOverview(PREFIX_OVERVIEW)

        requireNotNull(asn)
        assertEquals(15169, asn.number)
        assertEquals("GOOGLE - Google LLC", asn.holder)
        assertEquals("8.8.8.0/24", asn.prefix)
        assertTrue(asn.announced)
    }

    @Test
    fun `route objects keep their registry and gain the AS prefix on the origin`() {
        val routes = lookup.parseIrr(WHOIS_IRR)

        assertEquals(1, routes.size)
        assertEquals("200.160.0.0/20", routes[0].prefix)
        assertEquals("AS22548", routes[0].origin)
        assertEquals("RADB", routes[0].source)
        assertEquals("Registro.BR Network", routes[0].description)
    }

    @Test
    fun `a whois answer with no route objects yields an empty list`() {
        assertEquals(emptyList<Any>(), lookup.parseIrr("""{"data":{"records":[]}}"""))
    }

    @Test
    fun `geolocation is read down to the city and the carrier`() {
        val geo = lookup.parseGeo(GEO)

        requireNotNull(geo)
        assertEquals("Brazil", geo.country)
        assertEquals("São Paulo", geo.city)
        // City and region repeat here, and the place line says it once.
        assertEquals("São Paulo, Brazil", geo.place)
        assertEquals("NIC.BR", geo.isp)
        assertEquals(-23.5475, geo.latitude!!, 0.0001)
    }

    @Test
    fun `a place keeps city, region and country when they differ`() {
        val geo = lookup.parseGeo(
            GEO.replace("\"region\": \"São Paulo\"", "\"region\": \"California\"")
                .replace("\"city\": \"São Paulo\"", "\"city\": \"San Jose\"")
                .replace("\"country\": \"Brazil\"", "\"country\": \"United States\""),
        )

        assertEquals("San Jose, California, United States", geo!!.place)
    }

    @Test
    fun `a geolocation miss is reported as no answer, not as an empty place`() {
        assertNull(lookup.parseGeo("""{"ip":"10.0.0.1","success":false,"message":"Reserved range"}"""))
    }

    private companion object {
        val RDAP_BR = """
        {
          "objectClassName": "ip network",
          "handle": "200.160.0.0/20",
          "startAddress": "200.160.0.0",
          "endAddress": "200.160.15.255",
          "ipVersion": "v4",
          "name": "22817",
          "type": "ASSIGNED",
          "country": "BR",
          "cidr0_cidrs": [{"length": "20", "v4prefix": "200.160.0.0"}],
          "events": [
            {"eventAction": "registration", "eventDate": "2001-10-16T12:00:00Z"},
            {"eventAction": "last changed", "eventDate": "2013-03-07T23:00:38Z"}
          ],
          "entities": [
            {
              "handle": "05506560000136",
              "roles": ["registrant"],
              "vcardArray": ["vcard", [
                ["version", {}, "text", "4.0"],
                ["fn", {}, "text", "Núcleo de Inf. e Coord. do Ponto BR - NIC.BR"]
              ]]
            },
            {
              "handle": "FAN",
              "roles": ["technical", "abuse"],
              "vcardArray": ["vcard", [
                ["version", {}, "text", "4.0"],
                ["fn", {}, "text", "Frederico Augusto de Carvalho Neves"],
                ["email", {}, "text", "abuse@nic.br"]
              ]]
            }
          ]
        }
        """.trimIndent()

        val PREFIX_OVERVIEW = """
        {
          "status": "ok",
          "data": {
            "is_less_specific": true,
            "announced": true,
            "asns": [{"asn": 15169, "holder": "GOOGLE - Google LLC"}],
            "resource": "8.8.8.0/24"
          }
        }
        """.trimIndent()

        val WHOIS_IRR = """
        {
          "data": {
            "records": [],
            "irr_records": [[
              {"key": "route", "value": "200.160.0.0/20", "comment": null},
              {"key": "descr", "value": "Registro.BR Network", "comment": null},
              {"key": "origin", "value": "22548", "comment": null},
              {"key": "source", "value": "RADB", "comment": null},
              {"key": "last-modified", "value": "2023-11-13T15:41:56Z", "comment": null}
            ]],
            "authorities": ["lacnic"]
          }
        }
        """.trimIndent()

        val GEO = """
        {
          "ip": "200.160.2.3",
          "success": true,
          "country": "Brazil",
          "country_code": "BR",
          "region": "São Paulo",
          "city": "São Paulo",
          "latitude": -23.5475,
          "longitude": -46.63611,
          "connection": {"asn": 22548, "org": "NIC.BR", "isp": "NIC.BR", "domain": "nic.br"}
        }
        """.trimIndent()
    }
}
