package com.testradar.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentValidatorTest {

    private data class FakeUri(val scheme: String?, val path: String, val mime: String?)

    @Test
    fun `allows only content scheme and safe raster image MIME types`() {
        assertTrue(ShareIntentValidator.isAllowedScheme("content"))
        assertTrue(ShareIntentValidator.isAllowedScheme("CONTENT"))
        assertFalse(ShareIntentValidator.isAllowedScheme("file"))
        assertFalse(ShareIntentValidator.isAllowedScheme("http"))
        assertFalse(ShareIntentValidator.isAllowedScheme("https"))
        assertFalse(ShareIntentValidator.isAllowedScheme(null))

        assertTrue(ShareIntentValidator.isAllowedImageMime("image/png"))
        assertTrue(ShareIntentValidator.isAllowedImageMime("image/jpeg"))
        assertTrue(ShareIntentValidator.isAllowedImageMime("image/webp"))
        assertFalse(ShareIntentValidator.isAllowedImageMime("image/svg+xml"))
        assertFalse(ShareIntentValidator.isAllowedImageMime("text/html"))
        assertFalse(ShareIntentValidator.isAllowedImageMime("application/pdf"))
        assertFalse(ShareIntentValidator.isAllowedImageMime(null))
    }

    @Test
    fun `filterValid rejects unsafe schemes and non-images, deduplicates, and enforces max 8 cap`() {
        val items = listOf(
            FakeUri("file", "/etc/passwd", "image/png"),
            FakeUri("http", "evil.example/img.png", "image/png"),
            FakeUri("content", "/media/doc.pdf", "application/pdf"),
            FakeUri("content", "/media/vector.svg", "image/svg+xml"),
            FakeUri("content", "/media/shot1.png", "image/png"),
            FakeUri("content", "/media/shot1.png", "image/png"), // duplicate
            FakeUri("content", "/media/shot2.jpg", "image/jpeg"),
            FakeUri("content", "/media/shot3.webp", "image/webp"),
            FakeUri("content", "/media/shot4.png", null), // null MIME rejected
            FakeUri("content", "/media/shot5.png", "image/png"),
            FakeUri("content", "/media/shot6.png", "image/png"),
            FakeUri("content", "/media/shot7.png", "image/png"),
            FakeUri("content", "/media/shot8.png", "image/png"),
            FakeUri("content", "/media/shot9.png", "image/png"),
            FakeUri("content", "/media/shot10.png", "image/png") // exceeds cap of 8
        )

        val valid = ShareIntentValidator.filterValid(
            items = items,
            schemeOf = { it.scheme },
            mimeOf = { it.mime },
            keyOf = { "${it.scheme}://${it.path}" }
        )

        assertEquals(ShareIntentValidator.MAX_SHARED_IMAGES, valid.size)
        assertEquals("/media/shot1.png", valid.first().path)
        assertEquals("/media/shot9.png", valid.last().path)
        assertFalse(valid.any { it.path == "/media/shot4.png" })
    }
}
