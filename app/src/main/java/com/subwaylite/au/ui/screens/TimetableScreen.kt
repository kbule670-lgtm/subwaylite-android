@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subwaylite.au.data.CityInfo
import com.subwaylite.au.data.LineInfo
import com.subwaylite.au.data.SubwayDatabase
import com.subwaylite.au.data.TimetableEntry
import java.util.Calendar

@Composable
fun TimetableScreen(
    city: CityInfo,
    db: SubwayDatabase
) {
    val lines = remember(city.code) { db.getLines(city.code) }
    var selectedLine by remember(city.code) { mutableStateOf<LineInfo?>(lines.firstOrNull()) }
    var query by remember(city.code) { mutableStateOf("") }
    var selectedStation by remember(city.code) { mutableStateOf<String?>(null) }

    val lineStations = remember(city.code, selectedLine) {
        selectedLine?.let { db.getLineStations(city.code, it.key) } ?: emptyList()
    }
    val searchResults = remember(city.code, query) {
        if (query.isBlank()) emptyList() else db.searchStations(city.code, query, limit = 25)
    }
    val timetableEntries: List<TimetableEntry> = remember(city.code, selectedStation) {
        selectedStation?.let { db.getTimetableForStation(city.code, it) } ?: emptyList()
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; if (it.isNotBlank()) selectedStation = null },
            placeholder = { Text("搜索 ${city.name} 车站（支持拼音/首字母）") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = null) }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(Modifier.height(10.dp))

        if (query.isBlank()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(lines) { ln ->
                    FilterChip(
                        selected = selectedLine?.key == ln.key,
                        onClick = { selectedLine = ln; selectedStation = null },
                        label = { Text(ln.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (selectedStation != null) {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${selectedStation} · 首末班时刻表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { selectedStation = null }) { Text("返回列表") }
                    }
                    if (timetableEntries.isEmpty()) {
                        Text("暂无该站时刻表数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        timetableEntries.forEach { tt ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        LineBadge(tt.lineName, tt.colorHex)
                                        Text("开往 ${tt.direction}", fontWeight = FontWeight.Medium)
                                    }
                                    val countdown = lastTrainCountdown(tt.lastTime)
                                    if (countdown != null) {
                                        Text(countdown, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(
                                    "首 ${tt.firstTime ?: "--"} / 末 ${tt.lastTime ?: "--"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (query.isNotBlank()) {
                items(searchResults) { st ->
                    ListItem(
                        headlineContent = { Text(st.name, fontWeight = FontWeight.Medium) },
                        supportingContent = {
                            if (st.enName.isNotBlank()) Text(st.enName, style = MaterialTheme.typography.bodySmall)
                        },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                st.lines.take(3).forEach { LineBadge(it.name, it.colorHex) }
                            }
                        },
                        modifier = Modifier.clickable { selectedStation = st.name }
                    )
                    HorizontalDivider()
                }
            } else {
                items(lineStations) { sname ->
                    ListItem(
                        headlineContent = { Text(sname) },
                        trailingContent = { Text("查首末班", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { selectedStation = sname }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun lastTrainCountdown(lastTime: String?): String? {
    if (lastTime.isNullOrBlank() || !lastTime.contains(":")) return null
    val parts = lastTime.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
    val now = Calendar.getInstance()
    val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    var lastMin = h * 60 + m
    if (h < 4) lastMin += 24 * 60
    val diff = lastMin - nowMin
    return when {
        diff in 1..90 -> "末班车倒计时：还剩 $diff 分钟"
        diff <= 0 -> "今日末班车可能已开出"
        else -> null
    }
}
