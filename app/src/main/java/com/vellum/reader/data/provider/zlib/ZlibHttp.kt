package com.vellum.reader.data.provider.zlib

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class HttpResponse(
    val code: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
    /** All Set-Cookie header values; the EAPI login also returns the remix tokens as cookies. */
    val setCookies: List<String> = emptyList(),
) {
    val isSuccessful: Boolean get() = code in 200..299
    val isServerError: Boolean get() = code in 500..599
}

/** Thin transport seam so domain probing and provider logic are testable without a network. */
interface HttpTransport {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = ZlibConstants.REQUEST_TIMEOUT_MS,
    ): HttpResponse

    suspend fun head(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = ZlibConstants.PROBE_TIMEOUT_MS,
    ): HttpResponse

    suspend fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = ZlibConstants.REQUEST_TIMEOUT_MS,
    ): HttpResponse
}

class OkHttpTransport(
    private val client: OkHttpClient = OkHttpClient(),
) : HttpTransport {

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
        execute(Request.Builder().url(url).headers(headers.toOkHttpHeaders()).get().build(), timeoutMs)

    override suspend fun head(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse =
        execute(Request.Builder().url(url).headers(headers.toOkHttpHeaders()).head().build(), timeoutMs)

    override suspend fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String>,
        timeoutMs: Long,
    ): HttpResponse {
        val body = FormBody.Builder().apply {
            form.forEach { (name, value) -> add(name, value) }
        }.build()
        return execute(Request.Builder().url(url).headers(headers.toOkHttpHeaders()).post(body).build(), timeoutMs)
    }

    private suspend fun execute(request: Request, timeoutMs: Long): HttpResponse = withContext(Dispatchers.IO) {
        val derived = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        derived.newCall(request).execute().use { response ->
            HttpResponse(
                code = response.code,
                body = response.body?.string().orEmpty(),
                headers = response.headers.toMultimap().mapValues { (_, values) -> values.firstOrNull().orEmpty() },
                setCookies = response.headers.values("Set-Cookie"),
            )
        }
    }

    private fun Map<String, String>.toOkHttpHeaders(): Headers =
        Headers.Builder().apply { forEach { (name, value) -> add(name, value) } }.build()
}
