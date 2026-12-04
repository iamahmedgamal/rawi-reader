package com.iamahmedgamal.reader.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Remote settings/content, controlled later from a section of the existing dashboard (ijimmy.pages.dev).
 * Design rules: the app always works without it (defaults below), the last good copy is cached on disk,
 * and nothing in it can change what the app is allowed to do beyond the listed keys.
 * Endpoint is empty until the dashboard section exists, so no network call is made today.
 */
class RemoteConfig(private val ctx: Context) {
    data class Values(
        val minVersionCode: Int = 0,          // soft "please update" prompt
        val announcement: String = "",        // optional banner text
        val defaultRate: Float = 1.0f,
        val enabledEngines: List<String> = listOf("system"),
        /** Base URL of the audio caching Worker. Empty means the online voice is off and nothing is fetched. */
        val voiceWorkerUrl: String = "",
    )

    private val cache = File(ctx.filesDir, "remote_config.json")

    fun current(): Values = runCatching { parse(JSONObject(cache.readText())) }.getOrDefault(Values())

    /** Call from a background thread, at most once per app start. */
    fun refresh() {
        if (ENDPOINT.isEmpty()) return
        runCatching {
            val c = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
            if (c.responseCode in 200..299) {
                val body = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                parse(JSONObject(body)) // validate before replacing the good copy
                cache.writeText(body)
            }
        }
    }

    private fun parse(j: JSONObject) = Values(
        minVersionCode = j.optInt("minVersionCode", 0),
        announcement = j.optString("announcement", ""),
        defaultRate = j.optDouble("defaultRate", 1.0).toFloat().coerceIn(0.5f, 2.5f),
        enabledEngines = j.optJSONArray("enabledEngines")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: listOf("system"),
        voiceWorkerUrl = j.optString("voiceWorkerUrl", "").trim(),
    )

    companion object { const val ENDPOINT = "" }
}
