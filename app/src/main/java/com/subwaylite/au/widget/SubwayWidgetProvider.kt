package com.subwaylite.au.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.subwaylite.au.MainActivity
import com.subwaylite.au.R
import com.subwaylite.au.data.PreferencesStore
import com.subwaylite.au.data.SubwayDatabase

class SubwayWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val prefs = PreferencesStore(context)
        val cityCode = prefs.currentCity
        val cityName = runCatching { SubwayDatabase(context).getCity(cityCode)?.name }.getOrNull() ?: cityCode

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_subway)
            views.setTextViewText(R.id.widget_title, "轻地铁 · $cityName")
            views.setTextViewText(R.id.widget_subtitle, "点击快速查询换乘与首末班时刻")

            val intent = Intent(context, MainActivity::class.java).apply {
                putExtra("target_tab", "transfer")
            }
            val pi = PendingIntent.getActivity(
                context, widgetId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            views.setOnClickPendingIntent(R.id.widget_action, pi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
