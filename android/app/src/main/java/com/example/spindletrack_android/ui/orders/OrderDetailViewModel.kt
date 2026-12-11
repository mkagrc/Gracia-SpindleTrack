package com.example.spindletrack_android.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class OrderDetailUiState(
    val detail: CustomerOrderDetailResponse? = null,
    val liveStageOverride: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val realtimeFallbackPolling: Boolean = false
) {
    val effectiveStage: String?
        get() = liveStageOverride ?: detail?.order?.stage
}

class OrderDetailViewModel(
    private val orderId: String,
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrderDetailUiState())
    val uiState: StateFlow<OrderDetailUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    val realtimeTracker = OrderStatusChangeTracker(
        scope = viewModelScope,
        onStageChange = { id, stage ->
            if (id == orderId) {
                _uiState.value = _uiState.value.copy(liveStageOverride = stage)
            }
        },
        onPaymentRefresh = { id ->
            if (id == orderId) {
                silentRefresh()
            }
        }
    )

    init {
        load()
    }

    fun load() {
        _uiState.value = _uiState.value.copy(
            isLoading = _uiState.value.detail == null,
            errorMessage = null
        )
        fetchDetail(fromRefresh = false)
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.value = _uiState.value.copy(isRefreshing = true, errorMessage = null)
        fetchDetail(fromRefresh = true)
    }

    fun silentRefresh() {
        fetchDetail(fromRefresh = false, silent = true)
    }

    fun enablePollingFallback() {
        if (_uiState.value.realtimeFallbackPolling) return
        _uiState.value = _uiState.value.copy(realtimeFallbackPolling = true)
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(FALLBACK_POLL_INTERVAL_MS)
                silentRefresh()
            }
        }
    }

    fun stopPollingFallback() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun fetchDetail(fromRefresh: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.getMyOrder(orderId) }
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        detail = response,
                        liveStageOverride = null,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else if (!silent) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = AuthErrorMapper.toUserMessage(error)
                        )
                    } else if (fromRefresh) {
                        _uiState.value = _uiState.value.copy(isRefreshing = false)
                    }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPollingFallback()
        realtimeTracker.dispose()
    }

    companion object {
        const val FALLBACK_POLL_INTERVAL_MS = 10_000L

        fun provideFactory(
            orderId: String,
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OrderDetailViewModel(orderId, repository, onUnauthorized) as T
            }
        }
    }
}
