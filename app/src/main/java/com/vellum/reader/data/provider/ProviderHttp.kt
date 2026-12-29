package com.vellum.reader.data.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Small GET-only HTTP helper shared by the documented catalogue connectors. */
class ProviderHttpClient(
    private val client: OkHttpClient = OkHttpClient(),
) {
    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String? =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .apply { headers.forEach { (name, value) -> header(name, value) } }
                    .get()
                    .build()
                client.newBuilder()
                    .callTimeout(15, TimeUnit.SECONDS)
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build()
                    .newCall(request)
                    .execute()
                    .use { response ->
                        if (response.isSuccessful) response.body?.string() else null
                    }
            } catch (_: Exception) {
                null
            }
        }
}

internal fun encodeQuery(value: String): String =
    java.net.URLEncoder.encode(value, "UTF-8")

internal fun org.json.JSONObject.stringOrFirstArray(key: String): String? {
    val value = opt(key) ?: return null
    return when (value) {
        is String -> value.takeIf { it.isNotBlank() }
        is org.json.JSONArray -> if (value.length() > 0) value.optString(0).takeIf { it.isNotBlank() } else null
        else -> null
    }
}

internal fun org.json.JSONObject.stringList(key: String): List<String> {
    val value = opt(key) ?: return emptyList()
    return when (value) {
        is org.json.JSONArray -> buildList {
            for (index in 0 until value.length()) {
                val item = value.optString(index)
                if (item.isNotBlank()) add(item)
            }
        }
        is String -> if (value.isNotBlank()) listOf(value) else emptyList()
        else -> emptyList()
    }
}
