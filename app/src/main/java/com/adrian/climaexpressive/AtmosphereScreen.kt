package com.adrian.climaexpressive

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.*

private val atWhite = Color(0xFFF2F5FF)
private val atMuted = Color(0xFFB0BBD0)
private val atBlue = Color(0xFF86AAFF)
private val atCard = Color(0xFF202E40)
private val scaleColors = listOf(
    Color(0xFF43DB6A), Color(0xFFE5E84A),
    Color(0xFFFFA43C), Color(0xFFFF4949),
    Color(0xFFBD48F5)
)

private fun number(obj: JSONObject?, key: String): Double? {
    if (obj == null || obj.isNull(key)) return null
    return obj.optDouble(key, Double.NaN).takeIf { it.isFinite() }
}

private fun fmt(v: Double?, decimals: Int = 0): String =
    if (v == null) "--" else String.format(Locale("pt", "BR"), "%.${decimals}f", v)

@Composable
private fun AtCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(25.dp)
    Column(
        modifier
            .background(atCard.copy(alpha = .92f), shape)
            .border(1.dp, Color(0xFF53647A), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun AtLabel(label: String) {
    Text(label, color = atWhite, fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold, maxLines = 1,
        overflow = TextOverflow.Ellipsis)
}

@Composable
private fun AtValue(value: String, unit: String = "") {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, color = atWhite, fontSize = 32.sp,
            fontWeight = FontWeight.Bold, maxLines = 1)
        if (unit.isNotEmpty()) {
            Text(" $unit", color = atMuted, fontSize = 15.sp,
                modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun AtScale(fraction: Float?, gradient: Boolean = true) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = tween(durationMillis = 650),
        label = "AtmosphereScale"
    )
    val displayedFraction = if (fraction == null) null else animatedFraction
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val y = size.height / 2
        val pad = 7.dp.toPx()
        val end = size.width - pad
        if (gradient) {
            drawLine(
                Brush.horizontalGradient(scaleColors),
                Offset(pad, y), Offset(end, y),
                strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round
            )
        } else {
            drawLine(Color(0xFF405066), Offset(pad, y), Offset(end, y),
                strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
            if (displayedFraction != null && displayedFraction > 0f)
                drawLine(atBlue, Offset(pad, y),
                    Offset(pad + (end-pad)*displayedFraction.coerceIn(0f,1f), y),
                    strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
        }
        if (gradient && displayedFraction != null) {
            val x = pad + (end-pad)*displayedFraction.coerceIn(0f,1f)
            drawCircle(atCard, 8.dp.toPx(), Offset(x,y))
            drawCircle(Color.White, 5.dp.toPx(), Offset(x,y))
        }
    }
}

@Composable
private fun AtDial(value: String, unit: String, fraction: Float) {
    Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width/2, size.height*.58f)
            val r = min(size.width*.39f, size.height*.49f)
            for (i in 0..36) {
                val a = Math.toRadians(150.0 + i*240.0/36)
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                val inner = r * .84f
                drawLine(
                    if (i/36f <= fraction) atBlue else Color(0xFF526176),
                    Offset(center.x+inner*dx, center.y+inner*dy),
                    Offset(center.x+r*dx, center.y+r*dy),
                    2.dp.toPx()
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = atWhite, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text(unit, color = atMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun AtCompass(degrees: Double?) {
    val animatedDegrees by animateFloatAsState(
        targetValue = degrees?.toFloat() ?: 0f,
        animationSpec = tween(durationMillis = 650),
        label = "WindDirection"
    )
    val angle = Math.toRadians(animatedDegrees.toDouble())
    Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width/2, size.height/2)
            val r = size.width*.35f
            for (i in 0 until 60) {
                val a = Math.toRadians(i*6.0)
                val x = cos(a).toFloat()
                val y = sin(a).toFloat()
                drawLine(Color(0xFF60728A),
                    Offset(c.x+r*x,c.y+r*y),
                    Offset(c.x+(r+4.dp.toPx())*x,c.y+(r+4.dp.toPx())*y),
                    1.5.dp.toPx())
            }
            drawCircle(Color(0xFF34465C), r*.68f, c)
            if (degrees != null) {
                val dx = sin(angle).toFloat()
                val dy = -cos(angle).toFloat()
                drawLine(atBlue,
                    Offset(c.x+dx*r*.68f,c.y+dy*r*.68f),
                    Offset(c.x+dx*r*.94f,c.y+dy*r*.94f),
                    3.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Text("N", Modifier.align(Alignment.TopCenter), color = atMuted, fontSize = 11.sp)
        Text("S", Modifier.align(Alignment.BottomCenter), color = atMuted, fontSize = 11.sp)
        Text("O", Modifier.align(Alignment.CenterStart), color = atMuted, fontSize = 11.sp)
        Text("L", Modifier.align(Alignment.CenterEnd), color = atMuted, fontSize = 11.sp)
        Text(if (degrees == null) "--" else "${degrees.toInt()}°",
            color = atWhite, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun AtmosphereScreen(
    data: JSONObject,
    air: JSONObject,
    city: String,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    val current = data.optJSONObject("current")
    val daily = data.optJSONObject("daily")
    val hourly = data.optJSONObject("hourly")

    fun day(key: String): Double? {
        val a = daily?.optJSONArray(key) ?: return null
        return if (a.length() > 0 && !a.isNull(0)) a.optDouble(0).takeIf { it.isFinite() } else null
    }

    fun sunTime(key: String): String {
        val a = daily?.optJSONArray(key) ?: return "--:--"
        return a.optString(0, "").substringAfter("T", "").take(5).ifEmpty { "--:--" }
    }

    val humidity = number(current, "relative_humidity_2m")
    val pressure = number(current, "pressure_msl")
    val wind = number(current, "wind_speed_10m")
    val gust = number(current, "wind_gusts_10m")
    val direction = number(current, "wind_direction_10m")
    val uv = day("uv_index_max")
    val rain = day("precipitation_sum")
    val rainProb = day("precipitation_probability_max")
    val aqi = number(air.optJSONObject("current"), "us_aqi")

    val aqiLabel = when {
        aqi == null -> "Sem dados"
        aqi <= 50 -> "Bom"
        aqi <= 100 -> "Moderado"
        aqi <= 150 -> "Insalubre p/ sensíveis"
        aqi <= 200 -> "Insalubre"
        aqi <= 300 -> "Muito insalubre"
        else -> "Perigoso"
    }

    val uvLabel = when {
        uv == null -> "--"
        uv < 3 -> "Baixo"
        uv < 6 -> "Moderado"
        uv < 8 -> "Alto"
        uv < 11 -> "Muito alto"
        else -> "Extremo"
    }

    val visibility = remember(data) {
        try {
            val times = hourly!!.getJSONArray("time")
            val values = hourly.getJSONArray("visibility")
            val now = LocalDateTime.now(ZoneId.of("America/Sao_Paulo"))
                .toString().take(13)
            val index = (0 until times.length()).firstOrNull {
                times.optString(it).startsWith(now)
            } ?: -1
            if (index >= 0 && !values.isNull(index))
                values.optDouble(index).takeIf { it.isFinite() }?.div(1000)
            else null
        } catch (_: Exception) { null }
    }

    Box(
        Modifier.fillMaxSize().zIndex(1f)
    ) {
        Column(
            Modifier.fillMaxSize()
                .padding(bottom = 90.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Atmosfera", color = atWhite, fontSize = 28.sp,
                        fontWeight = FontWeight.Bold)
                    Text(city, color = atMuted, fontSize = 14.sp)
                }
                IconButton(onClick = onRefresh, enabled = !loading) {
                    Icon(Icons.Default.Refresh, "Atualizar atmosfera", tint = atWhite)
                }
            }

            AtCard(Modifier.fillMaxWidth()) {
                AtLabel("♧  IQA · Qualidade do ar")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { AtValue(fmt(aqi)) }
                    Text(aqiLabel, color = atWhite, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold)
                }
                AtScale(aqi?.let { (it/300).toFloat() })
                Text("Índice de qualidade do ar (US AQI)", color = atMuted, fontSize = 12.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AtCard(Modifier.weight(1f).height(210.dp)) {
                    AtLabel("◈  Umidade")
                    Spacer(Modifier.weight(1f))
                    AtValue(fmt(humidity), "%")
                    AtScale(humidity?.let { (it/100).toFloat() }, false)
                    Text("Umidade relativa", color = atMuted, fontSize = 13.sp)
                }
                AtCard(Modifier.weight(1f).height(210.dp)) {
                    AtLabel("◉  Pressão")
                    AtDial(fmt(pressure), "hPa",
                        pressure?.let { ((it-950)/100).toFloat().coerceIn(0f,1f) } ?: 0f)
                    Text("Atmosférica", color = atMuted, fontSize = 13.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AtCard(Modifier.weight(1f).height(210.dp)) {
                    AtLabel("☂  Chuva")
                    Spacer(Modifier.weight(1f))
                    AtValue(fmt(rain, 1), "mm")
                    Text("${fmt(rainProb)}% de chance hoje", color = atMuted, fontSize = 13.sp)
                }
                AtCard(Modifier.weight(1f).height(210.dp)) {
                    AtLabel("☀  Índice UV")
                    Spacer(Modifier.weight(1f))
                    AtValue(fmt(uv, 1))
                    Text(uvLabel, color = atWhite,
                        fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    AtScale(uv?.let { (it/11).toFloat() })
                    Text("Máximo hoje", color = atMuted, fontSize = 13.sp)
                }
            }

            AtCard(Modifier.fillMaxWidth()) {
                AtLabel("≋  Vento")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AtValue(fmt(wind), "km/h")
                        Text("Rajadas: ${fmt(gust)} km/h", color = atMuted, fontSize = 14.sp)
                        val dirs = listOf("N","NE","L","SE","S","SO","O","NO")
                        val dir = direction?.let { dirs[((it/45 + .5).toInt()) % 8] } ?: "--"
                        Text("Direção: $dir", color = atMuted, fontSize = 14.sp)
                    }
                    AtCompass(direction)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AtCard(Modifier.weight(1f)) {
                    AtLabel("☀  Nascer do sol")
                    AtValue(sunTime("sunrise"))
                }
                AtCard(Modifier.weight(1f)) {
                    AtLabel("◉  Pôr do sol")
                    AtValue(sunTime("sunset"))
                }
            }

            AtCard(Modifier.fillMaxWidth()) {
                AtLabel("◉  Visibilidade")
                AtValue(fmt(visibility, 1), "km")
            }
        }
    }
}
