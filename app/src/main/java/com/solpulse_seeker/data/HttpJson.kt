package com.solpulse_seeker.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal blocking HTTP+JSON helper (call from Dispatchers.IO).
 *
 * No API key is embedded anywhere in this app. CoinGecko is called through
 * its keyless public endpoints; see README ("How Coingecko API is used")
 * for the proxy requirement that applies to production key usage.
 */
internal object HttpJson {

    fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SolPulseSeeker/1.0 (Android; CoinGecko Long Tail demo)")
        }
        return conn.use { c ->
            if (c.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${c.responseCode} for $url")
            }
            BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8)).readText()
        }
    }

    fun postJson(url: String, body: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SolPulseSeeker/1.0 (Android)")
        }
        return conn.use { c ->
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (c.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${c.responseCode} for $url")
            }
            BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8)).readText()
        }
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try {
            block(this)
        } finally {
            disconnect()
        }
}
