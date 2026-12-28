package com.vellum.reader.domain.model

/** Per-user download quota reported by a provider. */
data class Quota(
    val limit: Int,
    val used: Int,
) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)
    val isExhausted: Boolean get() = limit > 0 && used >= limit
    val displayText: String get() = "$remaining of $limit left today"
}
