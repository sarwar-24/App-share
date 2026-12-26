package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

object QrCodeGenerator {
    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            val fg = Color.rgb(15, 23, 42)
            val bg = Color.WHITE
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) fg else bg
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    /**
     * Renders a branded shareable QR card PNG into cacheDir and returns its FileProvider URI.
     */
    fun saveShareableQrCard(
        context: Context,
        appName: String,
        url: String,
        expiryLabel: String,
    ): Uri? {
        return runCatching {
            val qr = generateQrBitmap(url, 600) ?: return null
            val cardW = 760
            val cardH = 920
            val bitmap = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(244, 247, 252))

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(40f, 40f, cardW - 40f, cardH - 40f), 40f, 40f, cardPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 40f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(37, 99, 235)
                textSize = 26f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 22f
                textAlign = Paint.Align.CENTER
            }

            canvas.drawText(appName.take(26), cardW / 2f, 118f, titlePaint)
            canvas.drawText("App Share • $expiryLabel", cardW / 2f, 162f, subPaint)
            canvas.drawBitmap(qr, (cardW - qr.width) / 2f, 195f, null)
            canvas.drawText("Scan to download APK", cardW / 2f, 835f, footPaint)

            val outDir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
            val outFile = File(outDir, "qr_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
    }
}
