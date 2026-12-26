@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.subwaylite.au.data.*
import com.subwaylite.au.ui.screens.*

enum class MainTab(val id: String, val label: String) {
    TRANSFER("transfer", "乘车"),
    MAP("map", "线网地图"),
    TIMETABLE("timetable", "时刻表"),
    NOTES("notes", "备忘录"),
    SETTINGS("settings", "设置")
}

@Composable
fun SubwayApp(
    db: SubwayDatabase,
    routeEngine: RouteEngine,
    remote: RemoteRepository,
    prefs: PreferencesStore,
    initialTab: String?,
    onRequestLocationPermission: () -> Unit
) {
    val allCities = remember { db.getCities() }
    var currentCityCode by remember { mutableStateOf(prefs.currentCity) }
    val currentCity = remember(currentCityCode, allCities) {
        allCities.firstOrNull { it.code == currentCityCode } ?: allCities.firstOrNull() ?: CityInfo("bj", "北京", 0, 0)
    }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    var selectedTab by remember {
        mutableStateOf(
            when (initialTab) {
                "map" -> MainTab.MAP
                "timetable" -> MainTab.TIMETABLE
                "notes" -> MainTab.NOTES
                "speed", "settings" -> MainTab.SETTINGS
                else -> MainTab.TRANSFER
            }
        )
    }
    var initialTool by remember { mutableStateOf(if (initialTab == "speed") "speed" else null) }
    var showCityPicker by remember { mutableStateOf(false) }

    val isExpandedScreen = LocalConfiguration.current.screenWidthDp >= 600

    com.subwaylite.au.ui.theme.SubwayLiteTheme(themeMode = themeMode) {
        Scaffold(
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab; if (tab != MainTab.SETTINGS) initialTool = null },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                // 大屏 / 折叠屏自动切换侧边栏（NavigationRail）
                if (isExpandedScreen) {
                    NavigationRail {
                        MainTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab; if (tab != MainTab.SETTINGS) initialTool = null },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        MainTab.TRANSFER -> TransferScreen(
                            city = currentCity,
                            db = db,
                            routeEngine = routeEngine,
                            prefs = prefs,
                            onOpenCityPicker = { showCityPicker = true },
                            onRequestLocationPermission = onRequestLocationPermission
                        )
                        MainTab.MAP -> MapScreen(
                            city = currentCity,
                            db = db,
                            remote = remote,
                            prefs = prefs
                        )
                        MainTab.TIMETABLE -> TimetableScreen(
                            city = currentCity,
                            db = db
                        )
                        MainTab.NOTES -> NotesScreen(prefs = prefs)
                        MainTab.SETTINGS -> SettingsAndToolsScreen(
                            city = currentCity,
                            db = db,
                            remote = remote,
                            prefs = prefs,
                            themeMode = themeMode,
                            initialTool = initialTool,
                            onThemeChange = {
                                themeMode = it
                                prefs.themeMode = it
                            },
                            onOpenCityPicker = { showCityPicker = true },
                            onRequestLocationPermission = onRequestLocationPermission
                        )
                    }
                }
            }
        }

        if (showCityPicker) {
            AlertDialog(
                onDismissRequest = { showCityPicker = false },
                title = { Text("选择城市（内置 ${allCities.size} 城）") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(allCities) { c ->
                            ListItem(
                                headlineContent = { Text(c.name) },
                                trailingContent = { Text("${c.lineCount} 线 · ${c.stationCount} 站", style = MaterialTheme.typography.bodySmall) },
                                modifier = Modifier.clickable {
                                    currentCityCode = c.code
                                    prefs.currentCity = c.code
                                    showCityPicker = false
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showCityPicker = false }) { Text("关闭") }
                }
            )
        }
    }
}

private fun tabIcon(tab: MainTab) = when (tab) {
    MainTab.TRANSFER -> Icons.Default.DirectionsSubway
    MainTab.MAP -> Icons.Default.Map
    MainTab.TIMETABLE -> Icons.Default.Schedule
    MainTab.NOTES -> Icons.Default.EditNote
    MainTab.SETTINGS -> Icons.Default.Settings
}
