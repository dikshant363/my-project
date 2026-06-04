package com.nexusfiles.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

/**
 * Nexus Files theme.
 *
 * Composes the curated Nexus palette ([DarkColorScheme] / [LightColorScheme]),
 * type system ([Typography]), shape system ([Shapes]), and design tokens
 * ([LocalSpacing], [LocalElevation], [LocalMotion]) into a single
 * [MaterialTheme] wrapper that every screen sits inside.
 *
 * `dynamicColor` defaults to **false** so the brand palette stays consistent
 * across users. Wallpaper-derived dynamic color on Android 12+ is opt-in only
 * (a future Settings toggle may surface it). Rationale: in a file organizer
 * users build trust with consistent visual cues across sessions; wallpaper
 * tinting reduces that consistency.
 */
@Composable
fun NexusFilesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else      -> LightColorScheme
    }

    CompositionLocalProvider(
        LocalSpacing   provides DefaultSpacing,
        LocalElevation provides DefaultElevation,
        LocalMotion    provides DefaultMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            shapes      = Shapes,
            content     = content,
        )
    }
}
