package com.subwaylite.au.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PreferencesStore(context: Context) {
    private val sp = context.getSharedPreferences("subway_lite_prefs", Context.MODE_PRIVATE)

    var currentCity: String
        get() = sp.getString("current_city", "bj") ?: "bj"
        set(value) = sp.edit().putString("current_city", value).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(sp.getString("theme_mode", "system"))
        set(value) = sp.edit().putString("theme_mode", value.key).apply()

    var allowCellularDownload: Boolean
        get() = sp.getBoolean("allow_cellular_dl", true)
        set(value) = sp.edit().putBoolean("allow_cellular_dl", value).apply()

    var allowWifiDownload: Boolean
        get() = sp.getBoolean("allow_wifi_dl", true)
        set(value) = sp.edit().putBoolean("allow_wifi_dl", value).apply()

    var aiProvider: AiProvider
        get() = AiProvider.fromId(sp.getString("ai_provider", AiProvider.DEEPSEEK.id))
        set(value) = sp.edit().putString("ai_provider", value.id).apply()

    var aiApiKey: String
        get() = sp.getString("ai_api_key", "") ?: ""
        set(value) = sp.edit().putString("ai_api_key", value).apply()

    var aiModel: String
        get() = sp.getString("ai_model", "") ?: ""
        set(value) = sp.edit().putString("ai_model", value).apply()

    fun loadNotes(): List<NoteItem> {
        val raw = sp.getString("notes_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                NoteItem(
                    id = o.optString("id", i.toString()),
                    title = o.optString("title", ""),
                    content = o.optString("content", ""),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveNotes(notes: List<NoteItem>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("content", n.content)
                    .put("updatedAt", n.updatedAt)
            )
        }
        sp.edit().putString("notes_json", arr.toString()).apply()
    }

    fun loadSearchHistory(cityCode: String): List<Pair<String, String>> {
        val raw = sp.getString("history_$cityCode", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                o.optString("from") to o.optString("to")
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSearchHistory(cityCode: String, from: String, to: String) {
        val list = loadSearchHistory(cityCode).filterNot { it.first == from && it.second == to }.toMutableList()
        list.add(0, from to to)
        val arr = JSONArray()
        list.take(8).forEach { (f, t) ->
            arr.put(JSONObject().put("from", f).put("to", t))
        }
        sp.edit().putString("history_$cityCode", arr.toString()).apply()
    }
}
