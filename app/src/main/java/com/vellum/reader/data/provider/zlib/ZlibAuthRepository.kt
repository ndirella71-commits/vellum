package com.vellum.reader.data.provider.zlib

import com.vellum.reader.core.util.TimeProvider
import org.json.JSONObject

sealed interface ZlibLoginResult {
    data class Success(val session: ZlibSession) : ZlibLoginResult
    data class NeedsPersonalDomain(val partial: ZlibSession) : ZlibLoginResult
    data class InvalidCredentials(
        val message: String = "Incorrect email or password.",
    ) : ZlibLoginResult
    data class RateLimited(
        val message: String = "Too many attempts. Try again later.",
    ) : ZlibLoginResult
    data class Challenge(
        val message: String = "Z-Library requires verification. Sign in at z-library.ec in your browser, then try again.",
    ) : ZlibLoginResult
    data class TwoFactorRequired(
        val message: String = "Enter the verification code from your authenticator.",
    ) : ZlibLoginResult
    data class NetworkError(val message: String) : ZlibLoginResult
    data class Error(val message: String) : ZlibLoginResult
}

private data class ZlibProfile(
    val downloadsLimit: Int,
    val downloadsToday: Int,
    val email: String,
    val personalDomain: String?,
)

/**
 * Native EAPI authentication. One form-encoded POST to /eapi/user/login per user action,
 * no embedded browser, no browser cookies, no retries on failure. The password is never stored;
 * only the returned remix_userid / remix_userkey are persisted (encrypted) in ZlibSession.
 */
class ZlibAuthRepository(
    private val prober: DomainProber,
    private val transport: HttpTransport,
    private val sessionManager: ZlibSessionManager,
    private val appUserIdProvider: suspend () -> String,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    suspend fun login(email: String, password: String, code: String? = null): ZlibLoginResult {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isEmpty()) {
            return ZlibLoginResult.InvalidCredentials("Enter your email and password.")
        }
        val publicDomain = prober.probePublicDomain()
            ?: return ZlibLoginResult.NetworkError(
                "Could not reach Z-Library. Check your connection and try again.",
            )
        val form = buildList {
            add("email" to cleanEmail)
            add("password" to password)
            if (!code.isNullOrBlank()) add("code" to code.trim())
        }
        val headers = mapOf(
            ZlibConstants.HEADER_USER_AGENT to ZlibConstants.USER_AGENT_MOBILE,
            "Accept" to "application/json",
            "Content-Type" to "application/x-www-form-urlencoded",
        )
        val response = try {
            transport.postForm(
                publicDomain.trimEnd('/') + ZlibConstants.PATH_LOGIN,
                form,
                headers,
                ZlibConstants.REQUEST_TIMEOUT_MS,
            )
        } catch (_: Exception) {
            return ZlibLoginResult.NetworkError("Network error. Check your connection and try again.")
        }

        if (response.code == 429) return ZlibLoginResult.RateLimited()
        val body = response.body
        if (looksLikeChallenge(response.code, body)) return ZlibLoginResult.Challenge()
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: return if (response.isSuccessful) {
                ZlibLoginResult.Challenge()
            } else {
                ZlibLoginResult.Error("Z-Library returned HTTP ${response.code}.")
            }
        if (root.optInt("success", 0) != 1) {
            return classifyFailure(response.code, root, body)
        }

        val user = root.optJSONObject(ZlibConstants.RESPONSE_USER)
        val remixUserId = firstNonBlank(
            root.optString("remix_userid"),
            user?.optString("remix_userid"),
            user?.optString("remixUserId"),
            cookieFrom(response.setCookies, ZlibConstants.COOKIE_USER_ID),
        ).orEmpty()
        val remixUserKey = firstNonBlank(
            root.optString("remix_userkey"),
            user?.optString("remix_userkey"),
            user?.optString("remixUserKey"),
            cookieFrom(response.setCookies, ZlibConstants.COOKIE_USER_KEY),
        ).orEmpty()
        if (remixUserId.isBlank() || remixUserKey.isBlank()) {
            return ZlibLoginResult.Error("Z-Library did not return a session token.")
        }

        val responseEmail = firstNonBlank(
            user?.optString("email"),
            root.optString("email"),
            cleanEmail,
        ).orEmpty()
        val responsePersonalDomain = firstNonBlank(
            root.optString("domain"),
            root.optString("personal_domain"),
            root.optString("personalDomain"),
            user?.optString("domain"),
            user?.optString("personal_domain"),
            user?.optString("personalDomain"),
        )
        val profile = fetchProfile(publicDomain, remixUserId, remixUserKey)
        val now = clock.nowMs()
        val personal = ZlibDomains.normalizeDomain(
            firstNonBlank(responsePersonalDomain, profile?.personalDomain),
        )
        val session = ZlibSession(
            appUserId = appUserIdProvider(),
            remixUserId = remixUserId,
            remixUserKey = remixUserKey,
            email = profile?.email?.takeIf { it.isNotBlank() } ?: responseEmail,
            personalDomain = personal.orEmpty(),
            publicDomain = publicDomain,
            readerDomain = "",
            downloadsLimit = profile?.downloadsLimit ?: 0,
            downloadsUsed = profile?.downloadsToday ?: 0,
            capturedAt = now,
            lastQuotaRefreshAt = if (profile != null) now else 0L,
            lastValidatedAt = now,
            expiresAt = null,
        )
        if (personal == null) return ZlibLoginResult.NeedsPersonalDomain(session)
        sessionManager.save(session)
        return ZlibLoginResult.Success(session)
    }

    /** Saves the session after the optional personal-domain step (blank = use main host). */
    suspend fun saveWithPersonalDomain(
        partial: ZlibSession,
        personalDomain: String?,
    ): ZlibLoginResult {
        val normalized = ZlibDomains.normalizeDomain(personalDomain)
        if (!personalDomain.isNullOrBlank() && normalized == null) {
            return ZlibLoginResult.Error("Enter a valid domain, e.g. your-domain.example")
        }
        val session = partial.copy(personalDomain = normalized.orEmpty())
        sessionManager.save(session)
        return ZlibLoginResult.Success(session)
    }

    private suspend fun fetchProfile(
        domain: String,
        remixUserId: String,
        remixUserKey: String,
    ): ZlibProfile? {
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
            val limit = user.optInt(
                ZlibConstants.RESPONSE_DOWNLOADS_LIMIT,
                root.optInt(ZlibConstants.RESPONSE_DOWNLOADS_LIMIT, 0),
            )
            val used = user.optInt(
                ZlibConstants.RESPONSE_DOWNLOADS_TODAY,
                root.optInt(ZlibConstants.RESPONSE_DOWNLOADS_TODAY, 0),
            )
            val email = user.optString("email").ifBlank { root.optString("email") }
            val personalDomain = firstNonBlank(
                user.optString("domain"),
                user.optString("personal_domain"),
                user.optString("personalDomain"),
                root.optString("domain"),
                root.optString("personal_domain"),
                root.optString("personalDomain"),
            )
            return ZlibProfile(
                downloadsLimit = limit,
                downloadsToday = used,
                email = email,
                personalDomain = personalDomain,
            )
        }
        return null
    }

    private fun looksLikeChallenge(code: Int, body: String): Boolean {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) return true
        if (code == 403) return true
        val lower = body.lowercase()
        return CHALLENGE_MARKERS.any { lower.contains(it) }
    }

    private fun classifyFailure(code: Int, root: JSONObject, body: String): ZlibLoginResult {
        val message = root.optString("error")
            .ifBlank { root.optString("message") }
            .ifBlank { body.take(200) }
        val lower = message.lowercase()
        if (code == 429 || lower.contains("too many") || lower.contains("rate limit") || lower.contains("limit exceeded")) {
            return ZlibLoginResult.RateLimited()
        }
        if (root.optBoolean("two_factor", false) || root.optBoolean("2fa", false) || isTwoFactor(lower)) {
            return ZlibLoginResult.TwoFactorRequired(message.ifBlank { "Enter the verification code from your authenticator." })
        }
        if (lower.contains("captcha") || lower.contains("challenge") || lower.contains("human verification")) {
            return ZlibLoginResult.Challenge()
        }
        if (lower.contains("incorrect") || lower.contains("invalid") || lower.contains("wrong") ||
            lower.contains("password") || lower.contains("credentials") || lower.contains("not found")
        ) {
            return ZlibLoginResult.InvalidCredentials()
        }
        return ZlibLoginResult.Error(message.ifBlank { "Sign-in failed (HTTP $code)." })
    }

    private fun isTwoFactor(lower: String): Boolean =
        lower.contains("2fa") || lower.contains("two-factor") || lower.contains("two_factor") ||
            lower.contains("two factor") || lower.contains("verification code") ||
            lower.contains("authenticator") || lower.contains("totp")

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()

    private fun cookieFrom(setCookies: List<String>, name: String): String? {
        for (cookie in setCookies) {
            val firstPart = cookie.substringBefore(';').trim()
            val separator = firstPart.indexOf('=')
            if (separator <= 0) continue
            if (firstPart.substring(0, separator).trim() == name) {
                return firstPart.substring(separator + 1).trim().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    companion object {
        private val CHALLENGE_MARKERS = listOf(
            "<html",
            "<!doctype",
            "captcha",
            "turnstile",
            "cf-chl",
            "challenge",
            "just a moment",
            "verify you are human",
            "diamwall",
        )
    }
}
