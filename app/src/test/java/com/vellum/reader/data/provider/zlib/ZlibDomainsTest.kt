package com.vellum.reader.data.provider.zlib

import org.junit.Assert.assertEquals
import org.junit.Test

class ZlibDomainsTest {

    @Test
    fun `clone domains in reader and download urls are rewritten to z-lib sk`() {
        assertEquals(
            "https://reader.z-lib.sk/read/abc",
            ZlibDomains.sanitizeOfficialUrl("https://reader.z-library.bz/read/abc"),
        )
        assertEquals(
            "https://z-lib.sk/book/1/x",
            ZlibDomains.sanitizeOfficialUrl("https://z-library.bz/book/1/x"),
        )
        assertEquals(
            "https://z-lib.sk/book/1/x",
            ZlibDomains.sanitizeOfficialUrl("https://www.z-library.bz/book/1/x"),
        )
        assertEquals(
            "https://reader.z-lib.help/read/abc",
            ZlibDomains.sanitizeOfficialUrl("https://reader.z-lib.help/read/abc"),
        )
        assertEquals("", ZlibDomains.sanitizeOfficialUrl(""))
    }

    @Test
    fun `legacy session on clone domain migrates to official host`() {
        val legacy = ZlibSession(
            appUserId = "u",
            remixUserId = "1",
            remixUserKey = "k",
            publicDomain = "https://z-library.bz",
            personalDomain = "https://z-library.bz",
        )
        val cleaned = ZlibDomains.sanitizeSession(legacy)
        assertEquals("https://z-lib.sk", cleaned.publicDomain)
        assertEquals("https://z-lib.sk", cleaned.personalDomain)

        val personal = legacy.copy(publicDomain = "https://z-lib.sk", personalDomain = "https://my.personal.example")
        assertEquals(personal, ZlibDomains.sanitizeSession(personal))
    }
}
