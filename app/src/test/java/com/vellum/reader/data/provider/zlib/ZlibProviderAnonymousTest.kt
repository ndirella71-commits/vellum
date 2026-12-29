package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val DOMAINS = "https://z-lib.sk/eapi/info/domains"
private const val SEARCH = "https://z-lib.sk/eapi/book/search"
private const val BOOK = "https://z-lib.sk/eapi/book/7/abc"

private class AnonymousStore : ZlibSessionStore {
    var stored: ZlibSession? = null
    override suspend fun load(appUserId: String): ZlibSession? = stored
    override suspend fun save(session: ZlibSession) { stored = session }
    override suspend fun clear(appUserId: String) { stored = null }
    override suspend fun update(appUserId: String, transform: (ZlibSession) -> ZlibSession): ZlibSession? {
        val current = stored ?: return null
        val updated = transform(current)
        stored = updated
        return updated
    }
}

private class AnonymousTransport(
    private val getRoutes: Map<String, HttpResponse> = emptyMap(),
    private val postRoutes: Map<String, HttpResponse> = emptyMap(),
) : HttpTransport {
    val postHeaders = mutableListOf<Map<String, String>>()
    val getHeaders = mutableListOf<Map<String, String>>()

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse {
        getHeaders += headers
        return getRoutes[url] ?: throw IOException("no route $url")
    }

    override suspend fun head(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
        throw IOException("no head route")

    override suspend fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String>,
        timeoutMs: Long,
    ): HttpResponse {
        postHeaders += headers
        return postRoutes[url] ?: throw IOException("no route $url")
    }
}

class ZlibProviderAnonymousTest {

    private fun provider(transport: AnonymousTransport, store: AnonymousStore = AnonymousStore()): ZlibProvider {
        val clock = TimeProvider { 1_700_000_000_000L }
        return ZlibProvider(
            store = store,
            transport = transport,
            prober = DomainProber(transport),
            appUserIdProvider = { "user-1" },
            anonymousQuota = null,
            clock = clock,
        )
    }

    @Test
    fun `search works anonymously without a session and sends no remix headers`() = runTest {
        val transport = AnonymousTransport(
            getRoutes = mapOf(DOMAINS to HttpResponse(200, """{"domains":[]}""")),
            postRoutes = mapOf(
                SEARCH to HttpResponse(
                    200,
                    """{"success":1,"books":[{"id":7,"hash":"abc","title":"Meditations","author":"Marcus Aurelius","extension":"epub","filesizeString":"1 MB"}]}""",
                ),
            ),
        )
        val books = provider(transport).search("meditations", page = 1, limit = 25)

        assertEquals(1, books.size)
        assertEquals("zlib:7:abc", books.first().id)
        assertEquals("Meditations", books.first().title)
        val headers = transport.postHeaders.first()
        assertFalse(headers.containsKey(ZlibConstants.HEADER_USER_ID))
        assertFalse(headers.containsKey(ZlibConstants.HEADER_USER_KEY))
        assertEquals(ZlibConstants.USER_AGENT_MOBILE, headers[ZlibConstants.HEADER_USER_AGENT])
    }

    @Test
    fun `details works anonymously`() = runTest {
        val transport = AnonymousTransport(
            getRoutes = mapOf(
                DOMAINS to HttpResponse(200, """{"domains":[]}"""),
                BOOK to HttpResponse(200, """{"book":{"id":7,"hash":"abc","title":"Meditations","description":"Notes"}}"""),
            ),
        )
        val details = provider(transport).details("7", "abc")

        assertEquals("Meditations", details.book.title)
        assertEquals("Notes", details.description)
        assertFalse(transport.getHeaders.any { it.containsKey(ZlibConstants.HEADER_USER_ID) })
    }

    @Test
    fun `anonymous quota falls back to the free daily allowance`() = runTest {
        val transport = AnonymousTransport(
            getRoutes = mapOf(DOMAINS to HttpResponse(200, """{"domains":[]}""")),
        )
        val quota = provider(transport).quota()

        assertEquals(ZlibAnonymousQuota.LIMIT, quota.limit)
        assertEquals(0, quota.used)
        assertTrue(QuotaPolicy.canDownload(quota))
    }

    @Test
    fun `expired session is ignored and requests proceed anonymously`() = runTest {
        val store = AnonymousStore().apply {
            stored = ZlibSession(
                appUserId = "user-1",
                remixUserId = "42",
                remixUserKey = "key",
                publicDomain = "https://z-lib.sk",
                expiresAt = 1L,
            )
        }
        val transport = AnonymousTransport(
            getRoutes = mapOf(DOMAINS to HttpResponse(200, """{"domains":[]}""")),
            postRoutes = mapOf(
                SEARCH to HttpResponse(200, """{"success":1,"books":[{"id":7,"hash":"abc","title":"Meditations"}]}"""),
            ),
        )
        val books = provider(transport, store).search("meditations", page = 1, limit = 25)

        assertEquals(1, books.size)
        assertFalse(transport.postHeaders.first().containsKey(ZlibConstants.HEADER_USER_ID))
    }
}
