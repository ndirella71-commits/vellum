package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val DOMAINS_URL = "https://z-lib.sk/eapi/info/domains"
private const val LOGIN_URL = "https://z-lib.sk/eapi/user/login"
private const val PROFILE_URL = "https://z-lib.sk/eapi/user/profile"

private class FakeSessionStore : ZlibSessionStore {
    val saved = mutableListOf<ZlibSession>()

    override suspend fun load(appUserId: String): ZlibSession? =
        saved.lastOrNull { it.appUserId == appUserId }

    override suspend fun save(session: ZlibSession) {
        saved += session
    }

    override suspend fun clear(appUserId: String) {
        saved.removeAll { it.appUserId == appUserId }
    }

    override suspend fun update(
        appUserId: String,
        transform: (ZlibSession) -> ZlibSession,
    ): ZlibSession? {
        val current = load(appUserId) ?: return null
        val updated = transform(current)
        save(updated)
        return updated
    }
}

private class AuthTransport(
    private val getRoutes: Map<String, HttpResponse> = emptyMap(),
    private val postRoutes: Map<String, HttpResponse> = emptyMap(),
) : HttpTransport {
    val postCalls = mutableListOf<Pair<String, List<Pair<String, String>>>>()
    val postHeaders = mutableListOf<Map<String, String>>()

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
        getRoutes[url] ?: throw IOException("no route $url")

    override suspend fun head(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
        throw IOException("no head route $url")

    override suspend fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String>,
        timeoutMs: Long,
    ): HttpResponse {
        postCalls += url to form
        postHeaders += headers
        return postRoutes[url] ?: throw IOException("no route $url")
    }
}

class ZlibAuthRepositoryTest {

    private val clock = TimeProvider { 1_700_000_000_000L }
    private val domainsOk = mapOf(DOMAINS_URL to HttpResponse(200, """{"domains":[]}"""))

    private fun repo(transport: AuthTransport, store: FakeSessionStore = FakeSessionStore()): Pair<ZlibAuthRepository, FakeSessionStore> {
        val manager = ZlibSessionManager(store) { "user-1" }
        return ZlibAuthRepository(DomainProber(transport), transport, manager, { "user-1" }, clock) to store
    }

    private fun successBody(extra: String = ""): String =
        """{"success":1,"remix_userid":42,"remix_userkey":"secret-key","user":{"email":"reader@example.com","downloads_limit":10,"downloads_today":2$extra}}"""

    @Test
    fun `login posts form encoded credentials once and saves tokens from the response`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk + mapOf(
                PROFILE_URL to HttpResponse(200, """{"user":{"email":"reader@example.com","downloads_limit":10,"downloads_today":2}}"""),
            ),
            postRoutes = mapOf(LOGIN_URL to HttpResponse(200, successBody())),
        )
        val (repository, store) = repo(transport)

        val result = repository.login("reader@example.com", "hunter2")

        assertTrue(result is ZlibLoginResult.NeedsPersonalDomain)
        assertEquals(1, transport.postCalls.size)
        val (url, form) = transport.postCalls.first()
        assertEquals(LOGIN_URL, url)
        assertEquals(listOf("email" to "reader@example.com", "password" to "hunter2"), form)
        assertEquals(
            "application/x-www-form-urlencoded",
            transport.postHeaders.first()["Content-Type"],
        )
        assertEquals(
            ZlibConstants.USER_AGENT_MOBILE,
            transport.postHeaders.first()[ZlibConstants.HEADER_USER_AGENT],
        )

        val session = (result as ZlibLoginResult.NeedsPersonalDomain).partial
        assertEquals("42", session.remixUserId)
        assertEquals("secret-key", session.remixUserKey)
        assertEquals("reader@example.com", session.email)
        assertEquals(10, session.downloadsLimit)
        assertEquals(2, session.downloadsUsed)
        assertEquals("https://z-lib.sk", session.publicDomain)
        assertEquals("", session.readerDomain)
        assertEquals(1_700_000_000_000L, session.lastValidatedAt)
        assertNull(session.expiresAt)
    }

    @Test
    fun `login accepts tokens delivered as Set-Cookie headers`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(
                    code = 200,
                    body = """{"success":1,"user":{"email":"reader@example.com"}}""",
                    setCookies = listOf(
                        "remix_userid=99; Path=/; HttpOnly",
                        "remix_userkey=cookie-key; Path=/; Secure",
                    ),
                ),
            ),
        )
        val (repository, _) = repo(transport)

        val result = repository.login("reader@example.com", "hunter2")

        assertTrue(result is ZlibLoginResult.NeedsPersonalDomain)
        val session = (result as ZlibLoginResult.NeedsPersonalDomain).partial
        assertEquals("99", session.remixUserId)
        assertEquals("cookie-key", session.remixUserKey)
    }

    @Test
    fun `login captures the personal domain from the response and saves the session`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(LOGIN_URL to HttpResponse(200, successBody(""","domain":"personal.example""""))),
        )
        val (repository, store) = repo(transport)

        val result = repository.login("reader@example.com", "hunter2")

        assertTrue(result is ZlibLoginResult.Success)
        assertEquals(1, store.saved.size)
        assertEquals("https://personal.example", store.saved.first().personalDomain)
    }

    @Test
    fun `login falls back to the personal domain from the profile response`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk + mapOf(
                PROFILE_URL to HttpResponse(
                    200,
                    """{"user":{"downloads_limit":8,"downloads_today":1,"personal_domain":"https://my.personal.example/"}}""",
                ),
            ),
            postRoutes = mapOf(LOGIN_URL to HttpResponse(200, successBody())),
        )
        val (repository, store) = repo(transport)

        val result = repository.login("reader@example.com", "hunter2")

        assertTrue(result is ZlibLoginResult.Success)
        val session = store.saved.first()
        assertEquals("https://my.personal.example", session.personalDomain)
        assertEquals(8, session.downloadsLimit)
        assertEquals(1, session.downloadsUsed)
    }

    @Test
    fun `wrong credentials are classified without retrying`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(200, """{"success":0,"error":"Incorrect email or password"}"""),
            ),
        )
        val (repository, store) = repo(transport)

        val result = repository.login("reader@example.com", "wrong")

        assertTrue(result is ZlibLoginResult.InvalidCredentials)
        assertEquals(1, transport.postCalls.size)
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun `http 429 and too many attempts are rate limited without retrying`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(LOGIN_URL to HttpResponse(429, "Too Many Requests")),
        )
        val (repository, _) = repo(transport)
        assertTrue(repository.login("reader@example.com", "x") is ZlibLoginResult.RateLimited)
        assertEquals(1, transport.postCalls.size)

        val transport2 = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(200, """{"success":0,"error":"Too many attempts, try later"}"""),
            ),
        )
        val (repository2, _) = repo(transport2)
        assertTrue(repository2.login("reader@example.com", "x") is ZlibLoginResult.RateLimited)
        assertEquals(1, transport2.postCalls.size)
    }

    @Test
    fun `html or 403 responses are treated as a verification challenge`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(200, "<!DOCTYPE html><html><body>Just a moment...</body></html>"),
            ),
        )
        val (repository, store) = repo(transport)
        val result = repository.login("reader@example.com", "x")
        assertTrue(result is ZlibLoginResult.Challenge)
        assertTrue(store.saved.isEmpty())

        val transport2 = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(LOGIN_URL to HttpResponse(403, "Forbidden")),
        )
        val (repository2, _) = repo(transport2)
        assertTrue(repository2.login("reader@example.com", "x") is ZlibLoginResult.Challenge)
    }

    @Test
    fun `two factor challenge asks for a code and posts it as a form field`() = runTest {
        val transport = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(200, """{"success":0,"error":"2FA code required"}"""),
            ),
        )
        val (repository, _) = repo(transport)

        val first = repository.login("reader@example.com", "x")
        assertTrue(first is ZlibLoginResult.TwoFactorRequired)

        val transport2 = AuthTransport(
            getRoutes = domainsOk,
            postRoutes = mapOf(
                LOGIN_URL to HttpResponse(200, successBody(""","domain":"personal.example""""))),
            ),
        )
        val (repository2, store2) = repo(transport2)
        val second = repository2.login("reader@example.com", "x", code = "123456")
        assertTrue(second is ZlibLoginResult.Success)
        assertEquals(
            listOf("email" to "reader@example.com", "password" to "x", "code" to "123456"),
            transport2.postCalls.first().second,
        )
        assertEquals(1, store2.saved.size)
    }

    @Test
    fun `network failure surfaces a retryable network error`() = runTest {
        val transport = AuthTransport(getRoutes = emptyMap(), postRoutes = emptyMap())
        val (repository, _) = repo(transport)

        val result = repository.login("reader@example.com", "x")

        assertTrue(result is ZlibLoginResult.NetworkError)
    }

    @Test
    fun `blank credentials never touch the network`() = runTest {
        val transport = AuthTransport()
        val (repository, _) = repo(transport)

        val result = repository.login(" ", "")

        assertTrue(result is ZlibLoginResult.InvalidCredentials)
        assertTrue(transport.postCalls.isEmpty())
    }

    @Test
    fun `personal domain step saves a normalised domain or rejects garbage`() = runTest {
        val transport = AuthTransport(getRoutes = domainsOk, postRoutes = emptyMap())
        val (repository, store) = repo(transport)
        val partial = ZlibSession(
            appUserId = "user-1",
            remixUserId = "1",
            remixUserKey = "k",
            email = "reader@example.com",
            publicDomain = "https://z-lib.sk",
        )

        val invalid = repository.saveWithPersonalDomain(partial, "not a domain")
        assertTrue(invalid is ZlibLoginResult.Error)
        assertTrue(store.saved.isEmpty())

        val ok = repository.saveWithPersonalDomain(partial, "my.personal.example/")
        assertTrue(ok is ZlibLoginResult.Success)
        assertEquals("https://my.personal.example", store.saved.first().personalDomain)

        val skipped = repository.saveWithPersonalDomain(partial, "")
        assertTrue(skipped is ZlibLoginResult.Success)
        assertEquals("", store.saved.last().personalDomain)
    }

    @Test
    fun `normalizeDomain and baseUrlOf handle messy input`() {
        assertEquals("https://personal.example", ZlibDomains.normalizeDomain("personal.example"))
        assertNull(ZlibDomains.normalizeDomain("localhost"))
        assertEquals("https://z-lib.sk", ZlibDomains.baseUrlOf("https://z-lib.sk/book/123?x=1"))
        assertNull(ZlibDomains.baseUrlOf("z-lib.sk"))
    }
}
