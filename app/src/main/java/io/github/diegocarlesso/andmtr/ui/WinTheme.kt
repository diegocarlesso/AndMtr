package io.github.diegocarlesso.andmtr.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The Windows common-control palette WinMTR inherits from its dialog template: flat 3D face
 * greys, a white sunken list, and the Aero-era blue for focus and selection.
 */
object WinColors {
    val Dialog = Color(0xFFF0F0F0)
    val ButtonFace = Color(0xFFE1E1E1)
    val ButtonBorder = Color(0xFFADADAD)
    val ButtonPressed = Color(0xFFCCE4F7)
    val ButtonPressedBorder = Color(0xFF005499)
    val ButtonDisabled = Color(0xFFCCCCCC)
    val ButtonDisabledText = Color(0xFF9A9A9A)

    val Field = Color(0xFFFFFFFF)
    val FieldBorder = Color(0xFF7A7A7A)
    val FieldBorderFocused = Color(0xFF0078D7)

    val Text = Color(0xFF000000)
    val TextMuted = Color(0xFF5A5A5A)

    val GroupBorder = Color(0xFFD5D5D5)
    val ListBackground = Color(0xFFFFFFFF)
    val HeaderBackground = Color(0xFFFFFFFF)
    val HeaderSeparator = Color(0xFFE2E2E2)
    val HeaderUnderline = Color(0xFFC8C8C8)
    val Grid = Color(0xFFEFEFEF)
    val Selection = Color(0xFFCBE8F6)

    val TitleBar = Color(0xFFFFFFFF)
    val TitleBorder = Color(0xFFCFCFCF)
    val StatusBackground = Color(0xFFF0F0F0)
    val StatusBorder = Color(0xFFD8D8D8)

    val Loss = Color(0xFFB00020)
    val Link = Color(0xFF0645AD)
    val Target = Color(0xFF0B5A0B)
}

object WinType {
    val control = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        color = WinColors.Text,
    )
    val cell = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        color = WinColors.Text,
    )
    val header = cell.copy(fontWeight = FontWeight.Normal)
    val title = control.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val status = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        color = WinColors.TextMuted,
    )
}
