package com.vellum.reader.data.sync.supabase

import com.vellum.reader.BuildConfig

/**
 * Supabase credentials come from Gradle properties (VELLUM_SUPABASE_URL / VELLUM_SUPABASE_ANON_KEY)
 * and are empty by default. The app compiles and runs fully offline with no Supabase account.
 */
data class SupabaseConfig(
    val url: String,
    val anonKey: String,
) {
    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()

    companion object {
        fun fromBuildConfig(): SupabaseConfig = SupabaseConfig(
            url = BuildConfig.SUPABASE_URL,
            anonKey = BuildConfig.SUPABASE_ANON_KEY,
        )
    }
}
