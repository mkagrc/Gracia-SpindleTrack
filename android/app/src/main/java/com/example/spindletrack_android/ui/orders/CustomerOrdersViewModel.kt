package com.example.spindletrack_android.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.orders.OrderGrouping
import com.example.spindletrack_android.data.orders.OrderRatingRules
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerOrdersUiState(
    val orders: List<CustomerOrderSummary> = emptyList(),
    val liveStages: Map<String, String> = emptyMap(),
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val ratedOrders: Map<String, Boolean> = emptyMap()
) {
    val hasMorePages: Boolean get() = currentPage + 1 < totalPages
    val effectiveOrders: List<CustomerOrderSummary>
        get() = orders.map { order ->
            val liveStage = liveStages[order.id]
            if (liveStage != null && liveStage != order.stage) {
                order.copy(stage = liveStage)
            } else {
                order
            }
        }
}

class CustomerOrdersViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerOrdersUiState())
    val uiState: StateFlow<CustomerOrdersUiState> = _uiState.asStateFlow()
    private var ratingPromptJob: Job? = null

    val realtimeTracker = OrderStatusChangeTracker(
        scope = viewModelScope,
        onStageChange = { orderId, stage ->
            val current = _uiState.value
            if (current.liveStages[orderId] != stage) {
                _uiState.value = current.copy(
                    liveStages = current.liveStages + (orderId to stage)
                )
                refreshRatingPrompts()
            }
        },
        onPaymentRefresh = { orderId ->
            refreshSingleOrder(orderId)
        }
    )

    init {
        loadInitial()
    }

    fun loadInitial() {
        _uiState.value = _uiState.value.copy(
            isInitialLoading = _uiState.value.orders.isEmpty(),
            errorMessage = null
        )
        fetchPage(page = 0, append = false)
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.value = _uiState.value.copy(isRefreshing = true, errorMessage = null)
        fetchPage(page = 0, append = false)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isInitialLoading || state.isRefreshing || state.isLoadingMore || !state.hasMorePages) return
        _uiState.value = state.copy(isLoadingMore = true, errorMessage = null)
        fetchPage(page = state.currentPage + 1, append = true)
    }

    private fun fetchPage(page: Int, append: Boolean) {
        viewModelScope.launch {
            runCatching { repository.listMyOrders(page) }
                .onSuccess { response ->
                    val current = _uiState.value
                    val mergedOrders = if (append) {
                        val existingIds = current.orders.mapTo(hashSetOf()) { it.id }
                        current.orders + response.content.filter { it.id !in existingIds }
                    } else {
                        response.content
                    }
                    _uiState.value = current.copy(
                        orders = mergedOrders,
                        currentPage = response.number,
                        totalPages = response.totalPages,
                        isInitialLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = null
                    )
                    refreshRatingPrompts()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    private fun refreshSingleOrder(orderId: String) {
        viewModelScope.launch {
            runCatching { repository.getMyOrder(orderId) }
                .onSuccess { detail ->
                    val updated = detail.order ?: return@onSuccess
                    val current = _uiState.value
                    val nextList = current.orders.map { if (it.id == orderId) updated else it }
                    _uiState.value = current.copy(orders = nextList)
                    refreshRatingPrompts()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    }
                }
        }
    }

    private fun refreshRatingPrompts() {
        val claimedIds = _uiState.value.effectiveOrders
            .filter { OrderRatingRules.isEligible(it.stage) }
            .map { it.id }
            .distinct()
            .take(OrderRatingRules.LIST_PROMPT_LIMIT)
        if (claimedIds.isEmpty()) {
            ratingPromptJob?.cancel()
            ratingPromptJob = null
            _uiState.update { it.copy(ratedOrders = emptyMap()) }
            return
        }
        ratingPromptJob?.cancel()
        ratingPromptJob = viewModelScope.launch {
            var unauthorized = false
            val results = coroutineScope {
                claimedIds.map { id ->
                    async {
                        runCatching { repository.getOrderRating(id) }
                            .fold(
                                onSuccess = { dto -> id to ((dto?.stars ?: 0) > 0) },
                                onFailure = { error ->
                                    if (AuthErrorMapper.isUnauthorized(error)) {
                                        unauthorized = true
                                    }
                                    id to true
                                }
                            )
                    }
                }.awaitAll()
            }
            if (unauthorized) {
                onUnauthorized()
                return@launch
            }
            _uiState.update { it.copy(ratedOrders = results.toMap()) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ratingPromptJob?.cancel()
        realtimeTracker.dispose()
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CustomerOrdersViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
