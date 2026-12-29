package com.vellum.reader.data.provider

import com.vellum.reader.data.repository.SummarySeed
import com.vellum.reader.domain.model.SummaryLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BookContentServiceTest {

    @Test
    fun `extracts internet archive identifier from embed urls`() {
        assertEquals(
            "invinciblecompendium1",
            BookContentService.extractArchiveIdentifier("https://archive.org/embed/invinciblecompendium1"),
        )
        assertEquals(
            "some_item-01",
            BookContentService.extractArchiveIdentifier("https://archive.org/embed/some_item-01?autoplay=1"),
        )
        assertNull(BookContentService.extractArchiveIdentifier("https://books.google.com/books?id=abc"))
        assertNull(BookContentService.extractArchiveIdentifier(null))
    }

    @Test
    fun `every summary has a gutenberg id for the built-in reader`() {
        SummarySeed.summaries.forEach { summary ->
            assertNotNull("Missing gutenberg id for ${summary.id}", SummaryLinks.gutenbergId(summary.id))
        }
    }
}
