@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.subwaylite.au.data.*
import kotlinx.coroutines.launch

@Composable
fun SettingsAndToolsScreen(
    city: CityInfo,
    db: SubwayDatabase,
    remote: RemoteRepository,
    prefs: PreferencesStore,
    themeMode: ThemeMode,
    initialTool: String? = null,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenCityPicker: () -> Unit,
    onRequestLocationPermission: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTool by remember(initialTool) { mutableStateOf(initialTool) }

    var allowCellular by remember { mutableStateOf(prefs.allowCellularDownload) }
    var allowWifi by remember { mutableStateOf(prefs.allowWifiDownload) }
    var cachedMaps by remember { mutableIntStateOf(remote.cachedMapCount()) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    when (activeTool) {
        "speed" -> SpeedometerToolView(onBack = { activeTool = null }, onRequestLocationPermission = onRequestLocationPermission)
        "ai" -> AiAssistantToolView(city = city, remote = remote, prefs = prefs, onBack = { activeTool = null })
        "construction" -> RemoteDataToolView(
            title = "在建进度",
            loader = { remote.fetchConstructionProgress() },
            onBack = { activeTool = null }
        )
        "briefing" -> RemoteDataToolView(
            title = "轨道视野简报",
            loader = { remote.fetchBriefing() },
            onBack = { activeTool = null }
        )
        "ranking" -> RankingToolView(db = db, onBack = { activeTool = null })
        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("工具箱", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
                        Column {
                            ToolRow(Icons.Default.Speed, "GPS 实时测速", "实时速度 km/h、海拔与定位精度") { activeTool = "speed" }
                            HorizontalDivider()
                            ToolRow(Icons.Default.SmartToy, "AI 出行助手 (BYOK)", "支持 DeepSeek / OpenAI / Claude / Kimi / 通义等") { activeTool = "ai" }
                            HorizontalDivider()
                            ToolRow(Icons.Default.Build, "在建进度与规划", "从 GitHub/jsDelivr 拉取最新在建状态") { activeTool = "construction" }
                            HorizontalDivider()
                            ToolRow(Icons.Default.Newspaper, "轨道视野简报", "查看最新城市轨道交通动态") { activeTool = "briefing" }
                            HorizontalDivider()
                            ToolRow(Icons.Default.Leaderboard, "全国 48 城规模排行", "按线路数与车站数对比内置城市") { activeTool = "ranking" }
                        }
                    }
                }

                item {
                    Text("设置与离线数据", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
                        Column {
                            ToolRow(Icons.Default.LocationCity, "切换城市", "当前：${city.name}（内置 48 城）", onClick = onOpenCityPicker)
                            HorizontalDivider()

                            // 深色模式切换（Material 3，已移除 iOS Liquid Glass 滑块页）
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("外观主题 (Material 3)", fontWeight = FontWeight.Medium)
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    ThemeMode.entries.forEachIndexed { idx, mode ->
                                        SegmentedButton(
                                            selected = themeMode == mode,
                                            onClick = { onThemeChange(mode) },
                                            shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                                        ) { Text(mode.label) }
                                    }
                                }
                            }
                            HorizontalDivider()

                            SwitchRow("允许蜂窝数据下载线网图", allowCellular) {
                                allowCellular = it
                                prefs.allowCellularDownload = it
                            }
                            SwitchRow("允许 Wi-Fi 下载线网图", allowWifi) {
                                allowWifi = it
                                prefs.allowWifiDownload = it
                            }
                            HorizontalDivider()

                            ToolRow(Icons.Default.Delete, "清除离线地图与缓存", "已缓存 $cachedMaps 张线网图") {
                                remote.clearMapCache()
                                remote.clearJsonCache()
                                cachedMaps = remote.cachedMapCount()
                                Toast.makeText(context, "缓存已清除", Toast.LENGTH_SHORT).show()
                            }
                            HorizontalDivider()

                            // Android 系统应用权限页一键跳转（替代 iOS 文本提示）
                            ToolRow(Icons.Default.MyLocation, "定位与通知权限设置", "跳转 Android 系统应用权限页") {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            }
                            HorizontalDivider()

                            // GitHub Releases 更新检查（替代 App Store）
                            ToolRow(Icons.Default.Refresh, "检查版本更新 (GitHub)", updateStatus ?: "当前版本 v1.0.0-android") {
                                scope.launch {
                                    updateStatus = "正在检查…"
                                    val res = remote.fetchLatestReleaseVersion()
                                    updateStatus = res.getOrElse { "检查失败：${it.message}" }
                                }
                            }
                            HorizontalDivider()

                            ToolRow(Icons.Default.Info, "隐私与数据来源", "零第三方追踪 SDK · 轨道地理数据 © OpenStreetMap (ODbL 1.0)") {
                                Toast.makeText(context, "数据来源：Andy-transport/Subway-Lite & OpenStreetMap", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SpeedometerToolView(onBack: () -> Unit, onRequestLocationPermission: () -> Unit) {
    val context = LocalContext.current
    var speedKmh by remember { mutableDoubleStateOf(0.0) }
    var altitude by remember { mutableDoubleStateOf(0.0) }
    var accuracy by remember { mutableFloatStateOf(0f) }
    var latLngText by remember { mutableStateOf("正在等待 GPS 信号…") }

    DisposableEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onRequestLocationPermission()
            onDispose { }
        } else {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val listener = LocationListener { loc: Location ->
                speedKmh = (loc.speed * 3.6).toDouble().coerceAtLeast(0.0)
                altitude = loc.altitude
                accuracy = loc.accuracy
                latLngText = "${"%.5f".format(loc.latitude)}, ${"%.5f".format(loc.longitude)}"
            }
            runCatching {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, listener)
            }
            onDispose {
                runCatching { lm.removeUpdates(listener) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBack) { Text("← 返回工具箱") }
        ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("GPS 实时测速", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text("${"%.1f".format(speedKmh)} km/h", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("坐标：$latLngText", style = MaterialTheme.typography.bodySmall)
                Text("海拔：${"%.1f".format(altitude)} m · 精度：±${"%.0f".format(accuracy)} m", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AiAssistantToolView(city: CityInfo, remote: RemoteRepository, prefs: PreferencesStore, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf(prefs.aiProvider) }
    var apiKey by remember { mutableStateOf(prefs.aiApiKey) }
    var model by remember { mutableStateOf(prefs.aiModel.ifBlank { provider.defaultModel }) }
    var prompt by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("← 返回工具箱") } }
        item {
            Text("AI 出行助手 (自带 Key)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(AiProvider.DEEPSEEK, AiProvider.OPENAI, AiProvider.MOONSHOT, AiProvider.DASHSCOPE).forEach { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = {
                            provider = p
                            prefs.aiProvider = p
                            model = p.defaultModel
                            prefs.aiModel = model
                        },
                        label = { Text(p.displayName.substringBefore(" ")) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it; prefs.aiApiKey = it },
                label = { Text("API Key（仅保存在本机）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = model,
                onValueChange = { model = it; prefs.aiModel = it },
                label = { Text("模型名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("输入地铁出行问题") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                enabled = !loading && prompt.isNotBlank(),
                onClick = {
                    scope.launch {
                        loading = true
                        val res = remote.askAiAssistant(provider, apiKey, model, prompt, city.name)
                        loading = false
                        reply = res.getOrElse { "请求失败：${it.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (loading) "思考中…" else "发送")
            }
        }
        if (reply.isNotBlank()) {
            item {
                ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(reply, modifier = Modifier.padding(14.dp))
                }
            }
        }
    }
}

@Composable
private fun RemoteDataToolView(title: String, loader: suspend () -> Result<String>, onBack: () -> Unit) {
    var content by remember { mutableStateOf("正在从 GitHub/jsDelivr 加载…") }
    LaunchedEffect(title) {
        content = loader().getOrElse { "加载失败：${it.message}" }
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TextButton(onClick = onBack) { Text("← 返回工具箱") } }
        item { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text(content.take(6000), modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RankingToolView(db: SubwayDatabase, onBack: () -> Unit) {
    val cities = remember { db.getCities() }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { TextButton(onClick = onBack) { Text("← 返回工具箱") } }
        item { Text("内置 48 城轨道规模排行", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(cities.withIndex().toList()) { (idx, c) ->
            ListItem(
                leadingContent = { Text("#${idx + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text(c.name, fontWeight = FontWeight.Medium) },
                trailingContent = { Text("${c.lineCount} 条线 · ${c.stationCount} 站") }
            )
            HorizontalDivider()
        }
    }
}
