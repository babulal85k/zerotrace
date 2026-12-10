package com.connect.chat.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import com.connect.chat.data.local.FontScaleOption

@Immutable
data class ThemeTypography(
    val fontScaleOption: FontScaleOption,
    val materialTypography: Typography,
    val numericStyle: TextStyle = ZeroTraceNumericStyle
) {
    companion object {
        fun forScale(option: FontScaleOption): ThemeTypography = ThemeTypography(
            fontScaleOption = option,
            materialTypography = zeroTraceTypography(option.scale),
            numericStyle = ZeroTraceNumericStyle
        )
    }
}
