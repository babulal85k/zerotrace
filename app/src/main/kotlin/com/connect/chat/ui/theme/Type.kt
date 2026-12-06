package com.connect.chat.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

fun zeroTraceTypography(scale: Float = 1.0f): Typography {
    fun spScaled(base: Float) = (base * scale).sp

    return Typography(
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(26f),
            lineHeight = spScaled(32f),
            letterSpacing = (-0.4).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(22f),
            lineHeight = spScaled(28f),
            letterSpacing = (-0.25).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = spScaled(19.5f),
            lineHeight = spScaled(25f),
            letterSpacing = (-0.15).sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(15.5f),
            lineHeight = spScaled(21f),
            letterSpacing = 0.05.sp
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(13.5f),
            lineHeight = spScaled(19f),
            letterSpacing = 0.1.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = spScaled(15.5f),
            lineHeight = spScaled(22f),
            letterSpacing = 0.12.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = spScaled(14f),
            lineHeight = spScaled(20f),
            letterSpacing = 0.12.sp
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = spScaled(12f),
            lineHeight = spScaled(17f),
            letterSpacing = 0.18.sp
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(13.5f),
            lineHeight = spScaled(19f),
            letterSpacing = 0.15.sp
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = spScaled(11.5f),
            lineHeight = spScaled(15f),
            letterSpacing = 0.25.sp
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = spScaled(10.5f),
            lineHeight = spScaled(13f),
            letterSpacing = 0.45.sp
        )
    )
}

val Typography = zeroTraceTypography(1.0f)

val ZeroTraceNumericStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum"
)
