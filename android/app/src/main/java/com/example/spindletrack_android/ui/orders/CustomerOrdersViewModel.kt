package com.example.spindletrack_android.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CustomerOrdersUiState(
    val orders: List<CustomerOrderSummary> = emptyList(),
    val liveStages: Map<String, String> = emptyMap(),
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null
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

    val realtimeTracker = OrderStatusChangeTracker(
        scope = viewModelScope,
        onStageChange = { orderId, stage ->
            val current = _uiState.value
            if (current.liveStages[orderId] != stage) {
                _uiState.value = current.copy(
                    liveStages = current.liveStages + (orderId to stage)
                )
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
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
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
