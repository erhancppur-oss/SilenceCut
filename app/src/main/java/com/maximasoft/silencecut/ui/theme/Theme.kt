package com.maximasoft.silencecut.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2DFFF),
    onPrimaryContainer = Color(0xFF14105E),
    secondary = Color(0xFF0E9F8E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9F2EA),
    onSecondaryContainer = Color(0xFF00382F),
    tertiary = Color(0xFFE0A100),
    background = Color(0xFFFBFAFF),
    surface = Color(0xFFFBFAFF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFC3BEFF),
    onPrimary = Color(0xFF221A8A),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE2DFFF),
    secondary = Color(0xFF6EDBC9),
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF005046),
    onSecondaryContainer = Color(0xFFC9F2EA),
    tertiary = Color(0xFFFFC94D),
    background = Color(0xFF121218),
    surface = Color(0xFF121218),
)

/** Material 3 with Dynamic Color (Android 12+) and dark mode following the system. */
@Composable
fun SilenceCutTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
