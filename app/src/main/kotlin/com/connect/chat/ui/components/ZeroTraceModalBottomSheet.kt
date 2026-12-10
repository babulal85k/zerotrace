package com.connect.chat.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Stabilized Material 3 ModalBottomSheet wrapper that eliminates upward-scroll/overscroll
 * vertical jumping and spring overshoot bounce while preserving smooth downward swipe-to-dismiss.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZeroTraceModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissEnabled: Boolean = true,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    maxHeightFraction: Float? = null,
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.(dismissSheet: () -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetDragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
    val dismissVelocityPx = remember(density) { with(density) { 650.dp.toPx() } }

    fun dismissSheet() {
        if (!dismissEnabled) return
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismissRequest()
            }
        }
    }

    val downwardDismissNestedScroll = remember(dismissEnabled, dismissThresholdPx, dismissVelocityPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val current = sheetDragOffsetY.value
                if (current > 0f && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = maxOf(available.y, -current)
                    val next = (current + consumedY).coerceAtLeast(0f)
                    scope.launch { sheetDragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (dismissEnabled && source == NestedScrollSource.UserInput && available.y > 0f) {
                    val next = (sheetDragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { sheetDragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                // Consume upward overscroll remainder so ModalBottomSheet never bounces or shifts.
                if (source == NestedScrollSource.UserInput && available.y < 0f) {
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val current = sheetDragOffsetY.value
                if (current > 0f) {
                    if (dismissEnabled && (current > dismissThresholdPx || available.y > dismissVelocityPx)) {
                        dismissSheet()
                    } else {
                        sheetDragOffsetY.animateTo(0f, tween(180))
                    }
                    return available
                }
                return if (available.y < 0f) available else Velocity.Zero
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (dismissEnabled) onDismissRequest() },
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (maxHeightFraction != null) Modifier.fillMaxHeight(maxHeightFraction) else Modifier)
                .graphicsLayer { translationY = sheetDragOffsetY.value }
                .nestedScroll(downwardDismissNestedScroll)
                .pointerInput(dismissEnabled, dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            if (!dismissEnabled) return@detectVerticalDragGestures
                            val current = sheetDragOffsetY.value
                            val next = (current + dragAmount).coerceAtLeast(0f)
                            if (dragAmount > 0f || current > 0f) {
                                change.consume()
                                scope.launch { sheetDragOffsetY.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (dismissEnabled && sheetDragOffsetY.value > dismissThresholdPx) {
                                    dismissSheet()
                                } else if (sheetDragOffsetY.value > 0f) {
                                    sheetDragOffsetY.animateTo(0f, tween(180))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                if (sheetDragOffsetY.value > 0f) {
                                    sheetDragOffsetY.animateTo(0f, tween(180))
                                }
                            }
                        }
                    )
                }
        ) {
            if (showDragHandle) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    BottomSheetDefaults.DragHandle()
                }
            }
            content(::dismissSheet)
        }
    }
}
