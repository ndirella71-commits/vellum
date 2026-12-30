package com.vellum.reader.data.repository

import com.vellum.reader.data.local.dao.PreferenceDao
import com.vellum.reader.data.local.entity.UserPreferenceEntity
import com.vellum.reader.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface PreferencesRepository {
    fun observe(): Flow<UserPreferences>
    fun observeLikedSummaryIds(): Flow<Set<String>>
    suspend fun setTheme(theme: String)
    suspend fun setAppFont(key: String)
    suspend fun setFontScale(scale: Float)
    suspend fun setDailyGoalMinutes(minutes: Int)
    suspend fun setDailyGoalBooks(books: Int)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setReminderTime(hour: Int, minute: Int)
    suspend fun setSummaryLiked(id: String, liked: Boolean)
}

class DefaultPreferencesRepository(
    private val preferenceDao: PreferenceDao,
) : PreferencesRepository {

    override fun observe(): Flow<UserPreferences> =
        preferenceDao.observeAll().map { rows ->
            val map = rows.associate { it.key to it.value }
            UserPreferences(
                theme = map[KEY_THEME] ?: "midnight",
                appFont = map[KEY_APP_FONT] ?: "inter",
                fontScale = map[KEY_FONT_SCALE]?.toFloatOrNull() ?: 1f,
                dailyGoalMinutes = map[KEY_DAILY_GOAL_MINUTES]?.toIntOrNull() ?: 30,
                dailyGoalBooks = map[KEY_DAILY_GOAL_BOOKS]?.toIntOrNull() ?: 24,
                notificationsEnabled = map[KEY_NOTIFICATIONS]?.toBooleanStrictOrNull() ?: false,
                reminderHour = (map[KEY_REMINDER_HOUR]?.toIntOrNull() ?: 20).coerceIn(0, 23),
                reminderMinute = (map[KEY_REMINDER_MINUTE]?.toIntOrNull() ?: 0).coerceIn(0, 59),
            )
        }

    override suspend fun setTheme(theme: String) = put(KEY_THEME, theme)

    override suspend fun setAppFont(key: String) = put(KEY_APP_FONT, key)

    override suspend fun setFontScale(scale: Float) = put(KEY_FONT_SCALE, scale.toString())

    override suspend fun setDailyGoalMinutes(minutes: Int) = put(KEY_DAILY_GOAL_MINUTES, minutes.toString())

    override suspend fun setDailyGoalBooks(books: Int) = put(KEY_DAILY_GOAL_BOOKS, books.toString())

    override suspend fun setNotificationsEnabled(enabled: Boolean) = put(KEY_NOTIFICATIONS, enabled.toString())

    override suspend fun setReminderTime(hour: Int, minute: Int) {
        put(KEY_REMINDER_HOUR, hour.coerceIn(0, 23).toString())
        put(KEY_REMINDER_MINUTE, minute.coerceIn(0, 59).toString())
    }

    override fun observeLikedSummaryIds(): Flow<Set<String>> =
        preferenceDao.observeAll().map { rows ->
            rows.filter { it.key.startsWith(KEY_SUMMARY_LIKE_PREFIX) && it.value == "true" }
                .map { it.key.removePrefix(KEY_SUMMARY_LIKE_PREFIX) }
                .toSet()
        }

    override suspend fun setSummaryLiked(id: String, liked: Boolean) =
        put(KEY_SUMMARY_LIKE_PREFIX + id, liked.toString())

    private suspend fun put(key: String, value: String) {
        preferenceDao.put(UserPreferenceEntity(key = key, value = value))
    }

    companion object {
        const val KEY_THEME = "theme"
        const val KEY_APP_FONT = "app_font"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_DAILY_GOAL_MINUTES = "daily_goal_minutes"
        const val KEY_DAILY_GOAL_BOOKS = "daily_goal_books"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_SUMMARY_LIKE_PREFIX = "summary_like_"
    }
}
