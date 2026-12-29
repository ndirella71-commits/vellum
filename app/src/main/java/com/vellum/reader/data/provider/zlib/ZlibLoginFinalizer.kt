package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import org.json.JSONObject

sealed interface ZlibFinalizeResult {
    data class Complete(val session: ZlibSession) : ZlibFinalizeResult
    data class NeedsPersonalDomain(val partial: ZlibSession) : ZlibFinalizeResult
    data class Failed(val message: String) : ZlibFinalizeResult
}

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
    ): ZlibFinalizeResult {
        val remixUserId = cookies[ZlibConstants.COOKIE_USER_ID].orEmpty()
        val remixUserKey = cookies[ZlibConstants.COOKIE_USER_KEY].orEmpty()
        if (remixUserId.isBlank() || remixUserKey.isBlank()) {
            return ZlibFinalizeResult.Failed("Login cookies were not captured.")
        }

        val publicDomain = prober.probePublicDomain()
            ?: return ZlibFinalizeResult.Failed("No healthy Z-Library EAPI domain was found.")
        // Reader hosts are optional at login: a missing one must not block the session.
        // readerUrl() re-probes lazily when the zero-quota reader is actually opened.
        val readerDomain = prober.probeReaderDomain().orEmpty()

        val headers = mapOf(
            ZlibConstants.HEADER_USER_ID to remixUserId,
            ZlibConstants.HEADER_USER_KEY to remixUserKey,
            ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
        )
        val profile = try {
            transport.get(
                publicDomain.trimEnd('/') + ZlibConstants.PATH_PROFILE,
                headers,
                ZlibConstants.REQUEST_TIMEOUT_MS,
            )
        } catch (_: Exception) {
            return ZlibFinalizeResult.Failed("Could not read your Z-Library profile.")
        }
        if (!profile.isSuccessful) {
            return ZlibFinalizeResult.Failed("Z-Library profile request failed (HTTP ${profile.code}).")
        }

        val root = runCatching { JSONObject(profile.body) }.getOrNull()
        val user = root?.optJSONObject(ZlibConstants.RESPONSE_USER) ?: root
        val limit = user?.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, 0) ?: 0
        val used = user?.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, 0) ?: 0
        val email = user?.optString("email").orEmpty()
        val now = clock.nowMs()
        val normalizedPersonal = normalizeDomain(personalDomain)

        val session = ZlibSession(
            appUserId = appUserId,
            remixUserId = remixUserId,
            remixUserKey = remixUserKey,
            email = email,
            personalDomain = normalizedPersonal.orEmpty(),
            publicDomain = publicDomain,
            readerDomain = readerDomain,
            downloadsLimit = limit,
            downloadsUsed = used,
            capturedAt = now,
            lastQuotaRefreshAt = now,
            lastValidatedAt = now,
            expiresAt = null,
        )

        if (normalizedPersonal == null) {
            return ZlibFinalizeResult.NeedsPersonalDomain(session)
        }
        store.save(session)
        return ZlibFinalizeResult.Complete(session)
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
    }
}
