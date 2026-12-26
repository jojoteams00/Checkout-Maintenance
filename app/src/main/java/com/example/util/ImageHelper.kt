package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object ImageHelper {
    private const val MAX_EDGE_PX = 640
    private const val MAX_JPEG_BYTES = 185_000

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun compressUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                // First pass: decode bounds
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return@withContext Result.failure(IllegalArgumentException("Could not read image."))
                }

                // Compute power-of-two sample size
                var sampleSize = 1
                val maxDim = max(bounds.outWidth, bounds.outHeight)
                while (maxDim / sampleSize > MAX_EDGE_PX * 2) {
                    sampleSize *= 2
                }

                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                } ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode image."))

                val scaled = scaleDown(decoded, MAX_EDGE_PX)
                if (scaled !== decoded) decoded.recycle()

                // Compress JPEG iteratively to fit comfortably inside Firestore rules (<= 350KB base64)
                var quality = 80
                var jpegBytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    jpegBytes = out.toByteArray()
                    quality -= 12
                } while (jpegBytes.size > MAX_JPEG_BYTES && quality >= 30)

                scaled.recycle()

                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                if (b64.length > 345_000) {
                    return@withContext Result.failure(IllegalArgumentException("Image is still too large after compression."))
                }
                Result.success(b64)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = max(w, h)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val newW = (w * ratio).roundToInt().coerceAtLeast(1)
        val newH = (h * ratio).roundToInt().coerceAtLeast(1)
        val matrix = Matrix().apply { postScale(newW.toFloat() / w, newH.toFloat() / h) }
        return Bitmap.createBitmap(bitmap, 0, 0, w, h, matrix, true)
    }
}
