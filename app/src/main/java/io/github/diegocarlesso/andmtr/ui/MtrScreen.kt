package io.github.diegocarlesso.andmtr.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.diegocarlesso.andmtr.R
import io.github.diegocarlesso.andmtr.core.HopStat
import io.github.diegocarlesso.andmtr.core.Report

/** Everything the shell around the report needs to hand back to the Activity. */
data class MtrActions(
    val onCopyText: () -> Unit,
    val onCopyHtml: () -> Unit,
    val onExportText: () -> Unit,
    val onExportHtml: () -> Unit,
    val onCopyValue: (label: String, value: String) -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onExit: () -> Unit,
)

@Composable
fun MtrScreen(viewModel: MtrViewModel, actions: MtrActions) {
    val snapshot = viewModel.snapshot
    var showOptions by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var selectedHop by remember { mutableIntStateOf(-1) }
    var contextHop by remember { mutableStateOf<HopStat?>(null) }
    val tableScroll = rememberScrollState()
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        Modifier
            .fillMaxSize()
            .background(WinColors.Dialog)
            // Edge to edge: keep the window chrome clear of the status and navigation bars.
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        TitleBar(
            title = if (viewModel.isRunning) {
                "AndMTR - ${snapshot.targetLabel}"
            } else {
                "AndMTR"
            },
            onExit = actions.onExit,
        )

        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(8.dp))
            WinGroupBox(title = "Host") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        WinTextField(
                            value = viewModel.host,
                            onValueChange = { viewModel.host = it },
                            enabled = !viewModel.isRunning,
                            placeholder = "hostname or IP",
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                                autoCorrectEnabled = false,
                                capitalization = KeyboardCapitalization.None,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    keyboard?.hide()
                                    viewModel.start()
                                },
                            ),
                        )
                        if (showHistory && viewModel.history.isNotEmpty()) {
                            HistoryPopup(
                                anchorHeight = with(LocalDensity.current) { 36.dp.roundToPx() },
                                entries = viewModel.history,
                                onPick = {
                                    viewModel.host = it
                                    showHistory = false
                                },
                                onClear = {
                                    viewModel.clearHistory()
                                    showHistory = false
                                },
                                onDismiss = { showHistory = false },
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    WinButton(
                        text = "▼",
                        onClick = { showHistory = !showHistory },
                        enabled = !viewModel.isRunning && viewModel.history.isNotEmpty(),
                        minWidth = 34.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    WinButton(
                        text = if (viewModel.isRunning) "Stop" else "Start",
                        onClick = {
                            keyboard?.hide()
                            showHistory = false
                            viewModel.toggle()
                        },
                        minWidth = 74.dp,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(WinColors.ListBackground)
                    .border(1.dp, WinColors.FieldBorder),
            ) {
                MtrTable(
                    hops = snapshot.hops,
                    noResponseLabel = HopStat.NO_RESPONSE,
                    selectedIndex = selectedHop,
                    onSelect = { selectedHop = it },
                    onLongPress = { contextHop = it },
                    scrollState = tableScroll,
                    modifier = Modifier.fillMaxSize(),
                )
                if (snapshot.hops.isEmpty()) {
                    BasicText(
                        text = "Enter a host and press Start.",
                        style = WinType.cell.copy(color = WinColors.TextMuted),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WinButton("Copy Text", actions.onCopyText, enabled = viewModel.hasReport)
                WinButton("Copy HTML", actions.onCopyHtml, enabled = viewModel.hasReport)
                WinButton("Export TEXT", actions.onExportText, enabled = viewModel.hasReport)
                WinButton("Export HTML", actions.onExportHtml, enabled = viewModel.hasReport)
                WinButton("Options", { showOptions = true })
                WinButton("Exit", actions.onExit)
            }

            Spacer(Modifier.height(8.dp))
        }

        StatusBar(viewModel)
    }

    if (showOptions) {
        OptionsDialog(
            config = viewModel.config,
            icmpSupported = viewModel.icmpSupported,
            onDismiss = { showOptions = false },
            onApply = viewModel::updateConfig,
        )
    }

    contextHop?.let { hop ->
        HopMenu(
            hop = hop,
            onDismiss = { contextHop = null },
            onCopy = actions.onCopyValue,
            onDetails = {
                contextHop = null
                viewModel.openDetails(hop)
            },
            onTrace = { address ->
                viewModel.host = address
                contextHop = null
            },
        )
    }

    if (viewModel.detailsState != DetailsState.Idle) {
        DetailsDialog(
            hop = viewModel.detailsHop,
            state = viewModel.detailsState,
            lookupsEnabled = viewModel.config.onlineLookups,
            onDismiss = viewModel::closeDetails,
            onCopy = { text -> actions.onCopyValue("AndMTR", text) },
            onOpenUrl = actions.onOpenUrl,
        )
    }

    viewModel.dialogMessage?.let { message ->
        WinMessageBox(
            title = "AndMTR",
            message = message,
            onDismiss = { viewModel.dialogMessage = null },
        )
    }
}

@Composable
private fun TitleBar(title: String, onExit: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(WinColors.TitleBar)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_app_glyph),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = title,
                style = WinType.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            CloseGlyph(onExit)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WinColors.TitleBorder))
    }
}

@Composable
private fun StatusBar(viewModel: MtrViewModel) {
    val snapshot = viewModel.snapshot
    val config = viewModel.config
    val left = when {
        snapshot.message != null -> snapshot.message.orEmpty()
        viewModel.isRunning -> buildString {
            append("Tracing ")
            append(snapshot.targetLabel)
            if (snapshot.targetAddress.isNotBlank() &&
                snapshot.targetAddress != snapshot.targetLabel
            ) {
                append(" [").append(snapshot.targetAddress).append("]")
            }
            append("  ").append(Report.duration(snapshot.elapsedMillis))
            if (snapshot.finalHop > 0) append("  ").append(snapshot.finalHop).append(" hops")
        }
        viewModel.hasReport -> "Stopped  ${Report.duration(snapshot.elapsedMillis)}"
        else -> "Ready"
    }
    val right = buildString {
        append(snapshot.probeMode.ifBlank { config.mode.label })
        append("  ")
        append(config.intervalMs / 1000.0)
        append("s  ")
        append(config.maxHops)
        append(" hops")
    }

    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(WinColors.StatusBorder))
        Row(
            Modifier
                .fillMaxWidth()
                .background(WinColors.StatusBackground)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = left,
                style = WinType.status.copy(
                    color = if (snapshot.message != null) WinColors.Loss else WinColors.TextMuted,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(right, style = WinType.status, maxLines = 1)
        }
    }
}

@Composable
private fun HistoryPopup(
    anchorHeight: Int,
    entries: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopStart,
        offset = androidx.compose.ui.unit.IntOffset(0, anchorHeight),
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        Column(
            Modifier
                .width(240.dp)
                .background(WinColors.Field)
                .border(1.dp, WinColors.FieldBorder),
        ) {
            entries.forEach { entry ->
                BasicText(
                    text = entry,
                    style = WinType.control,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onPick(entry) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
            WinSeparator()
            BasicText(
                text = "Clear history",
                style = WinType.control.copy(color = WinColors.TextMuted),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onClear() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun HopMenu(
    hop: HopStat,
    onDismiss: () -> Unit,
    onCopy: (String, String) -> Unit,
    onDetails: () -> Unit,
    onTrace: (String) -> Unit,
) {
    val address = hop.address
    WinDialog(title = "Hop ${hop.index}", onDismiss = onDismiss) {
        BasicText(hop.displayName(), style = WinType.control)
        if (hop.otherAddresses.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "also: " + hop.otherAddresses.joinToString(", "),
                style = WinType.status,
            )
        }
        Spacer(Modifier.height(12.dp))
        if (address != null) {
            MenuItem("Details...", onDetails)
        }
        MenuItem("Copy host name") {
            onCopy("host", hop.displayName())
            onDismiss()
        }
        if (address != null) {
            MenuItem("Copy IP address") {
                onCopy("address", address)
                onDismiss()
            }
            MenuItem("Trace this hop") { onTrace(address) }
        }
        MenuItem("Copy row") {
            onCopy(
                "row",
                "${hop.displayName()}\t${hop.index}\t${hop.lossPercent}%\t${hop.sent}\t" +
                    "${hop.received}\t${hop.best}\t${hop.average}\t${hop.worst}\t${hop.last}",
            )
            onDismiss()
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WinButton("Close", onDismiss)
        }
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) {
    BasicText(
        text = label,
        style = WinType.control,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 9.dp),
    )
}
