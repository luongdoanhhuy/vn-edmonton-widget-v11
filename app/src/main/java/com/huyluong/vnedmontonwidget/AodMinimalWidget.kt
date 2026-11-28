package com.huyluong.vnedmontonwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime

class AodMinimalWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WeatherSyncWorker.schedule(context)
        val (cachedVn, cachedEdm) = DualTimeWeatherWidget.getCachedWeather(context)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildAodRemoteViews(context, cachedVn, cachedEdm))
        }
        CoroutineScope(Dispatchers.IO).launch {
            val (vnLive, edmLive, _) = DualTimeWeatherWidget.fetchAllLive(context)
            for (id in appWidgetIds) {
                appWidgetManager.updateAppWidget(id, buildAodRemoteViews(context, vnLive, edmLive))
            }
        }
    }

    companion object {
        fun buildAodRemoteViews(
            context: Context,
            vnWeather: DualTimeWeatherWidget.Companion.WeatherInfo,
            edmWeather: DualTimeWeatherWidget.Companion.WeatherInfo
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_aod_minimal)

            val vnNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            val edmNow = ZonedDateTime.now(ZoneId.of("America/Edmonton"))

            views.setTextViewText(R.id.aod_temp_vn, "${vnWeather.temp}°")
            views.setTextViewText(R.id.aod_date_vn, "VN • ${DualTimeWeatherWidget.formatCompactDateLine(vnNow)}")

            views.setTextViewText(R.id.aod_temp_edm, "${edmWeather.temp}°")
            views.setTextViewText(R.id.aod_date_edm, "EDM • ${DualTimeWeatherWidget.formatCompactDateLine(edmNow)}")

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context, 202, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.aod_widget_root, openAppPending)

            return views
        }
    }
}
