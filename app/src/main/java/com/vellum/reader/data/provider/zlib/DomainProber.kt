package com.vellum.reader.data.provider.zlib

import org.json.JSONObject

/**
 * Runtime domain selection. Public hosts are healthy when GET /eapi/info/domains returns
 * HTTP 200 with a "domains" field; reader hosts are healthy when HEAD returns 200.
 * The first healthy candidate in list order wins.
 */
class DomainProber(
    private val transport: HttpTransport,
    private val timeoutMs: Long = ZlibConstants.PROBE_TIMEOUT_MS,
) {
    // Cloudflare rejects OkHttp's default UA with 403 on the reader hosts, so every probe
    // carries the same static mobile UA the app sends on every EAPI call.
    private val probeHeaders = mapOf(
        ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
    )

    suspend fun probePublicDomain(
        candidates: List<String> = ZlibConstants.PUBLIC_DOMAIN_CANDIDATES,
    ): String? {
        for (candidate in candidates) {
            val base = candidate.trimEnd('/')
            val response = runCatching {
                transport.get(base + ZlibConstants.PATH_DOMAINS, probeHeaders, timeoutMs)
            }.getOrNull() ?: continue
            if (response.code == 200 && hasDomainsField(response.body)) return base
        }
        return null
    }

    suspend fun probeReaderDomain(
        candidates: List<String> = ZlibConstants.READER_DOMAIN_CANDIDATES,
    ): String? {
        for (candidate in candidates) {
            val base = candidate.trimEnd('/')
            val response = runCatching {
                transport.head(base, probeHeaders, timeoutMs)
            }.getOrNull() ?: continue
            if (response.code in 200..399) return base
        }
        return null
    }

    private fun hasDomainsField(body: String): Boolean =
        runCatching { JSONObject(body).has("domains") }.getOrDefault(false)
}
