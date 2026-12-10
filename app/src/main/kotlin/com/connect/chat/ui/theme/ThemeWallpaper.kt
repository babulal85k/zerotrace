package com.connect.chat.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Local chat background wallpaper storage & rendering utilities for the Universal Theme Engine.
 * Copies user-selected images into app-private storage (`filesDir/theme_wallpapers`) so URI access
 * never expires across app restarts and remains completely isolated from encrypted message data.
 */
object ThemeWallpaperStorage {

    private const val WALLPAPER_DIR = "theme_wallpapers"
    private const val FILE_PREFIX = "chat_wallpaper_"
    private const val MAX_DIMENSION_PX = 1920
    private const val JPEG_QUALITY = 90

    suspend fun saveLocalWallpaperFromUri(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val openedBounds = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                true
            } ?: false
            if (!openedBounds) {
                error("Unable to open selected image.")
            }

            val srcWidth = bounds.outWidth
            val srcHeight = bounds.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) {
                error("Selected file is not a supported image.")
            }

            val sampleSize = computeInSampleSize(srcWidth, srcHeight, MAX_DIMENSION_PX)
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: error("Failed to decode selected wallpaper image.")

            val exifOrientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val oriented = applyExifOrientation(decoded, exifOrientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }

            val scaled = downscaleIfNeeded(oriented, MAX_DIMENSION_PX)
            if (scaled !== oriented) {
                oriented.recycle()
            }

            val dir = File(context.filesDir, WALLPAPER_DIR).apply { mkdirs() }
            val outFile = File(dir, "$FILE_PREFIX${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out ->
                val ok = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                if (!ok) error("Failed to save wallpaper file.")
            }
            scaled.recycle()
            outFile.absolutePath
        }
    }

    private val wallpaperBitmapCache = LruCache<String, ImageBitmap>(3)

    fun getCachedWallpaper(path: String?, maxDimensionPx: Int = MAX_DIMENSION_PX): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return wallpaperBitmapCache.get("$path|$maxDimensionPx")
    }

    fun cacheWallpaper(path: String, maxDimensionPx: Int, bitmap: ImageBitmap) {
        wallpaperBitmapCache.put("$path|$maxDimensionPx", bitmap)
    }

    fun deleteManagedWallpaperFile(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        wallpaperBitmapCache.snapshot().keys.forEach { key ->
            if (key.startsWith("$path|")) wallpaperBitmapCache.remove(key)
        }
        runCatching {
            val dir = File(context.filesDir, WALLPAPER_DIR).canonicalFile
            val target = File(path).canonicalFile
            if (target.parentFile == dir && target.exists()) {
                target.delete()
            }
        }
    }

    fun pruneUnusedWallpapers(context: Context, keepPath: String?) {
        runCatching {
            val dir = File(context.filesDir, WALLPAPER_DIR)
            if (!dir.exists() || !dir.isDirectory) return
            val keepCanonical = keepPath?.takeIf { it.isNotBlank() }?.let { File(it).canonicalPath }
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(FILE_PREFIX) && file.canonicalPath != keepCanonical) {
                    file.delete()
                }
            }
        }
    }

    fun decodeFileForDisplay(path: String, maxDimensionPx: Int = MAX_DIMENSION_PX): Bitmap? {
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while (longest / 2 >= maxDim) {
            longest /= 2
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}

@Composable
fun rememberLocalWallpaperBitmap(
    path: String?,
    maxDimensionPx: Int = 1920
): ImageBitmap? {
    val cached = remember(path, maxDimensionPx) {
        ThemeWallpaperStorage.getCachedWallpaper(path, maxDimensionPx)
    }
    val imageBitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = path, key2 = maxDimensionPx) {
        if (path.isNullOrBlank()) {
            value = null
        } else {
            val hit = ThemeWallpaperStorage.getCachedWallpaper(path, maxDimensionPx)
            if (hit != null) {
                value = hit
            } else {
                value = withContext(Dispatchers.IO) {
                    ThemeWallpaperStorage.decodeFileForDisplay(path, maxDimensionPx)?.asImageBitmap()?.also {
                        ThemeWallpaperStorage.cacheWallpaper(path, maxDimensionPx, it)
                    }
                }
            }
        }
    }
    return imageBitmap
}

@Composable
fun ChatWallpaperLayer(
    wallpaperPath: String?,
    dimAlpha: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    maxDimensionPx: Int = 1920
) {
    val bitmap = rememberLocalWallpaperBitmap(path = wallpaperPath, maxDimensionPx = maxDimensionPx) ?: return
    val clampedDim = dimAlpha.coerceIn(
        ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
        ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
    )
    val scrimColor = if (isDark) {
        Color(0xFF040D1A).copy(alpha = clampedDim)
    } else {
        Color(0xFFF6F9FF).copy(alpha = (clampedDim * 0.85f).coerceIn(0f, 0.72f))
    }

    Box(modifier = modifier) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (scrimColor.alpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
        }
    }
}
