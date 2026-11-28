package com.huyluong.vnedmontonwidget

import android.service.dreams.DreamService
import android.widget.TextView
import java.time.ZoneId
import java.time.ZonedDateTime

class AodDreamService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(R.layout.widget_aod_minimal)

        val (vnW, edmW) = DualTimeWeatherWidget.getCachedWeather(this)
        val vnNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        val edmNow = ZonedDateTime.now(ZoneId.of("America/Edmonton"))

        findViewById<TextView>(R.id.aod_temp_vn)?.text = "${vnW.temp}°"
        findViewById<TextView>(R.id.aod_date_vn)?.text = "VN • ${DualTimeWeatherWidget.formatCompactDateLine(vnNow)}"
        findViewById<TextView>(R.id.aod_temp_edm)?.text = "${edmW.temp}°"
        findViewById<TextView>(R.id.aod_date_edm)?.text = "EDM • ${DualTimeWeatherWidget.formatCompactDateLine(edmNow)}"
    }
}
