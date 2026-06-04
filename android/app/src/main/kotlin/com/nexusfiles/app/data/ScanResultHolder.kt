package com.nexusfiles.app.data

import com.nexusfiles.app.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton in-memory store for the most recent scan result.
 *
 * Backed by a [StateFlow] so that observers (e.g. HomeViewModel) see scan
 * results without triggering a re-scan. Persists every set to disk via
 * [ScanCacheRepository] and self-hydrates from the cache on construction so
 * cold start restores `HasData` instead of falling back to Idle.
 *
 * Thread-safety: [MutableStateFlow] is thread-safe; writes from any dispatcher
 * are immediately visible to all collectors.
 */
@Singleton
class ScanResultHolder @Inject constructor(
    private val cacheRepository: ScanCacheRepository,
    @AppScope private val appScope: CoroutineScope,
) {

    private val _files = MutableStateFlow<List<uniffi.nexus_core.ClassifiedFile>>(emptyList())

    /** Observable stream of the latest classified file list. */
    val filesFlow: StateFlow<List<uniffi.nexus_core.ClassifiedFile>> = _files.asStateFlow()

    /** Convenience accessor for non-reactive reads (e.g. SearchViewModel). */
    var files: List<uniffi.nexus_core.ClassifiedFile>
        get() = _files.value
        set(value) {
            _files.value = value
            // Skip persisting the initial empty list emitted while loading.
            if (value.isNotEmpty()) {
                appScope.launch { cacheRepository.save(value) }
            }
        }

    init {
        // Self-hydrate from disk on construction so cold starts don't drop to Idle.
        appScope.launch {
            cacheRepository.load()?.let { cached ->
                if (_files.value.isEmpty()) _files.value = cached
            }
        }
    }
}
