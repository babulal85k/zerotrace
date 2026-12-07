package com.connect.chat.data.invite

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.connect.chat.ui.components.QrEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object InviteQrUtils {

    /**
     * Generates a styled Midnight Navy + Electric Blue QR Invitation Bitmap
     * containing a crisp high-contrast white quiet zone for reliable scanning.
     */
    fun generateInviteQrBitmap(
        inviteUrl: String,
        inviterName: String,
        referralCode: String,
        widthPx: Int = 960,
        heightPx: Int = 1140
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Midnight Navy card background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#061326")
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), bgPaint)

        // Outer Electric Blue border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = android.graphics.Color.parseColor("#0878F9")
        }
        canvas.drawRoundRect(
            RectF(24f, 24f, widthPx - 24f, heightPx - 24f),
            44f,
            44f,
            borderPaint
        )

        // Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 52f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("ZeroTrace Invite", widthPx / 2f, 112f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#56A9FF")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        val safeName = inviterName.trim().take(28).ifBlank { "ZeroTrace User" }
        canvas.drawText("Connect privately with $safeName", widthPx / 2f, 158f, subtitlePaint)

        // White QR container with quiet zone
        val qrBoxSize = (widthPx * 0.72f).toInt()
        val qrLeft = (widthPx - qrBoxSize) / 2f
        val qrTop = 200f
        val qrBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
        }
        canvas.drawRoundRect(
            RectF(qrLeft, qrTop, qrLeft + qrBoxSize, qrTop + qrBoxSize),
            36f,
            36f,
            qrBgPaint
        )

        val matrix = QrEncoder.encode(inviteUrl)
        val count = matrix.size
        if (count > 0) {
            val quietMargin = qrBoxSize * 0.08f
            val innerSize = qrBoxSize - quietMargin * 2f
            val cellSize = innerSize / count.toFloat()
            val modulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#061326")
            }
            for (y in 0 until count) {
                for (x in 0 until count) {
                    if (matrix[y][x]) {
                        val left = qrLeft + quietMargin + x * cellSize
                        val top = qrTop + quietMargin + y * cellSize
                        canvas.drawRect(
                            left,
                            top,
                            left + cellSize + 0.6f,
                            top + cellSize + 0.6f,
                            modulePaint
                        )
                    }
                }
            }
        }

        // Referral code footer pill
        val pillTop = qrTop + qrBoxSize + 44f
        val pillRect = RectF(96f, pillTop, widthPx - 96f, pillTop + 100f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0E223F")
        }
        canvas.drawRoundRect(pillRect, 24f, 24f, pillPaint)
        canvas.drawRoundRect(pillRect, 24f, 24f, borderPaint)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#19C8FF")
            textSize = 38f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(referralCode, widthPx / 2f, pillTop + 62f, codePaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#9CB3D1")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan to connect • Zero cloud message storage", widthPx / 2f, heightPx - 58f, footerPaint)

        return bitmap
    }

    suspend fun saveQrBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String = "ZeroTrace_Invite_${System.currentTimeMillis()}.png"
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ZeroTrace")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: error("Unable to create image entry in gallery.")
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    error("Failed to compress QR image.")
                }
            } ?: error("Unable to open gallery output stream.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        }
    }

    suspend fun shareQrBitmap(
        context: Context,
        bitmap: Bitmap,
        inviteUrl: String,
        referralCode: String,
        inviterName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.cacheDir, "invite_qr").apply { mkdirs() }
            val file = File(cacheDir, "zerotrace_invite_qr.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareText = buildString {
                append("$inviterName invited you to connect privately on ZeroTrace.\n")
                append("Tap the link or scan the QR code to accept:\n")
                append(inviteUrl)
                if (referralCode.isNotBlank()) {
                    append("\nReferral code: $referralCode")
                }
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ZeroTrace QR Invitation").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
        }
    }
}
