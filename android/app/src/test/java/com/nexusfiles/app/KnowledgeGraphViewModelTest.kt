package com.nexusfiles.app

import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.UserPreferences
import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.ui.kg.KgUiState
import com.nexusfiles.app.ui.kg.KnowledgeGraphViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeGraphViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: NexusCoreRepository
    private lateinit var prefsRepository: UserPreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = mockk()
        prefsRepository = mockk {
            every { userPreferences } returns flowOf(UserPreferences())
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `empty KG data shows Empty state`() = runTest {
        val emptyData = uniffi.nexus_core.KgData(entities = emptyList(), edges = emptyList())
        coEvery { repository.getKnowledgeGraph() } returns Result.success(emptyData)

        val viewModel = KnowledgeGraphViewModel(repository, prefsRepository)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is KgUiState.Empty)
    }

    @Test
    fun `non-empty KG data shows Loaded state with entity count`() = runTest {
        val entity = uniffi.nexus_core.KgEntity(id = "e1", `type` = "topic", name = "Photos")
        val data = uniffi.nexus_core.KgData(entities = listOf(entity), edges = emptyList())
        coEvery { repository.getKnowledgeGraph() } returns Result.success(data)

        val viewModel = KnowledgeGraphViewModel(repository, prefsRepository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is KgUiState.Loaded)
        assertEquals(1, (state as KgUiState.Loaded).entityCount)
    }

    @Test
    fun `wipe calls repository then reloads`() = runTest {
        val emptyData = uniffi.nexus_core.KgData(entities = emptyList(), edges = emptyList())
        coEvery { repository.getKnowledgeGraph() } returns Result.success(emptyData)
        coEvery { repository.wipeKnowledgeGraph() } returns Result.success(Unit)

        val viewModel = KnowledgeGraphViewModel(repository, prefsRepository)
        advanceUntilIdle()

        viewModel.wipe()
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.wipeKnowledgeGraph() }
        coVerify(exactly = 2) { repository.getKnowledgeGraph() }  // init + after wipe
    }
}
