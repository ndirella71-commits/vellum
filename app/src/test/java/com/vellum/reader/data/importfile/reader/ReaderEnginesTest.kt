package com.vellum.reader.data.importfile.reader

import com.vellum.reader.domain.model.ReaderFormat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReaderEnginesTest {

    private fun tempDir(): File = File(System.getProperty("java.io.tmpdir"), "vellum-test-${System.nanoTime()}").apply { mkdirs() }

    @Test
    fun `txt engine splits chapters and paragraphs`() = runTest {
        val dir = tempDir()
        val file = File(dir, "sample.txt")
        file.writeText(
            "Chapter 1\n\nFirst paragraph line one.\nFirst paragraph line two.\n\nSecond paragraph.\n\nChapter 2\n\nThird paragraph.",
        )
        val engine = TxtReaderEngine()
        val document = engine.loadDocument(BookSource("b1", file.absolutePath, ReaderFormat.TXT))

        assertEquals(2, document.chapters.size)
        assertEquals("Chapter 1", document.chapters[0].title)
        assertEquals(2, document.chapters[0].paragraphs.size)
        assertEquals("First paragraph line one. First paragraph line two.", document.chapters[0].paragraphs[0])
        assertEquals("Chapter 2", document.chapters[1].title)
        assertEquals(listOf("Third paragraph."), document.chapters[1].paragraphs)
    }

    @Test
    fun `txt engine falls back to a single chapter`() = runTest {
        val dir = tempDir()
        val file = File(dir, "plain.txt")
        file.writeText("Just a short note with no headings.")
        val document = TxtReaderEngine().loadDocument(BookSource("b2", file.absolutePath, ReaderFormat.TXT))
        assertEquals(1, document.chapters.size)
        assertEquals("Text", document.chapters[0].title)
    }

    @Test
    fun `epub engine reads metadata and spine chapters`() = runTest {
        val dir = tempDir()
        val epub = File(dir, "book.epub")
        ZipOutputStream(epub.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                   <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                   </container>""".toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(
                """<?xml version="1.0" encoding="utf-8"?>
                   <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                     <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                       <dc:title>Test Book</dc:title>
                       <dc:creator>Ada Lovelace</dc:creator>
                       <dc:language>en</dc:language>
                     </metadata>
                     <manifest>
                       <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                       <item id="c2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
                     </manifest>
                     <spine><itemref idref="c1"/><itemref idref="c2"/></spine>
                   </package>""".toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/text/ch1.xhtml"))
            zip.write(
                """<html xmlns="http://www.w3.org/1999/xhtml"><body><h1>Opening</h1><p>First paragraph.</p><p>Second paragraph.</p></body></html>""".toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/text/ch2.xhtml"))
            zip.write(
                """<html xmlns="http://www.w3.org/1999/xhtml"><body><h2>Closing</h2><p>Final paragraph.</p></body></html>""".toByteArray(),
            )
            zip.closeEntry()
        }

        val engine = EpubReaderEngine(File(dir, "covers"))
        val metadata = engine.extractMetadata(BookSource("b3", epub.absolutePath, ReaderFormat.EPUB))
        assertNotNull(metadata)
        assertEquals("Test Book", metadata?.title)
        assertEquals(listOf("Ada Lovelace"), metadata?.authors)
        assertEquals("en", metadata?.language)

        val document = engine.loadDocument(BookSource("b3", epub.absolutePath, ReaderFormat.EPUB))
        assertEquals("Test Book", document.title)
        assertEquals("Ada Lovelace", document.author)
        assertEquals(2, document.chapters.size)
        assertEquals("Opening", document.chapters[0].title)
        assertEquals(true, document.chapters[0].hasHeading)
        assertEquals(listOf("Opening", "First paragraph.", "Second paragraph."), document.chapters[0].paragraphs)
        assertEquals("Closing", document.chapters[1].title)
        assertEquals(listOf("Closing", "Final paragraph."), document.chapters[1].paragraphs)
    }

    @Test
    fun `cbz engine lists image entries in order`() = runTest {
        val dir = tempDir()
        val cbz = File(dir, "comic.cbz")
        ZipOutputStream(cbz.outputStream()).use { zip ->
            listOf("002.png", "001.jpg", "notes.txt").forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }
        val entries = CbzReaderEngine.imageEntries(cbz.absolutePath)
        assertEquals(listOf("001.jpg", "002.png"), entries)
        val document = CbzReaderEngine().loadDocument(BookSource("b4", cbz.absolutePath, ReaderFormat.CBZ))
        assertEquals(2, document.pageCount)
        assertTrue(document.chapters.isEmpty())
    }
}
