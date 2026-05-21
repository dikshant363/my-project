package com.nexusfiles.app.work

import android.content.Context
import android.os.Environment
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic background worker that re-scans the device, updates the
 * [ScanResultHolder], optionally embeds new files for semantic search, and
 * extracts/updates the on-device knowledge graph.
 *
 * Runs every 6 hours when the battery is not low. Scheduled via
 * [NexusApplication.onCreate] using WorkManager's unique periodic work API.
 *
 * Non-destructive: never moves or renames files — only reads and indexes.
 */
@HiltWorker
class IncrementalScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: NexusCoreRepository,
    private val modelRepository: ModelRepository,
    private val scanResultHolder: ScanResultHolder,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val root = Environment.getExternalStorageDirectory().absolutePath
        repository.scanAndClassify(root)
            .onSuccess { files ->
                scanResultHolder.files = files
                if (modelRepository.isEmbeddingsReady()) {
                    repository.embedAndIndex(files)
                }
                repository.extractKnowledgeGraph(files)
            }
        return Result.success()
    }
}
