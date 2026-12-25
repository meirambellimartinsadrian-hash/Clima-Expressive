package com.adrian.climaexpressive

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.*
import org.json.JSONObject
import java.net.URL
import java.util.concurrent.TimeUnit

class ClimaWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        render(context)
        schedule(context)
        requestUpdate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        render(context)
    }

    override fun onEnabled(context: Context) {
        schedule(context)
    }

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context)
            .cancelUniqueWork("moto_clima_widget_periodic")
    }

    companion object {
        fun render(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ClimaWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val prefs = context.getSharedPreferences(
                "moto_widget", Context.MODE_PRIVATE
            )
            val theme = context.getSharedPreferences(
                "expressive_themes", Context.MODE_PRIVATE
            ).getInt("selected", 0).coerceIn(0, 4)

            val backgrounds = intArrayOf(
                R.drawable.widget_theme_0,
                R.drawable.widget_theme_1,
                R.drawable.widget_theme_2,
                R.drawable.widget_theme_3,
                R.drawable.widget_theme_4
            )

            for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            val width = options.getInt(
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180
            )
            val height = options.getInt(
                AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110
            )
            val wide = width >= 240
            val layoutId = if (wide) R.layout.widget_clima_wide
                           else R.layout.widget_clima
            val views = RemoteViews(context.packageName, layoutId)


            // SOLAR_TRANSITION_V1
            val solarPhase = if (
                prefs.getString("icon", "") in listOf("☀️", "🌤️", "🌙")
            ) {
                widgetSolarPhase(prefs)
            } else null

            val animationCondition = when (
                prefs.getString("icon", "🌤️")
            ) {
                "☀️" -> "sun"
                "🌙" -> "night"
                "☁️" -> "cloud"
                "🌫️" -> "fog"
                "🌦️", "🌧️" -> "rain"
                "⛈️" -> "storm"
                "❄️" -> "snow"
                else -> "partly"
            }

            val animationFrames = intArrayOf(
                R.id.widget_anim_frame_1,
                R.id.widget_anim_frame_2,
                R.id.widget_anim_frame_3
            )

            for (frame in animationFrames.indices) {
                val drawableId = context.resources.getIdentifier(
                    if (solarPhase != null)
                        "widget_solar_${solarPhase}_${theme}_$frame"
                    else
                        "widget_anim_${animationCondition}_$frame",
                    "drawable",
                    context.packageName
                )
                if (drawableId != 0) {
                    views.setImageViewResource(
                        animationFrames[frame], drawableId
                    )
                }
            }



            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                dynamicWidgetBackground(
                    theme, prefs.getString("icon", "🌤️")
                )
            )

            views.setTextViewText(
                R.id.widget_city, prefs.getString("city", "Moto Clima")
            )
            views.setTextViewText(
                R.id.widget_temp, prefs.getString("temp", "--") + "°"
            )
            val weatherIcon = prefs.getString("icon", "🌤️") ?: "🌤️"

            val nimbus = when (weatherIcon) {
                "☀️" -> R.drawable.nimbus_widget_sun
                "🌙" -> R.drawable.nimbus_widget_night
                "🌤️" -> R.drawable.nimbus_widget_partly
                "☁️" -> R.drawable.nimbus_widget_cloud
                "🌫️" -> R.drawable.nimbus_widget_fog
                "🌦️", "🌧️" -> R.drawable.nimbus_widget_rain
                "⛈️" -> R.drawable.nimbus_widget_storm
                "❄️" -> R.drawable.nimbus_widget_snow
                else -> R.drawable.nimbus_widget_partly
            }

            views.setImageViewResource(R.id.widget_icon, nimbus)

            val nimbusEnabled = context.getSharedPreferences(
                "clima_settings", Context.MODE_PRIVATE
            ).getBoolean("nimbus_enabled", true)

            views.setViewVisibility(
                R.id.widget_icon,
                if (nimbusEnabled) android.view.View.VISIBLE
                else android.view.View.GONE
            )
            views.setTextViewText(
                R.id.widget_desc, prefs.getString("desc", "Aguardando atualização")
            )
            views.setTextViewText(
                R.id.widget_details,
                "Sensação ${prefs.getString("feels", "--")}°  •  " +
                "Umidade ${prefs.getString("humidity", "--")}%" +
                "\\n☀ ${prefs.getString("solar_sunrise", "--:--")}  •  " +
                "🌇 ${prefs.getString("solar_sunset", "--:--")}"
            )

            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            views.setOnClickPendingIntent(R.id.widget_root, pending)
            if (wide) {
                views.setViewVisibility(
                    R.id.widget_extra,
                    if (height >= 140) android.view.View.VISIBLE
                    else android.view.View.GONE
                )
                views.setTextViewText(
                    R.id.widget_extra,
                    "Vento " + prefs.getString("wind", "--") +
                    " km/h  •  Chuva " +
                    prefs.getString("rain_probability", "--") + "%"
                )
            }
            manager.updateAppWidget(id, views)
            }
        }

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val work = PeriodicWorkRequestBuilder<ClimaWidgetWorker>(
                30, TimeUnit.MINUTES
            ).setConstraints(constraints).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "moto_clima_widget_periodic",
                ExistingPeriodicWorkPolicy.KEEP,
                work
            )
        }

        fun requestUpdate(context: Context) {
            val work = OneTimeWorkRequestBuilder<ClimaWidgetWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                ).build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "moto_clima_widget_now",
                ExistingWorkPolicy.REPLACE,
                work
            )
        }
    }
}

class ClimaWidgetWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        val context = applicationContext
        val location = context.getSharedPreferences(
            "weather_alerts", Context.MODE_PRIVATE
        )
        val prefs = context.getSharedPreferences(
            "moto_widget", Context.MODE_PRIVATE
        )

        val lat = location.getString("latitude", "-21.1775")
        val lon = location.getString("longitude", "-48.8128")

        return try {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,apparent_temperature," +
                "relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
                "&hourly=precipitation_probability" +
                "&daily=sunrise,sunset&timezone=auto"
            )

            val conn = url.openConnection()
            conn.connectTimeout = 15000
            conn.readTimeout = 15000

            val data = conn.getInputStream().bufferedReader().use {
                JSONObject(it.readText())
            }

            val current = data.getJSONObject("current")
            val hourly = data.optJSONObject("hourly")
            val times = hourly?.optJSONArray("time")
            val probabilities = hourly?.optJSONArray("precipitation_probability")
            val hour = current.optString("time").take(13)
            var rain = "--"
            if (times != null && probabilities != null) {
                for (i in 0 until times.length()) {
                    if (times.optString(i).take(13) == hour) {
                        rain = probabilities.optString(i, "--")
                        break
                    }
                }
            }


            // SOLAR_TIMES_WIDGET
            val solarDaily = data.optJSONObject("daily")
            val solarRise = solarDaily?.optJSONArray("sunrise")
                ?.optString(0, "")?.substringAfter("T")
                ?.take(5)?.takeIf { it.length == 5 } ?: "--:--"
            val solarSet = solarDaily?.optJSONArray("sunset")
                ?.optString(0, "")?.substringAfter("T")
                ?.take(5)?.takeIf { it.length == 5 } ?: "--:--"

            prefs.edit()
                .putString(
                    "solar_rise_iso",
                    solarDaily?.optJSONArray("sunrise")?.optString(0, "") ?: ""
                )
                .putString(
                    "solar_set_iso",
                    solarDaily?.optJSONArray("sunset")?.optString(0, "") ?: ""
                )
                .putString("solar_zone", data.optString("timezone", ""))
                .putString("solar_sunrise", solarRise)
                .putString("solar_sunset", solarSet)
                .apply()

            val code = current.getInt("weather_code")
            val day = current.getInt("is_day") == 1

            val icon = when (code) {
                0 -> if (day) "☀️" else "🌙"
                1, 2 -> if (day) "🌤️" else "☁️"
                3 -> "☁️"
                45, 48 -> "🌫️"
                in 51..57 -> "🌦️"
                in 61..67, in 80..82 -> "🌧️"
                in 71..77, 85, 86 -> "❄️"
                in 95..99 -> "⛈️"
                else -> "🌤️"
            }

            val desc = when (code) {
                0 -> "Céu limpo"
                1, 2 -> "Parcialmente nublado"
                3 -> "Nublado"
                45, 48 -> "Neblina"
                in 51..57 -> "Garoa"
                in 61..67, in 80..82 -> "Chuva"
                in 71..77, 85, 86 -> "Neve"
                in 95..99 -> "Tempestade"
                else -> "Tempo variável"
            }

            prefs.edit()
                .putString("wind", current.optDouble("wind_speed_10m", 0.0).toInt().toString())
                .putString("rain_probability", rain)
                .putString("temp", current.getDouble("temperature_2m").toInt().toString())
                .putString("feels", current.getDouble("apparent_temperature").toInt().toString())
                .putString("humidity", current.getInt("relative_humidity_2m").toString())
                .putString("icon", icon)
                .putString("desc", desc)
                .apply()

            ClimaWidget.render(context)
            Result.success()
        } catch (e: Exception) {
            ClimaWidget.render(context)
            Result.retry()
        }
    }
}


private fun dynamicWidgetBackground(theme: Int, icon: String?): Int {
    val condition = when (icon) {
        "☀️" -> 0
        "🌤️" -> 1
        "☁️" -> 2
        "🌦️", "🌧️" -> 3
        "⛈️" -> 4
        "🌙" -> 5
        "❄️" -> 6
        "🌫️" -> 7
        else -> 1
    }
    val backgrounds = intArrayOf(
        R.drawable.widget_dynamic_0_sun,
        R.drawable.widget_dynamic_0_partly,
        R.drawable.widget_dynamic_0_cloud,
        R.drawable.widget_dynamic_0_rain,
        R.drawable.widget_dynamic_0_storm,
        R.drawable.widget_dynamic_0_night,
        R.drawable.widget_dynamic_0_snow,
        R.drawable.widget_dynamic_0_fog,
        R.drawable.widget_dynamic_1_sun,
        R.drawable.widget_dynamic_1_partly,
        R.drawable.widget_dynamic_1_cloud,
        R.drawable.widget_dynamic_1_rain,
        R.drawable.widget_dynamic_1_storm,
        R.drawable.widget_dynamic_1_night,
        R.drawable.widget_dynamic_1_snow,
        R.drawable.widget_dynamic_1_fog,
        R.drawable.widget_dynamic_2_sun,
        R.drawable.widget_dynamic_2_partly,
        R.drawable.widget_dynamic_2_cloud,
        R.drawable.widget_dynamic_2_rain,
        R.drawable.widget_dynamic_2_storm,
        R.drawable.widget_dynamic_2_night,
        R.drawable.widget_dynamic_2_snow,
        R.drawable.widget_dynamic_2_fog,
        R.drawable.widget_dynamic_3_sun,
        R.drawable.widget_dynamic_3_partly,
        R.drawable.widget_dynamic_3_cloud,
        R.drawable.widget_dynamic_3_rain,
        R.drawable.widget_dynamic_3_storm,
        R.drawable.widget_dynamic_3_night,
        R.drawable.widget_dynamic_3_snow,
        R.drawable.widget_dynamic_3_fog,
        R.drawable.widget_dynamic_4_sun,
        R.drawable.widget_dynamic_4_partly,
        R.drawable.widget_dynamic_4_cloud,
        R.drawable.widget_dynamic_4_rain,
        R.drawable.widget_dynamic_4_storm,
        R.drawable.widget_dynamic_4_night,
        R.drawable.widget_dynamic_4_snow,
        R.drawable.widget_dynamic_4_fog
    )
    return backgrounds[theme.coerceIn(0, 4) * 8 + condition]
}


private fun widgetSolarPhase(
    prefs: android.content.SharedPreferences
): String? {
    return try {
        val zoneName = prefs.getString("solar_zone", "") ?: ""
        val zone = if (zoneName.isNotBlank())
            java.time.ZoneId.of(zoneName)
        else java.time.ZoneId.systemDefault()

        val now = java.time.LocalDateTime.now(zone)

        fun minutesUntil(key: String): Long? {
            val value = prefs.getString(key, "") ?: ""
            if (value.isBlank()) return null
            val event = java.time.LocalDateTime.parse(value)
            return java.time.Duration.between(now, event).toMinutes()
        }

        val rise = minutesUntil("solar_rise_iso")
        val set = minutesUntil("solar_set_iso")

        when {
            rise != null && rise in -30L..30L -> "rise"
            set != null && set in -30L..30L -> "set"
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}
