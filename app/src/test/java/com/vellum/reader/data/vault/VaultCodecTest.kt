package com.vellum.reader.data.vault

import com.vellum.reader.domain.model.Book
import com.vellum.reader.domain.model.BookAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCodecTest {

    private fun sampleBook() = Book(
        id = "zlib:42:abc",
        source = "zlib",
        sourceId = "42:abc",
        title = "Atomic Habits",
        authors = listOf("James Clear"),
        year = 2018,
        language = "en",
        formats = listOf("epub"),
        size = "1.2 MB",
        md5 = "md5",
        sha256 = "sha",
        coverUrl = "https://example.com/cover.jpg",
        description = "Tiny changes, remarkable results.",
        sourceUrl = "https://z-lib.sk/book/42/abc",
        readUrl = null,
        availability = BookAvailability(
            metadata = true,
            preview = false,
            borrow = false,
            download = true,
            locallyImported = true,
        ),
        license = "shadow",
    )

    @Test
    fun `library entry round trips provider id, metadata and local file`() {
        val entry = VaultBook(
            book = sampleBook(),
            localPath = "Atomic Habits.epub",
            format = "EPUB",
            sizeBytes = 1234L,
            sha256 = "sha",
            rawFile = "raw/zlib_42_abc.json",
        )
        val json = VaultCodec.encodeLibrary(listOf(entry), 1_700_000_000_000L, "/storage/emulated/0/Vellum")
        assertTrue(json.contains("\"source\": \"zlib\""))
        assertTrue(json.contains("\"sourceId\": \"42:abc\""))
        assertTrue(json.contains("Atomic Habits.epub"))

        val decoded = VaultCodec.decodeLibrary(json)
        assertEquals(1, decoded.size)
        val restored = decoded.first()
        assertEquals("zlib:42:abc", restored.book.id)
        assertEquals("zlib", restored.book.source)
        assertEquals("42:abc", restored.book.sourceId)
        assertEquals("Atomic Habits", restored.book.title)
        assertEquals(listOf("James Clear"), restored.book.authors)
        assertEquals(2018, restored.book.year)
        assertEquals("en", restored.book.language)
        assertEquals(listOf("epub"), restored.book.formats)
        assertEquals("https://example.com/cover.jpg", restored.book.coverUrl)
        assertTrue(restored.book.availability.locallyImported)
        assertFalse(restored.book.availability.preview)
        assertEquals("shadow", restored.book.license)
        assertEquals("Atomic Habits.epub", restored.localPath)
        assertEquals("EPUB", restored.format)
        assertEquals(1234L, restored.sizeBytes)
        assertEquals("raw/zlib_42_abc.json", restored.rawFile)
    }

    @Test
    fun `missing optional fields decode safely`() {
        val json = """
            {
              "version": 1,
              "books": [
                {
                  "id": "open_library:OL1W",
                  "source": "open_library",
                  "sourceId": "OL1W",
                  "title": "Some Book"
                }
              ]
            }
        """.trimIndent()
        val decoded = VaultCodec.decodeLibrary(json)
        assertEquals(1, decoded.size)
        val book = decoded.first().book
        assertEquals("Some Book", book.title)
        assertTrue(book.authors.isEmpty())
        assertNull(book.year)
        assertNull(decoded.first().localPath)
        assertTrue(book.availability.metadata)
        assertFalse(book.availability.locallyImported)
    }

    @Test
    fun `malformed or empty library json yields no entries`() {
        assertTrue(VaultCodec.decodeLibrary("").isEmpty())
        assertTrue(VaultCodec.decodeLibrary("not json").isEmpty())
        assertTrue(VaultCodec.decodeLibrary("{\"books\":[]}").isEmpty())
        assertTrue(
            VaultCodec.decodeLibrary("{\"books\":[{\"title\":\"missing ids\"}]}").isEmpty(),
        )
    }
}
