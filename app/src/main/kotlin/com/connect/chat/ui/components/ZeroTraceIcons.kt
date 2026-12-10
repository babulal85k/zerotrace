package com.connect.chat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ui.theme.LocalZeroTraceTokens

/**
 * Custom faceted hexagonal privacy emblem for ZeroTrace v3.0.
 */
@Composable
fun ZeroTraceBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    val tokens = LocalZeroTraceTokens.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f

        val hexPath = Path().apply {
            moveTo(cx, h * 0.06f)
            lineTo(w * 0.90f, h * 0.27f)
            lineTo(w * 0.90f, h * 0.71f)
            lineTo(cx, h * 0.94f)
            lineTo(w * 0.10f, h * 0.71f)
            lineTo(w * 0.10f, h * 0.27f)
            close()
        }

        drawPath(
            path = hexPath,
            brush = Brush.linearGradient(
                colors = listOf(tokens.primaryAccent, tokens.secondaryAccent),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        // Subtle inner facet border
        drawPath(
            path = hexPath,
            color = Color.White.copy(alpha = 0.28f),
            style = Stroke(width = w * 0.045f, join = StrokeJoin.Round)
        )

        // Futuristic Z-trace slash & zero node inside emblem
        val tracePath = Path().apply {
            moveTo(w * 0.34f, h * 0.36f)
            lineTo(w * 0.66f, h * 0.36f)
            lineTo(w * 0.34f, h * 0.64f)
            lineTo(w * 0.66f, h * 0.64f)
        }
        drawPath(
            path = tracePath,
            color = Color.White,
            style = Stroke(
                width = w * 0.105f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.055f,
            center = Offset(cx, cy)
        )
    }
}

enum class ZeroTraceNavGlyph {
    CHATS, GROUPS, STATUS, CALLS, VAULT, SETTINGS
}

/**
 * Custom geometric vector icons drawn cleanly for the v3.0 floating dock.
 */
@Composable
fun ZeroTraceCustomNavIcon(
    glyph: ZeroTraceNavGlyph,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = if (selected) w * 0.095f else w * 0.078f

        when (glyph) {
            ZeroTraceNavGlyph.CHATS -> {
                val bubble = Path().apply {
                    moveTo(w * 0.18f, h * 0.20f)
                    lineTo(w * 0.82f, h * 0.20f)
                    quadraticTo(w * 0.90f, h * 0.20f, w * 0.90f, h * 0.30f)
                    lineTo(w * 0.90f, h * 0.66f)
                    quadraticTo(w * 0.90f, h * 0.76f, w * 0.80f, h * 0.76f)
                    lineTo(w * 0.42f, h * 0.76f)
                    lineTo(w * 0.22f, h * 0.89f)
                    lineTo(w * 0.24f, h * 0.76f)
                    lineTo(w * 0.18f, h * 0.76f)
                    quadraticTo(w * 0.10f, h * 0.76f, w * 0.10f, h * 0.66f)
                    lineTo(w * 0.10f, h * 0.30f)
                    quadraticTo(w * 0.10f, h * 0.20f, w * 0.18f, h * 0.20f)
                    close()
                }
                if (selected) {
                    drawPath(bubble, color = tint.copy(alpha = 0.22f))
                }
                drawPath(
                    bubble,
                    color = tint,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.30f, h * 0.43f),
                    end = Offset(w * 0.70f, h * 0.43f),
                    strokeWidth = strokeWidth * 0.9f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.30f, h * 0.56f),
                    end = Offset(w * 0.56f, h * 0.56f),
                    strokeWidth = strokeWidth * 0.9f,
                    cap = StrokeCap.Round
                )
            }
            ZeroTraceNavGlyph.GROUPS -> {
                // Distinct geometric dual-member group silhouette icon
                val leftHead = Offset(w * 0.37f, h * 0.33f)
                val rightHead = Offset(w * 0.67f, h * 0.37f)
                if (selected) {
                    drawCircle(color = tint.copy(alpha = 0.22f), radius = w * 0.145f, center = leftHead)
                    drawCircle(color = tint.copy(alpha = 0.16f), radius = w * 0.115f, center = rightHead)
                }
                drawCircle(
                    color = tint,
                    radius = w * 0.145f,
                    center = leftHead,
                    style = Stroke(width = strokeWidth)
                )
                drawCircle(
                    color = tint.copy(alpha = 0.85f),
                    radius = w * 0.115f,
                    center = rightHead,
                    style = Stroke(width = strokeWidth * 0.9f)
                )
                val frontBody = Path().apply {
                    moveTo(w * 0.13f, h * 0.80f)
                    cubicTo(w * 0.13f, h * 0.57f, w * 0.61f, h * 0.57f, w * 0.61f, h * 0.80f)
                }
                val backBody = Path().apply {
                    moveTo(w * 0.56f, h * 0.60f)
                    cubicTo(w * 0.72f, h * 0.57f, w * 0.88f, h * 0.65f, w * 0.88f, h * 0.80f)
                }
                if (selected) {
                    val fillFront = Path().apply {
                        addPath(frontBody)
                        close()
                    }
                    drawPath(fillFront, color = tint.copy(alpha = 0.20f))
                }
                drawPath(
                    frontBody,
                    color = tint,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    backBody,
                    color = tint.copy(alpha = 0.85f),
                    style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            ZeroTraceNavGlyph.STATUS -> {
                val center = Offset(w / 2f, h / 2f)
                val outerR = w * 0.39f
                // Segmented orbit ring
                drawArc(
                    color = tint,
                    startAngle = -80f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = tint,
                    startAngle = 40f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = tint.copy(alpha = if (selected) 1f else 0.72f),
                    startAngle = 160f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                if (selected) {
                    drawCircle(color = tint.copy(alpha = 0.25f), radius = w * 0.22f, center = center)
                }
                drawCircle(color = tint, radius = w * 0.11f, center = center)
            }
            ZeroTraceNavGlyph.CALLS -> {
                val handset = Path().apply {
                    moveTo(w * 0.24f, h * 0.18f)
                    quadraticTo(w * 0.16f, h * 0.20f, w * 0.16f, h * 0.30f)
                    cubicTo(w * 0.16f, h * 0.62f, w * 0.38f, h * 0.84f, w * 0.70f, h * 0.84f)
                    quadraticTo(w * 0.80f, h * 0.84f, w * 0.82f, h * 0.74f)
                    lineTo(w * 0.84f, h * 0.64f)
                    quadraticTo(w * 0.84f, h * 0.58f, w * 0.76f, h * 0.56f)
                    lineTo(w * 0.64f, h * 0.53f)
                    quadraticTo(w * 0.58f, h * 0.52f, w * 0.54f, h * 0.57f)
                    lineTo(w * 0.50f, h * 0.62f)
                    cubicTo(w * 0.41f, h * 0.58f, w * 0.37f, h * 0.54f, w * 0.35f, h * 0.46f)
                    lineTo(w * 0.40f, h * 0.42f)
                    quadraticTo(w * 0.45f, h * 0.38f, w * 0.44f, h * 0.32f)
                    lineTo(w * 0.41f, h * 0.21f)
                    quadraticTo(w * 0.39f, h * 0.16f, w * 0.33f, h * 0.16f)
                    close()
                }
                if (selected) {
                    drawPath(handset, color = tint.copy(alpha = 0.22f))
                }
                drawPath(
                    handset,
                    color = tint,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Encrypted wave arc
                drawArc(
                    color = tint,
                    startAngle = -80f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(w * 0.52f, h * 0.14f),
                    size = Size(w * 0.34f, h * 0.34f),
                    style = Stroke(width = strokeWidth * 0.85f, cap = StrokeCap.Round)
                )
            }
            ZeroTraceNavGlyph.VAULT -> {
                val hex = Path().apply {
                    moveTo(w * 0.50f, h * 0.10f)
                    lineTo(w * 0.86f, h * 0.28f)
                    lineTo(w * 0.86f, h * 0.66f)
                    quadraticTo(w * 0.84f, h * 0.82f, w * 0.50f, h * 0.92f)
                    quadraticTo(w * 0.16f, h * 0.82f, w * 0.14f, h * 0.66f)
                    lineTo(w * 0.14f, h * 0.28f)
                    close()
                }
                if (selected) {
                    drawPath(hex, color = tint.copy(alpha = 0.22f))
                }
                drawPath(
                    hex,
                    color = tint,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.11f,
                    center = Offset(w * 0.50f, h * 0.46f),
                    style = Stroke(width = strokeWidth * 0.9f)
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.57f),
                    end = Offset(w * 0.50f, h * 0.68f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
            ZeroTraceNavGlyph.SETTINGS -> {
                // Architectural 3-slider control matrix
                val rows = listOf(0.28f to 0.34f, 0.50f to 0.66f, 0.72f to 0.44f)
                rows.forEach { (yFrac, knobFrac) ->
                    val y = h * yFrac
                    drawLine(
                        color = tint.copy(alpha = 0.65f),
                        start = Offset(w * 0.16f, y),
                        end = Offset(w * 0.84f, y),
                        strokeWidth = strokeWidth * 0.85f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = if (selected) tint else Color.Transparent,
                        radius = w * 0.105f,
                        center = Offset(w * knobFrac, y)
                    )
                    drawCircle(
                        color = tint,
                        radius = w * 0.105f,
                        center = Offset(w * knobFrac, y),
                        style = Stroke(width = strokeWidth * 0.9f)
                    )
                }
            }
        }
    }
}

@Composable
fun ZeroTraceSectionTag(
    label: String,
    modifier: Modifier = Modifier,
    trailing: String? = null
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 12.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tokens.primaryAccent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = tokens.secondaryText
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
        }
    }
}

@Composable
fun ZeroTraceStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = LocalZeroTraceTokens.current.primaryAccent
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(0.6.dp, accent.copy(alpha = 0.42f))
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
