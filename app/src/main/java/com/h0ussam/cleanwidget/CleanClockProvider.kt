package com.h0ussam.cleanwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.widget.RemoteViews
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class CleanClockProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.h0ussam.cleanwidget.ACTION_REFRESH"
        private const val PREFS = "clean_clock_prefs"
        private const val KEY_WEATHER = "last_weather"
        private val executor = Executors.newSingleThreadExecutor()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, CleanClockProvider::class.java)
            )
            onUpdate(context, manager, ids)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cachedWeather = prefs.getString(KEY_WEATHER, "Tap to refresh") ?: "Tap to refresh"

        applyViews(context, appWidgetManager, appWidgetIds, cachedWeather)

        val pendingResult = goAsync()
        executor.execute {
            try {
                val fresh = fetchWeather()
                if (fresh != null) {
                    prefs.edit().putString(KEY_WEATHER, fresh).apply()
                    applyViews(context, appWidgetManager, appWidgetIds, fresh)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun applyViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        weatherText: String
    ) {
        val clockIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val clockPending = PendingIntent.getActivity(
            context, 0, clockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(context, CleanClockProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        val refreshPending = PendingIntent.getBroadcast(
            context, 1, refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_clean_clock)
            views.setTextViewText(R.id.widget_weather, weatherText)
            views.setOnClickPendingIntent(R.id.widget_time, clockPending)
            views.setOnClickPendingIntent(R.id.widget_date, clockPending)
            views.setOnClickPendingIntent(R.id.weather_row, refreshPending)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun fetchWeather(): String? {
        return try {
            val url = URL("https://wttr.in/?format=%C|%t")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "curl/8.0")
            }
            if (conn.responseCode == 200) {
                val raw = conn.inputStream.bufferedReader().readText().trim()
                val parts = raw.split("|")
                if (parts.size == 2) {
                    val cond = parts[0].trim()
                    val temp = parts[1].trim()
                    "$cond  $temp"
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
