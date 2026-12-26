package com.subwaylite.au.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class RemoteRepository(private val context: Context) {
    companion object {
        const val REPO = "Andy-transport/Subway-Lite"
        const val DATA_REF = "test/structure"
        const val BRIEFING_REF = "main"
        const val CARDFACE_REF = "native-26h"
    }

    private val mapsDir = File(context.filesDir, "cached_maps").apply { mkdirs() }
    private val cacheDir = File(context.cacheDir, "remote_json").apply { mkdirs() }

    private fun mirrorUrls(path: String, ref: String): List<String> = listOf(
        "https://cdn.jsdelivr.net/gh/$REPO@$ref/$path",
        "https://fastly.jsdelivr.net/gh/$REPO@$ref/$path",
        "https://gcore.jsdelivr.net/gh/$REPO@$ref/$path",
        "https://raw.githubusercontent.com/$REPO/$ref/$path"
    )

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    suspend fun fetchWithFallback(path: String, ref: String = DATA_REF): Result<String> = withContext(Dispatchers.IO) {
        var lastErr: Exception? = null
        for (urlStr in mirrorUrls(path, ref)) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 15000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "SubwayLite-Android/1.0")
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    conn.disconnect()
                    if (body.isNotBlank()) return@withContext Result.success(body)
                } else {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        Result.failure(lastErr ?: RuntimeException("所有镜像源下载失败"))
    }

    fun getCachedMapFile(cityCode: String): File = File(mapsDir, "map_$cityCode.svg")

    fun hasCachedMap(cityCode: String): Boolean {
        val f = getCachedMapFile(cityCode)
        return f.exists() && f.length() > 500L
    }

    fun cachedMapCount(): Int = mapsDir.listFiles()?.count { it.name.endsWith(".svg") && it.length() > 500L } ?: 0

    fun clearMapCache() {
        mapsDir.listFiles()?.forEach { it.delete() }
    }

    fun clearJsonCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun loadOrDownloadCityMapSvg(
        cityCode: String,
        allowCellular: Boolean,
        allowWifi: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val cached = getCachedMapFile(cityCode)
        if (cached.exists() && cached.length() > 500L) {
            return@withContext Result.success(cached.readText(Charsets.UTF_8))
        }
        val onWifi = isOnWifi()
        if (onWifi && !allowWifi) return@withContext Result.failure(IllegalStateException("已关闭无线局域网下载线路图"))
        if (!onWifi && !allowCellular) return@withContext Result.failure(IllegalStateException("已关闭蜂窝数据下载线路图，请在设置中开启或连接 Wi-Fi"))

        val candidatePaths = listOf(
            "web/maps/$cityCode.svg",
            "maps/$cityCode.svg",
            "$cityCode/map.svg"
        )
        for (p in candidatePaths) {
            val res = fetchWithFallback(p, DATA_REF)
            val svg = res.getOrNull()
            if (svg != null && svg.contains("<svg")) {
                cached.writeText(svg, Charsets.UTF_8)
                return@withContext Result.success(svg)
            }
        }
        Result.failure(RuntimeException("未找到该城市的远程线网 SVG（请确认仓库 $REPO@$DATA_REF 路径）"))
    }

    suspend fun fetchConstructionProgress(): Result<String> = fetchCachedJson("construction-progress.json", "construction-progress.json", DATA_REF)

    suspend fun fetchBriefing(): Result<String> = fetchCachedJson("briefing.json", "briefing.json", BRIEFING_REF)

    suspend fun fetchLatestReleaseVersion(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$REPO/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SubwayLite-Android/1.0")
            }
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val obj = JSONObject(text)
                val tag = obj.optString("tag_name", "v1.0.0")
                val name = obj.optString("name", tag)
                Result.success("$name ($tag)")
            } else {
                conn.disconnect()
                Result.success("当前已是最新版本 (v1.0.0-android)")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchCachedJson(cacheName: String, remotePath: String, ref: String): Result<String> = withContext(Dispatchers.IO) {
        val file = File(cacheDir, cacheName)
        val res = fetchWithFallback(remotePath, ref)
        if (res.isSuccess) {
            val body = res.getOrThrow()
            file.writeText(body, Charsets.UTF_8)
            Result.success(body)
        } else if (file.exists()) {
            Result.success(file.readText(Charsets.UTF_8))
        } else {
            res
        }
    }

    suspend fun askAiAssistant(
        provider: AiProvider,
        apiKey: String,
        model: String,
        prompt: String,
        cityContext: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        try {
            val conn = (URL(provider.endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 30000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (provider.isAnthropic) {
                    setRequestProperty("x-api-key", apiKey.trim())
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
            }

            val systemPrompt = "你是轻地铁内置的轨道交通出行助手。当前用户所在城市：$cityContext。请用简洁中文回答地铁换乘、线路和出行问题。"
            val payload = JSONObject().apply {
                put("model", model.ifBlank { provider.defaultModel })
                if (provider.isAnthropic) {
                    put("max_tokens", 1024)
                    put("system", systemPrompt)
                    put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                } else {
                    put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", systemPrompt))
                            .put(JSONObject().put("role", "user").put("content", prompt))
                    )
                }
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext Result.failure(RuntimeException("HTTP $code: ${resp.take(200)}"))
            }
            val json = JSONObject(resp)
            val answer = if (provider.isAnthropic) {
                json.optJSONArray("content")?.optJSONObject(0)?.optString("text", resp) ?: resp
            } else {
                json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content", resp) ?: resp
            }
            Result.success(answer.trim())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
