package com.adrian.climaexpressive

import android.graphics.*
import kotlin.math.cos
import kotlin.math.sin

object NimbusNotificationArt {

    fun create(code: Int, night: Boolean, theme: Int = 0, frame: Int = 0): Bitmap {
        val bitmap = Bitmap.createBitmap(
            384, 384, Bitmap.Config.ARGB_8888
        )
        val c = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.scale(3f, 3f)

        val index = theme.coerceIn(0, 4)

        val palettes = arrayOf(
            intArrayOf(0xFF071523.toInt(), 0xFF192D3D.toInt(), 0xFF294454.toInt(), 0xFF72BFFF.toInt()),
            intArrayOf(0xFF03040C.toInt(), 0xFF15152F.toInt(), 0xFF252F52.toInt(), 0xFF8B9FFF.toInt()),
            intArrayOf(0xFF032238.toInt(), 0xFF006078.toInt(), 0xFF19A9AE.toInt(), 0xFF20E0D0.toInt()),
            intArrayOf(0xFF160B2E.toInt(), 0xFF46256B.toInt(), 0xFF9865CB.toInt(), 0xFFC477FF.toInt()),
            intArrayOf(0xFF32142E.toInt(), 0xFF9D4155.toInt(), 0xFFF59A61.toInt(), 0xFFFF936A.toInt())
        )

        val colors = palettes[index]
        val phase = frame.coerceIn(0, 3) * (Math.PI / 2.0).toFloat()
        val glowX = 64f + 38f * sin(phase)
        val glowY = 24f + 12f * cos(phase)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        val bounds = RectF(0f, 0f, 128f, 128f)

        bg.shader = LinearGradient(
            0f, 0f, 128f, 128f,
            intArrayOf(colors[0], colors[1], colors[2]),
            null, Shader.TileMode.CLAMP
        )

        c.drawRoundRect(bounds, 28f, 28f, bg)

        c.save()
        val clip = Path().apply {
            addRoundRect(bounds, 28f, 28f, Path.Direction.CW)
        }
        c.clipPath(clip)

        bg.shader = RadialGradient(
            glowX, glowY, 110f,
            intArrayOf(
                colors[3] and 0x00FFFFFF or 0x66000000,
                colors[3] and 0x00FFFFFF or 0x22000000,
                0x00000000
            ),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(bounds, bg)
        bg.shader = null

        if (index != 1) {
            for (layer in 0..2) {
                val wave = Path()
                val base = 75f + layer * 16f
                wave.moveTo(0f, 128f)
                for (step in 0..64) {
                    val x = step * 2f
                    val y = base + 8f * sin(
                        x * 0.045f + layer * 1.5f + index + phase
                    )
                    wave.lineTo(x, y)
                }
                wave.lineTo(128f, 128f)
                wave.close()
                bg.color = colors[3]
                bg.alpha = 24 + layer * 9
                c.drawPath(wave, bg)
            }
        }

        val random = kotlin.random.Random(123 + index)
        for (i in 0 until 30) {
            val x = (random.nextFloat() * 128f +
                4f * sin(phase + i * 0.7f)).coerceIn(0f, 128f)
            val y = (random.nextFloat() * 128f +
                3f * cos(phase + i * 0.6f)).coerceIn(0f, 128f)
            val r = random.nextFloat() * 1.2f + 0.4f
            bg.color = if (index == 1) 0xFFFFFFFF.toInt() else colors[3]
            val brightness = 0.5f + 0.5f * sin(phase + i * 1.7f)
            bg.alpha = (55 + random.nextInt(65) + 100 * brightness)
                .toInt().coerceIn(0, 255)
            c.drawCircle(x, y, r, bg)
        }
        c.restore()


        val rain = code in 51..67 || code in 80..82
        val storm = code in 95..99
        val snow = code in 71..77 || code == 85 || code == 86
        val clear = code == 0

        fun circle(x: Float, y: Float, r: Float, color: Int) {
            p.shader = null
            p.color = color
            p.style = Paint.Style.FILL
            c.drawCircle(x, y, r, p)
        }

        fun line(
            x1: Float, y1: Float, x2: Float, y2: Float,
            color: Int, width: Float
        ) {
            p.shader = null
            p.color = color
            p.style = Paint.Style.STROKE
            p.strokeWidth = width
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(x1, y1, x2, y2, p)
            p.style = Paint.Style.FILL
        }

        fun oval(
            l: Float, t: Float, r: Float, b: Float, color: Int
        ) {
            p.shader = null
            p.color = color
            p.style = Paint.Style.FILL
            c.drawOval(l, t, r, b, p)
        }

        val ink = 0xFF263047.toInt()
        val gold = 0xFFFFC94D.toInt()
        val white = 0xFFFFFFFF.toInt()

        oval(19f, 111f, 109f, 119f, 0x30000000)

        if (!clear && !rain && !storm && !snow) {
            if (night) {
                circle(88f, 27f, 19f, 0xFFB8C5FF.toInt())
                circle(96f, 19f, 16f, 0xFF263047.toInt())
            } else {
                circle(88f, 29f, 19f, gold)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    line(
                        88f + cos(a).toFloat() * 23f,
                        29f + sin(a).toFloat() * 23f,
                        88f + cos(a).toFloat() * 29f,
                        29f + sin(a).toFloat() * 29f,
                        gold, 3f
                    )
                }
            }
        }

        if (clear) {
            if (night) {
                circle(62f, 59f, 43f, 0xFFB7C5FF.toInt())
                circle(80f, 43f, 32f, 0xFF263047.toInt())
                line(34f, 59f, 43f, 62f, ink, 3f)
                line(54f, 59f, 63f, 62f, ink, 3f)
                line(99f, 14f, 99f, 28f, gold, 3f)
                line(92f, 21f, 106f, 21f, gold, 3f)
            } else {
                for (i in 0 until 12) {
                    val a = i * Math.PI / 6
                    line(
                        64f + cos(a).toFloat() * 42f,
                        60f + sin(a).toFloat() * 42f,
                        64f + cos(a).toFloat() * 51f,
                        60f + sin(a).toFloat() * 51f,
                        gold, 4f
                    )
                }
                circle(64f, 60f, 37f, gold)
                oval(36f, 48f, 60f, 65f, ink)
                oval(68f, 48f, 92f, 65f, ink)
                line(57f, 53f, 71f, 53f, ink, 4f)
                line(41f, 55f, 48f, 50f, 0xFF9EDCFF.toInt(), 2f)
                line(73f, 55f, 80f, 50f, 0xFF9EDCFF.toInt(), 2f)
                line(56f, 76f, 72f, 76f, ink, 3f)
            }
        } else {
            val top = when {
                storm -> 0xFF8995B0.toInt()
                rain -> 0xFFBDCAE2.toInt()
                night -> 0xFFCAD5FF.toInt()
                else -> 0xFFF8FAFF.toInt()
            }
            val bottom = when {
                storm -> 0xFF455371.toInt()
                rain -> 0xFF8198BE.toInt()
                else -> 0xFFA8BCEB.toInt()
            }

            p.color = white
            p.shader = LinearGradient(
                0f, 24f, 0f, 91f, top, bottom,
                Shader.TileMode.CLAMP
            )
            p.style = Paint.Style.FILL
            c.drawRoundRect(12f, 48f, 112f, 88f, 20f, 20f, p)
            c.drawCircle(37f, 48f, 23f, p)
            c.drawCircle(61f, 37f, 28f, p)
            c.drawCircle(91f, 49f, 22f, p)
            p.shader = null

            if (night && !rain && !storm) {
                line(35f, 57f, 47f, 60f, ink, 3f)
                line(73f, 57f, 85f, 60f, ink, 3f)
                line(101f, 15f, 111f, 15f, white, 2f)
                line(111f, 15f, 101f, 25f, white, 2f)
                line(101f, 25f, 111f, 25f, white, 2f)
            } else {
                circle(41f, 57f, 6f, ink)
                circle(79f, 57f, 6f, ink)
                circle(39f, 55f, 2f, white)
                circle(77f, 55f, 2f, white)
            }

            oval(23f, 66f, 35f, 72f, 0xFFFFA5B8.toInt())
            oval(85f, 66f, 97f, 72f, 0xFFFFA5B8.toInt())
            line(53f, 72f, 67f, 72f, ink, 3f)

            if (rain || storm) {
                line(101f, 21f, 101f, 96f, white, 4f)
                val umbrella = Path().apply {
                    moveTo(76f, 32f)
                    cubicTo(80f, 3f, 120f, 3f, 126f, 32f)
                    quadTo(113f, 25f, 101f, 32f)
                    quadTo(89f, 25f, 76f, 32f)
                    close()
                }
                p.color = 0xFF9574F5.toInt()
                c.drawPath(umbrella, p)

                for (x in listOf(29f, 52f, 75f)) {
                    line(x, 95f, x - 5f, 105f,
                        0xFF74C8FF.toInt(), 4f)
                }
            }

            if (storm) {
                val bolt = Path().apply {
                    moveTo(91f, 88f)
                    lineTo(79f, 105f)
                    lineTo(89f, 105f)
                    lineTo(83f, 120f)
                    lineTo(105f, 98f)
                    lineTo(94f, 98f)
                    lineTo(101f, 88f)
                    close()
                }
                p.color = gold
                c.drawPath(bolt, p)
            }

            if (snow) {
                for (x in listOf(29f, 60f, 91f)) {
                    line(x, 94f, x, 110f, white, 3f)
                    line(x - 7f, 102f, x + 7f, 102f, white, 3f)
                    line(x - 5f, 97f, x + 5f, 107f, white, 2f)
                    line(x + 5f, 97f, x - 5f, 107f, white, 2f)
                }
            }
        }
        return bitmap
    }
}
