package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compresses user-selected images from Android's zero-permission Photo Picker into compact
 * JPEG data URIs optimized for mobile networks and Firestore document size bounds (<= 140 KB).
 */
object MediaUtils {
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    suspend fun compressUriToDataUri(
        context: Context,
        uri: Uri,
        lowDataMode: Boolean = false,
        maxDimension: Int = if (lowDataMode) 360 else 520,
    ): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.applicationContext.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

            var sampleSize = 1
            val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
            while (longest / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val scale = minOf(
                1f,
                maxDimension.toFloat() / max(decoded.width, decoded.height).toFloat(),
            )
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    max(1, (decoded.width * scale).roundToInt()),
                    max(1, (decoded.height * scale).roundToInt()),
                    true,
                ).also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }

            var quality = if (lowDataMode) 52 else 68
            var encoded: String
            val stream = ByteArrayOutputStream()
            do {
                stream.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                encoded = DATA_URI_PREFIX + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                quality -= 10
            } while (encoded.length > 155_000 && quality >= 25)

            scaled.recycle()
            if (encoded.length <= 175_000) encoded else null
        } catch (_: Exception) {
            null
        }
    }

    fun decodeDataUriToBitmap(dataUri: String): Bitmap? {
        if (!dataUri.startsWith("data:image")) return null
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex == -1 || commaIndex >= dataUri.length - 1) return null
        return try {
            val bytes = Base64.decode(dataUri.substring(commaIndex + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun extractHashtags(text: String): List<String> {
        val regex = Regex("#([a-zA-Z0-9_]{2,30})")
        return regex.findAll(text)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(15)
            .toList()
    }

    fun sanitizeUsername(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9_]"), "")
            .take(24)
    }

    fun isValidUsername(username: String): Boolean {
        return username.matches(Regex("^[a-z0-9_]{3,24}$"))
    }
}
