package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FinalizerStore : ZlibSessionStore {
    var saved: ZlibSession? = null

    override suspend fun load(appUserId: String): ZlibSession? = saved

    override suspend fun save(session: ZlibSession) {
        saved = session
    }

    override suspend fun clear(appUserId: String) {
        saved = null
    }

    override suspend fun update(appUserId: String, transform: (ZlibSession) -> ZlibSession): ZlibSession? {
        val current = saved ?: return null
        val updated = transform(current)
        saved = updated
        return updated
    }
}

class ZlibLoginFinalizerTest {

    private val cookies = mapOf("remix_userid" to "123", "remix_userkey" to "secret-key")

    private fun transport(profileHandler: (headers: Map<String, String>) -> HttpResponse): HttpTransport =
        object : HttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
                when {
                    url.endsWith(ZlibConstants.PATH_DOMAINS) -> HttpResponse(200, """{"domains":["x"]}""")
                    url.contains(ZlibConstants.PATH_PROFILE) -> profileHandler(headers)
                    else -> HttpResponse(404, "")
                }

            override suspend fun head(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
                HttpResponse(403, "")

            override suspend fun postForm(
                url: String,
                form: List<Pair<String, String>>,
                headers: Map<String, String>,
                timeoutMs: Long,
            ): HttpResponse = HttpResponse(404, "")
        }

    private fun finalizer(store: FinalizerStore, http: HttpTransport): ZlibLoginFinalizer =
        ZlibLoginFinalizer(
            store = store,
            prober = DomainProber(http),
            transport = http,
            clock = TimeProvider { 1000L },
        )

    @Test
    fun `profile succeeds with headers and seeds quota`() = runTest {
        val store = FinalizerStore()
        val http = transport { headers ->
            if (headers.containsKey(ZlibConstants.HEADER_USER_KEY)) {
                HttpResponse(
                    200,
                    """{"success":1,"user":{"email":"reader@example.com","downloads_limit":10,"downloads_today":3}}""",
                )
            } else {
                HttpResponse(400, """{"success":0}""")
            }
        }
        val result = finalizer(store, http).finalize("u1", cookies, "personal.example")

        assertTrue(result is ZlibFinalizeResult.Complete)
        val session = (result as ZlibFinalizeResult.Complete).session
        assertEquals(10, session.downloadsLimit)
        assertEquals(3, session.downloadsUsed)
        assertEquals("reader@example.com", session.email)
        assertEquals("https://personal.example", session.personalDomain)
        assertEquals(session, store.saved)
    }

    @Test
    fun `profile falls back to cookie auth when headers are rejected`() = runTest {
        val store = FinalizerStore()
        val http = transport { headers ->
            if (headers["Cookie"]?.contains("remix_userkey=secret-key") == true) {
                HttpResponse(
                    200,
                    """{"success":1,"user":{"email":"c@example.com","downloads_limit":10,"downloads_today":4}}""",
                )
            } else {
                HttpResponse(400, """{"success":0}""")
            }
        }
        val result = finalizer(store, http).finalize("u1", cookies, "personal.example")

        assertTrue(result is ZlibFinalizeResult.Complete)
        val session = (result as ZlibFinalizeResult.Complete).session
        assertEquals(10, session.downloadsLimit)
        assertEquals(4, session.downloadsUsed)
    }

    @Test
    fun `login still completes when reader host and profile are unavailable`() = runTest {
        val store = FinalizerStore()
        val http = transport { HttpResponse(400, """{"success":0}""") }
        val result = finalizer(store, http).finalize(
            appUserId = "u1",
            cookies = cookies,
            personalDomain = "personal.example",
            loginUrl = "https://z-library.bz/login",
        )

        assertTrue(result is ZlibFinalizeResult.Complete)
        val session = (result as ZlibFinalizeResult.Complete).session
        assertEquals("", session.readerDomain)
        assertEquals(0, session.downloadsLimit)
        assertEquals(0, session.downloadsUsed)
        assertEquals("https://z-library.bz", session.publicDomain)
        assertEquals(session, store.saved)
    }

    @Test
    fun `skipping personal domain completes with an empty personal domain`() = runTest {
        val store = FinalizerStore()
        val http = transport {
            HttpResponse(200, """{"success":1,"user":{"downloads_limit":10,"downloads_today":1}}""")
        }
        val result = finalizer(store, http).finalize("u1", cookies, "")

        assertTrue(result is ZlibFinalizeResult.Complete)
        val session = (result as ZlibFinalizeResult.Complete).session
        assertEquals("", session.personalDomain)
        assertEquals(10, session.downloadsLimit)
        assertEquals(1, session.downloadsUsed)
    }

    @Test
    fun `missing personal domain asks only when not skipped`() = runTest {
        val store = FinalizerStore()
        val http = transport {
            HttpResponse(200, """{"success":1,"user":{"downloads_limit":10,"downloads_today":1}}""")
        }
        val result = finalizer(store, http).finalize("u1", cookies, null)
        assertTrue(result is ZlibFinalizeResult.NeedsPersonalDomain)
    }

    @Test
    fun `base url extraction`() {
        assertEquals("https://z-library.bz", ZlibLoginFinalizer.baseUrlOf("https://z-library.bz/login"))
        assertEquals("https://z-library.bz", ZlibLoginFinalizer.baseUrlOf("https://z-library.bz"))
        assertNull(ZlibLoginFinalizer.baseUrlOf("not a url"))
        assertNull(ZlibLoginFinalizer.baseUrlOf(null))
    }
}
