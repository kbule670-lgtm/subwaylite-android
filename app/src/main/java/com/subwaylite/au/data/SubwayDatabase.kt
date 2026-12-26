package com.subwaylite.au.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class SubwayDatabase(context: Context) {
    private val appContext = context.applicationContext
    private val dbFile: File = File(appContext.filesDir, "subway_lite_v1.db")
    private val db: SQLiteDatabase

    init {
        ensureCopied()
        db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    }

    private fun ensureCopied() {
        if (!dbFile.exists() || dbFile.length() < 100_000L) {
            appContext.assets.open("subway_lite.db").use { input ->
                dbFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    fun getCities(): List<CityInfo> {
        val list = mutableListOf<CityInfo>()
        db.rawQuery("SELECT code, name, line_count, station_count FROM cities ORDER BY station_count DESC", null).use { c ->
            while (c.moveToNext()) {
                list.add(CityInfo(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3)))
            }
        }
        return list
    }

    fun getCity(code: String): CityInfo? {
        db.rawQuery("SELECT code, name, line_count, station_count FROM cities WHERE code = ?", arrayOf(code)).use { c ->
            if (c.moveToFirst()) {
                return CityInfo(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3))
            }
        }
        return null
    }

    fun getLines(cityCode: String): List<LineInfo> {
        val list = mutableListOf<LineInfo>()
        db.rawQuery(
            "SELECT city_code, line_key, line_name, color_hex, sort_order FROM lines WHERE city_code = ? ORDER BY sort_order ASC",
            arrayOf(cityCode)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(LineInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
            }
        }
        return list
    }

    fun getLineStations(cityCode: String, lineKey: String): List<String> {
        val list = mutableListOf<String>()
        db.rawQuery(
            "SELECT station_name FROM line_stations WHERE city_code = ? AND line_key = ? ORDER BY seq ASC",
            arrayOf(cityCode, lineKey)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(c.getString(0))
            }
        }
        return list
    }

    fun getAllLineSequences(cityCode: String): Map<LineInfo, List<String>> {
        val lines = getLines(cityCode).associateBy { it.key }
        val result = linkedMapOf<LineInfo, MutableList<String>>()
        lines.values.forEach { result[it] = mutableListOf() }
        db.rawQuery(
            "SELECT line_key, station_name FROM line_stations WHERE city_code = ? ORDER BY line_key, seq ASC",
            arrayOf(cityCode)
        ).use { c ->
            while (c.moveToNext()) {
                val lk = c.getString(0)
                val sn = c.getString(1)
                val info = lines[lk] ?: continue
                result.getOrPut(info) { mutableListOf() }.add(sn)
            }
        }
        return result
    }

    fun getStationLines(cityCode: String, stationName: String): List<LineInfo> {
        val list = mutableListOf<LineInfo>()
        db.rawQuery(
            """
            SELECT DISTINCT l.city_code, l.line_key, l.line_name, l.color_hex, l.sort_order
            FROM line_stations ls
            JOIN lines l ON l.city_code = ls.city_code AND l.line_key = ls.line_key
            WHERE ls.city_code = ? AND ls.station_name = ?
            ORDER BY l.sort_order ASC
            """.trimIndent(),
            arrayOf(cityCode, stationName)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(LineInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
            }
        }
        return list
    }

    fun searchStations(cityCode: String, query: String, limit: Int = 12): List<StationInfo> {
        val q = query.trim().lowercase()
        val list = mutableListOf<StationInfo>()
        val sql = if (q.isEmpty()) {
            "SELECT city_code, name, pinyin, initials, en_name, lat, lng FROM stations WHERE city_code = ? ORDER BY name ASC LIMIT ?"
        } else {
            "SELECT city_code, name, pinyin, initials, en_name, lat, lng FROM stations WHERE city_code = ? AND search_key LIKE ? ORDER BY CASE WHEN name = ? THEN 0 WHEN name LIKE ? THEN 1 ELSE 2 END, length(name) ASC LIMIT ?"
        }
        val args = if (q.isEmpty()) {
            arrayOf(cityCode, limit.toString())
        } else {
            arrayOf(cityCode, "%$q%", q, "$q%", limit.toString())
        }
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                list.add(
                    StationInfo(
                        cityCode = c.getString(0),
                        name = name,
                        pinyin = c.getString(2),
                        initials = c.getString(3),
                        enName = c.getString(4),
                        lat = if (c.isNull(5)) null else c.getDouble(5),
                        lng = if (c.isNull(6)) null else c.getDouble(6),
                        lines = getStationLines(cityCode, name)
                    )
                )
            }
        }
        return list
    }

    fun getGeoStations(cityCode: String): List<StationInfo> {
        val list = mutableListOf<StationInfo>()
        db.rawQuery(
            "SELECT city_code, name, pinyin, initials, en_name, lat, lng FROM stations WHERE city_code = ? AND lat IS NOT NULL AND lng IS NOT NULL",
            arrayOf(cityCode)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    StationInfo(
                        cityCode = c.getString(0),
                        name = c.getString(1),
                        pinyin = c.getString(2),
                        initials = c.getString(3),
                        enName = c.getString(4),
                        lat = c.getDouble(5),
                        lng = c.getDouble(6)
                    )
                )
            }
        }
        return list
    }

    fun findNearbyStations(cityCode: String, userLat: Double, userLng: Double, maxKm: Double = 5.0, limit: Int = 5): List<Pair<StationInfo, Double>> {
        val all = getGeoStations(cityCode)
        return all.mapNotNull { st ->
            val lat = st.lat ?: return@mapNotNull null
            val lng = st.lng ?: return@mapNotNull null
            val dist = haversineKm(userLat, userLng, lat, lng)
            if (dist <= maxKm) st.copy(lines = getStationLines(cityCode, st.name)) to dist else null
        }.sortedBy { it.second }.take(limit)
    }

    fun getTimetableForStation(cityCode: String, stationName: String): List<TimetableEntry> {
        val list = mutableListOf<TimetableEntry>()
        db.rawQuery(
            """
            SELECT t.station_name, t.line_key, COALESCE(l.line_name, t.line_key), COALESCE(l.color_hex, '1976D2'), t.direction, t.first_time, t.last_time
            FROM timetables t
            LEFT JOIN lines l ON l.city_code = t.city_code AND l.line_key = t.line_key
            WHERE t.city_code = ? AND t.station_name = ?
            ORDER BY COALESCE(l.sort_order, 999), t.direction
            """.trimIndent(),
            arrayOf(cityCode, stationName)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    TimetableEntry(
                        stationName = c.getString(0),
                        lineKey = c.getString(1),
                        lineName = c.getString(2),
                        colorHex = c.getString(3),
                        direction = c.getString(4),
                        firstTime = if (c.isNull(5)) null else c.getString(5),
                        lastTime = if (c.isNull(6)) null else c.getString(6)
                    )
                )
            }
        }
        return list
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
