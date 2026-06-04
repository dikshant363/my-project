package com.nexusfiles.app

import com.nexusfiles.app.data.ScanCacheRepository
import com.nexusfiles.app.data.ScanResultHolder
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/**
 * Returns a `ScanResultHolder` with mocked persistence:
 *  - cache loads return null (so no startup hydration affects state)
 *  - cache saves are no-ops
 *  - the scope is unconfined so any launched work resolves synchronously in tests
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun fakeScanResultHolder(): ScanResultHolder {
    val cache = mockk<ScanCacheRepository>(relaxed = true)
    coEvery { cache.load() } returns null
    val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
    return ScanResultHolder(cache, scope)
}
