package org.verse.app

import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Keep cancellation attached until the response body has also been consumed. */
internal object TranslationHttp {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.MINUTES)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        form: Boolean = false,
        stream: ((BufferedReader, Boolean) -> String)? = null,
    ): String {
        val mime = if (form) "application/x-www-form-urlencoded" else "application/json"
        val request = Request.Builder().url(url)
            .post(body.toRequestBody("$mime; charset=utf-8".toMediaType()))
            .header("Cache-Control", "no-store")
            .header("Accept", if (stream != null) "text/event-stream, application/json" else "application/json")
            .apply { for ((name, value) in headers) header(name, value) }
            .build()
        // Android permits HTTP for user-configured WebDAV servers. Keep remote translation HTTPS-only.
        if (!request.url.isHttps && !request.url.isLoopback) throw TranslationException("HTTPS required")
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use {
                            if (!it.isSuccessful) throw TranslationException("HTTP ${it.code}")
                            val content = it.body ?: throw TranslationException("Missing body")
                            val events = content.contentType()?.subtype == "event-stream"
                            val input = LimitedInput(content.byteStream())
                            InputStreamReader(input, Charsets.UTF_8.newDecoder()).buffered().use { reader ->
                                stream?.invoke(reader, events) ?: reader.readText()
                            }
                        }
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                        return
                    }
                    continuation.resume(result)
                }
            })
        }
    }

    // Limit decompressed bytes even when an endpoint omits Content-Length or never ends a line.
    private class LimitedInput(source: InputStream) : FilterInputStream(source) {
        private var remaining = 4 * 1024 * 1024

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val n = super.read(buffer, offset, minOf(length, remaining + 1))
            if (n > 0) count(n)
            return n
        }

        override fun read(): Int = super.read().also { if (it != -1) count(1) }

        private fun count(bytes: Int) {
            remaining -= bytes
            if (remaining < 0) throw TranslationException("Response too large")
        }
    }
}
