package com.connect.chat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ThemeShapes(
    val cardCorner: Dp,
    val elevatedCardCorner: Dp,
    val buttonCorner: Dp,
    val chipCorner: Dp,
    val navBarCorner: Dp,
    val fabCorner: Dp,
    val cardShape: RoundedCornerShape = RoundedCornerShape(cardCorner),
    val elevatedCardShape: RoundedCornerShape = RoundedCornerShape(elevatedCardCorner),
    val buttonShape: RoundedCornerShape = RoundedCornerShape(buttonCorner),
    val chipShape: RoundedCornerShape = RoundedCornerShape(chipCorner),
    val navBarShape: RoundedCornerShape = RoundedCornerShape(navBarCorner),
    val fabShape: RoundedCornerShape = RoundedCornerShape(fabCorner)
) {
    companion object {
        fun forTheme(themeId: ZeroTraceThemeId, density: LayoutDensity): ThemeShapes {
            val scaleAdjust = when (density) {
                LayoutDensity.COMPACT -> (-2).dp
                LayoutDensity.BALANCED -> 0.dp
                LayoutDensity.SPACIOUS -> 2.dp
            }
            return when (themeId) {
                ZeroTraceThemeId.AMOLED -> ThemeShapes(
                    cardCorner = (18.dp + scaleAdjust).coerceAtLeast(14.dp),
                    elevatedCardCorner = (22.dp + scaleAdjust).coerceAtLeast(18.dp),
                    buttonCorner = 14.dp,
                    chipCorner = 12.dp,
                    navBarCorner = 28.dp,
                    fabCorner = 18.dp
                )
                ZeroTraceThemeId.CLASSIC_BLUE -> ThemeShapes(
                    cardCorner = (20.dp + scaleAdjust).coerceAtLeast(16.dp),
                    elevatedCardCorner = (24.dp + scaleAdjust).coerceAtLeast(20.dp),
                    buttonCorner = 16.dp,
                    chipCorner = 12.dp,
                    navBarCorner = 30.dp,
                    fabCorner = 18.dp
                )
                ZeroTraceThemeId.DYNAMIC_PRO, ZeroTraceThemeId.MIDNIGHT -> ThemeShapes(
                    cardCorner = (22.dp + scaleAdjust).coerceAtLeast(18.dp),
                    elevatedCardCorner = (26.dp + scaleAdjust).coerceAtLeast(22.dp),
                    buttonCorner = 16.dp,
                    chipCorner = 14.dp,
                    navBarCorner = 30.dp,
                    fabCorner = 19.dp
                )
            }
        }
    }
}
