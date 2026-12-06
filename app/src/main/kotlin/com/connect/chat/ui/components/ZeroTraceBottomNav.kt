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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.connect.chat.ui.theme.emeraldGlow

data class ZeroTraceNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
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
        ZeroTraceNavTab("Chats", Icons.AutoMirrored.Filled.Chat, Icons.Outlined.ChatBubbleOutline, unreadChatsCount),
        ZeroTraceNavTab("Status", Icons.Filled.DonutLarge, Icons.Outlined.DonutLarge, unviewedStatusCount),
        ZeroTraceNavTab("Calls", Icons.Filled.Call, Icons.Outlined.Call, missedCallsCount),
        ZeroTraceNavTab("Vault", Icons.Filled.Shield, Icons.Outlined.Shield, 0),
        ZeroTraceNavTab("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, 0)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = if (tokens.isDark) tokens.secondaryBg.copy(alpha = 0.96f) else tokens.surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(ZeroTraceRadius.pill),
            border = BorderStroke(
                1.dp,
                tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.28f else 0.22f)
            ),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selectedIndex == index
                    val interactionSource = remember { MutableInteractionSource() }

                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected && !reduceMotion) 1.12f else 1.0f,
                        animationSpec = if (reduceMotion) tween(0) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "navIconScale_$index"
                    )

                    val tintColor by animateColorAsState(
                        targetValue = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                        animationSpec = tween(if (reduceMotion) 0 else 180),
                        label = "navTint_$index"
                    )

                    val pillBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.18f else 0.14f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(if (reduceMotion) 0 else 180),
                        label = "navPill_$index"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(index) }
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = if (tab.badgeCount > 0) {
                                    "${tab.label}, ${tab.badgeCount} unread"
                                } else {
                                    tab.label
                                }
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(pillBg)
                                .then(
                                    if (isSelected) {
                                        Modifier.emeraldGlow(tokens.primaryAccent, alpha = 0.18f, radiusScale = 1.2f)
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val iconVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon
                            if (tab.badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = tokens.primaryAccent,
                                            contentColor = Color(0xFF02281F)
                                        ) {
                                            Text(
                                                text = if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = null,
                                        tint = tintColor,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .scale(iconScale)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = null,
                                    tint = tintColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .scale(iconScale)
                                )
                            }
                        }

                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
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
