package com.nexusfiles.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Reusable card composable that displays a single [uniffi.nexus_core.ClassifiedFile].
 *
 * The card itself carries the full accessibility label so TalkBack can read
 * all relevant details without requiring focus on the individual chips.
 * Minimum touch-target height is guaranteed by the card's padding + content.
 *
 * @param onClick   Optional tap handler. When provided the card becomes clickable.
 * @param onVaultSeal Optional callback to seal the file into the Vault.  When
 *                    non-null a "🔒 Vault" chip is shown at the bottom of the card.
 */
@Composable
fun FileCard(
    file: uniffi.nexus_core.ClassifiedFile,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onVaultSeal: ((filePath: String) -> Unit)? = null,
) {
    val confidence = file.confidence.roundToInt()
    val subcategoryLabel = file.subcategory ?: ""
    val description = buildString {
        append(file.name)
        append(", ")
        append(file.category)
        if (subcategoryLabel.isNotEmpty()) {
            append(", ")
            append(subcategoryLabel)
        }
        append(", ")
        append(confidence)
        append("% confidence")
    }

    // Use the clickable overload of ElevatedCard when a tap handler is provided.
    if (onClick != null) {
        ElevatedCard(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
        ) {
            FileCardContent(file, confidence, subcategoryLabel, onVaultSeal)
        }
    } else {
        ElevatedCard(
            modifier = modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
        ) {
            FileCardContent(file, confidence, subcategoryLabel, onVaultSeal)
        }
    }
}

@Composable
private fun FileCardContent(
    file: uniffi.nexus_core.ClassifiedFile,
    confidence: Int,
    subcategoryLabel: String,
    onVaultSeal: ((String) -> Unit)?,
) {
    Column(modifier = Modifier.padding(12.dp)) {
        Text(
            text = file.name,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Category chip — non-interactive; a11y label lives on the card.
            SuggestionChip(
                onClick = {},
                label = { Text(file.category) },
                modifier = Modifier.heightIn(min = 32.dp),
            )
            val sub = file.subcategory
            if (sub != null) {
                SuggestionChip(
                    onClick = {},
                    label = { Text(sub) },
                    modifier = Modifier.heightIn(min = 32.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "$confidence%",
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    confidence >= 90 -> MaterialTheme.colorScheme.primary
                    confidence >= 70 -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.error
                },
            )
        }
        Text(
            text = "-> ${file.suggestedFolder}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )

        // "Add to Vault" chip — only shown when the parent screen provides a handler.
        if (onVaultSeal != null) {
            Spacer(modifier = Modifier.height(4.dp))
            SuggestionChip(
                onClick = { onVaultSeal(file.path) },
                label = { Text("Add to Vault") },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .semantics { contentDescription = "Add ${file.name} to vault" },
            )
        }
    }
}
