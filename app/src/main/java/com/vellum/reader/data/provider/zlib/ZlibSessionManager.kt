package com.vellum.reader.data.provider.zlib

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Observable view of the encrypted session store for the UI layer. */
class ZlibSessionManager(
    private val store: ZlibSessionStore,
    private val appUserIdProvider: suspend () -> String,
) {
    private val _session = MutableStateFlow<ZlibSession?>(null)
    val session: StateFlow<ZlibSession?> = _session.asStateFlow()

    suspend fun refresh() {
        val loaded = store.load(appUserIdProvider())
        val cleaned = loaded?.let { ZlibDomains.sanitizeSession(it) }
        if (cleaned != null && cleaned != loaded) store.save(cleaned)
        _session.value = cleaned
    }

    suspend fun save(session: ZlibSession) {
        val cleaned = ZlibDomains.sanitizeSession(session)
        store.save(cleaned)
        _session.value = cleaned
    }

    suspend fun signOut() {
        store.clear(appUserIdProvider())
        _session.value = null
    }

    suspend fun setPersonalDomain(domain: String) {
        val current = _session.value ?: store.load(appUserIdProvider()) ?: return
        val updated = current.copy(personalDomain = ZlibDomains.normalizeDomain(domain).orEmpty())
        store.save(updated)
        _session.value = updated
    }
}
