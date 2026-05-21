package com.nexusfiles.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    // Select the appropriate permissions depending on API level.
    // On API 33+ we request granular media permissions; below that we use the
    // legacy READ_EXTERNAL_STORAGE (already constrained to maxSdkVersion=32 in
    // the manifest so the system won't grant it on API 33+).
    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        // Proceed if at least one permission was granted.
        if (results.values.any { it }) viewModel.scan()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nexus Files") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            when (val state = uiState) {
                is HomeUiState.Idle -> {
                    // Minimum 48dp touch target enforced by Button's default intrinsic height.
                    Button(
                        onClick = { launcher.launch(permissions) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Scan device files" }
                    ) {
                        Text("Scan My Files")
                    }
                }

                is HomeUiState.Loading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.semantics {
                                contentDescription = "Scanning files, please wait"
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Scanning…")
                    }
                }

                is HomeUiState.Success -> {
                    if (state.files.isEmpty()) {
                        Text(
                            text = "No files found.",
                            modifier = Modifier.semantics {
                                contentDescription = "No files found"
                            }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.files, key = { it.path }) { file ->
                                FileCard(file = file)
                            }
                        }
                    }
                }

                is HomeUiState.Error -> {
                    Text(
                        text = "Error: ${state.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics {
                            contentDescription = "Scan error: ${state.message}"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FileCard(file: uniffi.nexus_core.ClassifiedFile) {
    val confidence = (file.confidence * 100).roundToInt()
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

    // ElevatedCard is the touch-target container; minimum height guaranteed by
    // the padding + content inside (name text + chips row ≥ 48dp).
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Category chip — non-interactive, aria role "img" via contentDescription on card.
                SuggestionChip(
                    onClick = {},
                    label = { Text(file.category) },
                    modifier = Modifier.heightIn(min = 32.dp) // chips are decorative; card holds a11y label
                )
                val sub = file.subcategory
                if (sub != null) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text(sub) },
                        modifier = Modifier.heightIn(min = 32.dp)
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
                    }
                )
            }
            Text(
                text = "→ ${file.suggestedFolder}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
