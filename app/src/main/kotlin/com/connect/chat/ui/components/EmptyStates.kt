package com.connect.chat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.themeGlow

@Composable
fun EmptyChatsState(
    onStartConversation: () -> Unit,
    onFindPeople: () -> Unit,
    onInviteFriends: () -> Unit = {},
    peopleSearchEnabled: Boolean = true,
    invitesEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val shapes = themeConfig.shapes
    val dims = themeConfig.dimensions
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = dims.screenHorizontalPadding + 8.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            shape = shapes.elevatedCardShape,
            elevated = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .themeGlow(
                            color = themeConfig.colors.glowColor,
                            alpha = effects.componentGlowAlpha,
                            radiusScale = 0.95f
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    FuturisticChatOrbIllustration(
                        accent = tokens.primaryAccent,
                        secondary = tokens.secondaryAccent,
                        surface = tokens.surface
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                ZeroTraceStatusChip(text = "EPHEMERAL RELAY READY")

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Your conversations start here",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Connect privately with people you trust.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.secondaryText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onStartConversation,
                    shape = shapes.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Start a conversation",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                if (peopleSearchEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onFindPeople,
                        shape = shapes.buttonShape,
                        border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonSearch,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Find people",
                            color = tokens.primaryAccent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }

                if (invitesEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onInviteFriends,
                        shape = shapes.buttonShape,
                        border = BorderStroke(1.dp, tokens.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Invite friends",
                            color = tokens.primaryText,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "• Local SQLite Storage",
                        fontSize = 11.sp,
                        color = tokens.secondaryText
                    )
                    Text(
                        text = "• Zero Cloud Retention",
                        fontSize = 11.sp,
                        color = tokens.secondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun FuturisticChatOrbIllustration(
    accent: Color,
    secondary: Color,
    surface: Color
) {
    Canvas(modifier = Modifier.size(124.dp)) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)

        // Concentric telemetry rings
        drawCircle(
            color = accent.copy(alpha = 0.14f),
            radius = w * 0.46f,
            center = center,
            style = Stroke(width = 1.5f)
        )
        drawCircle(
            color = accent.copy(alpha = 0.24f),
            radius = w * 0.36f,
            center = center,
            style = Stroke(width = 1.5f)
        )

        // Back frosted secondary bubble
        drawRoundRect(
            color = surface.copy(alpha = 0.95f),
            topLeft = Offset(w * 0.30f, h * 0.18f),
            size = Size(w * 0.56f, h * 0.38f),
            cornerRadius = CornerRadius(24f, 24f)
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.40f),
            topLeft = Offset(w * 0.30f, h * 0.18f),
            size = Size(w * 0.56f, h * 0.38f),
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 2.2f)
        )

        // Foreground primary gradient bubble
        val bubbleLeft = w * 0.14f
        val bubbleTop = h * 0.36f
        val bubbleW = w * 0.62f
        val bubbleH = h * 0.42f

        drawRoundRect(
            brush = Brush.linearGradient(listOf(accent, secondary)),
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleW, bubbleH),
            cornerRadius = CornerRadius(26f, 26f)
        )

        val tail = Path().apply {
            moveTo(bubbleLeft + bubbleW * 0.22f, bubbleTop + bubbleH - 2f)
            lineTo(bubbleLeft + bubbleW * 0.10f, bubbleTop + bubbleH + h * 0.11f)
            lineTo(bubbleLeft + bubbleW * 0.38f, bubbleTop + bubbleH - 2f)
            close()
        }
        drawPath(tail, color = secondary)

        // Signal node & encrypted bars
        val lineY1 = bubbleTop + bubbleH * 0.38f
        val lineY2 = bubbleTop + bubbleH * 0.64f
        drawLine(
            color = Color.White,
            start = Offset(bubbleLeft + bubbleW * 0.22f, lineY1),
            end = Offset(bubbleLeft + bubbleW * 0.78f, lineY1),
            strokeWidth = 5.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.78f),
            start = Offset(bubbleLeft + bubbleW * 0.22f, lineY2),
            end = Offset(bubbleLeft + bubbleW * 0.56f, lineY2),
            strokeWidth = 5.5f,
            cap = StrokeCap.Round
        )
    }
}
