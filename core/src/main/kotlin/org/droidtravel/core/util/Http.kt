// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.core.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

data class HttpResponse(val code: Int, val body: String)

/** Tiny seam so tests (and the "offline mode" switch) can replace the network. */
interface HttpFetcher {
    /** @throws IOException on any network problem. */
    suspend fun get(url: String, headOnly: Boolean = false): HttpResponse
}

/** Used when the user turns online checks off: every call "fails" and providers fall back to local data. */
object NoNetworkFetcher : HttpFetcher {
    override suspend fun get(url: String, headOnly: Boolean): HttpResponse =
        throw IOException("Online checks are disabled")
}

/** Plain `HttpURLConnection`: no extra dependencies, HTTPS only, small timeouts, capped response size. */
class JavaHttpFetcher(
    private val userAgent: String,
    private val timeoutMs: Int = 10_000,
    private val maxBytes: Int = 2_000_000,
) : HttpFetcher {

    override suspend fun get(url: String, headOnly: Boolean): HttpResponse = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) throw IOException("Refusing non-HTTPS URL")
        val conn = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = if (headOnly) "HEAD" else "GET"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json, text/html;q=0.8, */*;q=0.5")
            val code = conn.responseCode
            if (headOnly) return@withContext HttpResponse(code, "")
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            HttpResponse(code, stream?.use { readCapped(it) }.orEmpty())
        } finally {
            conn.disconnect()
        }
    }

    private fun readCapped(input: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > maxBytes) throw IOException("Response too large")
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8)
    }
}
