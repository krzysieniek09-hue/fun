package com.testradar.app.data.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class ScreenshotParserCoordinator(
    private val context: Context,
    private val geminiVisionParser: GeminiVisionParser = GeminiVisionParser()
) {

    suspend fun parseUris(
        uris: List<Uri>,
        settings: AppSettings,
        existingTests: List<TestItem>,
        referenceDate: LocalDate = LocalDate.now(),
        forceOfflineOcr: Boolean = false
    ): ParseResult {
        if (uris.isEmpty()) {
            return ParseResult.Error("Select at least one Vulcan screenshot.")
        }

        val useOffline = forceOfflineOcr || settings.useOfflineOcr || settings.geminiApiKey.isBlank()

        val rawResult = if (useOffline) {
            OfflineOcrParser.parseImages(context, uris, referenceDate)
        } else {
            val encoded = encodeUrisForGemini(uris)
            if (encoded.isEmpty()) {
                return ParseResult.Error("Could not read the selected image files.")
            }
            geminiVisionParser.parse(
                images = encoded,
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
                referenceDate = referenceDate
            )
        }

        return when (rawResult) {
            is ParseResult.Error -> rawResult
            is ParseResult.Success -> {
                val deduped = DeduplicationEngine.mergeDrafts(
                    existing = existingTests,
                    incoming = rawResult.drafts
                )
                ParseResult.Success(drafts = deduped, engineUsed = rawResult.engineUsed)
            }
        }
    }

    private suspend fun encodeUrisForGemini(uris: List<Uri>): List<EncodedImage> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> encodeSingleImage(uri) }
        }

    private fun encodeSingleImage(uri: Uri): EncodedImage? {
        val scaled = decodeSafeBitmap(context, uri, maxDim = 1600) ?: return null
        return try {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            EncodedImage(mimeType = "image/jpeg", base64Data = b64)
        } catch (_: Exception) {
            null
        } finally {
            scaled.recycle()
        }
    }

    companion object {
        private const val MAX_PIXELS = 100_000_000L

        /**
         * Safely decodes an image URI with decompression-bomb protection (>100 MP rejected)
         * and downscales so the longest side does not exceed [maxDim].
         * Caller is responsible for recycling the returned [Bitmap].
         */
        internal fun decodeSafeBitmap(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
            return runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }

                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                val totalPixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
                if (totalPixels > MAX_PIXELS) return null

                var sampleSize = 1
                val longest = maxOf(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return null

                try {
                    val scaled = scaleBitmapIfNeeded(decoded, maxDim)
                    if (scaled !== decoded) {
                        decoded.recycle()
                    }
                    scaled
                } catch (t: Throwable) {
                    decoded.recycle()
                    throw t
                }
            }.getOrNull()
        }

        private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            val longest = maxOf(w, h)
            if (longest <= maxDim) return bitmap
            val ratio = maxDim.toFloat() / longest.toFloat()
            return Bitmap.createScaledBitmap(
                bitmap,
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
                true
            )
        }
    }
}
