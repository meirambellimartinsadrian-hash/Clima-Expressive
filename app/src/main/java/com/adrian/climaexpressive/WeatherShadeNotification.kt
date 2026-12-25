package com.adrian.climaexpressive

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

object WeatherShadeNotification {
    private const val CHANNEL = "clima_expressive_clima_atual"
    private const val ID = 2301

    private data class WeatherSnapshot(
        val hourly: String,
        val daily: String?,
        val time: LocalDateTime,
        val savedAt: Long
    )

    @Volatile
    private var lastWeather: WeatherSnapshot? = null

    fun refreshTheme(context: Context) {
        val snapshot = lastWeather ?: return

        val elapsed = (
            System.currentTimeMillis() - snapshot.savedAt
        ).coerceAtLeast(0L)

        val currentTime = snapshot.time.plusSeconds(elapsed / 1000L)

        show(
            context.applicationContext,
            JSONObject(snapshot.hourly),
            currentTime,
            snapshot.daily?.let { JSONObject(it) }
        )
    }


    private val animationHandler =
        android.os.Handler(android.os.Looper.getMainLooper())

    private var animationTask: Runnable? = null

    private fun stopThemeAnimation() {
        animationTask?.let { animationHandler.removeCallbacks(it) }
        animationTask = null
    }

    fun animateTheme(context: Context) {
        stopThemeAnimation()
        val snapshot = lastWeather ?: return
        val app = context.applicationContext
        val hourly = JSONObject(snapshot.hourly)
        val daily = snapshot.daily?.let { JSONObject(it) }

        var frame = 0
        val task = object : Runnable {
            override fun run() {
                if (animationTask !== this) return

                val settings = app.getSharedPreferences(
                    "clima_settings", Context.MODE_PRIVATE
                )
                if (!settings.getBoolean("notifications", false)) {
                    stopThemeAnimation()
                    return
                }

                val elapsed = (
                    System.currentTimeMillis() - snapshot.savedAt
                ).coerceAtLeast(0L)

                show(
                    app,
                    hourly,
                    snapshot.time.plusSeconds(elapsed / 1000L),
                    daily,
                    frame
                )

                frame++
                if (frame < 4) {
                    animationHandler.postDelayed(this, 1000L)
                } else {
                    animationTask = null
                }
            }
        }

        animationTask = task
        animationHandler.post(task)
    }

    fun cancel(context: Context) {
        stopThemeAnimation()
        NotificationManagerCompat.from(context).cancel(ID)
    }

    fun show(
        context: Context,
        hourly: JSONObject,
        now: LocalDateTime,
        daily: JSONObject? = null,
        frame: Int = 0
    ) {
        lastWeather = WeatherSnapshot(
            hourly = hourly.toString(),
            daily = daily?.toString(),
            time = now,
            savedAt = System.currentTimeMillis()
        )

        val settings = context.getSharedPreferences(
            "clima_settings", Context.MODE_PRIVATE
        )
        if (!settings.getBoolean("notifications", false)) {
            cancel(context)
            return
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "Clima atual",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Temperatura e condições meteorológicas atuais"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }

        val times = hourly.getJSONArray("time")
        if (times.length() == 0) return

        val hour = now.withMinute(0).withSecond(0).withNano(0)
        var index = -1
        for (i in 0 until times.length()) {
            val t = try {
                LocalDateTime.parse(times.getString(i))
            } catch (_: Exception) {
                continue
            }
            if (!t.isAfter(hour)) index = i
        }
        if (index < 0) return

        fun number(key: String): Double? {
            val array = hourly.optJSONArray(key) ?: return null
            if (array.isNull(index)) return null
            return array.optDouble(index).takeIf { it.isFinite() }
        }

        val temp = number("temperature_2m") ?: return
        val feels = number("apparent_temperature") ?: temp
        val rain = number("precipitation_probability")
        val humidity = number("relative_humidity_2m")
        val code = number("weather_code")?.toInt() ?: 0
        val sunrise = try {
            LocalDateTime.parse(
                daily?.optJSONArray("sunrise")?.optString(0)
            )
        } catch (_: Exception) {
            null
        }

        val sunset = try {
            LocalDateTime.parse(
                daily?.optJSONArray("sunset")?.optString(0)
            )
        } catch (_: Exception) {
            null
        }

        val night = if (
            sunrise != null && sunset != null &&
            sunrise.toLocalDate() == now.toLocalDate() &&
            sunset.toLocalDate() == now.toLocalDate()
        ) {
            now.isBefore(sunrise) || !now.isBefore(sunset)
        } else {
            now.hour < 6 || now.hour >= 18
        }

        val condition: String
        val icon: Int

        when (code) {
            in 95..99 -> {
                condition = "Tempestade"
                icon = R.drawable.clima_notif_storm
            }
            in 71..77, 85, 86 -> {
                condition = "Neve"
                icon = R.drawable.clima_notif_snow
            }
            in 51..67, in 80..82 -> {
                condition = "Chuva ou garoa"
                icon = R.drawable.clima_notif_rain
            }
            45, 48 -> {
                condition = "Neblina"
                icon = R.drawable.clima_notif_fog
            }
            0 -> {
                condition = if (night) "Céu limpo" else "Ensolarado"
                icon = if (night) R.drawable.clima_notif_moon
                       else R.drawable.clima_notif_sun
            }
            1, 2 -> {
                condition = "Parcialmente nublado"
                icon = R.drawable.clima_notif_cloud
            }
            else -> {
                condition = "Nublado"
                icon = R.drawable.clima_notif_cloud
            }
        }

        val prefs = context.getSharedPreferences(
            "weather_alerts", Context.MODE_PRIVATE
        )
        val city = prefs.getString("city", null)
            ?.takeIf { it.isNotBlank() } ?: "Clima atual"

        val temperature = "${temp.roundToInt()}°C"
        val feeling = "Sensação: ${feels.roundToInt()}°C"
        val rainText = rain?.let {
            "Chuva: ${it.roundToInt()}%"
        } ?: "Chuva: indisponível"
        val humidityText = humidity?.let {
            "Umidade: ${it.roundToInt()}%"
        } ?: "Umidade: indisponível"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 2301, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notificationTheme = context.getSharedPreferences(
            "expressive_themes", 0
        ).getInt("selected", 0).coerceIn(0, 4)

        val notificationAccent = intArrayOf(
            0xFF72BFFF.toInt(),
            0xFF8B9FFF.toInt(),
            0xFF20E0D0.toInt(),
            0xFFC477FF.toInt(),
            0xFFFF936A.toInt()
        )[notificationTheme]

        val expanded = NotificationCompat.InboxStyle()
            .setBigContentTitle("$temperature • $condition")
            .addLine(feeling)
            .addLine(humidityText)
            .addLine(rainText)
            .setSummaryText("Moto Clima Expressive")

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setLargeIcon(NimbusNotificationArt.create(code, night, notificationTheme, frame))
            .setColor(notificationAccent)
            .setSmallIcon(icon)
            .setContentTitle("$temperature • $condition")
            .setContentText("$feeling · $rainText")
            .setSubText(city)
            .setStyle(expanded)
            
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(ID, notification)
        } catch (_: SecurityException) {
        }
    }
}
