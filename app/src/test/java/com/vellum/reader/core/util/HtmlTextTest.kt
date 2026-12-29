package com.vellum.reader.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HtmlTextTest {

    @Test
    fun `strips font and span markup from archive descriptions`() {
        val raw = "<font face=\"-apple-system, .SFNSText-Regular\" ><span style=\"background-color:rgb(242,242,242);\" >" +
            "Girls, acne, homework. When you&#39;re a teenager it pays to be Invincible.</span></font><br />"
        assertEquals(
            "Girls, acne, homework. When you're a teenager it pays to be Invincible.",
            HtmlText.clean(raw),
        )
    }

    @Test
    fun `decodes double encoded html`() {
        assertEquals("Hello world", HtmlText.clean("&lt;p&gt;Hello &lt;b&gt;world&lt;/b&gt;&lt;/p&gt;"))
    }

    @Test
    fun `plain text passes through unchanged`() {
        assertEquals("A plain description.", HtmlText.clean("A plain description."))
    }

    @Test
    fun `blank input returns null`() {
        assertNull(HtmlText.clean(null))
        assertNull(HtmlText.clean("   "))
        assertNull(HtmlText.clean("<br />"))
    }
}
