package com.connect.chat.ui.theme

import androidx.compose.ui.graphics.Color

// ZEROTrace Midnight Navy + Electric Blue + Cyan Material Design 3 Palette
val ZeroTraceMainBg = Color(0xFF061426)          // Background
val ZeroTraceSecondaryBg = Color(0xFF0B2038)     // Surface
val ZeroTraceSurface = Color(0xFF102B46)         // Surface Container
val ZeroTraceElevatedSurface = Color(0xFF183B5B) // Elevated Surface
val ZeroTracePrimaryBlue = Color(0xFF0878F9)     // Primary
val ZeroTraceSecondaryCyan = Color(0xFF19C8FF)   // Secondary
val ZeroTraceTertiaryBlue = Color(0xFF56A9FF)    // Tertiary
val ZeroTracePrimaryText = Color(0xFFF0F6FF)     // Primary Text
val ZeroTraceSecondaryText = Color(0xFF9CB2C9)   // Secondary Text
val ZeroTraceDivider = Color(0xFF294966)         // Outline
val ZeroTraceError = Color(0xFFFF647C)           // Error
val ZeroTraceSuccess = Color(0xFF35D6A0)         // Success
val ZeroTraceWarning = Color(0xFFFFBE55)         // Caution / Standby

// Light Mode Companion Tokens (Theme Toggle Support)
val ZeroTraceLightMainBg = Color(0xFFEEF4FC)
val ZeroTraceLightSecondaryBg = Color(0xFFE3ECF8)
val ZeroTraceLightSurface = Color(0xFFF9FBFF)
val ZeroTraceLightElevatedSurface = Color(0xFFFFFFFF)
val ZeroTraceLightPrimaryText = Color(0xFF08172B)
val ZeroTraceLightSecondaryText = Color(0xFF49627D)
val ZeroTraceLightDivider = Color(0xFFC1D2E6)

// Semantic Aliases (Consistent Blue Identity)
val ConnectPrimaryGreen = ZeroTracePrimaryBlue
val ConnectDarkGreen = ZeroTraceSecondaryCyan
val ConnectTeal = ZeroTracePrimaryBlue
val ConnectCyanGlow = ZeroTraceSecondaryCyan

val ConnectLightBackground = ZeroTraceLightMainBg
val ConnectDarkBackground = ZeroTraceMainBg
val ConnectDarkSurface = ZeroTraceSurface
val ConnectDarkHeader = ZeroTraceSecondaryBg

// Translucent Glass Surfaces & Borders
val ConnectGlassSurfaceDark = Color(0xE0102B46)
val ConnectGlassSurfaceLight = Color(0xEBFFFFFF)
val ConnectGlassElevatedDark = Color(0xF0183B5B)
val ConnectGlassElevatedLight = Color(0xF7FFFFFF)
val ConnectGlassHeaderLight = Color(0xEBEEF4FC)
val ConnectGlassBorderTopDark = Color(0x4D0878F9)
val ConnectGlassBorderBottomDark = Color(0x33294966)
val ConnectGlassBorderTopLight = Color(0xEBFFFFFF)
val ConnectGlassBorderBottomLight = Color(0x330878F9)

// Chat Bubbles
val ConnectOutgoingBubbleLight = Color(0xFFD6E9FF)
val ConnectOutgoingBubbleDark = Color(0xFF0D3B73)
val ConnectIncomingBubbleLight = Color(0xFFFFFFFF)
val ConnectIncomingBubbleDark = Color(0xFF102B46)

val ConnectCheckmarkBlue = ZeroTraceSecondaryCyan
val ConnectCheckmarkGray = ZeroTraceSecondaryText
val ConnectOnlineGreen = ZeroTraceSuccess
val ConnectVaultGold = ZeroTraceTertiaryBlue
val ConnectMissedRed = ZeroTraceError

// Material 3 Scheme Tokens
val primaryLight = Color(0xFF0663D4)
val onPrimaryLight = Color(0xFFFFFFFF)
val primaryContainerLight = Color(0xFFD6E8FF)
val onPrimaryContainerLight = Color(0xFF002454)
val secondaryLight = Color(0xFF008DC4)
val tertiaryLight = Color(0xFF2B7CE9)
val backgroundLight = ZeroTraceLightMainBg
val surfaceLight = ZeroTraceLightSurface
val surfaceVariantLight = ZeroTraceLightSecondaryBg
val surfaceContainerLowestLight = Color(0xFFFFFFFF)
val surfaceContainerLowLight = ZeroTraceLightSecondaryBg
val surfaceContainerHighestLight = Color(0xFFD0DFEF)
val onSurfaceLight = ZeroTraceLightPrimaryText
val onSurfaceVariantLight = ZeroTraceLightSecondaryText
val outlineLight = ZeroTraceLightDivider

val primaryDark = ZeroTracePrimaryBlue
val onPrimaryDark = Color(0xFFFFFFFF)
val primaryContainerDark = ZeroTraceElevatedSurface
val onPrimaryContainerDark = ZeroTracePrimaryText
val secondaryDark = ZeroTraceSecondaryCyan
val onSecondaryDark = Color(0xFF04182B)
val tertiaryDark = ZeroTraceTertiaryBlue
val onTertiaryDark = Color(0xFF04182B)
val backgroundDark = ZeroTraceMainBg
val surfaceDark = ZeroTraceSecondaryBg
val surfaceVariantDark = ZeroTraceSurface
val surfaceContainerLowestDark = ZeroTraceMainBg
val surfaceContainerLowDark = ZeroTraceSecondaryBg
val surfaceContainerDark = ZeroTraceSurface
val surfaceContainerHighDark = ZeroTraceElevatedSurface
val surfaceContainerHighestDark = ZeroTraceElevatedSurface
val onSurfaceDark = ZeroTracePrimaryText
val onSurfaceVariantDark = ZeroTraceSecondaryText
val outlineDark = ZeroTraceDivider
