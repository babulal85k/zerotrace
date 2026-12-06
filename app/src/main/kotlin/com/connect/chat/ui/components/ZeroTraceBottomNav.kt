package com.connect.chat.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow

data class ZeroTraceNavTab(
    val label: String,
    val glyph: ZeroTraceNavGlyph,
    val badgeCount: Int = 0
)

@Composable
fun ZeroTraceBottomNav(
    selectedIndex: Int,
    unreadChatsCount: Int,
    unviewedStatusCount: Int,
    missedCallsCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = LocalReduceMotion.current

    val tabs = listOf(
        ZeroTraceNavTab("Chats", ZeroTraceNavGlyph.CHATS, unreadChatsCount),
        ZeroTraceNavTab("Status", ZeroTraceNavGlyph.STATUS, unviewedStatusCount),
        ZeroTraceNavTab("Calls", ZeroTraceNavGlyph.CALLS, missedCallsCount),
        ZeroTraceNavTab("Vault", ZeroTraceNavGlyph.VAULT, 0),
        ZeroTraceNavTab("Settings", ZeroTraceNavGlyph.SETTINGS, 0)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (tokens.isDark) tokens.secondaryBg.copy(alpha = 0.94f) else tokens.surface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(ZeroTraceRadius.pill),
            border = BorderStroke(
                width = 0.9.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.34f else 0.25f),
                        tokens.divider.copy(alpha = 0.55f),
                        tokens.secondaryAccent.copy(alpha = if (tokens.isDark) 0.22f else 0.16f)
                    )
                )
            ),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (tokens.isDark) 0.045f else 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    .height(68.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selectedIndex == index
                    val interactionSource = remember { MutableInteractionSource() }

                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected && !reduceMotion) 1.08f else 1.0f,
                        animationSpec = if (reduceMotion) tween(0) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "navIconScale_$index"
                    )

                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 0.dp,
                        animationSpec = tween(if (reduceMotion) 0 else 200),
                        label = "navBarWidth_$index"
                    )

                    val tintColor by animateColorAsState(
                        targetValue = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                        animationSpec = tween(if (reduceMotion) 0 else 180),
                        label = "navTint_$index"
                    )

                    val activeBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.16f else 0.13f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(if (reduceMotion) 0 else 180),
                        label = "navBg_$index"
                    )

                    val badgeLabel = when (tab.glyph) {
                        ZeroTraceNavGlyph.CHATS -> "${tab.badgeCount} unread"
                        ZeroTraceNavGlyph.STATUS -> "${tab.badgeCount} new"
                        ZeroTraceNavGlyph.CALLS -> "${tab.badgeCount} missed"
                        else -> "${tab.badgeCount}"
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
                            .padding(horizontal = 2.dp, vertical = 5.dp)
                            .clip(RoundedCornerShape(22.dp))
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
                        // Top electric blue locator pill
                        Box(
                            modifier = Modifier
                                .width(indicatorWidth)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(tokens.highlightGradient)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Box(
                            modifier = Modifier.then(
                                if (isSelected) {
                                    Modifier.blueGlow(tokens.primaryAccent, alpha = 0.24f, radiusScale = 1.3f)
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
                                size = 21.dp,
                                modifier = Modifier.scale(iconScale)
                            )

                            if (tab.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 10.dp, y = (-5).dp)
                                        .defaultMinSize(minWidth = 17.dp)
                                        .height(16.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tokens.primaryAccent)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tokens.onAccent,
                                        lineHeight = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = tab.label,
                            fontSize = 10.5.sp,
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
