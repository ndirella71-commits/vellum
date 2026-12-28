package com.vellum.reader.core.util

/** Injectable clock so quota/session logic is deterministic in tests. */
fun interface TimeProvider {
    fun nowMs(): Long

    companion object {
        val System: TimeProvider = TimeProvider { System.currentTimeMillis() }
    }
}
