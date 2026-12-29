package com.vellum.reader.data.provider.zlib

import org.junit.Assert.assertEquals
import org.junit.Test

class ZlibSiteUrlsTest {

    @Test
    fun `search url encodes spaces`() {
        assertEquals("https://z-lib.sk/s/harry%20potter", ZlibSiteUrls.searchUrl("harry potter"))
    }

    @Test
    fun `book page url uses id and hash`() {
        assertEquals("https://z-lib.sk/book/12345/abcdef", ZlibSiteUrls.bookPageUrl("12345", "abcdef"))
    }

    @Test
    fun `reader url uses sha256`() {
        assertEquals("https://reader.z-lib.sk/?source=deadbeef", ZlibSiteUrls.readerUrl("deadbeef"))
    }

    @Test
    fun `z-lib sk is the first public candidate`() {
        assertEquals("https://z-lib.sk", ZlibConstants.PUBLIC_DOMAIN_CANDIDATES.first())
        assertEquals("https://reader.z-lib.sk", ZlibConstants.READER_DOMAIN_CANDIDATES.first())
        assertEquals("https://z-lib.sk/login", ZlibConstants.LOGIN_ENTRY_URL)
    }
}
