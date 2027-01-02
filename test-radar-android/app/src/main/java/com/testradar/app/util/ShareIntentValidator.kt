package com.testradar.app.util

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri

/**
 * Validates incoming URIs from Android Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
 * to prevent untrusted `file://` or `http://` URI injection, non-image payloads, or
 * oversized batches.
 */
object ShareIntentValidator {

    const val MAX_SHARED_IMAGES = 8

    fun isAllowedScheme(scheme: String?): Boolean {
        return scheme.equals("content", ignoreCase = true)
    }

    fun isAllowedImageMime(mimeType: String?): Boolean {
        if (mimeType.isNullOrBlank()) return false
        val clean = mimeType.trim().lowercase()
        return clean.startsWith("image/") && !clean.contains("svg")
    }

    /**
     * Pure-Kotlin filter used both at runtime and in JVM unit tests.
     * - Rejects any URI whose scheme is not `content`.
     * - Rejects any URI whose resolved MIME type is null or not a safe raster `image/` type.
     * - Deduplicates by key and caps batch size at [MAX_SHARED_IMAGES].
     */
    fun <T> filterValid(
        items: List<T>,
        schemeOf: (T) -> String?,
        mimeOf: (T) -> String?,
        keyOf: (T) -> String = { it.toString() },
        maxCount: Int = MAX_SHARED_IMAGES
    ): List<T> {
        val seen = HashSet<String>()
        val result = ArrayList<T>(minOf(items.size, maxCount))
        for (item in items) {
            if (result.size >= maxCount) break
            if (!isAllowedScheme(schemeOf(item))) continue
            if (!isAllowedImageMime(mimeOf(item))) continue
            val key = keyOf(item)
            if (seen.add(key)) {
                result.add(item)
            }
        }
        return result
    }

    fun filterSharedUris(context: Context, rawUris: List<Uri>): List<Uri> {
        val resolver = context.contentResolver
        return filterValid(
            items = rawUris,
            schemeOf = { it.scheme },
            mimeOf = { uri ->
                val resolved = runCatching { resolver.getType(uri) }.getOrNull()
                if (!resolved.isNullOrBlank()) {
                    resolved
                } else {
                    // Fallback: probe image header bounds only if ContentResolver omitted MIME
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, opts)
                        }
                        opts.outMimeType
                    }.getOrNull()
                }
            },
            keyOf = { it.toString() }
        )
    }
}
