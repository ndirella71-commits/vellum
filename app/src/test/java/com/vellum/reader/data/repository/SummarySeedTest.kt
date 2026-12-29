package com.vellum.reader.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummarySeedTest {

    @Test
    fun `seed has ten unique summaries with complete content`() {
        val summaries = SummarySeed.summaries
        assertEquals(10, summaries.size)
        assertEquals(summaries.size, summaries.map { it.id }.distinct().size)
        summaries.forEach { summary ->
            assertTrue(summary.title.isNotBlank())
            assertTrue(summary.author.orEmpty().isNotBlank())
            assertTrue(summary.category.orEmpty().isNotBlank())
            assertTrue(summary.headline.isNotBlank())
            assertTrue(summary.body.isNotBlank())
            assertTrue(summary.quote.isNotBlank())
            assertTrue((summary.readTimeMinutes ?: 0) > 0)
            assertTrue(summary.body.contains("\n\n"))
        }
    }
}
