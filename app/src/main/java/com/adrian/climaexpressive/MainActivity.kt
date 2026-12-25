package com.adrian.climaexpressive

import androidx.compose.animation.animateColorAsState
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.*
import android.os.Bundle
import android.os.Build
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebChromeClient
import android.webkit.WebViewClient
import android.webkit.WebView
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.*
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume


import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex

private val navy = Color(0xFF101A35)
private val purple = Color(0xFFB9A5FF)
private val surfaceColor = Color(0xFF263454)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        val uiFlags = window.decorView.systemUiVisibility
        val layoutFlags = android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        val lightFlag = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        window.decorView.systemUiVisibility =
            (uiFlags or layoutFlags) and lightFlag.inv()

        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = purple,
                    secondary = Color(0xFF8DA7FF),
                    background = navy,
                    surface = surfaceColor
                )
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    WeatherScreen()
                }
            }
        }
    }
}

data class HourWeather(val hour: String, val temp: String)

data class DayWeather(
    val date: String,
    val condition: String,
    val max: String,
    val min: String,
    val rain: String,
    val uv: String
)

data class DevicePosition(
    val latitude: Double,
    val longitude: Double
)

fun hasLocationPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
    ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
}

@Suppress("MissingPermission")
suspend fun getDeviceLocation(context: Context): DevicePosition {
    val manager = context.getSystemService(Context.LOCATION_SERVICE)
            as LocationManager

    val providers = manager.getProviders(true).filter {
        it == LocationManager.GPS_PROVIDER ||
        it == LocationManager.NETWORK_PROVIDER
    }

    if (providers.isEmpty()) {
        throw Exception("Ative o GPS ou a localização do aparelho.")
    }

    val lastKnown = providers.mapNotNull {
        try {
            manager.getLastKnownLocation(it)
        } catch (_: Exception) {
            null
        }
    }.maxByOrNull { it.time }

    if (lastKnown != null &&
        System.currentTimeMillis() - lastKnown.time < 120000
    ) {
        return DevicePosition(lastKnown.latitude, lastKnown.longitude)
    }

    val fresh = withTimeoutOrNull(20000) {
        suspendCancellableCoroutine<Location?> { continuation ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (continuation.isActive) {
                        continuation.resume(location)
                    }
                }

                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            try {
                providers.forEach { provider ->
                    manager.requestLocationUpdates(
                        provider, 1000L, 0f,
                        listener, Looper.getMainLooper()
                    )
                }
            } catch (e: Exception) {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }

            continuation.invokeOnCancellation {
                manager.removeUpdates(listener)
            }
        }
    }

    if (fresh != null) {
        return DevicePosition(fresh.latitude, fresh.longitude)
    }

    if (lastKnown != null) {
        return DevicePosition(lastKnown.latitude, lastKnown.longitude)
    }

    throw Exception("Não foi possível obter sua localização. Verifique o GPS.")
}

@Suppress("DEPRECATION")
suspend fun getCityName(
    context: Context,
    latitude: Double,
    longitude: Double
): String = withContext(Dispatchers.IO) {
    try {
        val geocoder = Geocoder(context, Locale("pt", "BR"))
        val address = geocoder.getFromLocation(latitude, longitude, 1)
            ?.firstOrNull()

        if (address != null) {
            val city = address.locality
                ?: address.subAdminArea
                ?: address.subLocality

            val state = address.adminArea

            if (city != null) {
                return@withContext if (state != null) {
                    "$city, $state"
                } else {
                    city
                }
            }
        }
        "Localização identificada"
    } catch (_: Exception) {
        "Localização identificada"
    }
}

@Composable
fun WeatherScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alertSettings = remember(context) {
        context.getSharedPreferences("clima_settings", Context.MODE_PRIVATE)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            alertSettings.edit().putBoolean("notifications", false).apply()
            android.widget.Toast.makeText(
                context,
                "Permissão de notificações não concedida.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
    var showRadar by remember { mutableStateOf(false) }
    var navTab by remember { mutableIntStateOf(0) }
    val themeContext = androidx.compose.ui.platform.LocalContext.current
    val themePrefs = remember(themeContext) {
        themeContext.getSharedPreferences("expressive_themes", 0)
    }
    var selectedTheme by remember {
        mutableIntStateOf(themePrefs.getInt("selected", 0).coerceIn(0, 4))
    }
    val themePalettes = remember {
        listOf(
            listOf(Color(0xFF071523), Color(0xFF192D3D), Color(0xFF294454)),
            listOf(Color(0xFF03040C), Color(0xFF15152F), Color(0xFF252F52)),
            listOf(Color(0xFF032238), Color(0xFF006078), Color(0xFF19A9AE)),
            listOf(Color(0xFF160B2E), Color(0xFF46256B), Color(0xFF9865CB)),
            listOf(Color(0xFF32142E), Color(0xFF9D4155), Color(0xFFF59A61))
        )
    }
    var atmosphereData by remember { mutableStateOf(JSONObject()) }
    var airData by remember { mutableStateOf(JSONObject()) }


    if (showRadar) {
        RadarDialog(onDismiss = { showRadar = false })
    }


    var temperature by remember { mutableStateOf("--") }
    var feels by remember { mutableStateOf("--") }
    var humidity by remember { mutableStateOf("--") }
    var wind by remember { mutableStateOf("--") }
    var uvToday by remember { mutableStateOf("--") }
    var rainToday by remember { mutableStateOf("--") }
    var rainStatus by remember { mutableStateOf("Aguardando dados meteorológicos...") }
    var rainAmount by remember { mutableStateOf("0.0") }
    var selectedMetric by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("Aguardando localização...") }
    var weatherCode by remember { mutableIntStateOf(1) }
    var city by remember { mutableStateOf("Ribeirão Preto, SP") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf(listOf<HourWeather>()) }
    var selectedHour by remember { mutableStateOf<HourWeather?>(null) }
    var days by remember { mutableStateOf(listOf<DayWeather>()) }
    var selectedDay by remember { mutableStateOf<DayWeather?>(null) }
    var latitude by remember { mutableDoubleStateOf(-21.1775) }
    var longitude by remember { mutableDoubleStateOf(-48.8128) }

    suspend fun refresh() {
        loading = true
        message = ""

        try {
            val data = withContext(Dispatchers.IO) {
                val url =
                    "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latitude&longitude=$longitude" +
                    "&current=is_day,temperature_2m,relative_humidity_2m," +
                    "apparent_temperature,weather_code,wind_speed_10m,pressure_msl,wind_direction_10m,wind_gusts_10m,precipitation,rain,showers" +
                    "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,visibility,weather_code,precipitation_probability" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min," +
                    "precipitation_probability_max,uv_index_max,precipitation_sum,sunrise,sunset" +
                    "&forecast_days=7&timezone=America%2FSao_Paulo"

                val request = Request.Builder().url(url).build()

                OkHttpClient().newCall(request).execute().use {
                    if (!it.isSuccessful) error("HTTP ${it.code}")
                    JSONObject(it.body!!.string())
                }
            }


            atmosphereData = data

            airData = withContext(Dispatchers.IO) {
                try {
                    val url = "https://air-quality-api.open-meteo.com/v1/air-quality" +
                        "?latitude=$latitude&longitude=$longitude" +
                        "&current=us_aqi&timezone=America%2FSao_Paulo"

                    val req = Request.Builder().url(url).build()
                    OkHttpClient().newCall(req).execute().use {
                        if (!it.isSuccessful) error("HTTP ${it.code}")
                        JSONObject(it.body!!.string())
                    }
                } catch (_: Exception) {
                    JSONObject()
                }
            }

            val current = data.getJSONObject("current")
            temperature = current.getDouble("temperature_2m").toInt().toString()
            feels = current.getDouble("apparent_temperature").toInt().toString()
            humidity = current.getInt("relative_humidity_2m").toString()
            wind = current.getDouble("wind_speed_10m").toInt().toString()
            weatherCode = current.getInt("weather_code")
            description = weatherDescription(weatherCode)
            context.getSharedPreferences("moto_widget", Context.MODE_PRIVATE)
                .edit()
                .putString("city", city)
                .apply()
            ClimaWidget.render(context)
            ClimaWidget.requestUpdate(context)

            val precipitation = current.optDouble("precipitation", 0.0)
            val currentRain = current.optDouble("rain", 0.0)
            val currentShowers = current.optDouble("showers", 0.0)

            val amount = maxOf(precipitation, currentRain, currentShowers)
            rainAmount = "%.1f".format(amount)

            rainStatus = when {
                weatherCode in 51..55 -> "Garoa em andamento"
                weatherCode in 56..57 -> "Garoa congelante"
                weatherCode in 61..65 -> "Chovendo agora"
                weatherCode in 66..67 -> "Chuva congelante"
                weatherCode in 80..82 -> "Pancadas de chuva"
                weatherCode in 95..99 -> "Tempestade"
                amount > 0.0 -> "Precipitação detectada"
                else -> "Sem chuva no momento"
            }


            val hourly = data.getJSONObject("hourly")

            // Atualiza a notificação do Nimbus junto com o clima.
            try {
                context.getSharedPreferences(
                    "weather_alerts", Context.MODE_PRIVATE
                ).edit().putString("city", city).apply()

                val weatherNow = java.time.LocalDateTime.now(
                    java.time.ZoneId.of("America/Sao_Paulo")
                )

                WeatherShadeNotification.show(
                    context.applicationContext,
                    hourly,
                    weatherNow,
                    data.optJSONObject("daily")
                )
            } catch (e: Exception) {
                android.util.Log.w(
                    "ClimaExpressive",
                    "Falha ao atualizar a notificação",
                    e
                )
            }

            val temps = hourly.getJSONArray("temperature_2m")
            val times = hourly.getJSONArray("time")

            hours = (0 until minOf(8, temps.length())).map {
                HourWeather(
                    times.getString(it).substringAfter("T"),
                    temps.getDouble(it).toInt().toString()
                )
            }

            val daily = data.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val maximum = daily.getJSONArray("temperature_2m_max")
            val minimum = daily.getJSONArray("temperature_2m_min")
            val rain = daily.getJSONArray("precipitation_probability_max")
            val uvIndex = daily.getJSONArray("uv_index_max")

            uvToday = uvIndex.getDouble(0).toInt().toString()
            rainToday = rain.getInt(0).toString()

            days = (0 until minOf(7, dates.length())).map { i ->
                DayWeather(
                    date = if (i == 0) "Hoje" else
                        dates.getString(i).substringAfter("-"),
                    condition = weatherDescription(codes.getInt(i)),
                    max = maximum.getDouble(i).toInt().toString(),
                    min = minimum.getDouble(i).toInt().toString(),
                    rain = rain.getInt(i).toString(),
                    uv = uvIndex.getDouble(i).toInt().toString()
                )
            }
        } catch (e: Exception) {
            message = "Falha na atualização: ${e.message}"
            description = "Não foi possível consultar o clima"
        }

        loading = false
    }

    suspend fun updateLocation() {
        loading = true
        message = "Obtendo localização GPS..."

        try {
            val position = getDeviceLocation(context)

            latitude = position.latitude
            longitude = position.longitude

            context.getSharedPreferences("weather_alerts", Context.MODE_PRIVATE)
                .edit()
                .putString("latitude", position.latitude.toString())
                .putString("longitude", position.longitude.toString())
                .apply()

            city = getCityName(
                context,
                position.latitude,
                position.longitude
            )

            refresh()
        } catch (e: Exception) {
            loading = false
            message = e.message ?: "Erro ao obter localização."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            scope.launch { updateLocation() }
        } else {
            message = "Localização não autorizada. Usando cidade padrão."
            scope.launch { refresh() }
        }
    }

    fun requestLocation() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    val alertEnabled = androidx.compose.runtime.remember(alertSettings) {
        androidx.compose.runtime.mutableStateOf(
            alertSettings.getBoolean("notifications", false)
        )
    }

    val alertFrequency = androidx.compose.runtime.remember(alertSettings) {
        androidx.compose.runtime.mutableStateOf(
            alertSettings.getString("frequency", "3 horas") ?: "3 horas"
        )
    }

    androidx.compose.runtime.DisposableEffect(alertSettings) {
        val listener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
                when (key) {
                    "notifications" -> {
                        alertEnabled.value = prefs.getBoolean("notifications", false)
                    }
                    "frequency" -> {
                        alertFrequency.value =
                            prefs.getString("frequency", "3 horas") ?: "3 horas"
                    }
                }
            }

        alertSettings.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            alertSettings.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    LaunchedEffect(alertEnabled.value, alertFrequency.value) {
        if (!alertEnabled.value) {
            WeatherAlertWorker.cancel(context)
        } else if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            WeatherAlertWorker.cancel(context)
            notificationPermissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            WeatherAlertWorker.schedule(context)
        }
    }

    LaunchedEffect(Unit) {
        val settings = context.getSharedPreferences(
            "clima_settings", Context.MODE_PRIVATE
        )
        if (settings.getBoolean("auto_location", true)) {
            if (hasLocationPermission(context)) {
                updateLocation()
            } else {
                requestLocation()
            }
        } else {
            refresh()
        }
    }

    val frequencyContext =
        androidx.compose.ui.platform.LocalContext.current

    val frequencyPrefs = androidx.compose.runtime.remember(frequencyContext) {
        frequencyContext.getSharedPreferences(
            "clima_settings",
            android.content.Context.MODE_PRIVATE
        )
    }

    val updateFrequency = androidx.compose.runtime.remember(frequencyPrefs) {
        androidx.compose.runtime.mutableStateOf(
            frequencyPrefs.getString("frequency", "3 horas") ?: "3 horas"
        )
    }

    androidx.compose.runtime.DisposableEffect(frequencyPrefs) {
        val listener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
                if (key == "frequency") {
                    updateFrequency.value =
                        prefs.getString("frequency", "3 horas") ?: "3 horas"
                }
            }

        frequencyPrefs.registerOnSharedPreferenceChangeListener(listener)

        onDispose {
            frequencyPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val updateHours = when (updateFrequency.value) {
        "1 hora" -> 1L
        "3 horas" -> 3L
        "6 horas" -> 6L
        "12 horas" -> 12L
        else -> 3L
    }

    LaunchedEffect(updateHours) {
        while (true) {
            delay(updateHours * 60 * 60 * 1000L)
            refresh()
        }
    }

    val backgroundColors = when (weatherCode) {
        0 -> listOf(Color(0xFF355B91), Color(0xFF172747), Color(0xFF090F20))
        1, 2, 3 -> listOf(Color(0xFF344B78), Color(0xFF192744), Color(0xFF090F20))
        45, 48 -> listOf(Color(0xFF536477), Color(0xFF263448), Color(0xFF101827))
        in 51..67, in 80..82 ->
            listOf(Color(0xFF344D70), Color(0xFF17263F), Color(0xFF080F1D))
        in 95..99 ->
            listOf(Color(0xFF51416D), Color(0xFF201B38), Color(0xFF080B18))
        else -> listOf(Color(0xFF263D70), navy, Color(0xFF090F20))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    if (selectedTheme != 0) themePalettes[selectedTheme]
                    else if (navTab == 1 || navTab == 2 || navTab == 3)
                        listOf(
                            Color(0xFF071523),
                            Color(0xFF0D1D2C),
                            Color(0xFF192D3D),
                            Color(0xFF1F3645),
                            Color(0xFF294454)
                        )
                    else backgroundColors
                )
            )
    ) {
        if (navTab == 0 && selectedTheme == 0) {
        Image(
            painter = painterResource(id = R.drawable.clima_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        WeatherBackground(weatherCode)
        }

        // Fundos animados dos cinco temas
        if (navTab in 0..2) {
            AnimatedThemeBackground(
                selectedTheme = selectedTheme,
                palettes = themePalettes
            )
        }

        // StatusBarReadabilityOverlay
        Box(
            modifier = Modifier
                .zIndex(10f)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.88f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.45f)
                        )
                    )
                )
        )


        if (navTab == 1) {
            Box(
                Modifier.fillMaxSize().statusBarsPadding()
            ) {
            AtmosphereScreen(
                data = atmosphereData,
                air = airData,
                city = city,
                loading = loading,
                onRefresh = { scope.launch { refresh() } }
            )
            }
        }

        if (navTab == 2) {
            Box(
                Modifier.fillMaxSize().statusBarsPadding()
            ) {
            ConditionsScreen(
                data = atmosphereData,
                air = airData,
                city = city,
                loading = loading,
                onRefresh = { scope.launch { refresh() } }
            )
            }
        }


        if (navTab == 0) {
            Box(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
            ExpressiveHome(
                data = atmosphereData,
                city = city,
                temperature = temperature,
                feels = feels,
                description = description,
                weatherCode = weatherCode,
                loading = loading,
                onRefresh = { scope.launch { refresh() } },
                onLocation = {
                    if (hasLocationPermission(context)) {
                        scope.launch { updateLocation() }
                    } else {
                        requestLocation()
                    }
                },
                onRadar = { showRadar = true }
            )
            }
        }

        if (navTab == 3) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                ExpressiveThemesScreen(
                    selected = selectedTheme,
                    palettes = themePalettes,
                    onSelect = { index ->
                        selectedTheme = index
                        themePrefs.edit().putInt("selected", index).apply()
                        ClimaWidget.render(context)
                        WeatherShadeNotification.animateTheme(context)

                    }
                )
            }
        }

        ExpressiveNavBar(
            selected = navTab,
            onSelect = { navTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(2f)
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        )


        if (navTab == -1) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 112.dp)
        ) {
            Spacer(Modifier.height(20.dp))

            Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(50),
    color = Color(0xF207101E),
    border = androidx.compose.foundation.BorderStroke(
        1.dp, Color(0x667D9AC4)
    ),
    shadowElevation = 8.dp
) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF252B40),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Cloud,
                    contentDescription = null,
                    tint = purple,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Moto Clima",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                "Versão 1.0",
                color = Color(0xFFB9A5FF),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }

        IconButton(
            modifier = Modifier.size(36.dp),
            onClick = {
                if (hasLocationPermission(context)) {
                    scope.launch { updateLocation() }
                } else {
                    requestLocation()
                }
            }
        ) {
            Icon(
                Icons.Default.MyLocation,
                contentDescription = "Localização",
                tint = purple,
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            modifier = Modifier.size(36.dp),
            onClick = { scope.launch { refresh() } }
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = "Reiniciar previsão",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        ExpressiveSettingsButton()

    }
}

            Spacer(Modifier.height(36.dp))

            Text("CONDIÇÕES ATUAIS", color = purple, letterSpacing = 2.sp)
            Spacer(Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xCC102B49)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.WaterDrop,
                        contentDescription = "Condição da chuva",
                        tint = Color(0xFF91C9FF),
                        modifier = Modifier.size(34.dp)
                    )

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "CONDIÇÃO AGORA",
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            rainStatus,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Precipitação: $rainAmount mm/h",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))


            WeatherMotion(weatherCode)

            Text(
                "$temperature°",
                color = Color.White,
                fontSize = 92.sp,
                fontWeight = FontWeight.Light,
                lineHeight = 100.sp
            )

            Text(
                description,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Medium
            )
            Text("Sensação térmica de $feels°", color = Color.LightGray)

            Spacer(Modifier.height(30.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCard(
                        "Umidade",
                        "$humidity%",
                        Icons.Default.WaterDrop,
                        Modifier.weight(1f)
                    ) { selectedMetric = "Umidade" }

                    InfoCard(
                        "Vento",
                        "$wind km/h",
                        Icons.Default.Air,
                        Modifier.weight(1f)
                    ) { selectedMetric = "Vento" }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCard(
                        "Índice UV",
                        uvToday,
                        Icons.Default.WbSunny,
                        Modifier.weight(1f)
                    ) { selectedMetric = "Índice UV" }

                    InfoCard(
                        "Chance de chuva",
                        "$rainToday%",
                        Icons.Default.WaterDrop,
                        Modifier.weight(1f)
                    ) { selectedMetric = "Chance de chuva" }
                }
            }

            val metricDescription = when (selectedMetric) {
                "Umidade" ->
                    "Umidade relativa atual do ar. " +
                    "Valores elevados podem aumentar a sensação de abafamento."

                "Vento" ->
                    "Velocidade atual do vento em km/h, " +
                    "conforme a consulta meteorológica."

                "Índice UV" ->
                    "Índice ultravioleta máximo previsto para hoje. " +
                    "Quanto maior o índice, maior a necessidade de proteção solar."

                "Chance de chuva" ->
                    "Probabilidade máxima de precipitação prevista para hoje. " +
                    "Não representa uma garantia de que vai chover."

                else -> ""
            }

            if (selectedMetric.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xDD173D63),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                selectedMetric,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { selectedMetric = "" }
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Fechar detalhes",
                                    tint = Color.White
                                )
                            }
                        }
                        Text(
                            metricDescription,
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(30.dp))

            Text("PRÓXIMAS HORAS", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(hours) { item ->
                    Surface(
                        onClick = { selectedHour = item },
                        shape = RoundedCornerShape(24.dp),
                        color = if (selectedHour == item)
                            Color(0xFF51447F)
                        else Color.White.copy(alpha = 0.09f)
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(item.hour, color = Color.LightGray)
                            Icon(
                                Icons.Default.Cloud,
                                null,
                                tint = purple,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            Text("${item.temp}°", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            selectedHour?.let { selected ->
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xDD173D63),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "DETALHES DO HORÁRIO",
                            color = Color(0xFFD8CCFF),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            selected.hour,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Temperatura prevista: ${selected.temp}°",
                            color = Color.White,
                            fontSize = 16.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(30.dp))

            Text(
                "PREVISÃO PARA 7 DIAS",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(days) { day ->
                    Surface(
                        onClick = { selectedDay = day },
                        shape = RoundedCornerShape(24.dp),
                        color = if (selectedDay == day)
                            Color(0xFF51447F)
                        else Color.White.copy(alpha = 0.09f)
                    ) {
                        Column(
                            Modifier.width(145.dp).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                day.date,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                Icons.Default.Cloud,
                                null,
                                tint = purple,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                            Text(
                                day.condition,
                                color = Color.White,
                                maxLines = 2
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Máx. ${day.max}°",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Mín. ${day.min}°",
                                color = Color.LightGray
                            )
                        }
                    }
                }
            }

            selectedDay?.let { day ->
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xDD102B49),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            "DETALHES DA PREVISÃO",
                            color = Color(0xFFD8CCFF),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            day.date,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(day.condition, color = Color.White)
                        Text(
                            "Temperatura: ${day.min}° a ${day.max}°",
                            color = Color.White
                        )
                        Text(
                            "Probabilidade de chuva: ${day.rain}%",
                            color = Color.White
                        )
                        Text(
                            "Índice UV máximo: ${day.uv}",
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xDD102B49),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "CLIMA EXPRESSIVE",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(12.dp))

                    Text(
                        "Desenvolvido por",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )

                    Text(
                        "Adrian Meirambelli",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        "Versão 1.0",
                        color = purple,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        "© 2026 Adrian Meirambelli. Todos os direitos reservados.",
                        color = Color.LightGray,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            if (message.isNotEmpty()) {
                Text(message, color = Color(0xFFFFAAAA), fontSize = 11.sp)
            }

            Text(
                "CLIMA EXPRESSIVE 1.0 • MATERIAL 3",
                color = Color.Gray,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 14.dp)
            )
        }
        }

    }
}


@Composable
fun RadarDialog(onDismiss: () -> Unit) {
    var radarWebView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = navy,
            shape = RoundedCornerShape(0.dp)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "RADAR METEOROLÓGICO",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "CPTEC / INPE - DSAT",
                            color = Color.LightGray,
                            fontSize = 11.sp
                        )
                    }

                    IconButton(onClick = {
                        loading = true
                        radarWebView?.reload()
                    }) {
                        Icon(Icons.Default.Refresh, "Atualizar radar", tint = purple)
                    }

                    IconButton(onClick = {
                        radarWebView?.zoomIn()
                    }) {
                        Icon(Icons.Default.Add, "Aumentar zoom", tint = Color.White)
                    }

                    IconButton(onClick = {
                        radarWebView?.zoomOut()
                    }) {
                        Icon(Icons.Default.Remove, "Diminuir zoom", tint = Color.White)
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "Voltar ao clima", tint = Color.White)
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.setSupportZoom(true)

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?
                                    ) {
                                        loading = true
                                    }

                                    override fun onPageFinished(
                                        view: WebView?,
                                        url: String?
                                    ) {
                                        loading = false
                                    }
                                }

                                webChromeClient = WebChromeClient()
                                radarWebView = this
                                loadUrl("https://www.cptec.inpe.br/dsat/?options=false&tiles=true")
                            }
                        },
                        update = { radarWebView = it }
                    )

                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(16.dp),
                            color = purple
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InfoCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = Color(0xCC102B49)
    ) {
        Column(Modifier.padding(18.dp)) {
            Icon(icon, null, tint = purple)
            Spacer(Modifier.height(12.dp))
            Text(value, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Color.LightGray, fontSize = 12.sp)
        }
    }
}

fun weatherDescription(code: Int): String = when (code) {
    0 -> "Céu limpo"
    1, 2 -> "Parcialmente nublado"
    3 -> "Nublado"
    45, 48 -> "Neblina"
    51, 53, 55 -> "Garoa"
    61, 63, 65 -> "Chuva"
    66, 67 -> "Chuva congelante"
    71, 73, 75 -> "Neve"
    80, 81, 82 -> "Pancadas de chuva"
    95, 96, 99 -> "Tempestade"
    else -> "Condição variável"
}



@Composable
fun WeatherBackground(code: Int) {
    val phase = climaMotionPhase(2600)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val rain = code in 51..67 || code in 80..82 || code in 95..99
        val storm = code in 95..99
        val fog = code == 45 || code == 48
        val sunny = code == 0
        val cloudy = code in 1..3 || fog || rain

        if (sunny || code in 1..2) {
            val sunX = w * 0.78f
            val sunY = h * 0.13f
            val pulse = 0.85f + 0.15f * kotlin.math.sin(phase * 6.28f)

            drawCircle(
                Color(0xFFFFD76A).copy(alpha = 0.12f),
                radius = 95f * pulse,
                center = androidx.compose.ui.geometry.Offset(sunX, sunY)
            )
            drawCircle(
                Color(0xFFFFD76A).copy(alpha = 0.75f),
                radius = 30f * pulse,
                center = androidx.compose.ui.geometry.Offset(sunX, sunY)
            )

            for (i in 0 until 12) {
                val angle = i * Math.PI / 6.0
                val x1 = sunX + kotlin.math.cos(angle).toFloat() * 40f
                val y1 = sunY + kotlin.math.sin(angle).toFloat() * 40f
                val x2 = sunX + kotlin.math.cos(angle).toFloat() * 55f
                val y2 = sunY + kotlin.math.sin(angle).toFloat() * 55f

                drawLine(
                    Color(0xFFFFD76A).copy(alpha = 0.65f),
                    androidx.compose.ui.geometry.Offset(x1, y1),
                    androidx.compose.ui.geometry.Offset(x2, y2),
                    strokeWidth = 4f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }

        if (cloudy) {
            val movement = kotlin.math.sin(phase * 6.28f) * 35f
            val cloudY = h * 0.17f

            for (i in 0..2) {
                val x = w * (0.20f + i * 0.12f) + movement
                val y = cloudY + (i % 2) * 15f

                drawCircle(
                    Color(0xFFB9C9E8).copy(alpha = 0.13f),
                    radius = 65f,
                    center = androidx.compose.ui.geometry.Offset(x, y)
                )
            }
        }

        if (fog) {
            for (i in 0..7) {
                val y = h * (0.16f + i * 0.075f)
                val shift = kotlin.math.sin(phase * 6.28f + i) * 45f

                drawLine(
                    Color(0xFFD4E0F0).copy(alpha = 0.13f),
                    androidx.compose.ui.geometry.Offset(-40f + shift, y),
                    androidx.compose.ui.geometry.Offset(w + 40f + shift, y),
                    strokeWidth = 15f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }

        if (rain) {
            val amount = if (storm) 95 else 65

            for (i in 0 until amount) {
                val x = (i * 79f + (i % 4) * 13f) % w
                val y = (i * 113f + phase * h * 1.8f) % h
                val length = if (storm) 30f else 20f

                drawLine(
                    Color(0xFF91CFFF).copy(
                        alpha = if (storm) 0.55f else 0.38f
                    ),
                    androidx.compose.ui.geometry.Offset(x, y),
                    androidx.compose.ui.geometry.Offset(x - 9f, y + length),
                    strokeWidth = if (storm) 2.5f else 1.8f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }

        if (storm && phase > 0.78f && phase < 0.88f) {
            drawRect(Color.White.copy(alpha = 0.12f))

            val bolt = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.72f, h * 0.12f)
                lineTo(w * 0.64f, h * 0.21f)
                lineTo(w * 0.70f, h * 0.21f)
                lineTo(w * 0.61f, h * 0.32f)
                lineTo(w * 0.76f, h * 0.19f)
                lineTo(w * 0.69f, h * 0.19f)
                close()
            }

            drawPath(bolt, Color(0xFFFFE58A))
        }
    }
}

@Composable
fun WeatherMotion(code: Int) {
    val phase = climaMotionPhase(1600)

    Canvas(Modifier.size(if (code == 0) 120.dp else 240.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        val cloudColor = Color(0xFFB9C9E8)
        val rainColor = Color(0xFF75C9FF)

        if (code == 0) {
            val sunColor = Color(0xFFFFD76A)
            val sunCenter = androidx.compose.ui.geometry.Offset(
                46.dp.toPx(),
                55.dp.toPx()
            )

            val sunRadius = 29.dp.toPx()
            val rayStart = 37.dp.toPx()
            val rayEnd = 46.dp.toPx()

            drawCircle(
                color = sunColor,
                radius = sunRadius,
                center = sunCenter
            )

            for (i in 0 until 8) {
                val angle = i * Math.PI / 4.0
                val dx = kotlin.math.cos(angle).toFloat()
                val dy = kotlin.math.sin(angle).toFloat()

                drawLine(
                    color = sunColor,
                    start = androidx.compose.ui.geometry.Offset(
                        sunCenter.x + dx * rayStart,
                        sunCenter.y + dy * rayStart
                    ),
                    end = androidx.compose.ui.geometry.Offset(
                        sunCenter.x + dx * rayEnd,
                        sunCenter.y + dy * rayEnd
                    ),
                    strokeWidth = 5.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        } else {
            val cloudY = cy - 10f + kotlin.math.sin(phase * 6.28f) * 3f

            drawCircle(cloudColor, 23f, androidx.compose.ui.geometry.Offset(cx - 19f, cloudY + 5f))
            drawCircle(cloudColor, 29f, androidx.compose.ui.geometry.Offset(cx + 5f, cloudY - 5f))
            drawCircle(cloudColor, 21f, androidx.compose.ui.geometry.Offset(cx + 27f, cloudY + 7f))

            when {
                code in 51..67 || code in 80..82 -> {
                    for (i in 0 until 18) {
                        val x = (i * 23f + 8f) % w
                        val y = (i * 31f + phase * h * 1.7f) % h

                        drawLine(
                            rainColor,
                            androidx.compose.ui.geometry.Offset(x, y),
                            androidx.compose.ui.geometry.Offset(x - 6f, y + 13f),
                            strokeWidth = 2.5f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }
                }

                code in 95..99 -> {
                    for (i in 0 until 12) {
                        val x = (i * 29f + 5f) % w
                        val y = (i * 27f + phase * h * 1.5f) % h

                        drawLine(
                            rainColor,
                            androidx.compose.ui.geometry.Offset(x, y),
                            androidx.compose.ui.geometry.Offset(x - 5f, y + 12f),
                            strokeWidth = 2.5f
                        )
                    }

                    val bolt = androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx + 7f, cy + 5f)
                        lineTo(cx - 7f, cy + 27f)
                        lineTo(cx + 3f, cy + 27f)
                        lineTo(cx - 5f, cy + 48f)
                        lineTo(cx + 18f, cy + 20f)
                        lineTo(cx + 7f, cy + 20f)
                        close()
                    }

                    drawPath(bolt, Color(0xFFFFD76A))
                }

                code == 45 || code == 48 -> {
                    for (i in 0 until 4) {
                        val y = cy + 20f + i * 12f
                        val offset = kotlin.math.sin(phase * 6.28f + i) * 9f

                        drawLine(
                            Color(0xFFCAD7E8).copy(alpha = 0.65f),
                            androidx.compose.ui.geometry.Offset(12f + offset, y),
                            androidx.compose.ui.geometry.Offset(w - 12f + offset, y),
                            strokeWidth = 3f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun ExpressiveNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val accent = Brush.horizontalGradient(
        listOf(
            Color(0xFF65BFFF),
            Color(0xFF819AFF),
            Color(0xFFB276FF)
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF526387),
                        Color(0xFF25334F)
                    )
                )
            )
            .padding(1.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xF207101E))
                .padding(6.dp)
        ) {
            val itemWidth = maxWidth / 4
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selected,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "navIndicator"
            )

            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .height(58.dp)
                    .padding(horizontal = 3.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(accent)
                    .padding(1.5.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF202D50))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 0..3) {
                    val active = selected == index
                    val icon = when (index) {
                        0 -> Icons.Default.Home
                        1 -> Icons.Default.Cloud
                        2 -> Icons.Default.WbSunny
                        else -> Icons.Default.Settings
                    }
                    val name = when (index) {
                        0 -> "Início"
                        1 -> "Atmosfera"
                        2 -> "Condições"
                        else -> "Temas"
                    }

                    val tint by animateColorAsState(
                        targetValue = if (active)
                            Color(0xFFB9B5FF)
                        else Color(0xFF9AAAC4),
                        label = "navTint"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(shape)
                            .clickable { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = name,
                            tint = tint,
                            modifier = Modifier.size(23.dp)
                        )

                        Spacer(Modifier.height(3.dp))

                        Text(
                            name,
                            color = if (active) Color.White else tint,
                            fontSize = 11.sp,
                            fontWeight = if (active)
                                FontWeight.SemiBold else FontWeight.Normal
                        )

                        Spacer(Modifier.height(3.dp))

                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) purple else Color.Transparent
                                )
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun ExpressiveThemesScreen(
    selected: Int,
    palettes: List<List<Color>>,
    onSelect: (Int) -> Unit
) {
    val names = listOf("Expressive", "Noturno", "Oceano", "Violeta", "Aurora")
    val descriptions = listOf(
        "Fundo original",
        "Azul meia-noite",
        "Azul e turquesa",
        "Roxo e lilás",
        "Rosa e pôr do sol"
    )

    Column(
        Modifier.fillMaxSize()
            .padding(bottom = 90.dp)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Temas", color = Color.White, fontSize = 28.sp,
            fontWeight = FontWeight.Bold)
        Text("Escolha o fundo das três abas",
            color = Color(0xFFB9C6DB), fontSize = 14.sp)

        for (index in names.indices) {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xD91A263B))
                    .clickable { onSelect(index) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(palettes[index]))
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(names[index], color = Color.White,
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(descriptions[index], color = Color(0xFFB9C6DB),
                        fontSize = 13.sp)
                }
                if (selected == index) {
                    Text("Ativo", color = Color(0xFFB9B5FF), fontSize = 13.sp)
                }
            }
        }
    }
}


@Composable
fun ExpressiveSettingsButton() {
    val open = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    IconButton(
        modifier = Modifier.size(36.dp),
        onClick = { open.value = true }
    ) {
        Icon(
            Icons.Default.Settings,
            contentDescription = "Configurações",
            tint = Color(0xFFB9A5FF),
            modifier = Modifier.size(22.dp)
        )
    }

    if (open.value) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open.value = false },
            containerColor = Color(0xFF202039),
            shape = RoundedCornerShape(28.dp),
            icon = {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = null,
                    tint = Color(0xFFB9A5FF),
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text("Configurações", color = Color.White)
            },
            text = {
                Column {
                    Text(
                        "Aparência",
                        color = Color(0xFFB9A5FF),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Personalize o aplicativo na aba Temas.",
                        color = Color.LightGray,
                        fontSize = 13.sp
                    )

                    Spacer(Modifier.height(16.dp))

                    androidx.compose.material3.TextButton(
                        onClick = {
                            try {
                                val intent = android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + context.packageName)
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }
                    ) {
                        Text(
                            "Permissões do aplicativo",
                            color = Color(0xFFB9A5FF)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        "Sobre o aplicativo",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Clima Expressive • Versão 1.0",
                        color = Color.LightGray,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = { open.value = false }
                ) {
                    Text("Fechar", color = Color(0xFFB9A5FF))
                }
            }
        )
    }
}
