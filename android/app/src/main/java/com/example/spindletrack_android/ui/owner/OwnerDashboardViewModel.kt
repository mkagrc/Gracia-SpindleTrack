package com.example.spindletrack_android.ui.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopProfileDto
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.api.StaffPresenceDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.owner.OwnerDashboardRules
import com.example.spindletrack_android.data.owner.OwnerDashboardSources
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class OwnerStaffPresenceRow(
    val name: String,
    val initials: String,
    val online: Boolean,
    val lastSeenLabel: String
)

data class OwnerDashboardUiState(
    val registration: ShopRegistrationStatusDto? = null,
    val registrationError: String? = null,
    val profile: ShopProfileDto? = null,
    val profileError: String? = null,
    val services: List<ShopServiceDto>? = null,
    val addOns: List<ShopAddOnDto>? = null,
    val orders: StaffOrdersPageResponse? = null,
    val staff: List<StaffMemberDto>? = null,
    val readyOrders: ReadyOrdersResponse? = null,
    val report: OwnerReportDto? = null,
    val reportError: String? = null,
    val presence: List<OwnerStaffPresenceRow>? = null,
    val presenceLoading: Boolean = false,
    val presenceError: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false
) {
    val sources: OwnerDashboardSources
        get() = OwnerDashboardSources(
            services = services,
            addOns = addOns,
            orders = orders,
            staff = staff,
            unclaimedCount = readyOrders?.unclaimed?.size
        )

    val shopStatus: String? get() = registration?.status
    val shopIsActive: Boolean get() = shopStatus == "ACTIVE"
}

class OwnerDashboardViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerDashboardUiState())
    val uiState: StateFlow<OwnerDashboardUiState> = _uiState.asStateFlow()

    private var loadInFlight = false

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (loadInFlight) return
        fetchAll(refreshing = false)
    }

    fun refresh() {
        if (loadInFlight) return
        fetchAll(refreshing = true)
    }

    private fun fetchAll(refreshing: Boolean) {
        loadInFlight = true
        _uiState.update {
            it.copy(
                isLoading = it.registration == null && !refreshing,
                isRefreshing = refreshing
            )
        }
        viewModelScope.launch {
            coroutineScope {
                launch { loadRegistration() }
                launch { loadProfile() }
                launch { loadServices() }
                launch { loadAddOns() }
                launch { loadOrders() }
                launch { loadStaff() }
                launch { loadReadyOrders() }
                launch { loadReport() }
            }
            if (_uiState.value.shopIsActive) {
                loadPresence()
            } else {
                _uiState.update {
                    it.copy(presence = null, presenceLoading = false, presenceError = null)
                }
            }
            loadInFlight = false
            _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
        }
    }

    fun retryRegistration() = launchLoad { loadRegistration() }

    fun retryProfile() = launchLoad { loadProfile() }

    fun retryStats() = launchLoad {
        coroutineScope {
            if (_uiState.value.services == null) launch { loadServices() }
            if (_uiState.value.addOns == null) launch { loadAddOns() }
            if (_uiState.value.orders == null) launch { loadOrders() }
            if (_uiState.value.staff == null) launch { loadStaff() }
            if (_uiState.value.readyOrders == null) launch { loadReadyOrders() }
        }
    }

    fun retryOrders() = launchLoad { loadOrders() }

    fun retryReport() = launchLoad { loadReport() }

    fun retryPresence() = launchLoad { loadPresence() }

    /** Website realtime hook: a payment status change reloads the dashboard. */
    fun refreshAfterRealtime() {
        viewModelScope.launch {
            coroutineScope {
                launch { loadOrders() }
                launch { loadReport() }
            }
        }
    }

    /** Catalog mutations refresh dashboard service/add-on counts and onboarding state. */
    fun refreshCatalog() {
        viewModelScope.launch {
            coroutineScope {
                launch { loadServices() }
                launch { loadAddOns() }
            }
        }
    }

    /** Profile mutations refresh pin, hours, and image onboarding checklist state. */
    fun refreshProfile() {
        viewModelScope.launch {
            coroutineScope {
                launch { loadRegistration() }
                launch { loadProfile() }
            }
        }
    }

    /** Staff mutations refresh dashboard staff count and presence. */
    fun refreshStaff() {
        viewModelScope.launch {
            coroutineScope {
                launch { loadStaff() }
                if (_uiState.value.shopIsActive) {
                    launch { loadPresence() }
                } else {
                    _uiState.update {
                        it.copy(presence = null, presenceLoading = false, presenceError = null)
                    }
                }
            }
        }
    }

    private fun launchLoad(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private suspend fun loadRegistration() {
        _uiState.update { it.copy(registrationError = null) }
        runCatching { repository.getShopRegistration() }
            .onSuccess { registration ->
                _uiState.update { it.copy(registration = registration) }
            }
            .onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    onUnauthorized()
                    return
                }
                _uiState.update {
                    it.copy(registrationError = AuthErrorMapper.toUserMessage(error))
                }
            }
    }

    private suspend fun loadProfile() {
        _uiState.update { it.copy(profileError = null) }
        runCatching { repository.getShopProfile() }
            .onSuccess { profile ->
                _uiState.update { it.copy(profile = profile) }
            }
            .onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    onUnauthorized()
                    return
                }
                _uiState.update {
                    it.copy(profileError = AuthErrorMapper.toUserMessage(error))
                }
            }
    }

    private suspend fun loadServices() {
        runCatching { repository.listShopServices() }
            .onSuccess { services -> _uiState.update { it.copy(services = services) } }
            .onFailure { handleStatFailure(it) }
    }

    private suspend fun loadAddOns() {
        runCatching { repository.listShopAddOns() }
            .onSuccess { addOns -> _uiState.update { it.copy(addOns = addOns) } }
            .onFailure { handleStatFailure(it) }
    }

    private suspend fun loadOrders() {
        runCatching { repository.listShopOrders(stage = null, search = null, page = 0) }
            .onSuccess { orders -> _uiState.update { it.copy(orders = orders) } }
            .onFailure { handleStatFailure(it) }
    }

    private suspend fun loadStaff() {
        runCatching { repository.listShopStaff() }
            .onSuccess { staff -> _uiState.update { it.copy(staff = staff) } }
            .onFailure { handleStatFailure(it) }
    }

    private suspend fun loadReadyOrders() {
        runCatching { repository.listReadyOrders() }
            .onSuccess { ready -> _uiState.update { it.copy(readyOrders = ready) } }
            .onFailure { handleStatFailure(it) }
    }

    private fun handleStatFailure(error: Throwable) {
        if (AuthErrorMapper.isUnauthorized(error)) {
            onUnauthorized()
        }
    }

    private suspend fun loadReport() {
        _uiState.update { it.copy(reportError = null) }
        val params = OwnerDashboardRules.reportParams()
        runCatching {
            repository.getOwnerReport(
                from = params.from,
                to = params.to,
                year = params.year,
                timezone = params.timezone
            )
        }
            .onSuccess { report -> _uiState.update { it.copy(report = report) } }
            .onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    onUnauthorized()
                    return
                }
                _uiState.update { it.copy(reportError = REPORT_ERROR) }
            }
    }

    private suspend fun loadPresence() {
        _uiState.update { it.copy(presenceLoading = true, presenceError = null) }
        runCatching { repository.listStaffPresence() }
            .onSuccess { presence ->
                _uiState.update {
                    it.copy(
                        presence = presence.map { row -> row.toUiRow() },
                        presenceLoading = false,
                        presenceError = null
                    )
                }
            }
            .onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    onUnauthorized()
                    return
                }
                _uiState.update {
                    it.copy(
                        presenceLoading = false,
                        presenceError = AuthErrorMapper.toUserMessage(error)
                    )
                }
            }
    }

    companion object {
        const val REPORT_ERROR = "Shop metrics could not be loaded."

        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OwnerDashboardViewModel(repository, onUnauthorized) as T
            }
        }
    }
}

private fun StaffPresenceDto.toUiRow(): OwnerStaffPresenceRow {
    val formatted = lastSeen?.let { millis ->
        OrderFormatters.formatDateTime(Instant.ofEpochMilli(millis).toString())
    } ?: "—"
    return OwnerStaffPresenceRow(
        name = name?.takeIf { it.isNotBlank() } ?: "Staff member",
        initials = OwnerDashboardRules.staffInitials(name),
        online = online,
        lastSeenLabel = OwnerDashboardRules.lastSeenLabel(lastSeen, formatted)
    )
}
