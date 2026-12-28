package com.vellum.reader.data.provider.zlib

import org.json.JSONObject

/** Serialises [ZlibSession] for encrypted storage. Pure functions, unit-testable. */
object ZlibSessionJson {
    fun encode(session: ZlibSession): String = JSONObject().apply {
        put("appUserId", session.appUserId)
        put("remixUserId", session.remixUserId)
        put("remixUserKey", session.remixUserKey)
        put("email", session.email)
        put("personalDomain", session.personalDomain)
        put("publicDomain", session.publicDomain)
        put("readerDomain", session.readerDomain)
        put("downloadsLimit", session.downloadsLimit)
        put("downloadsUsed", session.downloadsUsed)
        put("capturedAt", session.capturedAt)
        put("lastQuotaRefreshAt", session.lastQuotaRefreshAt)
        put("lastValidatedAt", session.lastValidatedAt)
        session.expiresAt?.let { put("expiresAt", it) }
    }.toString()

    fun decode(raw: String): ZlibSession? = runCatching {
        val json = JSONObject(raw)
        ZlibSession(
            appUserId = json.getString("appUserId"),
            remixUserId = json.getString("remixUserId"),
            remixUserKey = json.getString("remixUserKey"),
            email = json.optString("email", ""),
            personalDomain = json.optString("personalDomain", ""),
            publicDomain = json.optString("publicDomain", ""),
            readerDomain = json.optString("readerDomain", ""),
            downloadsLimit = json.optInt("downloadsLimit", 0),
            downloadsUsed = json.optInt("downloadsUsed", 0),
            capturedAt = json.optLong("capturedAt", 0L),
            lastQuotaRefreshAt = json.optLong("lastQuotaRefreshAt", 0L),
            lastValidatedAt = json.optLong("lastValidatedAt", 0L),
            expiresAt = if (json.has("expiresAt") && !json.isNull("expiresAt")) json.getLong("expiresAt") else null,
        )
    }.getOrNull()
}
