package com.adrian.climaexpressive

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import kotlin.math.*
import kotlin.random.Random

@Composable
fun AnimatedThemeBackground(
    selectedTheme: Int,
    palettes: List<List<Color>>
) {
    val index = selectedTheme.coerceIn(0, 4)
    val palette = palettes[index]

    val transition = rememberInfiniteTransition(
        label = "DynamicBackground"
    )

    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "DynamicPhase"
    )

    val accent = when (index) {
        0 -> Color(0xFF72BFFF)
        1 -> Color(0xFF8B9FFF)
        2 -> Color(0xFF20E0D0)
        3 -> Color(0xFFC477FF)
        else -> Color(0xFFFF936A)
    }

    val particles = remember(index) {
        val random = Random(123 + index)
        List(45) {
            Triple(
                random.nextFloat(),
                random.nextFloat(),
                random.nextFloat()
            )
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val center = Offset(
            w * (0.5f + 0.42f * sin(phase)),
            h * (0.32f + 0.18f * cos(phase))
        )

        val radius = w * 1.2f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.48f),
                    palette.last().copy(alpha = 0.32f),
                    Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )

        if (index == 1) {
            for ((x, y, seed) in particles) {
                val brightness =
                    0.35f + 0.6f *
                    (0.5f + 0.5f * sin(phase * 2f + seed * 12f))

                drawCircle(
                    color = Color.White.copy(alpha = brightness),
                    radius = 1.5f + seed * 2.5f,
                    center = Offset(x * w, y * h)
                )
            }
        } else {
            for (layer in 0..3) {
                val path = Path()
                val base = h * (0.20f + layer * 0.21f)

                path.moveTo(0f, h)

                for (step in 0..60) {
                    val t = step / 60f
                    val x = w * t
                    val y = base + h * 0.065f * sin(
                        t * 5f + phase + layer * 1.5f
                    )
                    path.lineTo(x, y)
                }

                path.lineTo(w, h)
                path.close()

                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.32f),
                            palette.last().copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        startY = base - h * 0.07f,
                        endY = h
                    )
                )
            }
        }

        for ((x, y, seed) in particles) {
            val pos = Offset(
                w * (x + 0.035f * sin(phase + seed * 6f)),
                h * (y + 0.025f * cos(phase + seed * 6f))
            )

            val alpha = 0.25f + 0.45f *
                (0.5f + 0.5f * sin(phase * 2f + seed * 10f))

            drawCircle(
                color = accent.copy(alpha = alpha),
                radius = 1.5f + seed * 2f,
                center = pos
            )
        }
    }
}
