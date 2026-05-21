package com.nexusfiles.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Sort options for the search result list. */
enum class SortOrder { Name, Date, Size }

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
    private val modelRepository: ModelRepository,
) : ViewModel() {

    val query = MutableStateFlow("")
    val categoryFilter = MutableStateFlow<String?>(null)
    val sortOrder = MutableStateFlow(SortOrder.Name)

    private val _results = MutableStateFlow<List<uniffi.nexus_core.ClassifiedFile>>(emptyList())
    val results: StateFlow<List<uniffi.nexus_core.ClassifiedFile>> = _results.asStateFlow()

    private val _isSemanticActive = MutableStateFlow(false)
    /** True when hybrid (semantic) search is being used instead of keyword search. */
    val isSemanticActive: StateFlow<Boolean> = _isSemanticActive.asStateFlow()

    init {
        // Debounce query changes so we don't search on every keystroke.
        viewModelScope.launch {
            combine(
                query.debounce(200),
                categoryFilter,
                sortOrder,
            ) { q, cat, sort -> Triple(q, cat, sort) }
                .collect { (q, cat, sort) ->
                    val all = scanResultHolder.files
                    val filtered = when {
                        q.isBlank() && cat == null -> {
                            _isSemanticActive.value = false
                            all
                        }
                        modelRepository.isEmbeddingsReady() -> {
                            _isSemanticActive.value = true
                            repository.hybridSearch(q, all, cat, 30)
                                .getOrElse { repository.searchFiles(all, q, cat) }
                        }
                        else -> {
                            _isSemanticActive.value = false
                            repository.searchFiles(all, q, cat)
                        }
                    }
                    _results.value = filtered.sortedWith(sort.comparator())
                }
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setCategoryFilter(category: String?) {
        categoryFilter.value = category
    }

    fun setSortOrder(order: SortOrder) {
        sortOrder.value = order
    }

    private fun SortOrder.comparator(): Comparator<uniffi.nexus_core.ClassifiedFile> = when (this) {
        SortOrder.Name -> compareBy { it.name.lowercase() }
        SortOrder.Date -> compareByDescending { it.modifiedMs }
        SortOrder.Size -> compareByDescending { it.sizeBytes }
    }
}
