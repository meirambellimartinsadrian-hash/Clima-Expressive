package com.adrian.climaexpressive

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

private val cWhite = Color(0xFFF2F6FF)
private val cMuted = Color(0xFFB2C2D2)
private val cSun = Color(0xFFFFB17D)
private val cBlue = Color(0xFF87B9FF)

private fun cNum(obj: JSONObject?, key: String): Double? {
    if (obj == null || obj.isNull(key)) return null
    return obj.optDouble(key, Double.NaN).takeIf { it.isFinite() }
}

private fun cFmt(n: Double?, digits: Int = 0): String =
    if (n == null) "--" else
        String.format(Locale("pt", "BR"), "%.${digits}f", n)

@Composable
private fun CCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .background(Color(0xFF202F3D), shape)
            .border(1.dp, Color(0xFF526476), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun CLabel(text: String) {
    Text(text, color = cWhite, fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SolarArc(progress: Float?) {
    val animated by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(900),
        label = "solarProgress"
    )
    Canvas(Modifier.fillMaxWidth().height(105.dp)) {
        val left = 8.dp.toPx()
        val right = size.width - left
        val base = size.height * .82f
        val h = size.height * .65f

        fun point(t: Float): Offset {
            return Offset(
                left + (right-left)*t,
                base - sin(Math.PI*t).toFloat()*h
            )
        }

        drawLine(
            Color(0xFF637585),
            Offset(left, base), Offset(right, base),
            1.dp.toPx()
        )

        val track = Path()
        for (i in 0..100) {
            val p = point(i/100f)
            if (i == 0) track.moveTo(p.x,p.y)
            else track.lineTo(p.x,p.y)
        }
        drawPath(track, Color(0xFF536574),
            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))

        if (progress != null) {
            val t = animated.coerceIn(0f,1f)
            val path = Path()
            val p0 = point(0f)
            path.moveTo(p0.x,p0.y)
            for (i in 1..100) {
                val f = i/100f
                if (f >= t) break
                val p = point(f)
                path.lineTo(p.x,p.y)
            }
            val p = point(t)
            path.lineTo(p.x,p.y)
            drawPath(path, cSun,
                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(cSun.copy(alpha = .22f), 10.dp.toPx(), p)
            drawCircle(cSun, 6.dp.toPx(), p)
        }
    }
}

@Composable
private fun ActivityCard(
    name: String,
    label: String,
    score: Float?,
    note: String
) {
    CCard(Modifier.fillMaxWidth()) {
        CLabel(name)
        Text(label, color = cWhite, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val y = size.height/2
            val pad = 8.dp.toPx()
            val end = size.width-pad
            drawLine(
                Brush.horizontalGradient(listOf(
                    Color(0xFFEF5965), Color(0xFFF2C65A),
                    Color(0xFF68D49B), Color(0xFF55BFFF)
                )),
                Offset(pad,y), Offset(end,y),
                strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round
            )
            if (score != null) {
                val p = Offset(pad+(end-pad)*score.coerceIn(0f,1f),y)
                drawCircle(Color(0xFF202F3D), 9.dp.toPx(), p)
                drawCircle(cWhite, 5.dp.toPx(), p)
            }
        }
        Text(note, color = cMuted, fontSize = 13.sp)
    }
}

@Composable
fun ConditionsScreen(
    data: JSONObject,
    air: JSONObject,
    city: String,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    val daily = data.optJSONObject("daily")
    val current = data.optJSONObject("current")
    val hourly = data.optJSONObject("hourly")
    val zone = ZoneId.of("America/Sao_Paulo")

    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now(zone)
            kotlinx.coroutines.delay(60000)
        }
    }

    fun sunTime(key: String): LocalDateTime? {
        return try {
            val raw = daily?.optJSONArray(key)?.optString(0)
            if (raw.isNullOrBlank()) null else LocalDateTime.parse(raw)
        } catch (_: Exception) { null }
    }

    val sunrise = sunTime("sunrise")
    val sunset = sunTime("sunset")
    val clock = now.toLocalDateTime()
    val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    val riseText = sunrise?.format(timeFormat) ?: "--:--"
    val setText = sunset?.format(timeFormat) ?: "--:--"

    val progress = if (sunrise != null && sunset != null &&
        sunset.isAfter(sunrise)) {
        val total = Duration.between(sunrise,sunset).seconds.toFloat()
        val elapsed = Duration.between(sunrise,clock).seconds.toFloat()
        (elapsed/total).coerceIn(0f,1f)
    } else null

    val next = when {
        sunrise == null || sunset == null -> "Sem dados solares"
        clock.isBefore(sunrise) -> "Até o nascer do sol"
        clock.isBefore(sunset) -> "Até o pôr do sol"
        else -> "Período noturno"
    }

    val event = when {
        sunrise == null || sunset == null -> null
        clock.isBefore(sunrise) -> sunrise
        clock.isBefore(sunset) -> sunset
        else -> null
    }

    val remaining = event?.let {
        val minutes = Duration.between(clock,it).toMinutes().coerceAtLeast(0)
        "${minutes/60}h ${minutes%60}min"
    }

    val visibility = try {
        val times = hourly?.optJSONArray("time")
        val values = hourly?.optJSONArray("visibility")
        val hour = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH"))
        val i = if (times == null) -1 else
            (0 until times.length()).firstOrNull {
                times.optString(it).startsWith(hour)
            } ?: -1
        if (i >= 0 && values != null && !values.isNull(i))
            values.optDouble(i).takeIf { it.isFinite() }?.div(1000)
        else null
    } catch (_: Exception) { null }

    val temp = cNum(current,"temperature_2m")
    val feels = cNum(current,"apparent_temperature")
    val wind = cNum(current,"wind_speed_10m")
    val rain = cNum(current,"precipitation")
    val aqi = cNum(air.optJSONObject("current"),"us_aqi")

    val aqiLabel = when {
        aqi == null -> "Sem dados"
        aqi <= 50 -> "Bom"
        aqi <= 100 -> "Moderado"
        aqi <= 150 -> "Insalubre para sensíveis"
        aqi <= 200 -> "Insalubre"
        aqi <= 300 -> "Muito insalubre"
        else -> "Perigoso"
    }

    val score = if (temp == null || feels == null ||
        wind == null || rain == null || aqi == null) null
    else {
        var v = 1f
        if (feels > 30) v -= .30f
        if (feels > 35) v -= .25f
        if (feels < 12) v -= .20f
        if (wind > 25) v -= .20f
        if (rain > 0) v -= .25f
        if (aqi > 100) v -= .30f
        if (aqi > 150) v -= .25f
        v.coerceIn(0f,1f)
    }

    fun rating(v: Float?): String = when {
        v == null -> "Sem dados"
        v >= .8f -> "Favorável"
        v >= .6f -> "Moderado"
        v >= .4f -> "Desfavorável"
        else -> "Ruim"
    }

    val jd = now.toInstant().toEpochMilli()/86400000.0 + 2440587.5
    val phase = (((jd - 2451550.1)/29.530588853)%1 + 1)%1
    val moonName = when {
        phase < .0625 || phase >= .9375 -> "Lua nova"
        phase < .1875 -> "Crescente"
        phase < .3125 -> "Quarto crescente"
        phase < .4375 -> "Gibosa crescente"
        phase < .5625 -> "Lua cheia"
        phase < .6875 -> "Gibosa minguante"
        phase < .8125 -> "Quarto minguante"
        else -> "Minguante"
    }
    val illumination = (1-cos(2*Math.PI*phase))/2*100

    Box(
        Modifier.fillMaxSize().zIndex(1f)
    ) {
        Column(
            Modifier.fillMaxSize().padding(bottom = 90.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Condições", color = cWhite, fontSize = 28.sp,
                        fontWeight = FontWeight.Bold)
                    Text(city, color = cMuted, fontSize = 14.sp)
                }
                IconButton(onClick = onRefresh, enabled = !loading) {
                    Icon(Icons.Default.Refresh, "Atualizar condições",
                        tint = cWhite)
                }
            }

            CCard(Modifier.fillMaxWidth()) {
                CLabel("☀  Trajetória solar")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nascer do sol", color = cMuted, fontSize = 13.sp)
                        Text(riseText, color = cWhite, fontSize = 27.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Pôr do sol", color = cMuted, fontSize = 13.sp)
                        Text(setText, color = cWhite, fontSize = 27.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
                SolarArc(progress)
                Text(if (remaining != null) "$next: $remaining" else next,
                    color = cSun, fontSize = 14.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CCard(Modifier.weight(1f)) {
                    CLabel("◉  Visibilidade")
                    Text("${cFmt(visibility,1)} km", color = cWhite,
                        fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Distância estimada", color = cMuted, fontSize = 12.sp)
                }
                CCard(Modifier.weight(1f)) {
                    CLabel("≋  Ar")
                    Text(cFmt(aqi), color = cWhite, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold)
                    Text(aqiLabel, color = cMuted, fontSize = 13.sp)
                }
            }

            CCard(Modifier.fillMaxWidth()) {
                CLabel("☾  Fase lunar")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(moonName, color = cWhite, fontSize = 23.sp,
                            fontWeight = FontWeight.Bold)
                        Text("${illumination.toInt()}% iluminada",
                            color = cMuted, fontSize = 14.sp)
                        Text("Fase estimada", color = cMuted, fontSize = 12.sp)
                    }
                    Canvas(Modifier.size(68.dp)) {
                        val center = Offset(size.width/2,size.height/2)
                        val r = size.width*.45f
                        drawCircle(Color(0xFF435267), r, center)
                        val light = (illumination/100).toFloat()
                        if (light > .02f) {
                            drawCircle(Color(0xFFDCE4EE), r, center)
                            val shadow = (1-light)*2*r
                            val sign = if (phase < .5) -1 else 1
                            drawCircle(Color(0xFF435267), r*.98f,
                                Offset(center.x+sign*shadow,center.y))
                        }
                    }
                }
            }

            ActivityCard("🏃  Corrida e caminhada", rating(score), score,
                "Estimativa por sensação térmica, vento, chuva e IQA.")

            val cycling = score?.let {
                (it - if (wind != null && wind > 20) .15f else 0f)
                    .coerceIn(0f,1f)
            }
            ActivityCard("🚴  Ciclismo", rating(cycling), cycling,
                "Estimativa meteorológica; não considera o trajeto ou alertas locais.")

            CCard(Modifier.fillMaxWidth()) {
                CLabel("ⓘ  Sobre os indicadores")
                Text("As avaliações são estimativas, não garantias de segurança. Confira os alertas meteorológicos antes de sair.",
                    color = cMuted, fontSize = 13.sp)
            }
        }
    }
}
