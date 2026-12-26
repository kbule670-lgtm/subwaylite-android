@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.subwaylite.au.data.*
import com.subwaylite.au.service.TripForegroundService
import com.subwaylite.au.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferScreen(
    city: CityInfo,
    db: SubwayDatabase,
    routeEngine: RouteEngine,
    prefs: PreferencesStore,
    onOpenCityPicker: () -> Unit,
    onRequestLocationPermission: () -> Unit
) {
    val context = LocalContext.current

    // 独立输入状态 + 防抖，避免大状态树重绘卡顿
    var fromText by remember(city.code) { mutableStateOf("") }
    var toText by remember(city.code) { mutableStateOf("") }
    var activeField by remember(city.code) { mutableStateOf<String?>(null) }
    var suggestions by remember(city.code) { mutableStateOf<List<StationInfo>>(emptyList()) }

    var routes by remember(city.code) { mutableStateOf<List<RoutePlan>>(emptyList()) }
    var routeError by remember(city.code) { mutableStateOf<String?>(null) }
    var nearbyStations by remember(city.code) { mutableStateOf<List<Pair<StationInfo, Double>>>(emptyList()) }
    var history by remember(city.code) { mutableStateOf(prefs.loadSearchHistory(city.code)) }
    var tripRunning by remember { mutableStateOf(false) }

    // 80ms 防抖后台查询 SQLite 索引
    val currentQuery = when (activeField) {
        "from" -> fromText
        "to" -> toText
        else -> ""
    }
    LaunchedEffect(city.code, activeField, currentQuery) {
        if (activeField == null || currentQuery.isBlank()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(80)
        suggestions = withContext(Dispatchers.IO) {
            db.searchStations(city.code, currentQuery, limit = 8)
        }
    }

    fun runSearch(f: String = fromText, t: String = toText) {
        val from = f.trim()
        val to = t.trim()
        if (from.isEmpty() || to.isEmpty()) {
            routeError = "请输入出发站和到达站"
            return
        }
        activeField = null
        val res = routeEngine.computeRoutes(city.code, from, to)
        if (res.isEmpty()) {
            routes = emptyList()
            routeError = "未找到「$from → $to」的换乘路线，请确认站名是否准确"
        } else {
            routes = res
            routeError = null
            prefs.addSearchHistory(city.code, from, to)
            history = prefs.loadSearchHistory(city.code)
        }
    }

    fun locateNearby() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            onRequestLocationPermission()
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (loc == null) {
            Toast.makeText(context, "暂未获取到定位，请稍后重试", Toast.LENGTH_SHORT).show()
            return
        }
        nearbyStations = db.findNearbyStations(city.code, loc.latitude, loc.longitude, maxKm = 5.0, limit = 5)
        if (nearbyStations.isEmpty()) {
            Toast.makeText(context, "附近 5 公里内未找到 ${city.name} 车站", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("轻地铁", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${city.name} · ${city.lineCount} 条线 · ${city.stationCount} 站", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = onOpenCityPicker) {
                    Icon(Icons.Default.LocationCity, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(city.name)
                }
            }
        }

        // 出发 / 到达输入卡片
        item {
            ElevatedCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = fromText,
                                onValueChange = { fromText = it; activeField = "from" },
                                label = { Text("出发站") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = {
                                    if (fromText.isNotEmpty()) {
                                        IconButton(onClick = { fromText = ""; activeField = "from" }) {
                                            Icon(Icons.Default.Close, contentDescription = "清除")
                                        }
                                    }
                                }
                            )
                            OutlinedTextField(
                                value = toText,
                                onValueChange = { toText = it; activeField = "to" },
                                label = { Text("到达站") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = {
                                    if (toText.isNotEmpty()) {
                                        IconButton(onClick = { toText = ""; activeField = "to" }) {
                                            Icon(Icons.Default.Close, contentDescription = "清除")
                                        }
                                    }
                                }
                            )
                        }
                        IconButton(onClick = {
                            val tmp = fromText
                            fromText = toText
                            toText = tmp
                        }) {
                            Icon(Icons.Default.SwapVert, contentDescription = "交换出发和到达")
                        }
                    }

                    // 实时联想列表（最多 8 条，轻量渲染）
                    if (suggestions.isNotEmpty()) {
                        HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            suggestions.forEach { st ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (activeField == "from") fromText = st.name else toText = st.name
                                            activeField = null
                                            suggestions = emptyList()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(st.name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        st.lines.take(4).forEach { ln ->
                                            LineBadge(ln.name, ln.colorHex)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { runSearch() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("查询换乘路线")
                    }

                    // 快捷操作（已移除 Apple Pay，保留附近站与本地交通 App 跳转）
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { locateNearby() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("附近车站")
                        }
                        val transitApp = TransitAppPackages.forCity(city.code)
                        OutlinedButton(
                            onClick = {
                                val launch = context.packageManager.getLaunchIntentForPackage(transitApp.packageName)
                                if (launch != null) {
                                    context.startActivity(launch)
                                } else {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(transitApp.webFallback)))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(transitApp.name, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 附近车站推荐条
        if (nearbyStations.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("附近车站（点击设为出发站）", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(nearbyStations) { (st, dist) ->
                            AssistChip(
                                onClick = { fromText = st.name },
                                label = { Text("${st.name} · ${"%.1f".format(dist)}km") }
                            )
                        }
                    }
                }
            }
        }

        // 搜索历史
        if (routes.isEmpty() && history.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("最近搜索", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history) { (f, t) ->
                            SuggestionChip(
                                onClick = {
                                    fromText = f
                                    toText = t
                                    runSearch(f, t)
                                },
                                label = { Text("$f → $t") }
                            )
                        }
                    }
                }
            }
        }

        if (routeError != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(routeError!!, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        // 路线结果卡片
        items(routes) { plan ->
            ElevatedCard(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        AssistChip(onClick = {}, label = { Text(plan.strategyLabel) })
                        Text(
                            "约 ${plan.estimatedMinutes} 分钟 · ${plan.totalStops} 站 · 换乘 ${plan.transferCount} 次 · 约 ¥${plan.estimatedFareYuan}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    plan.segments.forEachIndexed { idx, seg ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LineBadge(seg.lineName, seg.colorHex)
                                Text(
                                    "${seg.stations.first()} → ${seg.stations.last()}（${seg.stations.size - 1} 站）",
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                seg.stations.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (idx < plan.segments.lastIndex) {
                                Text("↓ 站内换乘", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val allStops = arrayListOf<String>()
                                plan.segments.forEach { seg ->
                                    seg.stations.forEach { s ->
                                        if (allStops.lastOrNull() != s) allStops.add(s)
                                    }
                                }
                                val summary = plan.segments.joinToString(" → ") { it.lineName }
                                TripForegroundService.startTrip(context, summary, allStops)
                                tripRunning = true
                                Toast.makeText(context, "已在通知栏开启实时行程进度", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("开始行程（通知栏进度）")
                        }
                        if (tripRunning) {
                            OutlinedButton(onClick = {
                                TripForegroundService.stopTrip(context)
                                tripRunning = false
                            }) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("结束")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LineBadge(text: String, colorHex: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(parseHexColor(colorHex))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}
