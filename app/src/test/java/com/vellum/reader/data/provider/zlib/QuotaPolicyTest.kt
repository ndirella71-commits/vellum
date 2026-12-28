package com.vellum.reader.data.provider.zlib

import com.vellum.reader.domain.model.Quota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaPolicyTest {

    @Test
    fun `download is allowed while used is below limit`() {
        val quota = Quota(limit = 10, used = 3)
        assertTrue(QuotaPolicy.canDownload(quota))
        assertNull(QuotaPolicy.refusalMessage(quota))
        assertEquals("7 of 10 left today", quota.displayText)
        assertEquals(7, quota.remaining)
    }

    @Test
    fun `download is refused when used reaches limit`() {
        val quota = Quota(limit = 10, used = 10)
        assertFalse(QuotaPolicy.canDownload(quota))
        assertEquals(ZlibConstants.QUOTA_EXHAUSTED_MESSAGE, QuotaPolicy.refusalMessage(quota))
        assertEquals("Daily Z-Library download limit reached. Resets at 00:00 UTC.", QuotaPolicy.refusalMessage(quota))
        assertEquals(0, quota.remaining)
        assertTrue(quota.isExhausted)
    }

    @Test
    fun `remaining never goes negative when used exceeds limit`() {
        val quota = Quota(limit = 10, used = 14)
        assertTrue(quota.isExhausted)
        assertEquals(0, quota.remaining)
        assertEquals("0 of 10 left today", quota.displayText)
    }

    @Test
    fun `profile values are clamped to non-negative`() {
        val quota = QuotaPolicy.fromProfile(downloadsLimit = -1, downloadsToday = -5)
        assertEquals(0, quota.limit)
        assertEquals(0, quota.used)
        assertFalse(quota.isExhausted)
    }

    @Test
    fun `zero limit is treated as not exhausted`() {
        val quota = Quota(limit = 0, used = 0)
        assertFalse(quota.isExhausted)
        assertTrue(QuotaPolicy.canDownload(quota))
    }
}
