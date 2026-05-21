package com.nexusfiles.app.data

import kotlinx.serialization.Serializable

@Serializable
data class ModelManifest(val version: Int, val models: List<ModelEntry>)

@Serializable
data class ModelEntry(
    val id: String,
    val type: String,           // "embeddings" | "tokenizer" | "llm"
    val filename: String,
    val displayName: String,
    val description: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val required: Boolean,
    val minRamGb: Int,
)
