package com.vellum.reader.data.repository

import com.vellum.reader.data.local.dao.PreferenceDao
import com.vellum.reader.data.local.entity.UserPreferenceEntity
import com.vellum.reader.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface PreferencesRepository {
    fun observe(): Flow<UserPreferences>
    suspend fun setTheme(theme: String)
    suspend fun setFontScale(scale: Float)
    suspend fun setDailyGoalMinutes(minutes: Int)
    suspend fun setDailyGoalBooks(books: Int)
    suspend fun setNotificationsEnabled(enabled: Boolean)
}

class DefaultPreferencesRepository(
    private val preferenceDao: PreferenceDao,
) : PreferencesRepository {

    override fun observe(): Flow<UserPreferences> =
        preferenceDao.observeAll().map { rows ->
            val map = rows.associate { it.key to it.value }
            UserPreferences(
                theme = map[KEY_THEME] ?: "midnight",
                fontScale = map[KEY_FONT_SCALE]?.toFloatOrNull() ?: 1f,
                dailyGoalMinutes = map[KEY_DAILY_GOAL_MINUTES]?.toIntOrNull() ?: 30,
                dailyGoalBooks = map[KEY_DAILY_GOAL_BOOKS]?.toIntOrNull() ?: 24,
                notificationsEnabled = map[KEY_NOTIFICATIONS]?.toBooleanStrictOrNull() ?: false,
            )
        }

    override suspend fun setTheme(theme: String) = put(KEY_THEME, theme)

    override suspend fun setFontScale(scale: Float) = put(KEY_FONT_SCALE, scale.toString())

    override suspend fun setDailyGoalMinutes(minutes: Int) = put(KEY_DAILY_GOAL_MINUTES, minutes.toString())

    override suspend fun setDailyGoalBooks(books: Int) = put(KEY_DAILY_GOAL_BOOKS, books.toString())

    override suspend fun setNotificationsEnabled(enabled: Boolean) = put(KEY_NOTIFICATIONS, enabled.toString())

    private suspend fun put(key: String, value: String) {
        preferenceDao.put(UserPreferenceEntity(key = key, value = value))
    }

    companion object {
        const val KEY_THEME = "theme"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_DAILY_GOAL_MINUTES = "daily_goal_minutes"
        const val KEY_DAILY_GOAL_BOOKS = "daily_goal_books"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
    }
}
