package com.retailpos.app.cloud

import kotlinx.coroutines.Dispatchers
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
) : SupabaseTransport {
    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doInput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                if (!headers.containsKey("Content-Type")) {
                    setRequestProperty("Content-Type", "application/json")
                }
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                }
            }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()
            HttpResponse(code, text)
        } catch (e: Exception) {
            HttpResponse(0, e.message ?: "Network error")
        } finally {
            conn.disconnect()
        }
    }
}
