package com.vellum.reader.data.sync.supabase

import com.vellum.reader.core.result.AppError
import com.vellum.reader.core.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAt: Long,
)

/** Minimal Supabase REST/Auth surface. No SDK dependency, no privileged keys. */
interface SupabaseClient {
    val isConfigured: Boolean
    suspend fun signInWithPassword(email: String, password: String): AppResult<AuthSession>
    suspend fun signUp(email: String, password: String): AppResult<AuthSession>
    suspend fun signOut(accessToken: String): AppResult<Unit>
    suspend fun upsert(table: String, payload: JSONObject, onConflict: String, accessToken: String): AppResult<Unit>
    suspend fun select(table: String, query: String, accessToken: String): AppResult<String>
}

/** Used when no Supabase project is configured; every call fails cleanly and offline. */
class NoopSupabaseClient : SupabaseClient {
    override val isConfigured: Boolean = false

    private val notConfigured = AppResult.Failure(
        AppError.Network("Supabase is not configured. Set VELLUM_SUPABASE_URL and VELLUM_SUPABASE_ANON_KEY."),
    )

    override suspend fun signInWithPassword(email: String, password: String): AppResult<AuthSession> = notConfigured

    override suspend fun signUp(email: String, password: String): AppResult<AuthSession> = notConfigured

    override suspend fun signOut(accessToken: String): AppResult<Unit> = notConfigured

    override suspend fun upsert(
        table: String,
        payload: JSONObject,
        onConflict: String,
        accessToken: String,
    ): AppResult<Unit> = notConfigured

    override suspend fun select(table: String, query: String, accessToken: String): AppResult<String> = notConfigured
}

class HttpSupabaseClient(
    private val config: SupabaseConfig,
    private val http: OkHttpClient = OkHttpClient(),
) : SupabaseClient {

    override val isConfigured: Boolean get() = config.isConfigured

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    override suspend fun signInWithPassword(email: String, password: String): AppResult<AuthSession> =
        authRequest(
            path = "token?grant_type=password",
            body = JSONObject().put("email", email).put("password", password),
        )

    override suspend fun signUp(email: String, password: String): AppResult<AuthSession> =
        authRequest(
            path = "signup",
            body = JSONObject().put("email", email).put("password", password),
        )

    override suspend fun signOut(accessToken: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Failure(AppError.Network("Supabase is not configured."))
        try {
            val request = Request.Builder()
                .url(config.url.trimEnd('/') + "/auth/v1/logout")
                .header("apikey", config.anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            http.newBuilder().callTimeout(20, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppResult.Success(Unit)
                } else {
                    AppResult.Failure(AppError.Auth("Sign out failed (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e.message ?: "Network error"))
        }
    }

    override suspend fun upsert(
        table: String,
        payload: JSONObject,
        onConflict: String,
        accessToken: String,
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Failure(AppError.Network("Supabase is not configured."))
        try {
            val conflict = if (onConflict.isNotBlank()) "?on_conflict=$onConflict" else ""
            val request = Request.Builder()
                .url(config.url.trimEnd('/') + "/rest/v1/$table$conflict")
                .header("apikey", config.anonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .header("Prefer", "resolution=merge-duplicates")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            http.newBuilder().callTimeout(20, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    AppResult.Success(Unit)
                } else {
                    AppResult.Failure(AppError.Network("Supabase upsert failed (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e.message ?: "Network error"))
        }
    }

    override suspend fun select(table: String, query: String, accessToken: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) return@withContext AppResult.Failure(AppError.Network("Supabase is not configured."))
            try {
                val suffix = if (query.isNotBlank()) "?$query" else ""
                val request = Request.Builder()
                    .url(config.url.trimEnd('/') + "/rest/v1/$table$suffix")
                    .header("apikey", config.anonKey)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                http.newBuilder().callTimeout(20, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        AppResult.Success(text)
                    } else {
                        AppResult.Failure(AppError.Network("Supabase select failed (HTTP ${response.code})"))
                    }
                }
            } catch (e: Exception) {
                AppResult.Failure(AppError.Network(e.message ?: "Network error"))
            }
        }

    private suspend fun authRequest(path: String, body: JSONObject): AppResult<AuthSession> =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) return@withContext AppResult.Failure(AppError.Network("Supabase is not configured."))
            try {
                val request = Request.Builder()
                    .url(config.url.trimEnd('/') + "/auth/v1/$path")
                    .header("apikey", config.anonKey)
                    .header("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonMedia))
                    .build()
                http.newBuilder().callTimeout(20, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext AppResult.Failure(AppError.Auth(parseError(text, response.code)))
                    }
                    val json = JSONObject(text)
                    val session = json.optJSONObject("session") ?: json
                    val user = session.optJSONObject("user") ?: json.optJSONObject("user")
                    val accessToken = session.optString("access_token")
                    if (accessToken.isBlank()) {
                        return@withContext AppResult.Failure(
                            AppError.Auth("Check your email to confirm the account, then sign in."),
                        )
                    }
                    AppResult.Success(
                        AuthSession(
                            accessToken = accessToken,
                            refreshToken = session.optString("refresh_token"),
                            userId = user?.optString("id").orEmpty(),
                            email = user?.optString("email").orEmpty(),
                            expiresAt = session.optLong("expires_at", 0L),
                        ),
                    )
                }
            } catch (e: Exception) {
                AppResult.Failure(AppError.Network(e.message ?: "Network error"))
            }
        }

    private fun parseError(body: String, code: Int): String {
        val message = runCatching {
            val json = JSONObject(body)
            json.optString("msg").ifBlank { json.optString("error_description") }
        }.getOrNull()
        return message?.takeIf { it.isNotBlank() } ?: "Authentication failed (HTTP $code)"
    }
}
