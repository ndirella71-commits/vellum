package com.vellum.reader.data.provider.zlib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZlibSessionTest {

    private fun sample(expiresAt: Long? = null) = ZlibSession(
        appUserId = "app-user-1",
        remixUserId = "12345",
        remixUserKey = "super-secret-key",
        email = "reader@example.com",
        personalDomain = "https://personal.example",
        publicDomain = "https://public.example",
        readerDomain = "https://reader.example",
        downloadsLimit = 10,
        downloadsUsed = 3,
        capturedAt = 1000L,
        lastQuotaRefreshAt = 2000L,
        lastValidatedAt = 3000L,
        expiresAt = expiresAt,
    )

    @Test
    fun `json round trip preserves every field`() {
        val original = sample(expiresAt = 9000L)
        val decoded = ZlibSessionJson.decode(ZlibSessionJson.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `json round trip preserves null expiry`() {
        val original = sample(expiresAt = null)
        val decoded = ZlibSessionJson.decode(ZlibSessionJson.encode(original))
        assertEquals(original, decoded)
        assertNull(decoded?.expiresAt)
    }

    @Test
    fun `decode returns null for corrupt input`() {
        assertNull(ZlibSessionJson.decode("not json"))
        assertNull(ZlibSessionJson.decode("{}"))
    }

    @Test
    fun `toString never exposes remix credentials`() {
        val text = sample().toString()
        assertFalse(text.contains("super-secret-key"))
        assertFalse(text.contains("12345"))
        assertTrue(text.contains("reader@example.com"))
    }

    @Test
    fun `expiry flag follows expiresAt`() {
        assertFalse(sample(expiresAt = null).isExpired)
        assertTrue(sample(expiresAt = 1L).isExpired)
    }

    @Test
    fun `quota is derived from session counters`() {
        val quota = sample().quota
        assertEquals(10, quota.limit)
        assertEquals(3, quota.used)
        assertEquals(7, quota.remaining)
    }

    @Test
    fun `personal domain normalisation`() {
        assertEquals("https://personal.example", ZlibLoginFinalizer.normalizeDomain("personal.example"))
        assertEquals("https://personal.example", ZlibLoginFinalizer.normalizeDomain("  https://personal.example/  "))
        assertEquals("http://personal.example", ZlibLoginFinalizer.normalizeDomain("http://personal.example"))
        assertNull(ZlibLoginFinalizer.normalizeDomain(""))
        assertNull(ZlibLoginFinalizer.normalizeDomain("   "))
        assertNull(ZlibLoginFinalizer.normalizeDomain("not-a-domain"))
    }
}
