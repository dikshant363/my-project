package com.nexusfiles.app.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository that wraps the Rust nexus_core library exposed via UniFFI.
 *
 * The UniFFI-generated Kotlin bindings (uniffi.nexus_core package) are placed
 * at src/main/kotlin/com/nexusfiles/uniffi/nexus_core.kt by the generate.sh
 * script. Imports below reference the generated package directly.
 *
 * NOTE: Imports for uniffi.nexus_core types are intentionally kept as
 * fully-qualified references inside the function to avoid compile errors when
 * bindings have not yet been generated (i.e., during IDE indexing before the
 * first Rust build). When bindings are present, the compiler resolves them
 * correctly via the kotlin.srcDirs("src/main/kotlin") source set.
 */
@Singleton
class NexusCoreRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelRepo: ModelRepository,
    private val scanResultHolder: ScanResultHolder,
    private val storagePermissionHelper: StoragePermissionHelper,
) {

    companion object {
        /** Absolute path to the SQLite WAL database used for action history. */
        fun dbPath(context: Context): String =
            context.filesDir.absolutePath + "/nexus.db"

        /** Absolute path to the trash directory for recoverable deletions. */
        fun trashDir(context: Context): String =
            context.filesDir.absolutePath + "/trash"
    }

    private val dbPath: String get() = dbPath(context)
    private val trashDir: String get() = trashDir(context)

    /**
     * Calls [uniffi.nexus_core.scanAndClassify] on an IO dispatcher.
     * All file I/O runs inside Rust; this function never touches the filesystem
     * directly — all access goes through the FFI boundary.
     *
     * @param root Absolute path to the directory to scan.
     * @return [Result] wrapping the list of classified files, or a [Throwable]
     *         if the Rust side threw a [uniffi.nexus_core.NexusCoreException].
     */
    suspend fun scanAndClassify(root: String): Result<List<uniffi.nexus_core.ClassifiedFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.scanAndClassify(root)
            }
        }

    /** Move [srcPath] to [dstPath], recording the action. Returns the action ID. */
    suspend fun moveFile(srcPath: String, dstPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.moveFile(srcPath, dstPath, dbPath)
            }
        }

    /** Rename the file at [path] to [newName], recording the action. Returns the action ID. */
    suspend fun renameFile(path: String, newName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.renameFile(path, newName, dbPath)
            }
        }

    /** Move [path] to the app-private trash folder, recording the action. Returns the action ID. */
    suspend fun trashFile(path: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.trashFile(path, trashDir, dbPath)
            }
        }

    /** Undo the action identified by [actionId]. */
    suspend fun undoAction(actionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.undoAction(actionId, dbPath)
            }
        }

    /** Find duplicate groups among [files]. */
    suspend fun findDuplicates(
        files: List<uniffi.nexus_core.ClassifiedFile>,
    ): Result<List<uniffi.nexus_core.DuplicateGroup>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.findDuplicates(files)
            }
        }

    /**
     * Return all history entries recorded since epoch 0.
     * Callers can filter further in the ViewModel layer.
     */
    suspend fun getHistory(): Result<List<uniffi.nexus_core.HistoryEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getHistory(dbPath, sinceMs = 0L)
            }
        }

    /**
     * Filter [files] by [query] text and optional [categoryFilter].
     * Returns an empty list on error rather than propagating (search is best-effort).
     */
    suspend fun searchFiles(
        files: List<uniffi.nexus_core.ClassifiedFile>,
        query: String,
        categoryFilter: String?,
    ): List<uniffi.nexus_core.ClassifiedFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.searchFiles(files, query, categoryFilter)
            }.getOrDefault(emptyList())
        }

    /** Produce AI organize suggestions for [files]. Returns empty list on error. */
    suspend fun getSuggestions(
        files: List<uniffi.nexus_core.ClassifiedFile>,
    ): List<uniffi.nexus_core.OrganizeSuggestion> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getSuggestions(files)
            }.getOrDefault(emptyList())
        }

    /** Apply a single [suggestion], recording the action. Returns the action ID. */
    suspend fun applySuggestion(
        suggestion: uniffi.nexus_core.OrganizeSuggestion,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.applySuggestion(
                    suggestion,
                    storagePermissionHelper.storageRoot(),
                    dbPath,
                )
            }
        }

    // -------------------------------------------------------------------------
    // R4 AI methods
    // -------------------------------------------------------------------------

    /**
     * Embed and index [files] into the local vector DB using the on-device
     * embeddings model. Returns the number of files successfully indexed.
     */
    suspend fun embedAndIndex(
        files: List<uniffi.nexus_core.ClassifiedFile>,
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.embedAndIndex(
                    files,
                    modelRepo.vecDbPath(),
                    modelRepo.embeddingsModelPath(),
                    modelRepo.tokenizerPath(),
                ).toInt()
            }
        }

    /**
     * Hybrid (keyword + semantic) search over [allFiles]. Falls back to an
     * empty list on error. Returns up to [topK] results.
     */
    suspend fun hybridSearch(
        query: String,
        allFiles: List<uniffi.nexus_core.ClassifiedFile>,
        categoryFilter: String?,
        topK: Int = 20,
    ): Result<List<uniffi.nexus_core.ClassifiedFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.hybridSearch(
                    query,
                    allFiles,
                    modelRepo.vecDbPath(),
                    modelRepo.embeddingsModelPath(),
                    modelRepo.tokenizerPath(),
                    categoryFilter,
                    topK.toUInt(),
                )
            }
        }

    /**
     * Send [messages] to the on-device LLM with file context retrieved from
     * the vector DB.
     */
    suspend fun chatWithFiles(
        messages: List<uniffi.nexus_core.ChatMessage>,
    ): Result<uniffi.nexus_core.ChatResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.chatWithFiles(
                    messages,
                    scanResultHolder.files,
                    modelRepo.vecDbPath(),
                    modelRepo.embeddingsModelPath(),
                    modelRepo.tokenizerPath(),
                    modelRepo.llmPath(),
                )
            }
        }

    /**
     * Return the presence/load status for the three key model files.
     * This is a synchronous call — suitable for a StateFlow initialiser.
     */
    fun getModelStatus(): List<uniffi.nexus_core.ModelStatus> =
        runCatching {
            uniffi.nexus_core.getModelStatus(
                modelRepo.modelDir.absolutePath,
                listOf(
                    "all-MiniLM-L6-v2-q8.onnx",
                    "tokenizer.json",
                    "gemma-3-1b-q4_k_m.gguf",
                ),
            )
        }.getOrDefault(emptyList())

    // -------------------------------------------------------------------------
    // Phase 3 methods — agent proposals, trust stats, knowledge graph
    // -------------------------------------------------------------------------

    private val trustDbPath: String get() = context.filesDir.absolutePath + "/trust.db"

    private fun trustLevelString(level: Int): String = when (level) {
        0 -> "L0"
        1 -> "L1"
        2 -> "L2"
        else -> "L0"
    }

    /**
     * Generate agent proposals for the most recent scan using [trustLevel]
     * (0 = L0 / observe, 1 = L1 / suggest, 2 = L2 / auto-apply).
     */
    suspend fun getAgentProposals(
        trustLevel: Int,
    ): Result<List<uniffi.nexus_core.AgentProposal>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getAgentProposals(
                    scanResultHolder.files,
                    trustLevelString(trustLevel),
                )
            }
        }

    /** Auto-apply [proposals], returning the list of generated action IDs. */
    suspend fun autoApplyProposals(
        proposals: List<uniffi.nexus_core.AgentProposal>,
        trustLevel: Int,
    ): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.autoApplyProposals(
                    proposals,
                    dbPath,
                    trashDir,
                    storagePermissionHelper.storageRoot(),
                    trustLevelString(trustLevel),
                )
            }
        }

    /** Load trust statistics from the on-device trust DB. */
    suspend fun getTrustStats(): Result<uniffi.nexus_core.TrustStats> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getTrustStats(trustDbPath)
            }
        }

    /** Record whether the action identified by [actionId] was approved or rejected. */
    suspend fun recordApprovalOutcome(actionId: String, approved: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.recordApprovalOutcome(actionId, approved, trustDbPath)
            }
        }

    /** Load the full knowledge graph from the on-device KG database. */
    suspend fun getKnowledgeGraph(): Result<uniffi.nexus_core.KgData> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getKnowledgeGraph(modelRepo.kgDbPath())
            }
        }

    /**
     * Extract and persist knowledge graph entities and edges from [files].
     * Returns the number of entities extracted.
     */
    suspend fun extractKnowledgeGraph(
        files: List<uniffi.nexus_core.ClassifiedFile>,
    ): Result<UInt> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.extractKnowledgeGraph(files, modelRepo.kgDbPath())
            }
        }

    /** Wipe all knowledge graph data from the on-device KG database. */
    suspend fun wipeKnowledgeGraph(): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.wipeKnowledgeGraph(modelRepo.kgDbPath())
            }
        }

    /**
     * Export the knowledge graph as a JSON string.
     * Returns an empty JSON object string on error.
     */
    fun exportKnowledgeGraphJson(): String =
        runCatching {
            uniffi.nexus_core.exportKnowledgeGraphJson(modelRepo.kgDbPath())
        }.getOrDefault("{}")

    // -------------------------------------------------------------------------
    // Phase 4a: Vault methods
    // -------------------------------------------------------------------------

    /**
     * Encrypt the file at [filePath] and move it into the vault.
     *
     * [passphrase] is passed as a [ByteArray] so it can be zeroized on the
     * Rust side immediately after key derivation (decision #29).
     */
    suspend fun sealFile(
        filePath: String,
        passphrase: ByteArray,
    ): Result<uniffi.nexus_core.VaultItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.sealFile(
                    filePath,
                    passphrase.toList().map { it.toUByte() },
                    modelRepo.vaultDbPath(),
                    modelRepo.vaultDir(),
                )
            }
        }

    /**
     * Decrypt a vault item to a temporary file. Returns the absolute path of
     * the decrypted temp file.
     */
    suspend fun unsealFile(
        itemId: String,
        passphrase: ByteArray,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.unsealFile(
                    itemId,
                    passphrase.toList().map { it.toUByte() },
                    modelRepo.vaultDbPath(),
                    modelRepo.vaultTmpDir(),
                )
            }
        }

    /** List all items currently in the vault. */
    suspend fun listVaultItems(): Result<List<uniffi.nexus_core.VaultItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.listVaultItems(modelRepo.vaultDbPath())
            }
        }

    /** Permanently delete a vault item and its encrypted blob. */
    suspend fun deleteVaultItem(itemId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.deleteVaultItem(
                    itemId,
                    modelRepo.vaultDbPath(),
                    modelRepo.vaultDir(),
                )
            }
        }

    /** Delete stale plaintext temp files from vault_tmp. Call at app startup. */
    suspend fun cleanupVaultTmp(): Unit =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.cleanupVaultTmp(modelRepo.vaultTmpDir())
            }
        }

    // -------------------------------------------------------------------------
    // Phase 4a: History items for Trash screen
    // -------------------------------------------------------------------------

    /**
     * Return all history entries that represent files currently in trash
     * (action_type == Trash, undone == false).
     */
    suspend fun getTrashItems(): Result<List<uniffi.nexus_core.HistoryEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.getHistory(dbPath, sinceMs = 0L)
                    .filter { it.actionType == "Trash" && !it.undone }
            }
        }

    /**
     * Permanently delete a single file from Trash.
     *
     * Unlike [undoAction] (which RESTORES the file), this deletes the file from
     * the trash directory and marks the WAL entry as handled. Irreversible.
     */
    suspend fun purgeFromTrash(actionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.purgeFromTrash(actionId, dbPath)
            }
        }

    /**
     * Permanently delete ALL files currently in Trash.
     * Returns the number of items deleted.
     */
    suspend fun emptyTrash(): Result<UInt> =
        withContext(Dispatchers.IO) {
            runCatching {
                uniffi.nexus_core.emptyTrash(dbPath)
            }
        }
}
