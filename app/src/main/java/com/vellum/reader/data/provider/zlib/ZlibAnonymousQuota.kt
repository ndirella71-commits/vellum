package com.vellum.reader.data.provider.zlib

import android.content.Context
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.domain.model.Quota
import java.util.Calendar
import java.util.TimeZone

/**
 * Local anonymous (no-login) quota tracking: Z-Library gives a small number of free downloads
 * per day per IP/device. We keep the counter on-device and reset it at 00:00 UTC.
 */
class ZlibAnonymousQuota(
    context: Context,
    private val clock: TimeProvider = TimeProvider.Default,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun usedToday(): Int {
        val today = utcDay()
        if (prefs.getString(KEY_DAY, null) != today) return 0
        return prefs.getInt(KEY_USED, 0).coerceAtLeast(0)
    }

    fun increment() {
        val today = utcDay()
        val used = if (prefs.getString(KEY_DAY, null) == today) prefs.getInt(KEY_USED, 0) else 0
        prefs.edit().putString(KEY_DAY, today).putInt(KEY_USED, used + 1).apply()
    }

    fun quota(): Quota = Quota(limit = LIMIT, used = usedToday().coerceAtMost(LIMIT))

    private fun utcDay(): String {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        calendar.timeInMillis = clock.nowMs()
        return "%04d-%02d-%02d".format(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    companion object {
        const val LIMIT = 5
        private const val PREFS_NAME = "zlib_anonymous_quota"
        private const val KEY_DAY = "day"
        private const val KEY_USED = "used"
    }
}
