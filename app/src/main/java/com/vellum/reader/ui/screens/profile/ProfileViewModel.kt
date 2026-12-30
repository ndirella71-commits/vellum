package com.vellum.reader.ui.screens.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vellum.reader.core.result.AppResult
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.zlib.ZlibSession
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.data.repository.SummarySeed
import com.vellum.reader.data.vault.VellumVault
import com.vellum.reader.data.sync.AuthRepository
import com.vellum.reader.data.sync.AuthUser
import com.vellum.reader.data.sync.ReminderWorker
import com.vellum.reader.data.sync.SyncRepository
import com.vellum.reader.data.sync.supabase.SupabaseConfig
import com.vellum.reader.domain.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val preferences: UserPreferences = UserPreferences(),
    val bookCount: Int = 0,
    val totalMinutes: Int = 0,
    val booksFinished: Int = 0,
    val importedCount: Int = 0,
    val zlibSession: ZlibSession? = null,
    val authUser: AuthUser? = null,
    val supabaseConfigured: Boolean = false,
    val pendingSync: Int = 0,
    val authLoading: Boolean = false,
    val message: String? = null,
)

private data class ProfileStats(
    val preferences: UserPreferences,
    val bookCount: Int,
    val totalMinutes: Int,
    val booksFinished: Int,
    val importedCount: Int,
)

private data class ProfileAccount(
    val zlibSession: ZlibSession?,
    val authUser: AuthUser?,
    val pendingSync: Int,
)

class ProfileViewModel(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val libraryRepository: LibraryRepository,
    private val statsRepository: StatsRepository,
    private val zlibSessionManager: ZlibSessionManager,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val searchRepository: BookSearchRepository,
    private val supabaseConfig: SupabaseConfig,
    private val vault: VellumVault,
    private val summaryRepository: SummaryRepository,
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)
    private val authLoading = MutableStateFlow(false)

    private val stats = combine(
        preferencesRepository.observe(),
        libraryRepository.observeBookCount(),
        statsRepository.observeTotalMinutes(),
        statsRepository.observeTotalBooksFinished(),
        libraryRepository.observeImportedBooks(),
    ) { preferences, bookCount, totalMinutes, booksFinished, imported ->
        ProfileStats(
            preferences = preferences,
            bookCount = bookCount,
            totalMinutes = totalMinutes,
            booksFinished = booksFinished,
            importedCount = imported.size,
        )
    }

    private val account = combine(
        zlibSessionManager.session,
        authRepository.currentUser,
        syncRepository.observePendingCount(),
    ) { zlibSession, authUser, pendingSync ->
        ProfileAccount(zlibSession = zlibSession, authUser = authUser, pendingSync = pendingSync)
    }

    val uiState: StateFlow<ProfileUiState> = combine(stats, account, message, authLoading) { s, a, msg, loading ->
        ProfileUiState(
            preferences = s.preferences,
            bookCount = s.bookCount,
            totalMinutes = s.totalMinutes,
            booksFinished = s.booksFinished,
            importedCount = s.importedCount,
            zlibSession = a.zlibSession,
            authUser = a.authUser,
            supabaseConfigured = supabaseConfig.isConfigured,
            pendingSync = a.pendingSync,
            authLoading = loading,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { preferencesRepository.setDailyGoalMinutes(minutes.coerceIn(5, 240)) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
            if (enabled) {
                val prefs = uiState.value.preferences
                ReminderWorker.schedule(context, prefs.reminderHour, prefs.reminderMinute)
            } else {
                ReminderWorker.cancel(context)
            }
        }
    }

    fun setAppFont(key: String) {
        viewModelScope.launch {
            preferencesRepository.setAppFont(key)
            message.value = "App font updated."
        }
    }

    fun setAppearance(key: String) {
        viewModelScope.launch {
            preferencesRepository.setTheme(key)
            message.value = "Appearance set to ${key.replaceFirstChar { it.uppercase() }}."
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        viewModelScope.launch {
            preferencesRepository.setReminderTime(safeHour, safeMinute)
            if (uiState.value.preferences.notificationsEnabled) {
                ReminderWorker.schedule(context, safeHour, safeMinute)
            }
            message.value = "Reading reminder set to %02d:%02d.".format(safeHour, safeMinute)
        }
    }

    fun signOutZlib() {
        viewModelScope.launch {
            zlibSessionManager.signOut()
            message.value = "Signed out of Z-Library."
        }
    }

    fun refreshZlib() {
        viewModelScope.launch { zlibSessionManager.refresh() }
    }

    fun setPersonalDomain(domain: String) {
        viewModelScope.launch {
            zlibSessionManager.setPersonalDomain(domain)
            message.value = if (domain.isBlank()) "Personal domain cleared." else "Personal domain saved."
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            message.value = "Enter your email and password."
            return
        }
        authLoading.value = true
        viewModelScope.launch {
            when (val result = authRepository.signIn(email.trim(), password)) {
                is AppResult.Success -> message.value = "Signed in as ${result.value.email}."
                is AppResult.Failure -> message.value = result.error.message
            }
            authLoading.value = false
        }
    }

    fun signUp(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            message.value = "Enter your email and password."
            return
        }
        authLoading.value = true
        viewModelScope.launch {
            when (val result = authRepository.signUp(email.trim(), password)) {
                is AppResult.Success -> message.value = "Account created for ${result.value.email}."
                is AppResult.Failure -> message.value = result.error.message
            }
            authLoading.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            message.value = "Signed out."
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            searchRepository.clearSearchHistory()
            message.value = "Search history cleared."
        }
    }

    /** Explicit destructive action: wipes the Vellum folder and every library table. */
    fun removeAllData() {
        viewModelScope.launch {
            runCatching { vault.removeAll() }
            runCatching { zlibSessionManager.signOut() }
            runCatching { summaryRepository.seedIfEmpty(SummarySeed.summaries) }
            message.value = "All data removed: downloads, likes, saves, bookmarks and activity."
        }
    }

    fun showMessage(text: String) {
        message.value = text
    }

    fun clearMessage() {
        message.value = null
    }
}
