package com.vellum.reader.data.provider.zlib

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private class FakeTransport(
    private val getResponses: Map<String, HttpResponse> = emptyMap(),
    private val headResponses: Map<String, HttpResponse> = emptyMap(),
) : HttpTransport {
    val getCalls = mutableListOf<String>()
    val headCalls = mutableListOf<String>()
    val getHeaders = mutableListOf<Map<String, String>>()
    val headHeaders = mutableListOf<Map<String, String>>()
    var lastTimeoutMs: Long = -1L

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse {
        getCalls += url
        getHeaders += headers
        lastTimeoutMs = timeoutMs
        return getResponses[url] ?: throw IOException("no route")
    }

    override suspend fun head(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse {
        headCalls += url
        headHeaders += headers
        lastTimeoutMs = timeoutMs
        return headResponses[url] ?: throw IOException("no route")
    }

    override suspend fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String>,
        timeoutMs: Long,
    ): HttpResponse = throw UnsupportedOperationException("not used")
}

class DomainProberTest {

    private val candidates = listOf("https://a.example", "https://b.example", "https://c.example")

    @Test
    fun `public probe picks the first healthy candidate`() = runTest {
        val transport = FakeTransport(
            getResponses = mapOf(
                "https://a.example/eapi/info/domains" to HttpResponse(503, "down"),
                "https://b.example/eapi/info/domains" to HttpResponse(200, """{"domains":["x"]}"""),
                "https://c.example/eapi/info/domains" to HttpResponse(200, """{"domains":["y"]}"""),
            ),
        )
        val prober = DomainProber(transport)

        assertEquals("https://b.example", prober.probePublicDomain(candidates))
        assertEquals(
            listOf(
                "https://a.example/eapi/info/domains",
                "https://b.example/eapi/info/domains",
            ),
            transport.getCalls,
        )
        assertEquals(ZlibConstants.PROBE_TIMEOUT_MS, transport.lastTimeoutMs)
    }

    @Test
    fun `public probe rejects 200 responses without a domains field`() = runTest {
        val transport = FakeTransport(
            getResponses = mapOf(
                "https://a.example/eapi/info/domains" to HttpResponse(200, """{"ok":true}"""),
                "https://b.example/eapi/info/domains" to HttpResponse(200, "not json"),
                "https://c.example/eapi/info/domains" to HttpResponse(200, """{"domains":[]}"""),
            ),
        )
        val prober = DomainProber(transport)

        assertEquals("https://c.example", prober.probePublicDomain(candidates))
    }

    @Test
    fun `public probe skips network failures and returns null when all fail`() = runTest {
        val transport = FakeTransport(
            getResponses = mapOf(
                "https://b.example/eapi/info/domains" to HttpResponse(500, "boom"),
            ),
        )
        val prober = DomainProber(transport)

        assertNull(prober.probePublicDomain(candidates))
        assertEquals(3, transport.getCalls.size)
    }

    @Test
    fun `reader probe picks the first 200 on HEAD`() = runTest {
        val transport = FakeTransport(
            headResponses = mapOf(
                "https://reader.a.example" to HttpResponse(404, ""),
                "https://reader.b.example" to HttpResponse(200, ""),
            ),
        )
        val prober = DomainProber(transport)

        assertEquals(
            "https://reader.b.example",
            prober.probeReaderDomain(listOf("https://reader.a.example", "https://reader.b.example")),
        )
        assertEquals(
            listOf("https://reader.a.example", "https://reader.b.example"),
            transport.headCalls,
        )
    }

    @Test
    fun `reader probe returns null when every candidate fails`() = runTest {
        val transport = FakeTransport(
            headResponses = mapOf("https://reader.a.example" to HttpResponse(500, "")),
        )
        val prober = DomainProber(transport)

        assertNull(prober.probeReaderDomain(listOf("https://reader.a.example", "https://reader.b.example")))
        assertTrue(transport.headCalls.size == 2)
    }

    @Test
    fun `probes always send the static mobile user agent`() = runTest {
        val transport = FakeTransport(
            getResponses = mapOf(
                "https://a.example/eapi/info/domains" to HttpResponse(200, """{"domains":[]}"""),
            ),
            headResponses = mapOf("https://reader.a.example" to HttpResponse(200, "")),
        )
        val prober = DomainProber(transport)
        prober.probePublicDomain(listOf("https://a.example"))
        prober.probeReaderDomain(listOf("https://reader.a.example"))

        assertEquals(
            ZlibConstants.USER_AGENT_MOBILE,
            transport.getHeaders.first()[ZlibConstants.HEADER_USER_AGENT],
        )
        assertEquals(
            ZlibConstants.USER_AGENT_MOBILE,
            transport.headHeaders.first()[ZlibConstants.HEADER_USER_AGENT],
        )
    }

    @Test
    fun `reader probe accepts redirect responses`() = runTest {
        val transport = FakeTransport(
            headResponses = mapOf("https://reader.a.example" to HttpResponse(302, "")),
        )
        val prober = DomainProber(transport)
        assertEquals("https://reader.a.example", prober.probeReaderDomain(listOf("https://reader.a.example")))
    }

    @Test
    fun `reader probe rejects 403`() = runTest {
        val transport = FakeTransport(
            headResponses = mapOf("https://reader.a.example" to HttpResponse(403, "")),
        )
        val prober = DomainProber(transport)
        assertNull(prober.probeReaderDomain(listOf("https://reader.a.example")))
    }

    @Test
    fun `candidate trailing slashes are normalised`() = runTest {
        val transport = FakeTransport(
            getResponses = mapOf(
                "https://a.example/eapi/info/domains" to HttpResponse(200, """{"domains":[]}"""),
            ),
        )
        val prober = DomainProber(transport)

        assertEquals("https://a.example", prober.probePublicDomain(listOf("https://a.example/")))
    }
}
