package io.github.diegocarlesso.andmtr

import io.github.diegocarlesso.andmtr.core.IpScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.net.InetAddress
import org.junit.Test

class IpScopeTest {

    private fun label(ip: String) = IpScope.specialRange(InetAddress.getByName(ip))?.label

    @Test
    fun `the ranges a registry knows nothing about are named locally`() {
        assertEquals("Private network", label("192.168.0.1"))
        assertEquals("Private network", label("10.255.1.1"))
        assertEquals("Private network", label("172.20.0.1"))
        assertEquals("Carrier-grade NAT", label("100.100.1.1"))
        assertEquals("Loopback", label("127.0.0.1"))
        assertEquals("Link-local", label("169.254.3.4"))
    }

    @Test
    fun `addresses just outside the private blocks stay public`() {
        assertNull(label("172.15.0.1"))
        assertNull(label("172.32.0.1"))
        assertNull(label("192.169.0.1"))
        assertNull(label("100.63.0.1"))
        assertNull(label("11.0.0.1"))
        assertNull(label("8.8.8.8"))
        assertNull(label("200.160.2.3"))
    }

    @Test
    fun `IPv6 special ranges are recognised too`() {
        assertEquals("Loopback", label("::1"))
        assertEquals("Unique local", label("fd00::1"))
        assertEquals("Link-local", label("fe80::1"))
        assertNull(label("2001:4860:4860::8888"))
    }

    @Test
    fun `every reference link carries the address`() {
        val links = IpScope.referenceLinks("8.8.8.8")
        assertEquals(5, links.size)
        links.forEach { (label, url) ->
            assert(url.startsWith("https://")) { "$label must be https" }
            assert(url.contains("8.8.8.8")) { "$label must query the address" }
        }
    }
}
