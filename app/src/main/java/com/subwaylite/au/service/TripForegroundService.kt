package com.subwaylite.au.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.subwaylite.au.MainActivity
import com.subwaylite.au.R

/**
 * Android 常驻进度通知服务（替代 iOS 灵动岛 / Live Activities）
 */
class TripForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "subway_live_trip"
        const val NOTIF_ID = 2026
        const val ACTION_START = "com.subwaylite.au.ACTION_START_TRIP"
        const val ACTION_NEXT = "com.subwaylite.au.ACTION_NEXT_STOP"
        const val ACTION_STOP = "com.subwaylite.au.ACTION_STOP_TRIP"
        const val EXTRA_STATIONS = "extra_stations"
        const val EXTRA_LINE = "extra_line"

        fun startTrip(context: Context, lineSummary: String, stations: ArrayList<String>) {
            val intent = Intent(context, TripForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LINE, lineSummary)
                putStringArrayListExtra(EXTRA_STATIONS, stations)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopTrip(context: Context) {
            val intent = Intent(context, TripForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }

    private var stationList: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var lineSummary: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                lineSummary = intent.getStringExtra(EXTRA_LINE).orEmpty()
                stationList = intent.getStringArrayListExtra(EXTRA_STATIONS) ?: emptyList()
                currentIndex = 0
                val notif = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIF_ID, notif)
                }
            }
            ACTION_NEXT -> {
                if (currentIndex < stationList.lastIndex) {
                    currentIndex++
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification())
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val remaining = (stationList.lastIndex - currentIndex).coerceAtLeast(0)
        val nextStation = stationList.getOrNull(currentIndex + 1) ?: stationList.lastOrNull() ?: "终点站"
        val destStation = stationList.lastOrNull() ?: ""
        val title = if (remaining == 0) "已到达 $destStation" else "下一站：$nextStation · 还剩 $remaining 站"
        val content = "$lineSummary  (终点：$destStation · 约 ${remaining * 3} 分钟)"

        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TripForegroundService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, TripForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(stationList.size.coerceAtLeast(1), (currentIndex + 1).coerceAtMost(stationList.size), false)
            .setContentIntent(openAppIntent)
            .addAction(0, "到站 / 下一站", nextIntent)
            .addAction(0, "结束行程", stopIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "实时行程进度",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "在通知栏显示当前地铁行程的下一站与剩余站数"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }
}
