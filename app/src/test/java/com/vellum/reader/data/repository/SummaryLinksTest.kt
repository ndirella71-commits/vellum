package com.vellum.reader.data.repository

import com.vellum.reader.domain.model.SummaryLinks
import com.vellum.reader.domain.model.sections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryLinksTest {

    @Test
    fun `every seeded summary has an in-app full book link`() {
        SummarySeed.summaries.forEach { summary ->
            val url = SummaryLinks.readUrl(summary.id)
            assertNotNull("Missing read link for ${summary.id}", url)
            assertTrue(url!!.startsWith("https://www.gutenberg.org/cache/epub/"))
        }
    }

    @Test
    fun `sections split a summary into summary, deep dive and quote`() {
        val summary = SummarySeed.summaries.first()
        val sections = summary.sections()
        assertEquals(3, sections.size)
        assertEquals("Summary", sections[0].title)
        assertEquals("Deep dive", sections[1].title)
        assertEquals("Key quote", sections[2].title)
        assertTrue(sections[2].isQuote)
        assertTrue(sections[0].body.contains(summary.headline))
    }
}
