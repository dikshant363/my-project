package com.nexusfiles.app.di

import android.content.Context
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

/** Qualifier for the [Dispatchers.Main] binding. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideNexusCoreRepository(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository,
        scanResultHolder: ScanResultHolder,
    ): NexusCoreRepository = NexusCoreRepository(context, modelRepository, scanResultHolder)

    @Provides
    @Singleton
    fun provideModelRepository(
        @ApplicationContext context: Context,
    ): ModelRepository = ModelRepository(context)

    @Provides
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main
}
