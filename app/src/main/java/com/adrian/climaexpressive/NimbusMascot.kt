package com.adrian.climaexpressive

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI

@Composable
fun nimbusPreference(key: String, default: Boolean): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("clima_settings", Context.MODE_PRIVATE)
    }

    var value by remember(prefs, key) {
        mutableStateOf(prefs.getBoolean(key, default))
    }

    DisposableEffect(prefs, key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { p, k ->
                if (k == key || k == null) {
                    value = p.getBoolean(key, default)
                }
            }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return value
}

@Composable
fun NimbusMascot(
    weatherCode: Int,
    night: Boolean,
    windy: Boolean,
    sunset: Boolean = false
) {
    val enabled = nimbusPreference("nimbus_enabled", true)
    val animated = nimbusPreference("animations", true)

    if (!enabled) return

    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("clima_settings", Context.MODE_PRIVATE)
    }

    var demoMode by remember(prefs) {
        mutableIntStateOf(prefs.getInt("nimbus_demo_mode", 0))
    }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "nimbus_demo_mode" || key == null) {
                demoMode = p.getInt("nimbus_demo_mode", 0)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val displayCode = when (demoMode) {
        1, 6, 7 -> 0
        2, 8 -> 2
        3 -> 3
        4 -> 61
        5 -> 95
        else -> weatherCode
    }

    val displayNight = when (demoMode) {
        7, 8 -> true
        in 1..6 -> false
        else -> night
    }

    val displaySunset = if (demoMode == 0) sunset else demoMode == 6
    val displayWindy = if (demoMode == 0) windy else false


    val storm = displayCode in 95..99
    val snow = displayCode in 71..77 ||
        displayCode == 85 || displayCode == 86
    val rain = displayCode in 51..67 || displayCode in 80..82
    val clear = displayCode == 0
    val partly = displayCode in 1..2
    val dusk = displaySunset && !displayNight && !storm && !rain && !snow &&
        (clear || partly)

    val message = when {
        storm -> "Nimbus: tempestade"
        snow -> "Nimbus: neve"
        rain -> "Nimbus: chuva"
        dusk -> "Nimbus: por do sol"
        displayNight && clear -> "Nimbus: lua"
        displayNight -> "Nimbus: nuvem com lua"
        clear -> "Nimbus: sol"
        partly -> "Nimbus: sol entre nuvens"
        else -> "Nimbus: nublado"
    }

    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "Nimbus")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "Movimento meteorologico"
        )
        value
    } else 0f

    val angle = phase * 2f * PI.toFloat()
    val bob = if (animated) sin(angle) * 3f else 0f
    val ink = Color(0xFF263047)
    val gold = Color(0xFFFFC94D)
    val orange = Color(0xFFFF873D)

    Canvas(
        Modifier.size(120.dp, 94.dp)
            .semantics { contentDescription = message }
    ) {
        withTransform({
            scale(size.width / 160f, size.height / 125f, Offset.Zero)
        }) {
            drawOval(
                Color.Black.copy(alpha = 0.18f),
                Offset(24f, 112f), Size(112f, 8f)
            )

            withTransform({ translate(0f, bob) }) {

                fun face(cx: Float, cy: Float, light: Boolean = false) {
                    val color = if (light) Color.White else ink

                    for (x in listOf(cx - 19f, cx + 19f)) {
                        val blinking = animated && phase >= 0.88f && phase < 0.94f
                        if (blinking) {
                            drawArc(
                                color, 0f, 180f, false,
                                Offset(x - 7f, cy - 2f), Size(14f, 7f),
                                style = Stroke(3f, cap = StrokeCap.Round)
                            )
                        } else {
                            drawOval(
                                color, Offset(x - 7f, cy - 9f),
                                Size(14f, 19f)
                            )
                            drawCircle(
                                if (light) ink else Color.White,
                                3f, Offset(x - 2f, cy - 4f)
                            )
                        }
                    }

                    drawOval(
                        Color(0xFFFFA5B8),
                        Offset(cx - 35f, cy + 9f), Size(12f, 7f)
                    )
                    drawOval(
                        Color(0xFFFFA5B8),
                        Offset(cx + 23f, cy + 9f), Size(12f, 7f)
                    )

                    drawArc(
                        color, 0f, 180f, false,
                        Offset(cx - 10f, cy + 7f), Size(20f, 12f),
                        style = Stroke(3f, cap = StrokeCap.Round)
                    )
                }

                fun sun(cx: Float, cy: Float, r: Float) {
                    for (i in 0 until 12) {
                        val a = i * PI.toFloat() / 6f + angle / 12f
                        drawLine(
                            gold,
                            Offset(cx + cos(a) * (r + 5f),
                                cy + sin(a) * (r + 5f)),
                            Offset(cx + cos(a) * (r + 14f),
                                cy + sin(a) * (r + 14f)),
                            4f, cap = StrokeCap.Round
                        )
                    }

                    drawCircle(
                        Brush.verticalGradient(
                            listOf(Color(0xFFFFE879), orange),
                            cy - r, cy + r
                        ),
                        r, Offset(cx, cy)
                    )
                }

                fun star(x: Float, y: Float, r: Float) {
                    val p = Path().apply {
                        moveTo(x, y - r)
                        lineTo(x + r * .3f, y - r * .3f)
                        lineTo(x + r, y)
                        lineTo(x + r * .3f, y + r * .3f)
                        lineTo(x, y + r)
                        lineTo(x - r * .3f, y + r * .3f)
                        lineTo(x - r, y)
                        lineTo(x - r * .3f, y - r * .3f)
                        close()
                    }
                    drawPath(p, Color(0xFFFFE6A1))
                }

                fun moon(cx: Float, cy: Float, r: Float) {
                    val p = Path().apply {
                        moveTo(cx + r * .35f, cy - r * .9f)
                        cubicTo(
                            cx - r * 1.4f, cy - r * .9f,
                            cx - r * 1.4f, cy + r * 1.2f,
                            cx + r * .55f, cy + r * .85f
                        )
                        cubicTo(
                            cx - r * .25f, cy + r * .7f,
                            cx - r * .35f, cy - r * .35f,
                            cx + r * .35f, cy - r * .9f
                        )
                        close()
                    }

                    drawPath(
                        p,
                        Brush.verticalGradient(
                            listOf(Color.White, Color(0xFFADB9F5)),
                            cy - r, cy + r
                        )
                    )
                }

                if (clear && !displayNight && !dusk) {
                    sun(80f, 57f, 36f)
                    face(80f, 53f)

                } else if (clear && displayNight) {
                    moon(80f, 57f, 43f)
                    drawOval(ink, Offset(48f, 49f), Size(8f, 12f))
                    drawArc(
                        ink, 0f, 180f, false,
                        Offset(46f, 64f), Size(16f, 10f),
                        style = Stroke(3f, cap = StrokeCap.Round)
                    )
                    star(119f, 27f, 10f)
                    star(136f, 57f, 7f)
                    star(109f, 82f, 5f)

                } else if (dusk && clear) {
                    drawArc(
                        Brush.verticalGradient(
                            listOf(Color(0xFFFFDC70), Color(0xFFFF704D)),
                            28f, 78f
                        ),
                        180f, 180f, true,
                        Offset(37f, 35f), Size(86f, 86f)
                    )

                    drawRoundRect(
                        Color(0xFFE97991),
                        Offset(20f, 79f), Size(120f, 19f),
                        CornerRadius(9f)
                    )

                    drawLine(
                        Color(0xFFFFC6A0),
                        Offset(14f, 78f), Offset(146f, 78f),
                        4f, cap = StrokeCap.Round
                    )

                    drawLine(
                        Color(0xFFFFB6A0),
                        Offset(48f, 106f), Offset(112f, 106f),
                        3f, cap = StrokeCap.Round
                    )

                    for (x in listOf(66f, 94f)) {
                        drawCircle(ink, 4f, Offset(x, 60f))
                    }

                    drawArc(
                        ink, 0f, 180f, false,
                        Offset(71f, 65f), Size(18f, 10f),
                        style = Stroke(3f, cap = StrokeCap.Round)
                    )

                } else {
                    if (partly && !rain && !storm && !snow) {
                        if (dusk) {
                            drawCircle(orange, 26f, Offset(106f, 36f))
                        } else if (displayNight) {
                            moon(108f, 30f, 24f)
                            star(137f, 14f, 7f)
                        } else {
                            sun(106f, 32f, 23f)
                        }
                    }

                    val top = when {
                        storm -> Color(0xFF67748E)
                        rain -> Color(0xFFAAB9D2)
                        dusk -> Color(0xFFFFC0A0)
                        displayNight -> Color(0xFFBCC9ED)
                        else -> Color(0xFFF6F7FF)
                    }

                    val bottom = when {
                        storm -> Color(0xFF35415F)
                        rain -> Color(0xFF7185A9)
                        dusk -> Color(0xFFDB8DAB)
                        displayNight -> Color(0xFF8496C5)
                        else -> Color(0xFFB5C5E9)
                    }

                    val brush = Brush.verticalGradient(
                        listOf(top, bottom), 15f, 94f
                    )

                    drawRoundRect(
                        brush, Offset(18f, 48f), Size(124f, 45f),
                        CornerRadius(24f)
                    )
                    drawCircle(brush, 26f, Offset(48f, 48f))
                    drawCircle(brush, 32f, Offset(78f, 39f))
                    drawCircle(brush, 25f, Offset(111f, 51f))
                    drawRoundRect(
                        brush, Offset(24f, 53f), Size(111f, 39f),
                        CornerRadius(20f)
                    )

                    face(80f, 60f, storm)

                    if (rain || storm) {
                        for ((i, x) in
                            listOf(37f, 60f, 105f, 128f).withIndex()) {

                            val fall = if (animated)
                                ((phase * 3f + i * .23f) % 1f) * 12f
                            else 4f

                            drawLine(
                                Color(0xFF68BCFF),
                                Offset(x, 94f + fall),
                                Offset(x - 5f, 102f + fall),
                                4f, cap = StrokeCap.Round
                            )
                        }
                    }

                    if (storm) {
                        val bolt = Path().apply {
                            moveTo(80f, 88f)
                            lineTo(96f, 88f)
                            lineTo(84f, 102f)
                            lineTo(96f, 102f)
                            lineTo(70f, 122f)
                            lineTo(78f, 106f)
                            lineTo(67f, 106f)
                            close()
                        }
                        drawPath(bolt, Color(0xFFFFD44D))
                    }

                    if (snow) {
                        for ((i, x) in
                            listOf(35f, 67f, 99f, 128f).withIndex()) {

                            val y = 101f + if (animated)
                                ((phase * 2f + i * .2f) % 1f) * 12f
                            else 3f

                            star(x, y, 6f)
                        }
                    }
                }


                // NIMBUS_ACESSORIOS_CLIMA

                // Óculos escuros durante o sol forte
                if (clear && !displayNight && !dusk) {
                    val glasses = Color(0xFF18243B)
                    val frame = Color(0xFF394563)

                    drawRoundRect(
                        frame,
                        Offset(48f, 42f), Size(27f, 21f),
                        CornerRadius(7f)
                    )
                    drawRoundRect(
                        frame,
                        Offset(85f, 42f), Size(27f, 21f),
                        CornerRadius(7f)
                    )
                    drawRoundRect(
                        glasses,
                        Offset(51f, 45f), Size(21f, 15f),
                        CornerRadius(5f)
                    )
                    drawRoundRect(
                        glasses,
                        Offset(88f, 45f), Size(21f, 15f),
                        CornerRadius(5f)
                    )
                    drawLine(
                        frame, Offset(74f, 48f),
                        Offset(86f, 48f), 4f
                    )
                    for (x in listOf(55f, 92f)) {
                        drawLine(
                            Color(0xFF9EDCFF),
                            Offset(x, 53f), Offset(x + 7f, 47f),
                            2.5f, cap = StrokeCap.Round
                        )
                    }
                }

                // Guarda-chuva na chuva e na tempestade
                if (rain || storm) {
                    val sway = if (animated) sin(angle * 2f) * 3f else 0f

                    withTransform({ translate(sway, 0f) }) {
                        val umbrella = Path().apply {
                            moveTo(89f, 34f)
                            cubicTo(94f, 1f, 144f, 1f, 150f, 34f)
                            quadraticTo(139f, 26f, 129f, 34f)
                            quadraticTo(119f, 26f, 109f, 34f)
                            quadraticTo(99f, 26f, 89f, 34f)
                            close()
                        }

                        drawLine(
                            Color(0xFFDEE8FA),
                            Offset(120f, 21f), Offset(120f, 81f),
                            4f, cap = StrokeCap.Round
                        )

                        drawArc(
                            Color(0xFFDEE8FA),
                            0f, 180f, false,
                            Offset(108f, 72f), Size(12f, 16f),
                            style = Stroke(4f, cap = StrokeCap.Round)
                        )

                        drawPath(
                            umbrella,
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFFB69BFF),
                                    Color(0xFF7251D8)
                                ),
                                6f, 35f
                            )
                        )

                        drawLine(
                            Color(0xFFE1D5FF),
                            Offset(120f, 9f), Offset(109f, 32f),
                            2f, cap = StrokeCap.Round
                        )
                        drawLine(
                            Color(0xFFE1D5FF),
                            Offset(120f, 9f), Offset(129f, 32f),
                            2f, cap = StrokeCap.Round
                        )
                    }
                }

                // Pequenos Zzz durante a noite
                if (displayNight && !rain && !storm && !snow) {
                    val floatY = if (animated) phase * 8f else 0f
                    val sleepColor = Color(0xFFE1D8FF)

                    fun sleepZ(x: Float, y: Float, r: Float) {
                        drawLine(
                            sleepColor,
                            Offset(x, y), Offset(x + r, y),
                            2.5f, cap = StrokeCap.Round
                        )
                        drawLine(
                            sleepColor,
                            Offset(x + r, y), Offset(x, y + r),
                            2.5f, cap = StrokeCap.Round
                        )
                        drawLine(
                            sleepColor,
                            Offset(x, y + r), Offset(x + r, y + r),
                            2.5f, cap = StrokeCap.Round
                        )
                    }

                    sleepZ(124f, 22f - floatY, 8f)
                    sleepZ(138f, 8f - floatY * .5f, 11f)
                }

                if (displayWindy) {
                    for (y in listOf(39f, 53f, 67f)) {
                        drawLine(
                            Color(0xFFB9DFFF),
                            Offset(2f, y), Offset(17f, y),
                            2.5f, cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}
