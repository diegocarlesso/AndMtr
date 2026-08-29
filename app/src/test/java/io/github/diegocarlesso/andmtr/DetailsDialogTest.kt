package io.github.diegocarlesso.andmtr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.diegocarlesso.andmtr.core.AsnInfo
import io.github.diegocarlesso.andmtr.core.GeoInfo
import io.github.diegocarlesso.andmtr.core.HopStat
import io.github.diegocarlesso.andmtr.core.IpDetails
import io.github.diegocarlesso.andmtr.core.IpScope
import io.github.diegocarlesso.andmtr.core.NetworkInfo
import io.github.diegocarlesso.andmtr.core.RouteObject
import io.github.diegocarlesso.andmtr.ui.DetailsDialog
import io.github.diegocarlesso.andmtr.ui.DetailsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class DetailsDialogTest {

    @get:Rule
    val compose = createComposeRule()

    private val hop = HopStat(
        index = 4,
        address = "200.160.2.3",
        hostname = "a.dns.br",
        sent = 10,
        received = 10,
        bestMicros = 11_000,
        worstMicros = 40_000,
        lastMicros = 12_000,
        totalMicros = 130_000,
    )

    private val details = IpDetails(
        ip = "200.160.2.3",
        reverseName = "a.dns.br",
        network = NetworkInfo(
            holder = "Núcleo de Inf. e Coord. do Ponto BR - NIC.BR",
            cidr = "200.160.0.0/20",
            country = "BR",
            registry = "NIC.br (LACNIC)",
        ),
        asn = AsnInfo(number = 22548, holder = "NIC.BR", prefix = "200.160.0.0/20"),
        routes = listOf(RouteObject("200.160.0.0/20", "AS22548", "Registro.BR Network", "RADB")),
        geo = GeoInfo(country = "Brazil", city = "São Paulo", isp = "NIC.BR"),
    )

    private fun show(
        state: DetailsState,
        lookupsEnabled: Boolean = true,
        onOpenUrl: (String) -> Unit = {},
        onCopy: (String) -> Unit = {},
    ) {
        compose.setContent {
            DetailsDialog(
                hop = hop,
                state = state,
                lookupsEnabled = lookupsEnabled,
                onDismiss = {},
                onCopy = onCopy,
                onOpenUrl = onOpenUrl,
            )
        }
    }

    @Test
    fun `every block of a full answer reaches the window`() {
        show(DetailsState.Ready(details))

        listOf(
            "IP details - 200.160.2.3",
            "a.dns.br",
            "Núcleo de Inf. e Coord. do Ponto BR - NIC.BR",
            "200.160.0.0/20",
            "AS22548",
            "Routing registry",
            "Location",
            "São Paulo, Brazil",
        ).forEach { text ->
            // The prefix legitimately shows up in more than one block, so count rather than
            // demand a single node.
            val nodes = compose
                .onAllNodesWithText(text, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes()
            assertTrue("missing from the details window: ${'$'}text", nodes.isNotEmpty())
        }
    }

    @Test
    fun `a private hop says so instead of pretending a registry knows it`() {
        show(
            DetailsState.Ready(
                IpDetails(ip = "192.168.0.1", special = IpScope.Special("Private network", "RFC 1918")),
            ),
        )

        compose.onNodeWithText("Private network", substring = true, useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText("No registry holds", substring = true, useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun `a failed lookup still offers the lookup sites`() {
        var opened: String? = null
        show(DetailsState.Failed("Could not reach the lookup services."), onOpenUrl = { opened = it })

        compose.onNodeWithText("Could not reach", substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithText("bgp.he.net", useUnmergedTree = true).performClick()
        assertEquals("https://bgp.he.net/ip/200.160.2.3", opened)
    }

    @Test
    fun `copy hands over the whole answer as text`() {
        var copied: String? = null
        show(DetailsState.Ready(details), onCopy = { copied = it })

        compose.onNodeWithText("Copy").performClick()

        val text = requireNotNull(copied)
        assertTrue(text.contains("200.160.2.3"))
        assertTrue(text.contains("AS22548"))
        assertTrue(text.contains("RADB"))
        assertTrue(text.contains("NIC.BR"))
    }

    @Test
    fun `with lookups switched off the window says why it is empty`() {
        show(DetailsState.Ready(IpDetails(ip = "200.160.2.3")), lookupsEnabled = false)

        compose.onNodeWithText("switched off in Options", substring = true, useUnmergedTree = true)
            .assertExists()
    }
}
