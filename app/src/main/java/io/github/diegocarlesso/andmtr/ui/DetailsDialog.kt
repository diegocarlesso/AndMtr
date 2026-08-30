package io.github.diegocarlesso.andmtr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.diegocarlesso.andmtr.core.GeoInfo
import io.github.diegocarlesso.andmtr.core.HopStat
import io.github.diegocarlesso.andmtr.core.IpDetails
import io.github.diegocarlesso.andmtr.core.IpScope
import io.github.diegocarlesso.andmtr.core.NetworkInfo
import io.github.diegocarlesso.andmtr.core.RouteObject

/**
 * Everything the public registries will say about one hop: who holds the address, which AS
 * announces it, what the routing registries carry, and roughly where it sits - plus links out to
 * the lookup sites when that is not enough.
 */
@Composable
fun DetailsDialog(
    hop: HopStat?,
    state: DetailsState,
    lookupsEnabled: Boolean,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val address = (state as? DetailsState.Ready)?.details?.ip ?: hop?.address ?: return

    WinDialog(title = "IP details - $address", onDismiss = onDismiss) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            Section("Address") {
                Field("IP", address)
                (state as? DetailsState.Ready)?.details?.reverseName?.let { Field("Reverse DNS", it) }
                hop?.let {
                    Field("Hop", it.index.toString())
                    Field(
                        "Statistics",
                        "loss ${it.lossPercent}%   best ${it.best} ms   " +
                            "avg ${it.average} ms   worst ${it.worst} ms",
                    )
                }
            }

            when (state) {
                DetailsState.Idle, DetailsState.Loading -> {
                    Spacer(Modifier.height(12.dp))
                    BasicText(
                        text = "Looking up registries...",
                        style = WinType.control.copy(color = WinColors.TextMuted),
                    )
                }

                is DetailsState.Failed -> {
                    Spacer(Modifier.height(12.dp))
                    BasicText(state.reason, style = WinType.control.copy(color = WinColors.Loss))
                }

                is DetailsState.Ready -> ReadyBody(state.details, lookupsEnabled)
            }

            Spacer(Modifier.height(14.dp))
            Section("Look up elsewhere") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IpScope.referenceLinks(address).forEach { (label, url) ->
                        LinkText(label) { onOpenUrl(url) }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WinButton(
                text = "Copy",
                onClick = {
                    val details = (state as? DetailsState.Ready)?.details ?: IpDetails(ip = address)
                    onCopy(
                        io.github.diegocarlesso.andmtr.core.DetailsReport.asText(details, hop),
                    )
                },
            )
            Spacer(Modifier.width(8.dp))
            WinButton("Close", onDismiss)
        }
    }
}

@Composable
private fun ReadyBody(details: IpDetails, lookupsEnabled: Boolean) {
    details.special?.let { special ->
        Spacer(Modifier.height(12.dp))
        Section("Range") {
            Field(special.label, special.reference)
            BasicText(
                text = "No registry holds information about this range.",
                style = WinType.status,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        return
    }

    if (!lookupsEnabled) {
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = "Online lookups are switched off in Options, so only the links below are " +
                "available for this address.",
            style = WinType.control.copy(color = WinColors.TextMuted),
        )
        return
    }

    details.network?.let { network -> NetworkSection(network) }
    details.asn?.let { asn ->
        Spacer(Modifier.height(12.dp))
        Section("Autonomous system", "RIPEstat") {
            Field("ASN", "AS${asn.number}")
            Field("Holder", asn.holder)
            Field("Prefix", asn.prefix)
            if (!asn.announced) Field("Announced", "no")
        }
    }
    if (details.routes.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Section("Routing registry", "IRR") {
            details.routes.forEach { route -> RouteRow(route) }
        }
    }
    details.geo?.let { geo -> GeoSection(geo) }

    if (details.isEmpty) {
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = "The registries returned nothing for this address.",
            style = WinType.control.copy(color = WinColors.TextMuted),
        )
    }
    if (details.failures.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = "Unavailable: " + details.failures.joinToString(", "),
            style = WinType.status.copy(color = WinColors.Loss),
        )
    }
}

@Composable
private fun NetworkSection(network: NetworkInfo) {
    Spacer(Modifier.height(12.dp))
    Section("Network", network.registry?.let { "RDAP - $it" } ?: "RDAP") {
        Field("Holder", network.holder)
        Field("Name", network.name)
        Field("Range", network.range)
        Field("CIDR", network.cidr)
        Field("Type", network.type)
        Field("Country", network.country)
        Field("Abuse", network.abuseContact)
        Field("Registered", network.registered)
        Field("Last change", network.lastChanged)
    }
}

@Composable
private fun GeoSection(geo: GeoInfo) {
    Spacer(Modifier.height(12.dp))
    Section("Location", "ipwho.is") {
        Field("Place", geo.place)
        if (geo.latitude != null && geo.longitude != null) {
            Field("Coordinates", "${geo.latitude}, ${geo.longitude}")
        }
        Field("ISP", geo.isp)
        Field("Organisation", geo.organisation)
    }
}

@Composable
private fun RouteRow(route: RouteObject) {
    Column(Modifier.padding(bottom = 6.dp)) {
        BasicText(
            text = listOfNotNull(route.prefix, route.origin, route.source).joinToString("   "),
            style = WinType.cell,
        )
        route.description?.let {
            BasicText(it, style = WinType.status, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun Section(
    title: String,
    source: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            BasicText(title, style = WinType.title)
            source?.let {
                Spacer(Modifier.width(6.dp))
                BasicText(it, style = WinType.status, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Box(
            Modifier
                .padding(top = 3.dp, bottom = 6.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(WinColors.GroupBorder),
        )
        content()
    }
}

@Composable
private fun Field(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        BasicText(label, style = WinType.status, modifier = Modifier.width(96.dp))
        BasicText(value, style = WinType.cell, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun LinkText(label: String, onClick: () -> Unit) {
    BasicText(
        text = label,
        style = WinType.control.copy(
            color = WinColors.Link,
            textDecoration = TextDecoration.Underline,
        ),
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    )
}
