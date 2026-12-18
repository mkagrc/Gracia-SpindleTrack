package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.staff.CheckoutDraftRealtimeListener
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffNewOrderForm
import com.example.spindletrack_android.data.staff.StaffNewOrderRules
import com.example.spindletrack_android.data.staff.StaffOrderEstimate
import com.example.spindletrack_android.data.staff.StaffRequestIdHolder
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StaffNewOrderUiState(
    val step: Int = 1,
    val form: StaffNewOrderForm = StaffNewOrderForm(),
    val services: List<ShopServiceDto> = emptyList(),
    val addOns: List<ShopAddOnDto> = emptyList(),
    val isCatalogLoading: Boolean = true,
    val catalogError: String? = null,
    val lookupBusy: Boolean = false,
    val lookupError: String? = null,
    val candidateName: String? = null,
    val errorMessage: String? = null,
    val paymentError: String? = null,
    val isSubmitting: Boolean = false,
    val draft: CheckoutDraftDto? = null,
    val draftBusy: String? = null,
    val showCancelDraftDialog: Boolean = false,
    val createdOrderId: String? = null,
    val createdOrderCode: String? = null,
    val createdOrderFromDraft: Boolean = false
) {
    val service: ShopServiceDto? get() = services.firstOrNull { it.id == form.serviceId }
    val hasCandidate: Boolean get() = candidateName != null
    val estimate: StaffOrderEstimate
        get() = StaffNewOrderRules.estimate(form, service, addOns)
    val draftView get() = StaffNewOrderRules.checkoutDraftView(draft)
    val isDirty: Boolean get() = form.isDirty

    val canSubmit: Boolean
        get() {
            if (isSubmitting) return false
            if (hasCandidate && form.attachedEmail.isBlank()) return false
            if (form.customerName.trim().isEmpty() || form.mobile.trim().isEmpty()) return false
            if (form.serviceId.isBlank()) return false
            if (!StaffNewOrderRules.quantityValid(service, form)) return false
            if (!StaffNewOrderRules.actualWeightValid(form)) return false
            if (StaffNewOrderRules.capacityExceeded(service, form)) return false
            if (!StaffNewOrderRules.addOnsValid(form.addOns)) return false
            if (StaffNewOrderRules.paymentError(form) != null) return false
            if (form.draftFlow && form.attachedEmail.isBlank()) return false
            return true
        }
}

class StaffNewOrderViewModel(
    private val repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    shopId: String?,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffNewOrderUiState())
    val uiState: StateFlow<StaffNewOrderUiState> = _uiState.asStateFlow()

    private val requestIds = StaffRequestIdHolder()
    private var pollingJob: Job? = null
    private var realtimeKey: String? = null
    private val realtimeAvailable = !shopId.isNullOrBlank()
    private val realtimeListener = CheckoutDraftRealtimeListener(
        firebaseDatabase = firebaseDatabase,
        shopId = shopId,
        onDraftChanged = { fetchDraft(silent = true) },
        onPermissionError = { enablePollingFallback() }
    )

    init {
        loadCatalogs()
    }

    fun loadCatalogs() {
        if (_uiState.value.isCatalogLoading && _uiState.value.services.isNotEmpty()) return
        _uiState.update { it.copy(isCatalogLoading = true, catalogError = null) }
        viewModelScope.launch {
            val servicesTask = async { runCatching { repository.listShopServices() } }
            val addOnsTask = async { runCatching { repository.listShopAddOns() } }
            val servicesResult = servicesTask.await()
            val addOnsResult = addOnsTask.await()
            if (servicesResult.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true ||
                addOnsResult.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
            ) {
                onUnauthorized()
                return@launch
            }
            val error = servicesResult.exceptionOrNull() ?: addOnsResult.exceptionOrNull()
            if (error != null) {
                _uiState.update {
                    it.copy(
                        isCatalogLoading = false,
                        catalogError = "Catalogs could not be loaded."
                    )
                }
                return@launch
            }
            val services = servicesResult.getOrThrow().filter { it.active }
            val addOns = addOnsResult.getOrThrow().filter { it.active }
            _uiState.update {
                it.copy(
                    services = services,
                    addOns = addOns,
                    isCatalogLoading = false,
                    catalogError = null
                )
            }
        }
    }

    fun updateForm(transform: (StaffNewOrderForm) -> StaffNewOrderForm) {
        _uiState.update { it.copy(form = transform(it.form)) }
    }

    fun goNext() {
        val state = _uiState.value
        if (state.isSubmitting) return
        val error = StaffNewOrderRules.stepError(state.step, state.form, state.service, state.hasCandidate)
        if (error != null) {
            _uiState.update { it.copy(errorMessage = error) }
            return
        }
        _uiState.update {
            it.copy(step = (it.step + 1).coerceAtMost(LAST_STEP), errorMessage = null, paymentError = null)
        }
    }

    fun goBack() {
        _uiState.update {
            it.copy(
                step = (it.step - 1).coerceAtLeast(1),
                errorMessage = null,
                paymentError = null
            )
        }
    }

    fun onLookupEmailChanged(value: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(lookupEmail = value),
                candidateName = null
            )
        }
    }

    fun findCustomer() {
        val state = _uiState.value
        val email = state.form.lookupEmail.trim()
        if (state.lookupBusy || email.isEmpty()) return
        _uiState.update { it.copy(lookupBusy = true, lookupError = null, candidateName = null) }
        viewModelScope.launch {
            runCatching { repository.findStaffCustomerMatch(email) }
                .onSuccess { match ->
                    _uiState.update { it.copy(lookupBusy = false, candidateName = match.name) }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            lookupBusy = false,
                            lookupError = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    fun attachCandidate() {
        val state = _uiState.value
        val name = state.candidateName ?: return
        val email = state.form.lookupEmail.trim()
        if (email.isEmpty()) return
        _uiState.update {
            it.copy(
                form = it.form.copy(customerName = name, attachedEmail = email),
                candidateName = null,
                lookupError = null
            )
        }
    }

    fun dismissCandidate() {
        _uiState.update {
            it.copy(
                candidateName = null,
                lookupError = null,
                form = it.form.copy(lookupEmail = "")
            )
        }
    }

    fun clearAttachedCustomer() {
        _uiState.update {
            it.copy(
                form = it.form.copy(attachedEmail = "", customerName = "", lookupEmail = "")
            )
        }
    }

    fun selectService(serviceId: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(serviceId = serviceId, quantity = "", actualWeightKg = "")
            )
        }
    }

    fun selectPaymentMethod(method: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(paymentMethodPreference = method),
                paymentError = null
            )
        }
    }

    fun selectPaymentTiming(timing: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(paymentTiming = timing),
                paymentError = null
            )
        }
    }

    fun addAddOnRow() {
        _uiState.update {
            if (it.form.addOns.size >= MAX_ADD_ON_ROWS) return@update it
            it.copy(form = it.form.copy(addOns = it.form.addOns + StaffEditAddOnRow()))
        }
    }

    fun updateAddOnRow(index: Int, row: StaffEditAddOnRow) {
        _uiState.update { state ->
            if (index !in state.form.addOns.indices) return@update state
            state.copy(
                form = state.form.copy(
                    addOns = state.form.addOns.toMutableList().also { it[index] = row }
                )
            )
        }
    }

    fun removeAddOnRow(index: Int) {
        _uiState.update { state ->
            if (index !in state.form.addOns.indices) return@update state
            state.copy(
                form = state.form.copy(
                    addOns = state.form.addOns.filterIndexed { i, _ -> i != index }
                )
            )
        }
    }

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting) return
        if (state.hasCandidate && state.form.attachedEmail.isBlank()) {
            _uiState.update { it.copy(lookupError = StaffNewOrderRules.SUBMIT_ATTACH_ERROR) }
            return
        }
        val paymentError = StaffNewOrderRules.paymentError(state.form)
        if (paymentError != null) {
            _uiState.update { it.copy(paymentError = paymentError) }
            return
        }
        if (state.form.draftFlow && state.form.attachedEmail.isBlank()) {
            _uiState.update {
                it.copy(step = 1, paymentError = StaffNewOrderRules.DRAFT_NEEDS_CUSTOMER_ERROR)
            }
            return
        }
        if (!state.canSubmit) {
            val error = StaffNewOrderRules.submissionError(state.form, state.service, state.hasCandidate)
            if (error != null) {
                _uiState.update { it.copy(errorMessage = error) }
            }
            return
        }
        val payload = StaffNewOrderRules.buildPayload(
            form = state.form,
            service = state.service,
            clientRequestId = ""
        ) ?: return
        val fingerprint = StaffNewOrderRules.fingerprint(state.form, state.service)
        val requestId = requestIds.idFor(fingerprint)
        val request = payload.copy(clientRequestId = requestId)
        _uiState.update { it.copy(isSubmitting = true, errorMessage = null, paymentError = null) }
        viewModelScope.launch {
            if (state.form.draftFlow) {
                runCatching { repository.createStaffCheckoutDraft(request) }
                    .onSuccess { draft ->
                        _uiState.update { it.copy(isSubmitting = false, draft = draft) }
                        syncRealtime(draft)
                    }
                    .onFailure { error -> handleSubmitFailure(error, DRAFT_ERROR) }
            } else {
                runCatching { repository.createShopOrder(request) }
                    .onSuccess { order ->
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                createdOrderId = order.id,
                                createdOrderCode = order.orderCode,
                                createdOrderFromDraft = false
                            )
                        }
                    }
                    .onFailure { error -> handleSubmitFailure(error, ORDER_ERROR) }
            }
        }
    }

    private fun handleSubmitFailure(error: Throwable, fallback: String) {
        _uiState.update { it.copy(isSubmitting = false, errorMessage = null) }
        if (AuthErrorMapper.isUnauthorized(error)) {
            onUnauthorized()
            return
        }
        val message = AuthErrorMapper.toUserMessage(error).takeIf { it.isNotBlank() } ?: fallback
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun refreshDraft() {
        val state = _uiState.value
        if (state.draft == null || state.draftBusy != null) return
        _uiState.update { it.copy(draftBusy = "refresh", errorMessage = null) }
        viewModelScope.launch {
            runCatching { repository.getStaffCheckoutDraft(state.draft.id) }
                .onSuccess { draft ->
                    _uiState.update { it.copy(draftBusy = null, draft = draft) }
                    syncRealtime(draft)
                }
                .onFailure { error ->
                    _uiState.update { it.copy(draftBusy = null) }
                    handleDraftFailure(error, "The checkout status could not be refreshed.")
                }
        }
    }

    fun requestCancelDraft() {
        if (_uiState.value.draft == null) return
        _uiState.update { it.copy(showCancelDraftDialog = true) }
    }

    fun dismissCancelDraft() {
        _uiState.update { it.copy(showCancelDraftDialog = false) }
    }

    fun cancelDraft() {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.draftBusy != null) return
        _uiState.update { it.copy(draftBusy = "cancel", errorMessage = null) }
        viewModelScope.launch {
            runCatching { repository.cancelStaffCheckoutDraft(draft.id) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(draftBusy = null, draft = updated, showCancelDraftDialog = false)
                    }
                    syncRealtime(updated)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(draftBusy = null, showCancelDraftDialog = false)
                    }
                    handleDraftFailure(error, "The checkout could not be cancelled.")
                }
        }
    }

    fun createOrderFromDraft() {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.draftBusy != null) return
        if (!StaffNewOrderRules.checkoutDraftView(draft).paid) return
        _uiState.update { it.copy(draftBusy = "create", errorMessage = null) }
        viewModelScope.launch {
            runCatching { repository.createOrderFromStaffCheckoutDraft(draft.id) }
                .onSuccess { order ->
                    realtimeListener.dispose()
                    stopPollingFallback()
                    _uiState.update {
                        it.copy(
                            draftBusy = null,
                            createdOrderId = order.id,
                            createdOrderCode = order.orderCode,
                            createdOrderFromDraft = true
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(draftBusy = null) }
                    handleDraftFailure(error, "The order could not be created from this checkout.")
                }
        }
    }

    private fun handleDraftFailure(error: Throwable, fallback: String) {
        if (AuthErrorMapper.isUnauthorized(error)) {
            onUnauthorized()
            return
        }
        val message = AuthErrorMapper.toUserMessage(error).takeIf { it.isNotBlank() } ?: fallback
        _uiState.update { it.copy(errorMessage = message) }
    }

    private fun fetchDraft(silent: Boolean) {
        val draft = _uiState.value.draft ?: return
        viewModelScope.launch {
            runCatching { repository.getStaffCheckoutDraft(draft.id) }
                .onSuccess { updated ->
                    _uiState.update { it.copy(draft = updated) }
                    syncRealtime(updated)
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else if (!silent) {
                        _uiState.update {
                            it.copy(
                                errorMessage = AuthErrorMapper.toUserMessage(error)
                                    .takeIf { message -> message.isNotBlank() }
                                    ?: "The checkout status could not be refreshed."
                            )
                        }
                    }
                }
        }
    }

    private fun syncRealtime(draft: CheckoutDraftDto) {
        if (StaffNewOrderRules.isActiveStatus(draft.status)) {
            if (!realtimeAvailable) {
                enablePollingFallback()
                return
            }
            val key = "${draft.id}:${draft.status}"
            if (key != realtimeKey) {
                realtimeKey = key
                realtimeListener.subscribe(draft.id)
            }
        } else {
            realtimeListener.dispose()
            realtimeKey = null
            stopPollingFallback()
        }
    }

    private fun enablePollingFallback() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(FALLBACK_POLL_INTERVAL_MS)
                val current = _uiState.value.draft
                if (current == null || !StaffNewOrderRules.isActiveStatus(current.status)) break
                runCatching { repository.getStaffCheckoutDraft(current.id) }
                    .onSuccess { updated ->
                        _uiState.update { it.copy(draft = updated) }
                        if (!StaffNewOrderRules.isActiveStatus(updated.status)) {
                            realtimeListener.dispose()
                        }
                    }
            }
        }
    }

    private fun stopPollingFallback() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun resetForAnotherOrder() {
        realtimeListener.dispose()
        stopPollingFallback()
        requestIds.reset()
        _uiState.update {
            StaffNewOrderUiState(
                services = it.services,
                addOns = it.addOns,
                isCatalogLoading = false
            )
        }
    }

    fun discardAndClear() {
        resetForAnotherOrder()
    }

    fun consumeCreatedOrder() {
        if (_uiState.value.createdOrderId == null) return
        resetForAnotherOrder()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        realtimeListener.dispose()
        stopPollingFallback()
        super.onCleared()
    }

    companion object {
        const val LAST_STEP = 4
        const val MAX_ADD_ON_ROWS = 20
        private const val FALLBACK_POLL_INTERVAL_MS = 10_000L
        private const val ORDER_ERROR = "The order could not be created."
        private const val DRAFT_ERROR = "The checkout could not be confirmed."

        fun provideFactory(
            repository: AuthRepository,
            firebaseDatabase: FirebaseDatabase,
            shopId: String?,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StaffNewOrderViewModel(repository, firebaseDatabase, shopId, onUnauthorized) as T
            }
        }
    }
}
