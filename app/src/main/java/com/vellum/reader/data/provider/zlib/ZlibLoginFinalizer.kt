package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import org.json.JSONObject

sealed interface ZlibFinalizeResult {
    data class Complete(val session: ZlibSession) : ZlibFinalizeResult
    data class NeedsPersonalDomain(val partial: ZlibSession) : ZlibFinalizeResult
    data class Failed(val message: String) : ZlibFinalizeResult
}

private data class ProfileData(
    val downloadsLimit: Int,
    val downloadsToday: Int,
    val email: String,
)

/**
 * Post-login finalisation: probe domains, seed quota from the profile endpoint, ask for the
 * personal domain when missing, then write the encrypted session.
 */
class ZlibLoginFinalizer(
    private val store: ZlibSessionStore,
    private val prober: DomainProber,
    private val transport: HttpTransport,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun finalize(
        appUserId: String,
        cookies: Map<String, String>,
        personalDomain: String?,
        loginUrl: String? = null,
    ): ZlibFinalizeResult {
        val remixUserId = cookies[ZlibConstants.COOKIE_USER_ID].orEmpty()
        val remixUserKey = cookies[ZlibConstants.COOKIE_USER_KEY].orEmpty()
        if (remixUserId.isBlank() || remixUserKey.isBlank()) {
            return ZlibFinalizeResult.Failed("Login cookies were not captured.")
        }

        val loginHost = loginUrl?.let { baseUrlOf(it) }
        val publicCandidates = buildList {
            if (loginHost != null) add(loginHost)
            addAll(ZlibConstants.PUBLIC_DOMAIN_CANDIDATES)
        }.distinct()
        val publicDomain = prober.probePublicDomain(publicCandidates)
            ?: loginHost
            ?: return ZlibFinalizeResult.Failed("No healthy Z-Library EAPI domain was found.")
        // Reader hosts are optional at login: a missing one must not block the session.
        // readerUrl() re-probes lazily when the zero-quota reader is actually opened.
        val readerDomain = prober.probeReaderDomain().orEmpty()

        val profile = fetchProfile(publicDomain, remixUserId, remixUserKey)
            ?: loginHost?.takeIf { it != publicDomain }?.let { fetchProfile(it, remixUserId, remixUserKey) }

        val now = clock.nowMs()
        // null = not asked yet; blank = user skipped (optional; downloads fall back to publicDomain).
        val skippedPersonal = personalDomain != null && personalDomain.isBlank()
        val normalizedPersonal = normalizeDomain(personalDomain)
        val session = ZlibSession(
            appUserId = appUserId,
            remixUserId = remixUserId,
            remixUserKey = remixUserKey,
            email = profile?.email.orEmpty(),
            personalDomain = normalizedPersonal.orEmpty(),
            publicDomain = publicDomain,
            readerDomain = readerDomain,
            downloadsLimit = profile?.downloadsLimit ?: 0,
            downloadsUsed = profile?.downloadsToday ?: 0,
            capturedAt = now,
            lastQuotaRefreshAt = if (profile != null) now else 0L,
            lastValidatedAt = now,
            expiresAt = null,
        )

        if (personalDomain == null || (!skippedPersonal && normalizedPersonal == null)) {
            return ZlibFinalizeResult.NeedsPersonalDomain(session)
        }
        store.save(session)
        return ZlibFinalizeResult.Complete(session)
    }

    /**
     * The EAPI accepts remix credentials either as headers or as cookies depending on the
     * mirror/version; try headers first, then headers + cookie, then cookie only, then query.
     */
    private suspend fun fetchProfile(
        domain: String,
        remixUserId: String,
        remixUserKey: String,
    ): ProfileData? {
        val base = domain.trimEnd('/') + ZlibConstants.PATH_PROFILE
        val cookie = "${ZlibConstants.COOKIE_USER_ID}=$remixUserId; ${ZlibConstants.COOKIE_USER_KEY}=$remixUserKey"
        val headerSet = mapOf(
            ZlibConstants.HEADER_USER_ID to remixUserId,
            ZlibConstants.HEADER_USER_KEY to remixUserKey,
            ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
            "Accept" to "application/json",
        )
        val attempts = listOf(
            base to headerSet,
            base to headerSet + ("Cookie" to cookie),
            base to mapOf(
                ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
                "Accept" to "application/json",
                "Cookie" to cookie,
            ),
            "$base?remix_userid=$remixUserId&remix_userkey=$remixUserKey" to headerSet,
        )
        for ((url, headers) in attempts) {
            val response = runCatching {
                transport.get(url, headers, ZlibConstants.REQUEST_TIMEOUT_MS)
            }.getOrNull() ?: continue
            if (!response.isSuccessful) continue
            val root = runCatching { JSONObject(response.body) }.getOrNull() ?: continue
            val user = root.optJSONObject(ZlibConstants.RESPONSE_USER) ?: root
            val limit = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, root.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, 0))
            val used = user.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, root.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, 0))
            val email = user.optString("email").ifBlank { root.optString("email") }
            return ProfileData(downloadsLimit = limit, downloadsToday = used, email = email)
        }
        return null
    }

    companion object {
        /** Normalises a user-entered domain to https://host form; null when unusable. */
        fun normalizeDomain(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val withoutTrailing = withScheme.trimEnd('/')
            val host = withoutTrailing.substringAfter("://").substringBefore('/')
            return if (host.isBlank() || !host.contains('.')) null else withoutTrailing
        }

        /** Scheme + host of a URL, e.g. https://z-library.bz from a login page URL. */
        fun baseUrlOf(url: String?): String? {
            val trimmed = url?.trim().orEmpty()
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
            val scheme = trimmed.substringBefore("://")
            val host = trimmed.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            if (host.isBlank() || !host.contains('.')) return null
            return "$scheme://$host"
        }
    }
}
