@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.subwaylite.au.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.subwaylite.au.data.CityInfo
import com.subwaylite.au.data.PreferencesStore
import com.subwaylite.au.data.RemoteRepository
import com.subwaylite.au.data.SubwayDatabase
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapScreen(
    city: CityInfo,
    db: SubwayDatabase,
    remote: RemoteRepository,
    prefs: PreferencesStore
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableIntStateOf(0) } // 0 = 线网SVG图, 1 = OSM车站地理地图
    var svgContent by remember(city.code) { mutableStateOf<String?>(null) }
    var loading by remember(city.code) { mutableStateOf(false) }
    var errorMsg by remember(city.code) { mutableStateOf<String?>(null) }

    fun loadSvg() {
        scope.launch {
            loading = true
            errorMsg = null
            val res = remote.loadOrDownloadCityMapSvg(city.code, prefs.allowCellularDownload, prefs.allowWifiDownload)
            loading = false
            res.onSuccess { svgContent = it }
                .onFailure { errorMsg = it.message ?: "加载失败" }
        }
    }

    LaunchedEffect(city.code, mode) {
        if (mode == 0 && svgContent == null) {
            loadSvg()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(selected = mode == 0, onClick = { mode = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                    Text("${city.name}线网图")
                }
                SegmentedButton(selected = mode == 1, onClick = { mode = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text("车站地图 (OSM)")
                }
            }
            if (mode == 0) {
                IconButton(onClick = {
                    svgContent = null
                    loadSvg()
                    Toast.makeText(context, "正在刷新线网图", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新")
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (mode == 0) {
                when {
                    loading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("正在从四路 CDN 加载 ${city.name} 线网图…")
                        }
                    }
                    svgContent != null -> {
                        val html = remember(svgContent) {
                            """
                            <!DOCTYPE html>
                            <html>
                            <head>
                              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=6.0, user-scalable=yes">
                              <style>
                                html, body { margin:0; padding:0; width:100%; height:100%; background:#ffffff; overflow:auto; }
                                svg { width:100%; height:auto; display:block; }
                              </style>
                            </head>
                            <body>$svgContent</body>
                            </html>
                            """.trimIndent()
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                }
                            },
                            update = { wv ->
                                wv.loadDataWithBaseURL("file:///android_asset/map/", html, "text/html", "UTF-8", null)
                            }
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(errorMsg ?: "该城市线网图暂未缓存", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { loadSvg() }) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("立即下载 ${city.name} 线网图")
                            }
                        }
                    }
                }
            } else {
                // OpenStreetMap 车站地理地图（替代 Apple MapKit，免 API Key）
                val geoStations = remember(city.code) { db.getGeoStations(city.code) }
                val centerLat = geoStations.firstOrNull()?.lat ?: 39.9042
                val centerLng = geoStations.firstOrNull()?.lng ?: 116.4074
                val markersJs = remember(geoStations) {
                    geoStations.take(450).joinToString(",") { st ->
                        val safeName = st.name.replace("'", "\'")
                        "[${st.lat},${st.lng},'$safeName']"
                    }
                }
                val osmHtml = remember(city.code, markersJs) {
                    """
                    <!DOCTYPE html>
                    <html>
                    <head>
                      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                      <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
                      <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
                      <style>html,body,#map{margin:0;padding:0;width:100%;height:100%;}</style>
                    </head>
                    <body>
                      <div id="map"></div>
                      <script>
                        var map = L.map('map').setView([$centerLat, $centerLng], 12);
                        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
                          maxZoom: 18,
                          attribution: '© OpenStreetMap contributors'
                        }).addTo(map);
                        var pts = [$markersJs];
                        pts.forEach(function(p) {
                          L.circleMarker([p[0], p[1]], {radius: 5, color: '#1565C0', fillColor: '#42A5F5', fillOpacity: 0.9})
                           .bindPopup(p[2]).addTo(map);
                        });
                      </script>
                    </body>
                    </html>
                    """.trimIndent()
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                        }
                    },
                    update = { wv ->
                        wv.loadDataWithBaseURL("https://openstreetmap.org/", osmHtml, "text/html", "UTF-8", null)
                    }
                )
            }
        }
    }
}
