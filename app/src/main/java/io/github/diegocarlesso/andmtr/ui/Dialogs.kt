package io.github.diegocarlesso.andmtr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.diegocarlesso.andmtr.core.IpVersion
import io.github.diegocarlesso.andmtr.core.MtrConfig
import io.github.diegocarlesso.andmtr.core.ProbeMode
import java.util.Locale

/** A modal window frame with the caption bar and 1px frame of a Win32 dialog. */
@Composable
fun WinDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .background(WinColors.Dialog)
                .border(1.dp, WinColors.ButtonBorder),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(WinColors.TitleBar)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(title, style = WinType.title)
                Spacer(Modifier.weight(1f))
                CloseGlyph(onDismiss)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(WinColors.TitleBorder))
            Column(Modifier.padding(14.dp), content = content)
        }
    }
}

/** WinMTR reports failures through a plain message box; so does this. */
@Composable
fun WinMessageBox(title: String, message: String, onDismiss: () -> Unit) {
    WinDialog(title = title, onDismiss = onDismiss) {
        BasicText(message, style = WinType.control)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WinButton("OK", onClick = onDismiss)
        }
    }
}

@Composable
fun OptionsDialog(
    config: MtrConfig,
    icmpSupported: Boolean,
    onDismiss: () -> Unit,
    onApply: (MtrConfig) -> Unit,
) {
    var interval by remember { mutableStateOf(seconds(config.intervalMs)) }
    var size by remember { mutableStateOf(config.pingSizeBytes.toString()) }
    var maxHops by remember { mutableStateOf(config.maxHops.toString()) }
    var timeout by remember { mutableStateOf(seconds(config.timeoutMs)) }
    var maxLru by remember { mutableStateOf(config.maxLru.toString()) }
    var resolve by remember { mutableStateOf(config.resolveNames) }
    var lookups by remember { mutableStateOf(config.onlineLookups) }
    var mode by remember { mutableStateOf(config.mode) }
    var ipVersion by remember { mutableStateOf(config.ipVersion) }

    WinDialog(title = "Options", onDismiss = onDismiss) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            WinField("Interval (sec)") {
                NumberBox(interval) { interval = it }
            }
            WinField("Ping size (bytes)") {
                NumberBox(size) { size = it }
            }
            WinField("Max hops (TTL)") {
                NumberBox(maxHops) { maxHops = it }
            }
            WinField("Timeout (sec)") {
                NumberBox(timeout) { timeout = it }
            }
            WinField("Host history size") {
                NumberBox(maxLru) { maxLru = it }
            }
            Spacer(Modifier.height(8.dp))
            WinCheckBox(
                checked = resolve,
                onCheckedChange = { resolve = it },
                label = "Resolve names",
            )
            Spacer(Modifier.height(8.dp))
            WinCheckBox(
                checked = lookups,
                onCheckedChange = { lookups = it },
                label = "Look up IP details online",
            )
            BasicText(
                text = "Sends a hop address to RDAP, RIPEstat and ipwho.is, and only when you " +
                    "open the details window.",
                style = WinType.status,
                modifier = Modifier.padding(start = 24.dp, top = 2.dp),
            )
            Spacer(Modifier.height(12.dp))
            WinSeparator()
            Spacer(Modifier.height(12.dp))
            BasicText("Probe type", style = WinType.control)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ProbeMode.entries.forEach { option ->
                    WinRadio(
                        selected = mode == option,
                        onSelect = { mode = option },
                        label = if (option == ProbeMode.ICMP && !icmpSupported) {
                            "ICMP (blocked)"
                        } else {
                            option.label
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            BasicText("IP version", style = WinType.control)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                IpVersion.entries.forEach { option ->
                    WinRadio(
                        selected = ipVersion == option,
                        onSelect = { ipVersion = option },
                        label = option.label,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            WinButton("OK", onClick = {
                onApply(
                    config.copy(
                        intervalMs = millis(interval, config.intervalMs),
                        pingSizeBytes = intOrDefault(size, config.pingSizeBytes),
                        maxHops = intOrDefault(maxHops, config.maxHops),
                        timeoutMs = millis(timeout, config.timeoutMs),
                        maxLru = intOrDefault(maxLru, config.maxLru),
                        resolveNames = resolve,
                        onlineLookups = lookups,
                        mode = mode,
                        ipVersion = ipVersion,
                    ),
                )
                onDismiss()
            })
            Spacer(Modifier.width(8.dp))
            WinButton("Cancel", onClick = onDismiss)
        }
    }
}

@Composable
private fun NumberBox(value: String, onChange: (String) -> Unit) {
    WinTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it.isDigit() || it == '.' }) },
        modifier = Modifier.width(96.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
internal fun CloseGlyph(onClick: () -> Unit) {
    WinButton(
        text = "\u00D7",
        onClick = onClick,
        minWidth = 34.dp,
        modifier = Modifier.height(24.dp).width(34.dp),
    )
}

private fun seconds(millis: Int): String {
    val value = millis / 1000.0
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun millis(text: String, fallback: Int): Int =
    text.toDoubleOrNull()?.let { (it * 1000).toInt() } ?: fallback

private fun intOrDefault(text: String, fallback: Int): Int = text.toIntOrNull() ?: fallback
