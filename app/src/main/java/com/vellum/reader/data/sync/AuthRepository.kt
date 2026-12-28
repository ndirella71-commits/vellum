package com.vellum.reader.data.sync

import com.vellum.reader.core.result.AppResult
import com.vellum.reader.data.sync.supabase.AuthSession
import com.vellum.reader.data.sync.supabase.SupabaseClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuthUser(val id: String, val email: String)

interface AuthRepository {
    val isAvailable: Boolean
    val currentUser: Flow<AuthUser?>
    suspend fun signIn(email: String, password: String): AppResult<AuthUser>
    suspend fun signUp(email: String, password: String): AppResult<AuthUser>
    suspend fun signOut(): AppResult<Unit>
    suspend fun currentAccessToken(): String?
}

class SupabaseAuthRepository(
    private val client: SupabaseClient,
) : AuthRepository {

    private val userState = MutableStateFlow<AuthUser?>(null)
    private var session: AuthSession? = null

    override val isAvailable: Boolean get() = client.isConfigured
    override val currentUser: Flow<AuthUser?> = userState.asStateFlow()

    override suspend fun signIn(email: String, password: String): AppResult<AuthUser> =
        when (val result = client.signInWithPassword(email, password)) {
            is AppResult.Success -> accept(result.value)
            is AppResult.Failure -> result
        }

    override suspend fun signUp(email: String, password: String): AppResult<AuthUser> =
        when (val result = client.signUp(email, password)) {
            is AppResult.Success -> accept(result.value)
            is AppResult.Failure -> result
        }

    override suspend fun signOut(): AppResult<Unit> {
        val token = session?.accessToken
        session = null
        userState.value = null
        return if (token != null) client.signOut(token) else AppResult.Success(Unit)
    }

    override suspend fun currentAccessToken(): String? = session?.accessToken

    private fun accept(authSession: AuthSession): AppResult<AuthUser> {
        session = authSession
        val user = AuthUser(id = authSession.userId, email = authSession.email)
        userState.value = user
        return AppResult.Success(user)
    }
}
