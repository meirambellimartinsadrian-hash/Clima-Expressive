package com.adrian.climaexpressive

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val homeWhite = Color(0xFFF5F7FA)
private val homeMuted = Color(0xFFBAC8D4)
private val homeCard = Color(0xCC182A38)
private val homeBorder = Color(0xFF526878)

private fun homeIcon(code: Int, night: Boolean): String = when (code) {
    0 -> if (night) "🌙" else "☀️"
    1, 2 -> if (night) "🌙" else "🌤️"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..57 -> "🌦️"
    in 61..67, in 80..82 -> "🌧️"
    in 71..77, 85, 86 -> "🌨️"
    in 95..99 -> "⛈️"
    else -> "☁️"
}

@Composable
private fun HomePanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(25.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(homeCard, shape)
            .border(1.dp, homeBorder, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun ExpressiveHome(
    data: JSONObject,
    city: String,
    temperature: String,
    feels: String,
    description: String,
    weatherCode: Int,
    loading: Boolean,
    onRefresh: () -> Unit,
    onLocation: () -> Unit,
    onRadar: () -> Unit
) {
    val unit = climaSettingString("unit", "°C")
    val daily = data.optJSONObject("daily")
    val hourly = data.optJSONObject("hourly")
    val current = data.optJSONObject("current")

    val locale = Locale("pt", "BR")

    fun dailyValue(key: String, index: Int = 0): String {
        val arr = daily?.optJSONArray(key) ?: return "--"
        if (index >= arr.length() || arr.isNull(index)) return "--"
        val value = arr.optDouble(index, Double.NaN)
        return if (!value.isFinite()) "--"
        else if (key.startsWith("temperature_"))
            climaDegrees(value.toString(), unit)
        else value.toInt().toString()
    }

    val today = remember {
        LocalDate.now().format(
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", locale)
        ).replaceFirstChar { it.titlecase(locale) }
    }

    val hourTimes = hourly?.optJSONArray("time")
    val hourTemps = hourly?.optJSONArray("temperature_2m")
    val hourRain = hourly?.optJSONArray("precipitation_probability")
    val hourCodes = hourly?.optJSONArray("weather_code")
    val currentTime = current?.optString("time", "")?.take(13) ?: ""

    val firstHour = if (hourTimes != null && currentTime.isNotEmpty()) {
        (0 until hourTimes.length()).firstOrNull {
            hourTimes.optString(it).startsWith(currentTime)
        } ?: 0
    } else 0

    val count = if (hourTimes != null)
        minOf(24, (hourTimes.length() - firstHour).coerceAtLeast(0))
        else 0

    val temps = (0 until count).map { n ->
        hourTemps?.optDouble(firstHour + n, Double.NaN)
            ?.takeIf { it.isFinite() }?.toInt() ?: 0
    }
    val low = temps.minOrNull() ?: 0
    val high = temps.maxOrNull() ?: 1

    Column(
        Modifier.fillMaxSize().zIndex(1f)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF252B40),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Cloud, null,
                            tint = Color(0xFFB9A5FF),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(Modifier.weight(1f)) {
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
                    onClick = onLocation,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.MyLocation, "Localização",
                        tint = Color(0xFFB9A5FF),
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !loading,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Refresh, "Atualizar",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                ExpressiveSettingsPageButton()
            }
        }

        Column(
            Modifier.padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                Modifier.clickable { onLocation() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LocationOn, "Localização",
                    tint = homeMuted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Localização atual", color = homeMuted, fontSize = 13.sp)
            }

            Row(
                Modifier.clickable { onLocation() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(city, color = homeWhite, fontSize = 23.sp,
                    fontWeight = FontWeight.Medium)
                Icon(Icons.Default.ChevronRight, null, tint = homeWhite)
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = homeIcon(
                            weatherCode,
                            (current?.optInt("is_day", 1) ?: 1) == 0
                        ),
                        fontSize = 48.sp,
                        lineHeight = 56.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${climaDegrees(temperature, unit)}$unit",
                fontSize = 76.sp,
                lineHeight = 84.sp,
                fontWeight = FontWeight.Medium,
                style = LocalTextStyle.current.copy(
                    brush = Brush.verticalGradient(
                        listOf(Color.White, Color(0xFFB7C6D3))
                    )
                )
            )

                }
                NimbusMascot(
                    weatherCode = weatherCode,
                    night = (current?.optInt("is_day", 1) ?: 1) == 0,
                    windy = (current?.optDouble("wind_speed_10m", 0.0) ?: 0.0) >= 40.0,
                    sunset = run {
                        val sunsetTime = daily?.optJSONArray("sunset")?.optString(0, "") ?: ""
                        val weatherTime = current?.optString("time", "") ?: ""
                        try {
                            val end = java.time.LocalDateTime.parse(sunsetTime)
                            val now = java.time.LocalDateTime.parse(weatherTime)
                            !now.isBefore(end.minusMinutes(30)) &&
                                !now.isAfter(end.plusMinutes(10))
                        } catch (e: Exception) {
                            false
                        }
                    }
                )
            }

            Text(description, color = homeWhite, fontSize = 22.sp,
                fontWeight = FontWeight.Bold)

            Text(
                "${dailyValue("temperature_2m_min")}°–" +
                "${dailyValue("temperature_2m_max")}°  Sensação ${climaDegrees(feels, unit)}°",
                color = homeWhite, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }


        // SOLAR_TIMES_HOME
        val solarRise = daily?.optJSONArray("sunrise")
            ?.optString(0, "")?.substringAfter("T")
            ?.take(5)?.takeIf { it.length == 5 } ?: "--:--"

        val solarSet = daily?.optJSONArray("sunset")
            ?.optString(0, "")?.substringAfter("T")
            ?.take(5)?.takeIf { it.length == 5 } ?: "--:--"

        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement =
                androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            listOf(
                Triple("Nascer do sol", solarRise, Color(0xFFFFD080)),
                Triple("Pôr do sol", solarSet, Color(0xFFFFA477))
            ).forEach { item ->
                androidx.compose.material3.Surface(
                    modifier = Modifier.weight(1f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                    color = Color(0xFF253345).copy(alpha = 0.88f)
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = item.first,
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp
                        )
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.height(6.dp)
                        )
                        androidx.compose.material3.Text(
                            text = item.second,
                            color = item.third,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        HomePanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(homeIcon(weatherCode, false), fontSize = 26.sp)
                Spacer(Modifier.width(10.dp))
                Text("Clima de hoje", color = homeWhite,
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(description, color = homeMuted, fontSize = 15.sp)
            Text(
                "Chance de chuva: ${dailyValue("precipitation_probability_max")}%",
                color = homeMuted, fontSize = 14.sp
            )
        }

        HomePanel {
            Text(today, color = homeWhite, fontSize = 18.sp,
                fontWeight = FontWeight.Bold)
            Text("Previsão por hora", color = homeMuted, fontSize = 13.sp)

            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                for (n in 0 until count) {
                    val index = firstHour + n
                    val time = hourTimes?.optString(index, "")
                        ?.substringAfter("T")?.take(5) ?: "--"
                    val code = hourCodes?.optInt(index, weatherCode) ?: weatherCode
                    val rain = hourRain?.optInt(index, 0) ?: 0
                    val h = time.take(2).toIntOrNull() ?: 12
                    val temp = temps[n]

                    Column(
                        Modifier.width(58.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(time, color = homeWhite, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(homeIcon(code, h < 6 || h >= 19), fontSize = 23.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("${climaDegrees(temp.toString(), unit)}°", color = homeWhite, fontSize = 19.sp)
                        Canvas(Modifier.fillMaxWidth().height(42.dp)) {
                            fun y(t: Int): Float {
                                val range = (high - low).coerceAtLeast(1)
                                return size.height * (
                                    .78f - .56f * (t - low).toFloat() / range
                                )
                            }
                            val mid = Offset(size.width / 2, y(temp))
                            val prev = temps.getOrNull(n - 1)
                            val next = temps.getOrNull(n + 1)
                            if (prev != null) drawLine(
                                homeMuted.copy(alpha = .65f),
                                Offset(0f, (y(prev) + mid.y) / 2), mid,
                                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
                            )
                            if (next != null) drawLine(
                                homeMuted.copy(alpha = .65f),
                                mid, Offset(size.width, (y(next) + mid.y) / 2),
                                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
                            )
                            drawCircle(homeWhite, 3.dp.toPx(), mid)
                        }
                        Text("💧$rain%", color = homeMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        HomePanel {
            Text("Previsão para 7 dias", color = homeWhite,
                fontSize = 19.sp, fontWeight = FontWeight.Bold)

            val dates = daily?.optJSONArray("time")
            val codes = daily?.optJSONArray("weather_code")
            val daysCount = minOf(7, dates?.length() ?: 0)

            for (i in 0 until daysCount) {
                val date = try {
                    LocalDate.parse(dates!!.optString(i))
                        .format(DateTimeFormatter.ofPattern("EEE, dd/MM", locale))
                } catch (_: Exception) { "--" }

                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(date, Modifier.weight(1f), color = homeWhite, fontSize = 15.sp)
                    Text(homeIcon(codes?.optInt(i, 3) ?: 3, false), fontSize = 20.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("${dailyValue("temperature_2m_min", i)}°",
                        color = homeMuted, fontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("${dailyValue("temperature_2m_max", i)}°",
                        color = homeWhite, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                }
                if (i < daysCount - 1)
                    HorizontalDivider(color = homeBorder.copy(alpha = .5f))
            }
        }

        Text(
            "Clima Expressive",
            Modifier.align(Alignment.CenterHorizontally),
            color = homeMuted, fontSize = 13.sp
        )
    }
}



@Composable
fun ExpressiveSettingsPageButton() {
    var open by remember { mutableStateOf(false) }

    IconButton(
        onClick = { open = true },
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            Icons.Default.Settings,
            contentDescription = "Configurações",
            tint = Color(0xFFB9A5FF),
            modifier = Modifier.size(22.dp)
        )
    }

    if (open) {
        ExpressiveSettingsPage(onBack = { open = false })
    }
}

@Composable
private fun ExpressiveSettingsPage(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("clima_settings", 0)
    }

    val accent = Color(0xFFB9A5FF)
    val panel = Color(0xFF222A40)
    val muted = Color(0xFFBAC8D4)

    var autoLocation by remember {
        mutableStateOf(prefs.getBoolean("auto_location", true))
    }
    var unit by remember {
        mutableStateOf(prefs.getString("unit", "°C") ?: "°C")
    }
    var frequency by remember {
        mutableStateOf(prefs.getString("frequency", "3 horas") ?: "3 horas")
    }
    var notifications by remember {
        mutableStateOf(prefs.getBoolean("notifications", false))
    }
    var animations by remember {
        mutableStateOf(prefs.getBoolean("animations", true))
    }

    var nimbusEnabled by remember {
        mutableStateOf(prefs.getBoolean("nimbus_enabled", true))
    }

    var choice by remember { mutableStateOf("") }

    val demoOptions = listOf(
        "Automático",
        "☀️ Ensolarado",
        "🌤️ Parcialmente nublado",
        "☁️ Nublado",
        "🌧️ Chuvoso",
        "⛈️ Tempestade",
        "🌅 Pôr do sol",
        "🌙 Noite",
        "🌙☁️ Noite nublada"
    )

    var demoMode by remember {
        mutableIntStateOf(prefs.getInt("nimbus_demo_mode", 0).coerceIn(0, 8))
    }
    var demoDialog by remember { mutableStateOf(false) }


    val metrics = listOf(
        "Umidade", "Chuva", "Vento",
        "Índice UV", "Pressão atmosférica"
    )

    val enabledMetrics = remember {
        mutableStateMapOf<String, Boolean>().apply {
            metrics.forEach {
                put(it, prefs.getBoolean("metric_$it", true))
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onBack,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            Modifier.fillMaxSize()
                .background(Color(0xFF10131E))
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.ArrowBack,
                        "Voltar",
                        tint = Color.White
                    )
                }
            }

            Text(
                "Clima",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )

            Text("Configurações", color = accent, fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF493D80)
            ) {
                Row(
                    Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MyLocation, null, tint = accent)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Localização atual",
                        Modifier.weight(1f),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = autoLocation,
                        onCheckedChange = {
                            autoLocation = it
                            prefs.edit().putBoolean("auto_location", it).apply()
                        }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = panel
            ) {
                Column {
                    SettingsEntry(
                        "Unidades do clima",
                        if (unit == "°C") "Métricas (°C)" else "Fahrenheit (°F)",
                        accent, muted
                    ) { choice = "unit" }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsEntry(
                        "Frequência de atualização",
                        frequency, accent, muted
                    ) { choice = "frequency" }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsSwitch(
                        "Notificações sobre o clima",
                        "Preferência de avisos meteorológicos",
                        notifications, muted
                    ) {
                        notifications = it
                        prefs.edit().putBoolean("notifications", it).apply()
                    }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsEntry(
                        "Condições atuais",
                        "Escolher informações meteorológicas",
                        accent, muted
                    ) { choice = "metrics" }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsSwitch(
                        "Mascote Nimbus",
                        "Expressões e acessórios conforme o clima",
                        nimbusEnabled, muted
                    ) {
                        nimbusEnabled = it
                        prefs.edit().putBoolean("nimbus_enabled", it).apply()
                    }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsEntry(
                        "Modo demonstração do Nimbus",
                        demoOptions[demoMode],
                        accent, muted
                    ) { demoDialog = true }

                    HorizontalDivider(color = Color(0xFF394358))

                    SettingsSwitch(
                        "Animações meteorológicas",
                        "Efeitos visuais do aplicativo",
                        animations, muted
                    ) {
                        animations = it
                        prefs.edit().putBoolean("animations", it).apply()
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                "Clima Expressive • Versão 1.0",
                color = muted,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(24.dp))
        }

        if (demoDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { demoDialog = false },
                containerColor = panel,
                shape = RoundedCornerShape(26.dp),
                title = {
                    Text("Demonstração do Nimbus", color = Color.White)
                },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            "Escolha uma aparência para o mascote.",
                            color = muted,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        
// NIMBUS_PREVIEW_INTERATIVO

Column(
    modifier = Modifier.fillMaxWidth()
        .background(
            Color(0xFF20283B),
            RoundedCornerShape(20.dp)
        )
        .padding(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Text(
        "Prévia do Nimbus",
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp
    )

    if (demoMode != 0) {
        NimbusMascot(
            weatherCode = 0,
            night = false,
            windy = false
        )
    } else {
        Text(
            "Clima automático",
            color = Color(0xFFB9A5FF),
            modifier = Modifier.padding(16.dp)
        )
    }

    Text(
        demoOptions[demoMode],
        color = Color(0xFFB9A5FF),
        fontSize = 14.sp
    )

    TextButton(
        onClick = {
            demoMode = 0
            prefs.edit()
                .putInt("nimbus_demo_mode", 0)
                .apply()
        }
    ) {
        Text("Voltar ao clima real", color = accent)
    }
}

Spacer(Modifier.height(12.dp))

demoOptions.forEachIndexed { index, option ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        demoMode = index
                                        prefs.edit()
                                            .putInt("nimbus_demo_mode", index)
                                            .apply()
                                        // Mantém a prévia aberta
                                    }
                                    .padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = demoMode == index,
                                    onClick = null
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(option, color = Color.White)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { demoDialog = false }) {
                        Text("Fechar", color = accent)
                    }
                }
            )
        }

        if (choice.isNotEmpty()) {
            val title = when (choice) {
                "unit" -> "Unidades do clima"
                "frequency" -> "Frequência de atualização"
                else -> "Condições atuais"
            }

            androidx.compose.material3.AlertDialog(
                onDismissRequest = { choice = "" },
                containerColor = panel,
                shape = RoundedCornerShape(26.dp),
                title = { Text(title, color = Color.White) },
                text = {
                    Column {
                        if (choice == "metrics") {
                            metrics.forEach { metric ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = enabledMetrics[metric] == true,
                                        onCheckedChange = {
                                            enabledMetrics[metric] = it
                                            prefs.edit()
                                                .putBoolean("metric_$metric", it)
                                                .apply()
                                        }
                                    )
                                    Text(metric, color = Color.White)
                                }
                            }
                        } else {
                            val options = if (choice == "unit")
                                listOf("°C", "°F")
                            else listOf("1 hora", "3 horas", "6 horas", "12 horas")

                            options.forEach { option ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            if (choice == "unit") {
                                                unit = option
                                                prefs.edit().putString("unit", option).apply()
                                            } else {
                                                frequency = option
                                                prefs.edit().putString("frequency", option).apply()
                                            }
                                            choice = ""
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = option == if (choice == "unit") unit else frequency,
                                        onClick = null
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(option, color = Color.White)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { choice = "" }) {
                        Text("Concluir", color = accent)
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsEntry(
    title: String,
    subtitle: String,
    accent: Color,
    muted: Color,
    onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(20.dp)
    ) {
        Text(title, color = Color.White, fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = muted, fontSize = 14.sp)
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    muted: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = muted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
