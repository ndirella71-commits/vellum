package com.vellum.reader.data.provider.zlib

import com.vellum.reader.domain.model.Quota

/** Quota rules for the per-user Z-Library download budget. */
object QuotaPolicy {
    fun fromProfile(downloadsLimit: Int, downloadsToday: Int): Quota =
        Quota(limit = downloadsLimit.coerceAtLeast(0), used = downloadsToday.coerceAtLeast(0))

    fun canDownload(quota: Quota): Boolean = !quota.isExhausted

    fun refusalMessage(quota: Quota): String? =
        if (quota.isExhausted) ZlibConstants.QUOTA_EXHAUSTED_MESSAGE else null
}
