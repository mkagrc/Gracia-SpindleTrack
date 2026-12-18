package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.staff.StaffCatalogSection
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StaffServicesUiState(
    val services: List<ShopServiceDto> = emptyList(),
    val addOns: List<ShopAddOnDto> = emptyList(),
    val section: StaffCatalogSection = StaffCatalogSection.SERVICES,
    val searchQuery: String = "",
    val selectedCategory: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class StaffServicesViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffServicesUiState())
    val uiState: StateFlow<StaffServicesUiState> = _uiState.asStateFlow()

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

    fun selectSection(section: StaffCatalogSection) {
        if (_uiState.value.section == section) return
        _uiState.update {
            it.copy(section = section, searchQuery = "", selectedCategory = "")
        }
    }

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun clearFilters() {
        _uiState.update { it.copy(searchQuery = "", selectedCategory = "") }
    }

    private fun fetch(refreshing: Boolean) {
        isLoadingInFlight = true
        _uiState.update {
            it.copy(
                isLoading = true,
                isRefreshing = refreshing && !it.isLoading,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val servicesTask = async { runCatching { repository.listShopServices() } }
            val addOnsTask = async { runCatching { repository.listShopAddOns() } }
            val servicesResult = servicesTask.await()
            val addOnsResult = addOnsTask.await()
            isLoadingInFlight = false

            val results = listOf(servicesResult, addOnsResult)
            if (results.any { result ->
                    result.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
                }
            ) {
                onUnauthorized()
                return@launch
            }

            val error = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (error != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = AuthErrorMapper.toUserMessage(error)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    services = servicesResult.getOrDefault(emptyList()).filter { service -> service.active },
                    addOns = addOnsResult.getOrDefault(emptyList()).filter { addOn -> addOn.active },
                    isLoading = false,
                    isRefreshing = false,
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
                return StaffServicesViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
