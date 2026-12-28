package com.vellum.reader.data.provider.zlib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZlibCookieParserTest {

    @Test
    fun `parses multiple cookies and trims whitespace`() {
        val cookies = ZlibCookieParser.parse("remix_userid=12345; remix_userkey=abcDEF; theme=dark")
        assertEquals("12345", cookies["remix_userid"])
        assertEquals("abcDEF", cookies["remix_userkey"])
        assertEquals("dark", cookies["theme"])
    }

    @Test
    fun `keeps equals signs inside cookie values`() {
        val cookies = ZlibCookieParser.parse("remix_userkey=abc==; other=x=y=z")
        assertEquals("abc==", cookies["remix_userkey"])
        assertEquals("x=y=z", cookies["other"])
    }

    @Test
    fun `ignores malformed segments and empty values`() {
        val cookies = ZlibCookieParser.parse("; ; broken; =novalue; empty=; remix_userid=1")
        assertEquals(mapOf("remix_userid" to "1"), cookies)
    }

    @Test
    fun `null and blank headers produce an empty map`() {
        assertTrue(ZlibCookieParser.parse(null).isEmpty())
        assertTrue(ZlibCookieParser.parse("   ").isEmpty())
    }

    @Test
    fun `login requires both remix cookies`() {
        assertFalse(ZlibCookieParser.hasLoginCookies(emptyMap()))
        assertFalse(ZlibCookieParser.hasLoginCookies(mapOf("remix_userid" to "1")))
        assertFalse(ZlibCookieParser.hasLoginCookies(mapOf("remix_userkey" to "k")))
        assertFalse(ZlibCookieParser.hasLoginCookies(mapOf("remix_userid" to "1", "remix_userkey" to " ")))
        assertTrue(ZlibCookieParser.hasLoginCookies(mapOf("remix_userid" to "1", "remix_userkey" to "k")))
    }

    @Test
    fun `extractLoginCookies returns the pair only when complete`() {
        assertNull(ZlibCookieParser.extractLoginCookies("remix_userid=1"))
        val pair = ZlibCookieParser.extractLoginCookies("remix_userid=1; remix_userkey=secret")
        assertEquals("1" to "secret", pair)
    }
}
