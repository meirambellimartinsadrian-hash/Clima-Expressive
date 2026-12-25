package com.adrian.climaexpressive

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class WeatherAlertWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val settings = applicationContext.getSharedPreferences(
                "clima_settings", Context.MODE_PRIVATE
            )
            if (!settings.getBoolean("notifications", false)) {
                return@withContext Result.success()
            }

            val prefs = applicationContext.getSharedPreferences(
                "weather_alerts", Context.MODE_PRIVATE
            )

            val latitude = prefs.getString("latitude", "-21.1775") ?: "-21.1775"
            val longitude = prefs.getString("longitude", "-48.8128") ?: "-48.8128"

            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude" +
                "&hourly=precipitation_probability,precipitation,weather_code," +
                "temperature_2m,apparent_temperature,wind_gusts_10m,relative_humidity_2m" +
                "&daily=sunrise,sunset" +
                "&forecast_days=1&timezone=America%2FSao_Paulo"

            val request = Request.Builder().url(url).build()
            val json = OkHttpClient().newCall(request).execute().use {
                if (!it.isSuccessful) error("HTTP ${it.code}")
                JSONObject(it.body!!.string())
            }

            val hourly = json.getJSONObject("hourly")
            val probability = hourly.getJSONArray("precipitation_probability")
            val precipitation = hourly.getJSONArray("precipitation")
            val codes = hourly.getJSONArray("weather_code")
            val temperatures = hourly.getJSONArray("temperature_2m")
            val feels = hourly.getJSONArray("apparent_temperature")
            val gusts = hourly.getJSONArray("wind_gusts_10m")

            val alerts = mutableMapOf<String, Pair<String, String>>()
            val hourlyTimes = hourly.getJSONArray("time")
            val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
            val now = LocalDateTime.now(ZoneId.of("America/Sao_Paulo"))
            try {
                WeatherShadeNotification.show(
                    applicationContext, hourly, now,
                    json.optJSONObject("daily")
                )
            } catch (_: Exception) {
                // A notificação de clima não deve impedir os alertas.
            }

            var checkedHours = 0

            for (i in 0 until probability.length()) {
                val forecastTime = LocalDateTime.parse(
                    hourlyTimes.getString(i), formatter
                )

                if (forecastTime.isBefore(now)) continue
                if (checkedHours >= 6) break
                checkedHours++
                val rainChance = probability.optDouble(i, 0.0)
                val rainAmount = precipitation.optDouble(i, 0.0)
                val code = codes.optInt(i, 0)
                val temp = temperatures.optDouble(i, 0.0)
                val apparent = feels.optDouble(i, temp)
                val gust = gusts.optDouble(i, 0.0)

                if (rainChance >= 75 && rainAmount >= 4.0) {
                    alerts["rain"] = "Chuva forte prevista" to
                        "Há previsão de chuva intensa nas próximas horas. Acompanhe as condições."
                }

                if (code in 95..99) {
                    alerts["storm"] = "Tempestade prevista" to
                        "Há previsão de trovoadas. Procure abrigo seguro e evite áreas abertas."
                }

                if (maxOf(temp, apparent) >= 40.0) {
                    alerts["heat"] = "Calor extremo previsto" to
                        "A temperatura pode chegar a 40 °C ou mais. Hidrate-se e evite exposição prolongada ao sol."
                }

                if (minOf(temp, apparent) <= 5.0) {
                    alerts["cold"] = "Frio intenso previsto" to
                        "A previsão indica temperatura de 5 °C ou menos. Proteja-se do frio."
                }

                if (gust >= 60.0) {
                    alerts["wind"] = "Ventos fortes previstos" to
                        "Rajadas de vento podem atingir 60 km/h ou mais. Redobre a atenção."
                }
            }

            if (settings.getBoolean("notifications", false)) {
                sendAlerts(alerts, prefs)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun sendAlerts(
        alerts: Map<String, Pair<String, String>>,
        prefs: android.content.SharedPreferences
    ) {
        val context = applicationContext

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as android.app.NotificationManager

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = android.app.NotificationChannel(
                CHANNEL_ID,
                "Alertas meteorológicos",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos preventivos de condições meteorológicas"
            }
            manager.createNotificationChannel(channel)
        }

        val now = System.currentTimeMillis()
        val cooldown = TimeUnit.HOURS.toMillis(6)

        alerts.forEach { (type, alert) ->
            val last = prefs.getLong("last_$type", 0L)

            if (now - last >= cooldown) {
                val openApp = android.content.Intent(
                    context, MainActivity::class.java
                ).apply {
                    flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                }

                val pending = android.app.PendingIntent.getActivity(
                    context,
                    2302,
                    openApp,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                        android.app.PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pending)
                    .setOnlyAlertOnce(true)
                    .setContentTitle(alert.first)
                    .setContentText(alert.second)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(alert.second))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()

                try {
                    NotificationManagerCompat.from(context)
                        .notify(type.hashCode(), notification)
                    prefs.edit().putLong("last_$type", now).apply()
                } catch (_: SecurityException) {
                    return@forEach
                }
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "clima_alertas"

        fun sendTestNotification(context: Context) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                android.widget.Toast.makeText(
                    context,
                    "Permita as notificações nas configurações do aplicativo.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as android.app.NotificationManager

            if (Build.VERSION.SDK_INT >= 26) {
                val channel = android.app.NotificationChannel(
                    CHANNEL_ID,
                    "Alertas meteorológicos",
                    android.app.NotificationManager.IMPORTANCE_HIGH
                )
                manager.createNotificationChannel(channel)
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Clima Expressive")
                .setContentText("Teste de notificação realizado com sucesso!")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "O sistema de notificações do Clima Expressive está funcionando."
                    )
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(999, notification)
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<WeatherAlertWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueue(request)
        }

        fun cancel(context: Context) {
            WeatherShadeNotification.cancel(context)
            WorkManager.getInstance(context)
                .cancelUniqueWork("clima_expressive_alertas")
        }

        fun schedule(context: Context) {
            val settings = context.getSharedPreferences(
                "clima_settings", Context.MODE_PRIVATE
            )

            if (!settings.getBoolean("notifications", false)) {
                cancel(context)
                return
            }

            val hours = when (settings.getString("frequency", "3 horas")) {
                "1 hora" -> 1L
                "3 horas" -> 3L
                "6 horas" -> 6L
                "12 horas" -> 12L
                else -> 3L
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<WeatherAlertWorker>(
                hours, TimeUnit.HOURS
            ).setConstraints(constraints).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "clima_expressive_alertas",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )

            runNow(context)
        }
    }
}
