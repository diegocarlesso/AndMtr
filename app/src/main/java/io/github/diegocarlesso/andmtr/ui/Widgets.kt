package io.github.diegocarlesso.andmtr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A push button with the flat Windows 10 common-control look. */
@Composable
fun WinButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minWidth: Dp = 84.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background = when {
        !enabled -> WinColors.ButtonDisabled
        pressed -> WinColors.ButtonPressed
        else -> WinColors.ButtonFace
    }
    val border = if (pressed && enabled) WinColors.ButtonPressedBorder else WinColors.ButtonBorder

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 34.dp)
            .background(background)
            .border(1.dp, border)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = WinType.control.copy(
                color = if (enabled) WinColors.Text else WinColors.ButtonDisabledText,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Single-line sunken edit control. */
@Composable
fun WinTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: TextStyle = WinType.control,
) {
    val interaction = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(WinColors.Text),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interaction,
        modifier = modifier
            .background(if (enabled) WinColors.Field else WinColors.Dialog)
            .border(1.dp, WinColors.FieldBorder)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    BasicText(placeholder, style = textStyle.copy(color = WinColors.TextMuted))
                }
                inner()
            }
        },
    )
}

/** Classic group box: a hairline frame with the caption punched into the top edge. */
@Composable
fun WinGroupBox(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .border(1.dp, WinColors.GroupBorder)
                .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
            content = content,
        )
        BasicText(
            text = title,
            style = WinType.control,
            modifier = Modifier
                .padding(start = 9.dp)
                .background(WinColors.Dialog)
                .padding(horizontal = 3.dp),
        )
    }
}

@Composable
fun WinCheckBox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .size(16.dp)
                .background(if (enabled) WinColors.Field else WinColors.Dialog)
                .border(1.dp, if (enabled) WinColors.FieldBorder else WinColors.ButtonBorder),
        ) {
            if (!checked) return@Canvas
            val w = size.width
            val stroke = w * 0.13f
            val color = if (enabled) Color(0xFF0078D7) else WinColors.ButtonDisabledText
            drawLine(
                color = color,
                start = Offset(w * 0.22f, w * 0.52f),
                end = Offset(w * 0.42f, w * 0.74f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(w * 0.42f, w * 0.74f),
                end = Offset(w * 0.79f, w * 0.28f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        BasicText(
            text = label,
            style = WinType.control.copy(
                color = if (enabled) WinColors.Text else WinColors.ButtonDisabledText,
            ),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** A labelled option row: caption on the left, editor on the right, as in the Options dialog. */
@Composable
fun WinField(
    label: String,
    modifier: Modifier = Modifier,
    labelWidth: Dp = 150.dp,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = WinType.control, modifier = Modifier.width(labelWidth))
        content()
    }
}

/** Horizontal separator with the etched look of a Win32 dialog divider. */
@Composable
fun WinSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(WinColors.GroupBorder),
    )
}

/** Win32 radio button: a small ring with a filled dot when selected. */
@Composable
fun WinRadio(
    selected: Boolean,
    onSelect: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onSelect,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
            val radius = size.minDimension / 2f
            drawCircle(color = WinColors.Field, radius = radius - 1f)
            drawCircle(
                color = WinColors.FieldBorder,
                radius = radius - 1f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
            )
            if (selected) drawCircle(color = Color(0xFF0078D7), radius = radius * 0.42f)
        }
        BasicText(label, style = WinType.control, modifier = Modifier.padding(start = 6.dp))
    }
}
