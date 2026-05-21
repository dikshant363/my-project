package com.nexusfiles.app.data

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
class NexusCoreRepository @Inject constructor() {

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
}
