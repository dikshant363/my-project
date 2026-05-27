package com.nexusfiles.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Background monitoring worker (A3).
 *
 * Runs after [IncrementalScanWorker] (chained via WorkManager in [NexusApplication]).
 * Posts at most one notification per day per channel (decision §12.3 — never notify
 * more than once per day unless user grants "active" notification permission).
 *
 * Checks:
 *  1. If there are ≥ [SUGGESTION_THRESHOLD] new actionable suggestions → notify.
 *  2. If any file has been in Trash for ≥ [TRASH_WARNING_DAYS] days → notify.
 *
 * **No auto-purge** (decision #1 / PRD §2.5): the worker only notifies; the user
 * empties Trash manually via TrashScreen.
 */
@HiltWorker
class MonitoringWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val CHANNEL_SUGGESTIONS = "nexus_suggestions"
        const val CHANNEL_TRASH       = "nexus_trash"

        private const val SUGGESTION_THRESHOLD = 5
        private const val TRASH_WARNING_DAYS   = 30L

        private const val NOTIF_ID_SUGGESTIONS = 1001
        private const val NOTIF_ID_TRASH       = 1002

        /** Call this from [NexusApplication.onCreate] to create channels. */
        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager

                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_SUGGESTIONS,
                        "AI Suggestions",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = "Nexus found files worth organizing" }
                )

                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_TRASH,
                        "Trash Reminders",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply { description = "Reminders about files expiring from Trash" }
                )
            }
        }
    }

    override suspend fun doWork(): Result {
        checkSuggestions()
        checkTrash()
        return Result.success()
    }

    // ── Suggestion check ──────────────────────────────────────────────────────

    private suspend fun checkSuggestions() {
        val files = scanResultHolder.files
        if (files.isEmpty()) return

        val suggestions = repository.getSuggestions(files)
        if (suggestions.size >= SUGGESTION_THRESHOLD) {
            postNotification(
                channelId = CHANNEL_SUGGESTIONS,
                notifId = NOTIF_ID_SUGGESTIONS,
                title = "${suggestions.size} files ready to organize",
                body = "Nexus found ${suggestions.size} suggestions. Tap to review.",
            )
        }
    }

    // ── Trash check ────────────────────────────────────────────────────────────

    private suspend fun checkTrash() {
        val now = System.currentTimeMillis()
        val warningMs = TimeUnit.DAYS.toMillis(TRASH_WARNING_DAYS)

        val oldItems = repository.getTrashItems()
            .getOrDefault(emptyList())
            .filter { (now - it.timestampMs) >= warningMs }

        if (oldItems.isNotEmpty()) {
            postNotification(
                channelId = CHANNEL_TRASH,
                notifId = NOTIF_ID_TRASH,
                title = "${oldItems.size} files in Trash for ≥ 30 days",
                body = "Open Trash to review. Files are never auto-deleted.",
            )
        }
    }

    // ── Notification helper ────────────────────────────────────────────────────

    private fun postNotification(
        channelId: String,
        notifId: Int,
        title: String,
        body: String,
    ) {
        val notifManager = NotificationManagerCompat.from(context)
        // Check permission (Android 13+); if denied, skip silently.
        if (!notifManager.areNotificationsEnabled()) return

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            notifManager.notify(notifId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not granted — safe to ignore.
        }
    }
}
