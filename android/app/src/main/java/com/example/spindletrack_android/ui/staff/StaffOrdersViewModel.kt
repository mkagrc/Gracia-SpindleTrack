package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.orders.LaundryStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StaffOrdersUiState(
    val orders: List<StaffOrderSummaryDto> = emptyList(),
    val stageCounts: Map<String, Long?> = emptyMap(),
    val selectedStage: LaundryStage? = null,
    val searchQuery: String = "",
    val appliedSearch: String = "",
    val page: Int = 0,
    val totalPages: Int = 0,
    val totalElements: Long = 0L,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: Boolean = false
) {
    val hasMorePages: Boolean get() = page + 1 < totalPages

    val hasActiveFilters: Boolean
        get() = selectedStage != null || appliedSearch.isNotBlank()
}

class StaffOrdersViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffOrdersUiState())
    val uiState: StateFlow<StaffOrdersUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var requestSeq = 0
    private var isLoadingInFlight = false

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (isLoadingInFlight) return
        _uiState.update {
            it.copy(
                isInitialLoading = it.orders.isEmpty(),
                errorMessage = null,
                loadMoreError = false
            )
        }
        fetchCounts()
        fetchPage(page = 0, append = false)
    }

    fun refresh() {
        if (isLoadingInFlight) return
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null, loadMoreError = false) }
        fetchCounts()
        fetchPage(page = 0, append = false)
    }

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val trimmed = query.trim()
            if (trimmed == _uiState.value.appliedSearch) return@launch
            _uiState.update {
                it.copy(
                    appliedSearch = trimmed,
                    orders = emptyList(),
                    isInitialLoading = true,
                    errorMessage = null,
                    loadMoreError = false
                )
            }
            requestSeq++
            fetchPage(page = 0, append = false)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        if (_uiState.value.searchQuery.isBlank()) return
        _uiState.update {
            it.copy(
                searchQuery = "",
                appliedSearch = "",
                orders = emptyList(),
                isInitialLoading = true,
                errorMessage = null,
                loadMoreError = false
            )
        }
        fetchPage(page = 0, append = false)
    }

    fun selectStage(stage: LaundryStage?) {
        if (_uiState.value.selectedStage == stage) return
        _uiState.update {
            it.copy(
                selectedStage = stage,
                orders = emptyList(),
                isInitialLoading = true,
                errorMessage = null,
                loadMoreError = false
            )
        }
        fetchPage(page = 0, append = false)
    }

    fun clearFilters() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                appliedSearch = "",
                selectedStage = null,
                orders = emptyList(),
                isInitialLoading = true,
                errorMessage = null,
                loadMoreError = false
            )
        }
        fetchPage(page = 0, append = false)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isInitialLoading || state.isRefreshing || state.isLoadingMore || !state.hasMorePages) return
        _uiState.update { it.copy(isLoadingMore = true, loadMoreError = false) }
        fetchPage(page = state.page + 1, append = true)
    }

    private fun fetchCounts() {
        viewModelScope.launch {
            val results = coroutineScope {
                LaundryStage.ORDERED.map { stage ->
                    async {
                        stage.apiValue to runCatching {
                            repository.listShopOrders(stage.apiValue, null, 0).totalElements
                        }
                    }
                }.awaitAll()
            }
            if (results.any { (_, result) ->
                    result.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
                }
            ) {
                onUnauthorized()
                return@launch
            }
            val updated = results.associate { (stage, result) -> stage to result.getOrNull() }
            val current = _uiState.value
            val merged = current.stageCounts.toMutableMap()
            updated.forEach { (stage, count) ->
                if (count != null) merged[stage] = count
            }
            _uiState.update { it.copy(stageCounts = merged) }
        }
    }

    private fun fetchPage(page: Int, append: Boolean) {
        val seq = ++requestSeq
        isLoadingInFlight = !append
        val state = _uiState.value
        viewModelScope.launch {
            runCatching {
                repository.listShopOrders(
                    stage = state.selectedStage?.apiValue,
                    search = state.appliedSearch.takeIf { it.isNotBlank() },
                    page = page
                )
            }
                .onSuccess { response ->
                    if (seq != requestSeq) return@onSuccess
                    isLoadingInFlight = false
                    _uiState.update { current ->
                        val merged = if (append) {
                            val existing = current.orders.mapTo(hashSetOf()) { it.id }
                            current.orders + response.content.filter { it.id !in existing }
                        } else {
                            response.content
                        }
                        current.copy(
                            orders = merged,
                            page = response.number,
                            totalPages = response.totalPages,
                            totalElements = response.totalElements,
                            isInitialLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = null,
                            loadMoreError = false
                        )
                    }
                }
                .onFailure { error ->
                    if (seq != requestSeq) return@onFailure
                    isLoadingInFlight = false
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else {
                        _uiState.update { current ->
                            current.copy(
                                isInitialLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                errorMessage = if (append) null else AuthErrorMapper.toUserMessage(error),
                                loadMoreError = append
                            )
                        }
                    }
                }
        }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L

        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StaffOrdersViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
