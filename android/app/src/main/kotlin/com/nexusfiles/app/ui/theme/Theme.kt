package com.nexusfiles.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = NexusIndigo,
    secondary = NexusCyan,
    tertiary = NexusCyanDark,
)

private val LightColorScheme = lightColorScheme(
    primary = NexusIndigo,
    secondary = NexusCyan,
    tertiary = NexusCyanDark,
)

@Composable
fun NexusFilesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color uses the system wallpaper palette on Android 12+ (S / API 31).
    // Falls back to the static Nexus Indigo palette on older devices.
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
