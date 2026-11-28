package com.huyluong.vnedmontonwidget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class MainActivity : AppCompatActivity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)
            WeatherSyncWorker.schedule(this)

            val rgTime = findViewById<RadioGroup>(R.id.rg_time_theme)
            when (DualTimeWeatherWidget.getTimeThemeOverride(this)) {
                "morning" -> rgTime?.check(R.id.rb_time_morning)
                "noon" -> rgTime?.check(R.id.rb_time_noon)
                "afternoon" -> rgTime?.check(R.id.rb_time_afternoon)
                "night" -> rgTime?.check(R.id.rb_time_night)
                else -> rgTime?.check(R.id.rb_time_auto)
            }

            rgTime?.setOnCheckedChangeListener { _, checkedId ->
                val mode = when (checkedId) {
                    R.id.rb_time_morning -> "morning"
                    R.id.rb_time_noon -> "noon"
                    R.id.rb_time_afternoon -> "afternoon"
                    R.id.rb_time_night -> "night"
                    else -> "auto"
                }
                DualTimeWeatherWidget.saveTimeThemeOverride(this, mode)
                refreshPreview(forceNetwork = false)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = false)
            }

            val rgGlass = findViewById<RadioGroup>(R.id.rg_glass_level)
            val savedLevel = DualTimeWeatherWidget.getGlassLevel(this)
            when (savedLevel) {
                0 -> rgGlass?.check(R.id.rb_glass_0)
                2 -> rgGlass?.check(R.id.rb_glass_2)
                3 -> rgGlass?.check(R.id.rb_glass_3)
                4 -> rgGlass?.check(R.id.rb_glass_4)
                else -> rgGlass?.check(R.id.rb_glass_1)
            }

            rgGlass?.setOnCheckedChangeListener { _, checkedId ->
                val lvl = when (checkedId) {
                    R.id.rb_glass_0 -> 0
                    R.id.rb_glass_2 -> 2
                    R.id.rb_glass_3 -> 3
                    R.id.rb_glass_4 -> 4
                    else -> 1
                }
                DualTimeWeatherWidget.saveGlassLevel(this, lvl)
                refreshPreview(forceNetwork = false)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = false)
            }

            refreshPreview(forceNetwork = true)

            findViewById<TextView>(R.id.btn_widget_refresh)?.setOnClickListener {
                refreshPreview(forceNetwork = true)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = true)
            }

            findViewById<Button>(R.id.btn_refresh)?.setOnClickListener {
                refreshPreview(forceNetwork = true)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = true)
            }

            val btnNotif = findViewById<Button>(R.id.btn_aod_notif)
            updateNotifButtonLabel(btnNotif)
            btnNotif?.setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 99)
                    DualTimeWeatherWidget.setAodNotifEnabled(this, true)
                    updateNotifButtonLabel(btnNotif)
                    return@setOnClickListener
                }
                val nextState = !DualTimeWeatherWidget.isAodNotifEnabled(this)
                DualTimeWeatherWidget.setAodNotifEnabled(this, nextState)
                updateNotifButtonLabel(btnNotif)
                val msg = if (nextState) {
                    "Đã ghim thẻ VN - Edmonton lên Màn hình khóa & AOD!"
                } else {
                    "Đã tắt thẻ thông báo Màn hình khóa & AOD."
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }

            findViewById<Button>(R.id.btn_pin_widget)?.setOnClickListener {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val appWidgetManager = getSystemService(AppWidgetManager::class.java)
                        val myProvider = ComponentName(this, DualTimeWeatherWidget::class.java)
                        if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported) {
                            appWidgetManager.requestPinAppWidget(myProvider, null, null)
                            return@setOnClickListener
                        }
                    }
                    Toast.makeText(this, "Nhấn giữ màn hình chính -> Tiện ích -> VN - Edmonton.", Toast.LENGTH_LONG).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Nhấn giữ màn hình chính -> Tiện ích -> VN - Edmonton.", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Lỗi khởi tạo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateNotifButtonLabel(btn: Button?) {
        if (DualTimeWeatherWidget.isAodNotifEnabled(this)) {
            btn?.text = "✅ Đang ghim trên Màn Hình Khóa / AOD (Bấm để tắt)"
        } else {
            btn?.text = "🔔 Ghim Thẻ Giờ VN - Edmonton lên Màn Hình Khóa / AOD"
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPreview(forceNetwork = true)
        DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = false)
    }

    private fun refreshPreview(forceNetwork: Boolean) {
        val (cachedVn, cachedEdm) = DualTimeWeatherWidget.getCachedWeather(this)
        val cachedFx = DualTimeWeatherWidget.getCachedFx(this)
        renderData(cachedVn, cachedEdm, cachedFx)

        if (!forceNetwork) return

        uiScope.launch {
            try {
                val (vnW, edmW, fx) = withContext(Dispatchers.IO) {
                    DualTimeWeatherWidget.fetchAllLive(this@MainActivity)
                }
                renderData(vnW, edmW, fx)
            } catch (_: Exception) {
            }
        }
    }

    private fun renderData(
        vnW: DualTimeWeatherWidget.Companion.WeatherInfo,
        edmW: DualTimeWeatherWidget.Companion.WeatherInfo,
        fx: DualTimeWeatherWidget.Companion.FxRates
    ) {
        try {
            val glassLvl = DualTimeWeatherWidget.getGlassLevel(this)
            val themeOverride = DualTimeWeatherWidget.getTimeThemeOverride(this)
            val shellRes = when (glassLvl) {
                0 -> R.drawable.bg_shell_0
                2 -> R.drawable.bg_shell_2
                3 -> R.drawable.bg_shell_3
                4 -> R.drawable.bg_shell_4
                else -> R.drawable.bg_shell_1
            }
            findViewById<LinearLayout>(R.id.widget_root)?.setBackgroundResource(shellRes)
            findViewById<LinearLayout>(R.id.footer_fx_bar)?.setBackgroundResource(
                if (glassLvl == 4) R.drawable.bg_fx_footer_bordered_clear else R.drawable.bg_fx_footer
            )

            val vnNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            val edmNow = ZonedDateTime.now(ZoneId.of("America/Edmonton"))
            val diffHours = ChronoUnit.HOURS.between(vnNow.toLocalDateTime(), edmNow.toLocalDateTime())

            val vnTimeStr = String.format("%02d:%02d", vnNow.hour, vnNow.minute)
            val edmTimeStr = String.format("%02d:%02d", edmNow.hour, edmNow.minute)
            val callStatus = if (vnNow.hour in 7..22 && edmNow.hour in 7..22) {
                "Khung giờ tốt ($vnTimeStr VN / $edmTimeStr EDM) - Tiện gọi điện!"
            } else {
                "Hiện tại ($vnTimeStr VN / $edmTimeStr EDM) - Một bên đang nghỉ ngơi."
            }
            findViewById<TextView>(R.id.tv_call_window_status)?.text = callStatus

            val vnSevere = DualTimeWeatherWidget.isSevereWeather(vnW.temp, vnW.code, false)
            val vnLunar = LunarCalendar.convertSolar2Lunar(vnNow.dayOfMonth, vnNow.monthValue, vnNow.year, 7.0)
            findViewById<TextView>(R.id.tv_vn_offset)?.text = "${DualTimeWeatherWidget.getTimePeriodLabel(vnNow.hour)} • +${-diffHours}g"
            findViewById<TextView>(R.id.tv_vn_solar)?.text = DualTimeWeatherWidget.formatFullSolarDate(vnNow)
            findViewById<TextView>(R.id.tv_vn_lunar)?.apply {
                text = vnLunar.formatFullCanChi()
                setBackgroundResource(if (vnLunar.isSpecialDay()) R.drawable.bg_lunar_special else R.drawable.bg_lunar_normal)
            }
            findViewById<TextView>(R.id.tv_vn_temp)?.text = "${DualTimeWeatherWidget.weatherEmoji(vnW.code, vnNow.hour)} ${vnW.temp}°"
            val vnPrefix = if (vnSevere) "⚠️ Mưa dông • " else ""
            findViewById<TextView>(R.id.tv_vn_weather_desc)?.text = "${vnPrefix}Ẩm ${vnW.humidity}% • Gió ${vnW.wind}km/h"
            findViewById<LinearLayout>(R.id.panel_vn)?.setBackgroundResource(
                DualTimeWeatherWidget.pickCardDrawable(this, vnW.code, vnNow.hour, vnSevere, glassLvl, themeOverride)
            )

            val edmSevere = DualTimeWeatherWidget.isSevereWeather(edmW.temp, edmW.code, true)
            val edmDayTag = when {
                edmNow.toLocalDate().isBefore(vnNow.toLocalDate()) -> "Hôm qua"
                edmNow.toLocalDate().isAfter(vnNow.toLocalDate()) -> "Ngày mai"
                else -> DualTimeWeatherWidget.getTimePeriodLabel(edmNow.hour)
            }
            val edmLunar = LunarCalendar.convertSolar2Lunar(edmNow.dayOfMonth, edmNow.monthValue, edmNow.year, 7.0)
            findViewById<TextView>(R.id.tv_edm_offset)?.text = "$edmDayTag • ${diffHours}g"
            findViewById<TextView>(R.id.tv_edm_solar)?.text = DualTimeWeatherWidget.formatFullSolarDate(edmNow)
            findViewById<TextView>(R.id.tv_edm_lunar)?.apply {
                text = edmLunar.formatFullCanChi()
                setBackgroundResource(if (edmLunar.isSpecialDay()) R.drawable.bg_lunar_special else R.drawable.bg_lunar_normal)
            }
            findViewById<TextView>(R.id.tv_edm_temp)?.text = "${DualTimeWeatherWidget.weatherEmoji(edmW.code, edmNow.hour)} ${edmW.temp}°"
            val edmPrefix = if (edmW.temp <= -20) "🥶 Rét đậm • " else ""
            findViewById<TextView>(R.id.tv_edm_weather_desc)?.text = "${edmPrefix}Ẩm ${edmW.humidity}% • Gió ${edmW.wind}km/h"
            findViewById<LinearLayout>(R.id.panel_edm)?.setBackgroundResource(
                DualTimeWeatherWidget.pickCardDrawable(this, edmW.code, edmNow.hour, edmSevere, glassLvl, themeOverride)
            )

            val cadFormatted = DualTimeWeatherWidget.formatVnd(fx.cadToVnd)
            val usdFormatted = DualTimeWeatherWidget.formatVnd(fx.usdToVnd)
            findViewById<TextView>(R.id.tv_fx_rates)?.text = "CAD: $cadFormatted • USD: $usdFormatted"

            findViewById<TextView>(R.id.aod_temp_vn)?.text = "${vnW.temp}°"
            findViewById<TextView>(R.id.aod_date_vn)?.text = "VN • ${DualTimeWeatherWidget.formatCompactDateLine(vnNow)}"
            findViewById<TextView>(R.id.aod_temp_edm)?.text = "${edmW.temp}°"
            findViewById<TextView>(R.id.aod_date_edm)?.text = "EDM • ${DualTimeWeatherWidget.formatCompactDateLine(edmNow)}"

            val forecastText = "Việt Nam:\n" + vnW.forecast5Days + "\n\nEdmonton:\n" + edmW.forecast5Days
            findViewById<TextView>(R.id.tv_forecast_5days)?.text = forecastText

            val statusSuffix = if (vnW.isLive && edmW.isLive) "Trực tiếp" else "Lưu tạm"
            val lastSync = DualTimeWeatherWidget.getLastSyncText(this)
            findViewById<TextView>(R.id.tv_sync_status)?.text = "Cập nhật: $lastSync ($statusSuffix) • Tự động mỗi 15 phút"
        } catch (_: Exception) {
        }
    }
}
