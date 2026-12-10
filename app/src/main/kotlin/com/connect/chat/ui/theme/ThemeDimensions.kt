package com.connect.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ThemeDimensions(
    val density: LayoutDensity,
    val screenHorizontalPadding: Dp,
    val sectionGap: Dp,
    val cardHorizontalMargin: Dp,
    val cardVerticalSpacing: Dp,
    val cardInnerPaddingHorizontal: Dp,
    val cardInnerPaddingVertical: Dp,
    val chatRowPaddingTopBottom: Dp,
    val chatAvatarSize: Dp,
    val headerHorizontalPadding: Dp,
    val headerVerticalPadding: Dp,
    val searchBarMinHeight: Dp,
    val filterChipMinHeight: Dp,
    val bottomNavHeight: Dp,
    val fabSize: Dp,
    val minTouchTarget: Dp,
    val listBottomContentPadding: Dp,
    val sectionHeaderSpacing: Dp
) {
    companion object {
        fun forDensity(density: LayoutDensity): ThemeDimensions = when (density) {
            LayoutDensity.COMPACT -> ThemeDimensions(
                density = LayoutDensity.COMPACT,
                screenHorizontalPadding = 14.dp,
                sectionGap = 10.dp,
                cardHorizontalMargin = 14.dp,
                cardVerticalSpacing = 3.5.dp,
                cardInnerPaddingHorizontal = 14.dp,
                cardInnerPaddingVertical = 10.dp,
                chatRowPaddingTopBottom = 10.dp,
                chatAvatarSize = 48.dp,
                headerHorizontalPadding = 16.dp,
                headerVerticalPadding = 8.dp,
                searchBarMinHeight = 48.dp,
                filterChipMinHeight = 34.dp,
                bottomNavHeight = 64.dp,
                fabSize = 54.dp,
                minTouchTarget = 48.dp,
                listBottomContentPadding = 108.dp,
                sectionHeaderSpacing = 6.dp
            )
            LayoutDensity.BALANCED -> ThemeDimensions(
                density = LayoutDensity.BALANCED,
                screenHorizontalPadding = 16.dp,
                sectionGap = 14.dp,
                cardHorizontalMargin = 14.dp,
                cardVerticalSpacing = 5.dp,
                cardInnerPaddingHorizontal = 16.dp,
                cardInnerPaddingVertical = 12.dp,
                chatRowPaddingTopBottom = 13.dp,
                chatAvatarSize = 52.dp,
                headerHorizontalPadding = 16.dp,
                headerVerticalPadding = 10.dp,
                searchBarMinHeight = 50.dp,
                filterChipMinHeight = 36.dp,
                bottomNavHeight = 68.dp,
                fabSize = 56.dp,
                minTouchTarget = 48.dp,
                listBottomContentPadding = 116.dp,
                sectionHeaderSpacing = 8.dp
            )
            LayoutDensity.SPACIOUS -> ThemeDimensions(
                density = LayoutDensity.SPACIOUS,
                screenHorizontalPadding = 18.dp,
                sectionGap = 18.dp,
                cardHorizontalMargin = 16.dp,
                cardVerticalSpacing = 7.dp,
                cardInnerPaddingHorizontal = 18.dp,
                cardInnerPaddingVertical = 15.dp,
                chatRowPaddingTopBottom = 16.dp,
                chatAvatarSize = 56.dp,
                headerHorizontalPadding = 18.dp,
                headerVerticalPadding = 12.dp,
                searchBarMinHeight = 54.dp,
                filterChipMinHeight = 40.dp,
                bottomNavHeight = 72.dp,
                fabSize = 58.dp,
                minTouchTarget = 48.dp,
                listBottomContentPadding = 124.dp,
                sectionHeaderSpacing = 10.dp
            )
        }
    }
}
