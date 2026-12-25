package com.retailpos.app.cloud

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class HttpResponse(
    val statusCode: Int,
    val body: String,
) {
    val isSuccessful: Boolean get() = statusCode in 200..299
}

interface SupabaseTransport {
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): HttpResponse
}

class HttpSupabaseTransport(
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 15_000,
    private val maxRetries: Int = 2,
    private val onUnauthorizedRefresh: (suspend () -> String?)? = null,
) : SupabaseTransport {
    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResponse = withContext(Dispatchers.IO) {
        var currentHeaders = headers
        var refreshedOnce = false
        var attempt = 0
        while (true) {
            val response = executeOnce(method, url, currentHeaders, body)
            val isAuthEndpoint = url.contains("/auth/v1/", ignoreCase = true)
            if (response.statusCode == 401 && !refreshedOnce && !isAuthEndpoint && onUnauthorizedRefresh != null) {
                refreshedOnce = true
                val newToken = onUnauthorizedRefresh.invoke()
                if (!newToken.isNullOrBlank()) {
                    currentHeaders = currentHeaders.toMutableMap().apply {
                        keys.removeAll { it.equals("Authorization", ignoreCase = true) }
                        put("Authorization", "Bearer $newToken")
                    }
                    continue
                }
            }
            val upperMethod = method.uppercase()
            val isIdempotent = upperMethod == "GET" ||
                upperMethod == "HEAD" ||
                upperMethod == "PUT" ||
                upperMethod == "DELETE" ||
                headers.any { (k, v) ->
                    k.equals("Prefer", ignoreCase = true) && v.contains("resolution=merge-duplicates", ignoreCase = true)
                } ||
                url.contains("on_conflict=", ignoreCase = true)
            val isTransient = response.statusCode == 0 || response.statusCode in 500..599
            if (!isTransient || !isIdempotent || attempt >= maxRetries) {
                return@withContext response
            }
            val backoffMs = 250L * (1L shl attempt)
            attempt += 1
            delay(backoffMs)
        }
        @Suppress("UNREACHABLE_CODE")
        HttpResponse(0, "Unreachable")
    }

    private fun executeOnce(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doInput = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                        setRequestProperty("Content-Type", "application/json")
                    }
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(body)
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()
            HttpResponse(code, text)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            HttpResponse(0, e.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }
}
