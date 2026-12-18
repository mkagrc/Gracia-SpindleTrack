package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.staff.StaffQueueCatalogRules
import com.example.spindletrack_android.data.staff.StaffQueueStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StaffQueueUiState(
    val readyOrders: ReadyOrdersResponse? = null,
    val stats: StaffQueueStats? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class StaffQueueViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffQueueUiState())
    val uiState: StateFlow<StaffQueueUiState> = _uiState.asStateFlow()

    private var isLoadingInFlight = false

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (isLoadingInFlight) return
        fetch(refreshing = false)
    }

    fun refresh() {
        if (isLoadingInFlight) return
        fetch(refreshing = true)
    }

    private fun fetch(refreshing: Boolean) {
        isLoadingInFlight = true
        _uiState.update {
            it.copy(
                isLoading = it.readyOrders == null,
                isRefreshing = refreshing && it.readyOrders != null,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            runCatching { repository.listReadyOrders() }
                .onSuccess { response ->
                    isLoadingInFlight = false
                    _uiState.update {
                        it.copy(
                            readyOrders = response,
                            stats = StaffQueueCatalogRules.queueStats(response),
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    isLoadingInFlight = false
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                        return@onFailure
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StaffQueueViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
