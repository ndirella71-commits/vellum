package com.vellum.reader.data.provider.zlib

import com.vellum.reader.domain.model.Quota

/**
 * Per-user Z-Library session. One instance per app user, stored encrypted on the device.
 * remixUserKey is a bearer credential: never log it, never sync it, never bake it into a build.
 */
data class ZlibSession(
    val appUserId: String,
    val remixUserId: String,
    val remixUserKey: String,
    val email: String = "",
    val personalDomain: String = "",
    val publicDomain: String = "",
    val readerDomain: String = "",
    val downloadsLimit: Int = 0,
    val downloadsUsed: Int = 0,
    val capturedAt: Long = 0L,
    val lastQuotaRefreshAt: Long = 0L,
    val lastValidatedAt: Long = 0L,
    val expiresAt: Long? = null,
) {
    val isExpired: Boolean get() = expiresAt != null
    val quota: Quota get() = Quota(limit = downloadsLimit, used = downloadsUsed)

    /** Redacted on purpose: credentials must never reach a log line. */
    override fun toString(): String =
        "ZlibSession(appUserId=$appUserId, email=$email, personalDomain=$personalDomain, " +
            "publicDomain=$publicDomain, readerDomain=$readerDomain, downloadsLimit=$downloadsLimit, " +
            "downloadsUsed=$downloadsUsed, capturedAt=$capturedAt, lastQuotaRefreshAt=$lastQuotaRefreshAt, " +
            "lastValidatedAt=$lastValidatedAt, expiresAt=$expiresAt)"
}
