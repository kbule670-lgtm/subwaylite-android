package com.subwaylite.au.bridge

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.webkit.JavascriptInterface
import android.widget.Toast
import androidx.core.content.FileProvider
import com.subwaylite.au.service.TripForegroundService
import com.subwaylite.au.widget.SubwayWidgetProvider
import org.json.JSONObject
import java.io.File

class AndroidWebBridge(
    private val context: Context,
    private val onThemeChanged: (dark: Boolean) -> Unit,
    private val onClearWebCache: () -> Unit,
    private val onRequestNotificationPermission: () -> Unit
) {
    private val sp = context.getSharedPreferences("subwaylite_prefs", Context.MODE_PRIVATE)
    @Volatile
    private var currentCity: String = sp.getString("current_city", "bj") ?: "bj"

    @JavascriptInterface
    fun postMessage(handler: String, jsonPayload: String) {
        val obj = try {
            JSONObject(jsonPayload)
        } catch (_: Exception) {
            JSONObject()
        }

        when (handler) {
            "themeState" -> {
                val dark = obj.optBoolean("dark", false)
                onThemeChanged(dark)
            }

            "cityChanged" -> {
                val city = obj.optString("city", "bj").ifBlank { "bj" }
                currentCity = city
                sp.edit()
                    .putString("current_city", city)
                    .putString("current_city_label", CITY_NAMES[city] ?: city.uppercase())
                    .apply()
                SubwayWidgetProvider.refreshAll(context)
            }

            "liveActivity" -> {
                handleLiveActivity(obj)
            }

            "openURL" -> {
                val url = obj.optString("url", "")
                val fallback = obj.optString("fallback", "")
                openUrlOrSettings(url, fallback)
            }

            "openTransitApp" -> {
                openLocalTransitApp(currentCity)
            }

            "clearCache" -> {
                onClearWebCache()
            }

            "notifAuth" -> {
                onRequestNotificationPermission()
            }

            "mapFileExport" -> {
                handleMapFileExport(obj)
            }

            "saveCardFace" -> {
                handleSaveCardFace(obj)
            }
        }
    }

    private fun handleLiveActivity(obj: JSONObject) {
        val action = obj.optString("action", "")
        if (action == "end" || action == "stop" || obj.optBoolean("done", false)) {
            TripForegroundService.stop(context)
            return
        }
        val from = obj.optString("from", "")
        val to = obj.optString("to", "")
        val next = obj.optString("next", "")
        val line = obj.optString("line", "")
        val remaining = obj.optInt("remaining", -1)
        val remainMin = obj.optInt("remainMin", -1)

        val title = when {
            from.isNotBlank() && to.isNotBlank() -> "$from → $to"
            line.isNotBlank() -> "轻地铁 · $line"
            else -> "轻地铁 · 行程进行中"
        }
        val parts = mutableListOf<String>()
        if (next.isNotBlank()) parts.add("下一站：$next")
        if (remaining >= 0) parts.add("剩余 $remaining 站")
        if (remainMin >= 0) parts.add("约 $remainMin 分钟")
        val body = if (parts.isNotEmpty()) parts.joinToString(" · ") else "实时乘车引导已开启"

        TripForegroundService.startOrUpdate(context, title, body)
    }

    private fun openUrlOrSettings(url: String, fallback: String) {
        if (url == "app-settings") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        }
        val target = url.ifBlank { fallback }
        if (target.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            if (fallback.isNotBlank() && fallback != target) {
                try {
                    val fbIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallback)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fbIntent)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun openLocalTransitApp(city: String) {
        val info = TRANSIT_APPS[city] ?: TRANSIT_APPS["bj"]!!
        val launch = context.packageManager.getLaunchIntentForPackage(info.first)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
        } else {
            openUrlOrSettings(info.second, "")
        }
    }

    private fun handleMapFileExport(obj: JSONObject) {
        val dataUrl = obj.optString("dataUrl", obj.optString("data", ""))
        val filename = obj.optString("filename", "subway_export.png").ifBlank { "subway_export.png" }
        if (dataUrl.isBlank()) return
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, filename)
            val base64Part = if (dataUrl.contains(",")) dataUrl.substringAfter(",") else dataUrl
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            outFile.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = if (filename.endsWith(".svg")) "image/svg+xml" else "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "分享线网图").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
            Toast.makeText(context, "导出失败", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleSaveCardFace(obj: JSONObject) {
        val dataUrl = obj.optString("dataUrl", obj.optString("image", ""))
        val id = obj.optString("id", "cardface")
        if (dataUrl.isBlank()) {
            Toast.makeText(context, "已准备卡面图片", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val base64Part = if (dataUrl.contains(",")) dataUrl.substringAfter(",") else dataUrl
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "SubwayLite_${id}_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SubwayLite")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Toast.makeText(context, "卡面已保存到相册", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(context, "保存相册失败", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private val CITY_NAMES = mapOf(
            "bj" to "北京", "sh" to "上海", "gz" to "广州", "sz" to "深圳",
            "cd" to "成都", "cq" to "重庆", "hz" to "杭州", "wh" to "武汉",
            "nj" to "南京", "xa" to "西安", "tj" to "天津", "su" to "苏州",
            "zz" to "郑州", "cs" to "长沙", "sy" to "沈阳", "qd" to "青岛",
            "dl" to "大连", "hf" to "合肥", "km" to "昆明", "fz" to "福州",
            "xm" to "厦门", "nb" to "宁波", "wx" to "无锡", "cz" to "常州",
            "cc" to "长春", "hb" to "哈尔滨", "sjz" to "石家庄", "jn" to "济南",
            "nc" to "南昌", "hk" to "香港", "mo" to "澳门"
        )

        private val TRANSIT_APPS = mapOf(
            "bj" to ("com.ruubypay.yitongxing" to "https://www.bjsubway.com"),
            "sh" to ("com.shmetro.metro" to "https://www.shmetro.com"),
            "gz" to ("com.gzmetro.gzmetro" to "https://www.gzmtr.com"),
            "sz" to ("com.szmc.szmetro" to "https://www.szmc.net"),
            "cd" to ("com.tianfutong.app" to "https://www.chengdurail.com"),
            "cq" to ("com.cqmetro.app" to "https://www.cqmetro.cn"),
            "hz" to ("com.hzmetro.app" to "https://www.hzmetro.com"),
            "wh" to ("com.whmetro.app" to "https://www.whrt.gov.cn"),
            "nj" to ("com.njmetro.app" to "https://www.njmetro.com.cn"),
            "xa" to ("com.xametro.app" to "https://www.xianrail.com"),
            "sy" to ("com.symetro.app" to "https://www.symtc.com"),
            "rail" to ("com.MobileTicket" to "https://www.12306.cn")
        )
    }
}
