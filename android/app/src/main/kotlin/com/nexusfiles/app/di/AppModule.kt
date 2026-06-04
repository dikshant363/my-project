package com.nexusfiles.app.di

import android.content.Context
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.StoragePermissionHelper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** Qualifier for the [Dispatchers.Main] binding. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher

/**
 * Qualifier for an application-scoped [CoroutineScope] backed by a [SupervisorJob].
 * Used by singletons (e.g. [com.nexusfiles.app.data.ScanResultHolder]) that
 * need to launch fire-and-forget work outside any ViewModel lifecycle.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideNexusCoreRepository(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository,
        scanResultHolder: ScanResultHolder,
        storagePermissionHelper: StoragePermissionHelper,
    ): NexusCoreRepository = NexusCoreRepository(
        context,
        modelRepository,
        scanResultHolder,
        storagePermissionHelper,
    )

    @Provides
    @Singleton
    fun provideModelRepository(
        @ApplicationContext context: Context,
    ): ModelRepository = ModelRepository(context)

    @Provides
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main

    @Provides
    @Singleton
    @AppScope
    fun provideAppCoroutineScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
