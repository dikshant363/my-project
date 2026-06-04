package com.nexusfiles.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nexusfiles.app.ui.theme.Spacing
import com.nexusfiles.app.ui.theme.categoryColor

/**
 * Map the Rust classifier's category string to its display icon.
 *
 * Co-located with [categoryColor] (in `Color.kt`) so both lookups stay in
 * lock-step. Every screen that renders a category badge / sticky-header /
 * tile / filter chip routes through this function so icons can never
 * diverge across screens.
 */
fun iconForCategory(category: String): ImageVector = when (category.lowercase()) {
    "images", "photos"                            -> Icons.Filled.Image
    "videos", "movies"                            -> Icons.Filled.Movie
    "audio", "music"                              -> Icons.Filled.Audiotrack
    "documents", "spreadsheets", "presentations"  -> Icons.Filled.Description
    "archives"                                    -> Icons.Filled.Archive
    "downloads"                                   -> Icons.Filled.Download
    else                                          -> Icons.AutoMirrored.Filled.InsertDriveFile
}

/**
 * A grid/list tile representing one file category — for Home's category grid,
 * Search's category filters, future Analytics breakdowns, etc.
 *
 * Visual: a 40dp circular container tinted at 15% of the category color sits
 * on the left, with the icon at full saturation inside. The name + formatted
 * byte count sit to the right in a `bodyLarge` / `bodySmall` pair. The tile
 * lives inside a `NexusCard(Compact)` so it picks up the standard 12dp
 * corner + surfaceVariant background + Spacing.md padding without bespoke
 * code on the call-site.
 *
 * The whole tile is clickable when [onClick] is supplied; the ripple is
 * tinted with the category color so the tactile response inherits the
 * branded color, and a light haptic tick fires on press.
 */
@Composable
fun CategoryTile(
    category: String,
    bytesLabel: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val tint    = categoryColor(category)
    val icon    = iconForCategory(category)
    val haptics = rememberHaptics()

    NexusCard(
        modifier = modifier,
        tone     = CardTone.Compact,
        onClick  = onClick?.let { handler -> { haptics.tick(); handler() } },
    ) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(
                modifier         = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = icon,
                    contentDescription = null, // labelled via outer Text content
                    tint               = tint,
                    modifier           = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text  = category,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text  = bytesLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
