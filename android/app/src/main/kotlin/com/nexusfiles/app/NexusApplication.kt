package com.nexusfiles.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nexusfiles.app.work.IncrementalScanWorker
import com.nexusfiles.app.work.MonitoringWorker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * Application class for Nexus Files.
 *
 * Uses [Configuration.Provider] + [EntryPointAccessors] to supply
 * [HiltWorkerFactory] to WorkManager without requiring a field-injected
 * `@Inject lateinit var` — which triggers a Kotlin-metadata version error
 * in Hilt 2.51.x's bytecode transformer when compiled with Kotlin 2.1.
 *
 * The default WorkManager InitializationProvider is removed in AndroidManifest.xml
 * so that WorkManager uses this custom configuration instead.
 */
@HiltAndroidApp
class NexusApplication : Application(), Configuration.Provider {

    // Entry point interface to retrieve HiltWorkerFactory without field injection.
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerFactoryEntryPoint {
        fun workerFactory(): HiltWorkerFactory
    }

    override val workManagerConfiguration: Configuration
        get() {
            val factory = EntryPointAccessors.fromApplication(
                this,
                WorkerFactoryEntryPoint::class.java,
            ).workerFactory()
            return Configuration.Builder()
                .setWorkerFactory(factory)
                .build()
        }

    override fun onCreate() {
        super.onCreate()

        // Register notification channels for MonitoringWorker (A3).
        MonitoringWorker.createNotificationChannels(this)

        // Incremental scan + monitoring, chained: scan first, then monitor.
        val scanRequest = PeriodicWorkRequestBuilder<IncrementalScanWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()

        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "nexus_incremental_scan",
                ExistingPeriodicWorkPolicy.KEEP,
                scanRequest,
            )

        // MonitoringWorker also runs every 6 hours, independent of scan chain,
        // to check for suggestions and trash expirations.
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "nexus_monitoring",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<MonitoringWorker>(6, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiresBatteryNotLow(true)
                            .build()
                    )
                    .build()
            )
    }
}
