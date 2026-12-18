package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.staff.StaffDashboardStats
import com.example.spindletrack_android.data.staff.StaffOrderRules
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StaffDashboardUiState(
    val services: List<ShopServiceDto> = emptyList(),
    val addOns: List<ShopAddOnDto> = emptyList(),
    val ordersPage: StaffOrdersPageResponse? = null,
    val readyOrders: ReadyOrdersResponse? = null,
    val stats: StaffDashboardStats? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val partialError: Boolean = false,
    val errorMessage: String? = null
)

class StaffDashboardViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffDashboardUiState())
    val uiState: StateFlow<StaffDashboardUiState> = _uiState.asStateFlow()

    private var isLoadingInFlight = false

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (isLoadingInFlight) return
        fetchAll(refreshing = false)
    }

    fun refresh() {
        if (isLoadingInFlight) return
        fetchAll(refreshing = true)
    }

    private fun fetchAll(refreshing: Boolean) {
        isLoadingInFlight = true
        _uiState.update {
            it.copy(
                isLoading = it.stats == null,
                isRefreshing = refreshing && it.stats != null,
                errorMessage = null,
                partialError = false
            )
        }
        viewModelScope.launch {
            val servicesTask = async { runCatching { repository.listShopServices() } }
            val addOnsTask = async { runCatching { repository.listShopAddOns() } }
            val ordersTask = async { runCatching { repository.listShopOrders(null, null, 0) } }
            val readyTask = async { runCatching { repository.listReadyOrders() } }

            val servicesResult = servicesTask.await()
            val addOnsResult = addOnsTask.await()
            val ordersResult = ordersTask.await()
            val readyResult = readyTask.await()
            isLoadingInFlight = false

            val results = listOf(servicesResult, addOnsResult, ordersResult, readyResult)
            if (results.any { result ->
                    result.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
                }
            ) {
                onUnauthorized()
                return@launch
            }

            val services = servicesResult.getOrNull()
            val addOns = addOnsResult.getOrNull()
            val ordersPage = ordersResult.getOrNull()
            val readyOrders = readyResult.getOrNull()
            val failures = results.count { it.isFailure }
            val current = _uiState.value
            val mergedServices = services ?: current.services
            val mergedAddOns = addOns ?: current.addOns
            val mergedOrders = ordersPage ?: current.ordersPage
            val mergedReady = readyOrders ?: current.readyOrders

            if (failures == results.size) {
                val error = results.firstNotNullOfOrNull { it.exceptionOrNull() }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = error?.let(AuthErrorMapper::toUserMessage)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    services = mergedServices,
                    addOns = mergedAddOns,
                    ordersPage = mergedOrders,
                    readyOrders = mergedReady,
                    stats = StaffOrderRules.dashboardStats(
                        services = mergedServices,
                        addOns = mergedAddOns,
                        ordersPage = mergedOrders,
                        readyOrders = mergedReady
                    ),
                    isLoading = false,
                    isRefreshing = false,
                    partialError = failures > 0,
                    errorMessage = null
                )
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
                return StaffDashboardViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
