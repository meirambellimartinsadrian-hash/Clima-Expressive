package com.adrian.climaexpressive

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.*

@Composable
fun climaSettingString(key: String, default: String): String {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("clima_settings", 0)
    }
    var value by remember(prefs, key) {
        mutableStateOf(prefs.getString(key, default) ?: default)
    }

    DisposableEffect(prefs, key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { p, k ->
                if (k == key || k == null) {
                    value = p.getString(key, default) ?: default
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
fun climaSettingBoolean(key: String, default: Boolean): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("clima_settings", 0)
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

fun climaDegrees(value: String, unit: String): String {
    val c = value.toDoubleOrNull() ?: return value
    if (!c.isFinite()) return "--"
    val result = if (unit == "°F") c * 9.0 / 5.0 + 32.0 else c
    return kotlin.math.round(result).toInt().toString()
}

@Composable
fun climaMotionPhase(duration: Int): Float {
    val enabled = climaSettingBoolean("animations", true)
    if (!enabled) return 0f

    val transition = rememberInfiniteTransition()
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(duration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    return phase
}
