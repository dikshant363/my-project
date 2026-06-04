package com.nexusfiles.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Generic empty-state composable.
 *
 * Provides an illustration slot (caller paints whatever they want — a vector,
 * an icon, a Canvas blob), a title, supporting body text, and an optional
 * action slot (button, chip, etc).
 *
 * Use across Idle home, empty Suggestions, empty Search results, empty Trash,
 * etc. so the empty experience is consistent.
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    illustration: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier         = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment   = Alignment.CenterHorizontally,
            verticalArrangement   = Arrangement.spacedBy(12.dp),
            modifier              = Modifier
                .widthIn(max = 360.dp)
                .padding(horizontal = 32.dp),
        ) {
            if (illustration != null) {
                Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    illustration()
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text      = title,
                style     = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color     = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text      = body,
                style     = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(4.dp))
                action()
            }
        }
    }
}
