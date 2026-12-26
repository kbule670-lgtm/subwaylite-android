package com.subwaylite.au.data

data class CityInfo(
    val code: String,
    val name: String,
    val lineCount: Int,
    val stationCount: Int
)

data class LineInfo(
    val cityCode: String,
    val key: String,
    val name: String,
    val colorHex: String,
    val sortOrder: Int
)

data class StationInfo(
    val cityCode: String,
    val name: String,
    val pinyin: String,
    val initials: String,
    val enName: String,
    val lat: Double?,
    val lng: Double?,
    val lines: List<LineInfo> = emptyList()
)

data class TimetableEntry(
    val stationName: String,
    val lineKey: String,
    val lineName: String,
    val colorHex: String,
    val direction: String,
    val firstTime: String?,
    val lastTime: String?
)

data class RouteSegment(
    val lineKey: String,
    val lineName: String,
    val colorHex: String,
    val stations: List<String>
)

data class RoutePlan(
    val strategyLabel: String,
    val segments: List<RouteSegment>,
    val totalStops: Int,
    val transferCount: Int,
    val estimatedMinutes: Int,
    val estimatedFareYuan: Int
)

data class NoteItem(
    val id: String,
    val title: String,
    val content: String,
    val updatedAt: Long
)

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromKey(k: String?): ThemeMode = entries.firstOrNull { it.key == k } ?: SYSTEM
    }
}

enum class AiProvider(
    val id: String,
    val displayName: String,
    val endpoint: String,
    val defaultModel: String,
    val isAnthropic: Boolean = false
) {
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com/chat/completions", "deepseek-chat"),
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
    ANTHROPIC("anthropic", "Anthropic Claude", "https://api.anthropic.com/v1/messages", "claude-3-5-haiku-latest", true),
    MOONSHOT("moonshot", "Kimi (Moonshot)", "https://api.moonshot.cn/v1/chat/completions", "moonshot-v1-8k"),
    DASHSCOPE("dashscope", "通义千问 (DashScope)", "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions", "qwen-plus"),
    VOLCES("volces", "豆包 (火山方舟)", "https://ark.cn-beijing.volces.com/api/v3/chat/completions", "doubao-pro-32k"),
    HUNYUAN("hunyuan", "腾讯混元", "https://api.hunyuan.cloud.tencent.com/v1/chat/completions", "hunyuan-lite");

    companion object {
        fun fromId(id: String?): AiProvider = entries.firstOrNull { it.id == id } ?: DEEPSEEK
    }
}

object TransitAppPackages {
    data class TransitApp(val name: String, val packageName: String, val webFallback: String)

    private val map = mapOf(
        "bj" to TransitApp("亿通行", "com.ruubypay.yitongxing", "https://www.bjsubway.com"),
        "sh" to TransitApp("Metro大都会", "com.shentong.metro", "https://www.shmetro.com"),
        "gz" to TransitApp("广州地铁", "com.gzmtr.app", "https://www.gzmtr.com"),
        "sz" to TransitApp("深圳地铁", "com.szmc.app", "https://www.szmc.net"),
        "cd" to TransitApp("天府通", "com.tft.app", "https://www.chengdurail.com"),
        "cq" to TransitApp("渝畅行", "com.cqmetro.app", "https://www.cqmetro.cn"),
        "hz" to TransitApp("杭州地铁", "com.hzmetro.app", "https://www.hzmetro.com"),
        "wh" to TransitApp("Metro新时代", "com.wuhanrt.app", "https://www.wuhanrt.com"),
        "nj" to TransitApp("南京地铁", "com.njmetro.app", "https://www.nj-metro.com.cn"),
        "xa" to TransitApp("西安地铁", "com.xianrail.app", "https://www.xianrail.com"),
        "tj" to TransitApp("天津地铁", "com.tjgdjt.app", "https://www.tjgdjt.com"),
        "sy" to TransitApp("盛京通", "com.symtc.app", "https://www.symtc.com"),
        "qd" to TransitApp("青岛地铁", "com.qdmetro.app", "https://www.qd-metro.com"),
        "hk" to TransitApp("MTR Mobile", "com.mtr.mtrmobile", "https://www.mtr.com.hk")
    )

    fun forCity(cityCode: String): TransitApp {
        return map[cityCode] ?: TransitApp("铁路12306", "com.MobileTicket", "https://www.12306.cn")
    }
}
