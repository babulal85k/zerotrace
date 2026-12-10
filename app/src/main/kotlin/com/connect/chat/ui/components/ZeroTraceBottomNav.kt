package com.connect.chat.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.themeGlow

data class ZeroTraceNavTab(
    val label: String,
    val glyph: ZeroTraceNavGlyph,
    val badgeCount: Int = 0
)

@Composable
fun ZeroTraceBottomNav(
    selectedIndex: Int,
    unreadChatsCount: Int,
    unreadGroupsCount: Int,
    unviewedStatusCount: Int,
    missedCallsCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalThemeConfig.current
    val colors = config.colors
    val dims = config.dimensions
    val shapes = config.shapes
    val effects = config.effects
    val animations = config.animations
    val isDark = colors.isDark
    val navAnimEnabled = !animations.isReducedOrOff && animations.navigationTransitionAnimated
    val transitionMs = if (navAnimEnabled) animations.navigationTransitionMs else 0

    val tabs = remember(unreadChatsCount, unreadGroupsCount, unviewedStatusCount, missedCallsCount) {
        listOf(
            ZeroTraceNavTab("Chats", ZeroTraceNavGlyph.CHATS, unreadChatsCount),
            ZeroTraceNavTab("Groups", ZeroTraceNavGlyph.GROUPS, unreadGroupsCount),
            ZeroTraceNavTab("Status", ZeroTraceNavGlyph.STATUS, unviewedStatusCount),
            ZeroTraceNavTab("Calls", ZeroTraceNavGlyph.CALLS, missedCallsCount),
            ZeroTraceNavTab("Vault", ZeroTraceNavGlyph.VAULT, 0),
            ZeroTraceNavTab("Settings", ZeroTraceNavGlyph.SETTINGS, 0)
        )
    }

    val barTopSheen = remember(isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.045f else 0.45f),
                Color.Transparent
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = (dims.cardHorizontalMargin - 2.dp).coerceAtLeast(8.dp), vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.navBarBackground,
            shape = shapes.navBarShape,
            border = BorderStroke(
                width = effects.cardBorderWidth,
                brush = config.gradients.cardBorderBrush
            ),
            shadowElevation = if (effects.isGlowEnabled) 14.dp else 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barTopSheen)
                    .height(dims.bottomNavHeight)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selectedIndex == index
                    val interactionSource = remember { MutableInteractionSource() }

                    val iconScaleState = animateFloatAsState(
                        targetValue = if (isSelected && navAnimEnabled) 1.08f else 1.0f,
                        animationSpec = if (!navAnimEnabled) tween(0) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "navIconScale_$index"
                    )

                    val indicatorProgressState = animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = tween(transitionMs),
                        label = "navBarWidth_$index"
                    )

                    val tintColor by animateColorAsState(
                        targetValue = if (isSelected) colors.primaryAccent else colors.secondaryText,
                        animationSpec = tween(transitionMs),
                        label = "navTint_$index"
                    )

                    val activeBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            colors.primaryAccent.copy(alpha = if (isDark) 0.16f else 0.13f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(transitionMs),
                        label = "navBg_$index"
                    )

                    val badgeLabel = when (tab.glyph) {
                        ZeroTraceNavGlyph.CHATS -> "${tab.badgeCount} unread"
                        ZeroTraceNavGlyph.GROUPS -> "${tab.badgeCount} unread group messages"
                        ZeroTraceNavGlyph.STATUS -> "${tab.badgeCount} new"
                        ZeroTraceNavGlyph.CALLS -> "${tab.badgeCount} missed"
                        else -> "${tab.badgeCount}"
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = dims.minTouchTarget, minHeight = dims.minTouchTarget)
                            .padding(horizontal = 1.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(activeBg)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(index) }
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = if (tab.badgeCount > 0) {
                                    "${tab.label}, $badgeLabel"
                                } else {
                                    tab.label
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Top theme highlight locator pill (phase-deferred to Draw/Graphics)
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(2.5.dp)
                                .graphicsLayer {
                                    val p = indicatorProgressState.value
                                    scaleX = p
                                    alpha = p
                                }
                                .clip(CircleShape)
                                .background(config.gradients.highlightBrush)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Box(
                            modifier = Modifier.then(
                                if (isSelected && effects.isGlowEnabled) {
                                    Modifier.themeGlow(colors.glowColor, alpha = effects.componentGlowAlpha, radiusScale = 1.3f)
                                } else {
                                    Modifier
                                }
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            ZeroTraceCustomNavIcon(
                                glyph = tab.glyph,
                                selected = isSelected,
                                tint = tintColor,
                                size = 20.dp,
                                modifier = Modifier.graphicsLayer {
                                    val s = iconScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                            )

                            if (tab.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 9.dp, y = (-5).dp)
                                        .defaultMinSize(minWidth = 16.dp)
                                        .height(15.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.primaryAccent)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.onAccent,
                                        lineHeight = 9.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = tab.label,
                            fontSize = 9.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = tintColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
