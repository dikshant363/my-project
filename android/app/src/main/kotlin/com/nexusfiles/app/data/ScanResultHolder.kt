package com.nexusfiles.app.data

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton in-memory store for the most recent scan result.
 *
 * [HomeViewModel] writes here after a successful scan so that
 * [SearchViewModel] and other downstream consumers can read the last
 * classified file list without triggering a second scan.
 *
 * Thread-safety: reads/writes are coordinated via Hilt's @Singleton scope;
 * all mutations happen on Dispatchers.IO (inside coroutines) and reads happen
 * on the same dispatcher, so no explicit synchronisation is needed beyond the
 * JVM's visibility guarantees for @Volatile.
 */
@Singleton
class ScanResultHolder @Inject constructor() {
    @Volatile
    var files: List<uniffi.nexus_core.ClassifiedFile> = emptyList()
}
