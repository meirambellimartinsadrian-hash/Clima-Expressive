package com.adrian.climaexpressive

import android.graphics.*

object NimbusExpandedArt {

    fun create(code: Int, night: Boolean): Bitmap {
        val width = 720
        val height = 320

        val bitmap = Bitmap.createBitmap(
            width, height, Bitmap.Config.ARGB_8888
        )

        val canvas = Canvas(bitmap)
        val paint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
        )

        val colors = when {
            code in 95..99 ->
                0xFF25283D.toInt() to 0xFF606782.toInt()

            code in 51..67 || code in 80..82 ->
                0xFF405675.toInt() to 0xFF849BB9.toInt()

            code in 71..77 || code == 85 || code == 86 ->
                0xFF829ABF.toInt() to 0xFFDDEBFF.toInt()

            night ->
                0xFF10152F.toInt() to 0xFF424B83.toInt()

            code == 0 ->
                0xFF4C9EEB.toInt() to 0xFFBCE6FF.toInt()

            else ->
                0xFF607FA8.toInt() to 0xFFB9D5EF.toInt()
        }

        paint.shader = LinearGradient(
            0f, 0f, 720f, 320f,
            colors.first, colors.second,
            Shader.TileMode.CLAMP
        )

        canvas.drawRect(0f, 0f, 720f, 320f, paint)
        paint.shader = null

        val mascot = NimbusNotificationArt.create(code, night)

        val size = 310f
        val left = (720f - size) / 2f
        val top = (320f - size) / 2f

        canvas.drawBitmap(
            mascot,
            null,
            RectF(left, top, left + size, top + size),
            paint
        )

        return bitmap
    }
}
