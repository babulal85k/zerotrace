package com.connect.chat.ui.groupcall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.livekit.android.compose.ui.RendererType
import io.livekit.android.compose.ui.ScaleType
import io.livekit.android.compose.ui.VideoTrackView
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack

@Composable
fun GroupCallVideoRenderer(
    videoTrackHandle: Any?,
    roomHandle: Any?,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    fitInside: Boolean = false
) {
    val videoTrack = videoTrackHandle as? VideoTrack
    val room = roomHandle as? Room
    if (videoTrack != null && room != null) {
        VideoTrackView(
            videoTrack = videoTrack,
            modifier = modifier,
            passedRoom = room,
            mirror = mirror,
            scaleType = if (fitInside) ScaleType.FitInside else ScaleType.Fill,
            rendererType = RendererType.Texture
        )
    } else {
        Box(modifier = modifier.background(Color.Black.copy(alpha = 0.25f)))
    }
}
