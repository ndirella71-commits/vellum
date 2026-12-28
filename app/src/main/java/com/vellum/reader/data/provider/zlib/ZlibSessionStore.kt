package com.vellum.reader.data.provider.zlib

import android.content.Context
import com.vellum.reader.core.storage.KeystoreCipher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Encrypted, per-user session persistence. Keyed by the app's own user id. */
interface ZlibSessionStore {
    suspend fun load(appUserId: String): ZlibSession?
    suspend fun save(session: ZlibSession)
    suspend fun clear(appUserId: String)
    suspend fun update(appUserId: String, transform: (ZlibSession) -> ZlibSession): ZlibSession?
}

/**
 * Keystore-backed encrypted SharedPreferences store. Each user id maps to one encrypted
 * blob; the AES-GCM key lives in AndroidKeyStore and never leaves the device.
 */
class EncryptedZlibSessionStore(
    context: Context,
    private val cipher: KeystoreCipher = KeystoreCipher(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ZlibSessionStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override suspend fun load(appUserId: String): ZlibSession? = withContext(ioDispatcher) {
        val blob = prefs.getString(keyFor(appUserId), null) ?: return@withContext null
        val plaintext = cipher.decrypt(blob) ?: return@withContext null
        ZlibSessionJson.decode(plaintext)
    }

    override suspend fun save(session: ZlibSession) = withContext(ioDispatcher) {
        val blob = cipher.encrypt(ZlibSessionJson.encode(session))
        prefs.edit().putString(keyFor(session.appUserId), blob).commit()
        Unit
    }

    override suspend fun clear(appUserId: String) = withContext(ioDispatcher) {
        prefs.edit().remove(keyFor(appUserId)).commit()
        Unit
    }

    override suspend fun update(appUserId: String, transform: (ZlibSession) -> ZlibSession): ZlibSession? {
        val current = load(appUserId) ?: return null
        val updated = transform(current)
        save(updated)
        return updated
    }

    private fun keyFor(appUserId: String): String = "session_$appUserId"

    companion object {
        const val PREFS_NAME = "zlib_session_store"
    }
}
