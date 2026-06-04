package com.nexusfiles.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// BRAND CORE
// PRD §6.4 calls for a deep indigo seed (#3D3DDB) with an electric cyan accent
// (#00E5FF). Both are tuned for OLED — saturated enough to feel premium under
// dark themes without bleeding on edge pixels.
// ---------------------------------------------------------------------------

val NexusIndigo       = Color(0xFF3D3DDB)
val NexusIndigoBright = Color(0xFFB4B4FF) // dark-mode primary (light text contrast on dark)
val NexusIndigoDeep   = Color(0xFF11116D) // dark container for light mode

val NexusCyan         = Color(0xFF00E5FF)
val NexusCyanBright   = Color(0xFF5DDCEC)
val NexusCyanDark     = Color(0xFF00B2CC)

// ---------------------------------------------------------------------------
// DARK COLOR SCHEME — primary canvas for this app
// Surfaces are deliberately not pure black (#000): #101013 prevents OLED smear
// on diagonal motion and keeps low-elevation cards distinguishable.
// ---------------------------------------------------------------------------

val DarkColorScheme = darkColorScheme(
    primary                 = NexusIndigoBright,
    onPrimary               = Color(0xFF1F1F73),
    primaryContainer        = NexusIndigo,
    onPrimaryContainer      = Color(0xFFDBDBFF),

    secondary               = NexusCyanBright,
    onSecondary             = Color(0xFF00363D),
    secondaryContainer      = NexusCyanDark,
    onSecondaryContainer    = Color(0xFFB0F0FF),

    tertiary                = Color(0xFFFFB59D), // warm peach — celebration / approvals
    onTertiary              = Color(0xFF5A1B00),
    tertiaryContainer       = Color(0xFF7A3210),
    onTertiaryContainer     = Color(0xFFFFDBCB),

    error                   = Color(0xFFFFB4AB),
    onError                 = Color(0xFF690005),
    errorContainer          = Color(0xFF93000A),
    onErrorContainer        = Color(0xFFFFDAD6),

    background              = Color(0xFF101013),
    onBackground            = Color(0xFFE5E5EC),
    surface                 = Color(0xFF101013),
    onSurface               = Color(0xFFE5E5EC),

    surfaceVariant          = Color(0xFF1E1F23),
    onSurfaceVariant        = Color(0xFFC7C7CF),

    outline                 = Color(0xFF5A5A66),
    outlineVariant          = Color(0xFF2B2C32),

    inverseSurface          = Color(0xFFE5E5EC),
    inverseOnSurface        = Color(0xFF1E1F23),
    inversePrimary          = NexusIndigo,
    scrim                   = Color(0xFF000000),

    // Tonal-surface roles (Material 3 2024): used by NexusCard tones below.
    surfaceContainerLowest  = Color(0xFF0B0B0D),
    surfaceContainerLow     = Color(0xFF18181C),
    surfaceContainer        = Color(0xFF1C1C20),
    surfaceContainerHigh    = Color(0xFF262629),
    surfaceContainerHighest = Color(0xFF313134),
)

// ---------------------------------------------------------------------------
// LIGHT COLOR SCHEME
// Off-white background (#FBFAFD) prevents pure-white glare and keeps the
// indigo brand legible without a heavy tonal overlay.
// ---------------------------------------------------------------------------

val LightColorScheme = lightColorScheme(
    primary                 = NexusIndigo,
    onPrimary               = Color(0xFFFFFFFF),
    primaryContainer        = Color(0xFFDBDBFF),
    onPrimaryContainer      = NexusIndigoDeep,

    secondary               = NexusCyanDark,
    onSecondary             = Color(0xFFFFFFFF),
    secondaryContainer      = Color(0xFFB0F0FF),
    onSecondaryContainer    = Color(0xFF001F25),

    tertiary                = Color(0xFF8C4A2C),
    onTertiary              = Color(0xFFFFFFFF),
    tertiaryContainer       = Color(0xFFFFDBCB),
    onTertiaryContainer     = Color(0xFF351000),

    error                   = Color(0xFFBA1A1A),
    onError                 = Color(0xFFFFFFFF),
    errorContainer          = Color(0xFFFFDAD6),
    onErrorContainer        = Color(0xFF410002),

    background              = Color(0xFFFBFAFD),
    onBackground            = Color(0xFF1B1B1F),
    surface                 = Color(0xFFFBFAFD),
    onSurface               = Color(0xFF1B1B1F),

    surfaceVariant          = Color(0xFFE3E1EC),
    onSurfaceVariant        = Color(0xFF46464F),

    outline                 = Color(0xFF777680),
    outlineVariant          = Color(0xFFC7C5D0),

    inverseSurface          = Color(0xFF303034),
    inverseOnSurface        = Color(0xFFF2EFF7),
    inversePrimary          = NexusIndigoBright,
    scrim                   = Color(0xFF000000),

    surfaceContainerLowest  = Color(0xFFFFFFFF),
    surfaceContainerLow     = Color(0xFFF5F3F8),
    surfaceContainer        = Color(0xFFEFEDF3),
    surfaceContainerHigh    = Color(0xFFE9E7ED),
    surfaceContainerHighest = Color(0xFFE3E1E8),
)

// ---------------------------------------------------------------------------
// SEMANTIC TOKENS — beyond Material 3 roles.
// These are domain-specific colors that screens can reference directly.
// They DO adapt to dark/light via composables that read from MaterialTheme;
// see [SemanticColors] below.
// ---------------------------------------------------------------------------

/** Confidence band colors (PRD §17 ported palette). */
val ConfidenceHigh   = Color(0xFF43A047) // ≥ 85%
val ConfidenceMedium = Color(0xFFFFB300) // 60–84%

/** Category-tint colors used by CategoryTile + SuggestionsScreen sticky headers. */
val CategoryImages    = Color(0xFFFF6B9D) // pink — Photos/Images
val CategoryVideos    = Color(0xFFFF8A65) // orange — Videos
val CategoryDocuments = Color(0xFF5C8DEF) // blue — Documents/Spreadsheets/Presentations
val CategoryAudio     = Color(0xFFB388FF) // purple — Audio
val CategoryArchives  = Color(0xFF8D6E63) // brown — Archives
val CategoryDownloads = Color(0xFF4DB6AC) // teal — Downloads
val CategoryOther     = Color(0xFF78909C) // slate — Other / Code / unknown

/**
 * Map the Rust classifier's category string to its brand tint color.
 *
 * Single source of truth — every place that needs to render a category in
 * its branded color (CategoryTile, SuggestionsScreen sticky headers, Search
 * filter chips, future Analytics) routes through here so the mapping never
 * diverges across screens. Unknown / blank categories fall back to
 * [CategoryOther] (slate).
 */
fun categoryColor(category: String): androidx.compose.ui.graphics.Color = when (category.lowercase()) {
    "images", "photos"                            -> CategoryImages
    "videos", "movies"                            -> CategoryVideos
    "documents", "spreadsheets", "presentations"  -> CategoryDocuments
    "audio", "music"                              -> CategoryAudio
    "archives"                                    -> CategoryArchives
    "downloads"                                   -> CategoryDownloads
    else                                          -> CategoryOther
}
