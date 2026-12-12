package com.example.spindletrack_android.ui.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffOrderDetailResponse
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.UpdateShopOrderRequest
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderStageProgression
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffEditForm
import com.example.spindletrack_android.data.staff.StaffOrderRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class StaffOrderDetailUiState(
    val detail: StaffOrderDetailResponse? = null,
    val liveStageOverride: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val realtimeFallbackPolling: Boolean = false,
    val isAdvancing: Boolean = false,
    val advanceCooldown: Boolean = false,
    val isRecordingCash: Boolean = false,
    val showCashDialog: Boolean = false,
    val cashError: String? = null,
    val showDeleteDialog: Boolean = false,
    val deleteReason: String = "",
    val isDeleting: Boolean = false,
    val deleteError: String? = null,
    val isDeleted: Boolean = false,
    val showEditDialog: Boolean = false,
    val editForm: StaffEditForm? = null,
    val isSavingEdit: Boolean = false,
    val editAttempted: Boolean = false,
    val editServerError: String? = null,
    val showDiscardConfirm: Boolean = false,
    val services: List<ShopServiceDto> = emptyList(),
    val addOns: List<ShopAddOnDto> = emptyList(),
    val isCatalogLoading: Boolean = false,
    val notice: String? = null,
    val actionSuccessVersion: Int = 0
) {
    val order: StaffOrderSummaryDto? get() = detail?.order
    val effectiveStage: String? get() = liveStageOverride ?: detail?.order?.stage
}

class StaffOrderDetailViewModel(
    private val orderId: String,
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffOrderDetailUiState())
    val uiState: StateFlow<StaffOrderDetailUiState> = _uiState.asStateFlow()

    private val clientRequestIds = mutableMapOf<String, String>()
    private var cooldownJob: Job? = null
    private var pollingJob: Job? = null
    private var editInitialForm: StaffEditForm? = null

    val realtimeTracker = OrderStatusChangeTracker(
        scope = viewModelScope,
        onStageChange = { id, stage ->
            if (id == orderId) {
                _uiState.update { it.copy(liveStageOverride = stage) }
                silentRefresh()
            }
        },
        onPaymentRefresh = { id ->
            if (id == orderId) silentRefresh()
        }
    )

    init {
        load()
        loadCatalogs()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = it.detail == null, errorMessage = null) }
        fetchDetail()
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        fetchDetail(refreshing = true)
    }

    fun silentRefresh() {
        fetchDetail(silent = true)
    }

    fun enablePollingFallback() {
        if (_uiState.value.realtimeFallbackPolling) return
        _uiState.update { it.copy(realtimeFallbackPolling = true) }
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(FALLBACK_POLL_INTERVAL_MS)
                fetchDetail(silent = true)
            }
        }
    }

    fun stopPollingFallback() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun advanceStage() {
        val state = _uiState.value
        if (state.isAdvancing || state.advanceCooldown) return
        val order = state.order ?: return
        val expectedStage = StaffOrderRules.stageValue(order).ifBlank {
            order.stage?.trim()?.uppercase(Locale.ROOT).orEmpty()
        }
        if (expectedStage.isBlank()) return
        val next = StaffOrderRules.nextStage(expectedStage) ?: return
        val key = "$orderId:$expectedStage"
        val requestId = clientRequestIds[key] ?: UUID.randomUUID().toString().also {
            clientRequestIds[key] = it
        }
        _uiState.update { it.copy(isAdvancing = true) }
        viewModelScope.launch {
            runCatching { repository.advanceShopOrder(orderId, expectedStage, requestId) }
                .onSuccess { updated ->
                    clientRequestIds.remove(key)
                    applyOrderUpdate(updated)
                    startCooldown()
                    _uiState.update {
                        it.copy(
                            isAdvancing = false,
                            notice = "Order ${updated.orderCode.ifBlank { order.orderCode }} moved to ${next.label}.",
                            actionSuccessVersion = it.actionSuccessVersion + 1
                        )
                    }
                    silentRefresh()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isAdvancing = false) }
                        onUnauthorized()
                        return@onFailure
                    }
                    if (StaffOrderRules.isStageConflict(error)) {
                        _uiState.update {
                            it.copy(
                                isAdvancing = false,
                                notice = StaffOrderRules.ADVANCE_STAGE_CHANGED_MESSAGE
                            )
                        }
                        silentRefresh()
                    } else {
                        _uiState.update {
                            it.copy(
                                isAdvancing = false,
                                notice = AuthErrorMapper.toUserMessage(error)
                            )
                        }
                    }
                }
        }
    }

    fun showCashDialog() {
        val order = _uiState.value.order ?: return
        if (!StaffOrderRules.mayRecordCashPayment(order)) return
        _uiState.update { it.copy(showCashDialog = true, cashError = null) }
    }

    fun dismissCashDialog() {
        if (_uiState.value.isRecordingCash) return
        _uiState.update { it.copy(showCashDialog = false, cashError = null) }
    }

    fun confirmCashPayment() {
        val state = _uiState.value
        if (state.isRecordingCash) return
        val order = state.order ?: return
        if (!StaffOrderRules.mayRecordCashPayment(order)) return
        _uiState.update { it.copy(isRecordingCash = true, cashError = null) }
        viewModelScope.launch {
            runCatching { repository.recordShopCashPayment(orderId) }
                .onSuccess { updated ->
                    applyOrderUpdate(updated)
                    _uiState.update {
                        it.copy(
                            isRecordingCash = false,
                            showCashDialog = false,
                            notice = "Cash payment recorded for ${updated.orderCode.ifBlank { order.orderCode }}.",
                            actionSuccessVersion = it.actionSuccessVersion + 1
                        )
                    }
                    silentRefresh()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isRecordingCash = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isRecordingCash = false,
                                cashError = AuthErrorMapper.toUserMessage(error)
                            )
                        }
                    }
                }
        }
    }

    fun showDeleteDialog() {
        val order = _uiState.value.order ?: return
        if (!StaffOrderRules.actionAvailability(order).canDelete) return
        _uiState.update { it.copy(showDeleteDialog = true, deleteReason = "", deleteError = null) }
    }

    fun dismissDeleteDialog() {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(showDeleteDialog = false, deleteReason = "", deleteError = null) }
    }

    fun onDeleteReasonChanged(reason: String) {
        if (reason.length > MAX_DELETE_REASON) return
        _uiState.update { it.copy(deleteReason = reason) }
    }

    fun confirmDelete() {
        val state = _uiState.value
        if (state.isDeleting) return
        val order = state.order ?: return
        if (!StaffOrderRules.actionAvailability(order).canDelete) return
        _uiState.update { it.copy(isDeleting = true, deleteError = null) }
        viewModelScope.launch {
            runCatching {
                repository.deleteShopOrder(orderId, StaffOrderRules.buildDeleteReason(state.deleteReason))
            }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            showDeleteDialog = false,
                            isDeleted = true,
                            actionSuccessVersion = it.actionSuccessVersion + 1
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isDeleting = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isDeleting = false,
                                deleteError = AuthErrorMapper.toUserMessage(error)
                            )
                        }
                    }
                }
        }
    }

    fun openEditDialog() {
        val order = _uiState.value.order ?: return
        if (!StaffOrderRules.actionAvailability(order).canEdit) return
        val form = buildEditForm(_uiState.value.detail, order)
        editInitialForm = form
        _uiState.update {
            it.copy(
                showEditDialog = true,
                editForm = form,
                editAttempted = false,
                editServerError = null,
                showDiscardConfirm = false
            )
        }
    }

    fun requestCloseEditDialog() {
        if (_uiState.value.isSavingEdit) return
        val form = _uiState.value.editForm
        if (form != null && form != editInitialForm) {
            _uiState.update { it.copy(showDiscardConfirm = true) }
        } else {
            closeEditDialog()
        }
    }

    fun dismissDiscardConfirm() {
        _uiState.update { it.copy(showDiscardConfirm = false) }
    }

    fun discardEdit() {
        closeEditDialog()
    }

    private fun closeEditDialog() {
        editInitialForm = null
        _uiState.update {
            it.copy(
                showEditDialog = false,
                editForm = null,
                showDiscardConfirm = false,
                editAttempted = false,
                editServerError = null
            )
        }
    }

    fun updateEditForm(transform: (StaffEditForm) -> StaffEditForm) {
        val form = _uiState.value.editForm ?: return
        _uiState.update { it.copy(editForm = transform(form)) }
    }

    fun addEditAddOnRow() {
        val form = _uiState.value.editForm ?: return
        _uiState.update {
            it.copy(editForm = form.copy(addOns = form.addOns + StaffEditAddOnRow()), editAttempted = false)
        }
    }

    fun updateEditAddOnRow(index: Int, row: StaffEditAddOnRow) {
        val form = _uiState.value.editForm ?: return
        if (index !in form.addOns.indices) return
        val rows = form.addOns.toMutableList()
        rows[index] = row
        _uiState.update { it.copy(editForm = form.copy(addOns = rows), editAttempted = false) }
    }

    fun removeEditAddOnRow(index: Int) {
        val form = _uiState.value.editForm ?: return
        if (index !in form.addOns.indices) return
        val rows = form.addOns.toMutableList()
        rows.removeAt(index)
        _uiState.update { it.copy(editForm = form.copy(addOns = rows), editAttempted = false) }
    }

    fun saveEdit() {
        val state = _uiState.value
        if (state.isSavingEdit) return
        val form = state.editForm ?: return
        val order = state.order ?: return
        val service = state.services.firstOrNull { it.id == form.serviceId }
        val validation = StaffOrderRules.validateEdit(form, service, order, state.addOns)
        if (!validation.isValid || validation.payload == null) {
            _uiState.update { it.copy(editAttempted = true, editServerError = null) }
            return
        }
        val payload: UpdateShopOrderRequest = validation.payload
        _uiState.update { it.copy(isSavingEdit = true, editServerError = null) }
        viewModelScope.launch {
            runCatching { repository.updateShopOrder(orderId, payload) }
                .onSuccess { updated ->
                    applyOrderUpdate(updated)
                    editInitialForm = null
                    _uiState.update {
                        it.copy(
                            isSavingEdit = false,
                            showEditDialog = false,
                            editForm = null,
                            editAttempted = false,
                            notice = "Order ${updated.orderCode.ifBlank { order.orderCode }} was updated.",
                            actionSuccessVersion = it.actionSuccessVersion + 1
                        )
                    }
                    silentRefresh()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isSavingEdit = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isSavingEdit = false,
                                editServerError = AuthErrorMapper.toUserMessage(error)
                            )
                        }
                    }
                }
        }
    }

    private fun applyOrderUpdate(updated: StaffOrderSummaryDto) {
        _uiState.update { current ->
            val detail = current.detail
            current.copy(
                detail = detail?.copy(order = updated),
                liveStageOverride = OrderStageProgression.retainOverride(
                    updated.stage,
                    current.liveStageOverride
                )
            )
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        _uiState.update { it.copy(advanceCooldown = true) }
        cooldownJob = viewModelScope.launch {
            delay(ADVANCE_COOLDOWN_MS)
            _uiState.update { it.copy(advanceCooldown = false) }
        }
    }

    private fun loadCatalogs() {
        _uiState.update { it.copy(isCatalogLoading = true) }
        viewModelScope.launch {
            val services = runCatching { repository.listShopServices() }
            if (services.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true) {
                _uiState.update { it.copy(isCatalogLoading = false) }
                onUnauthorized()
                return@launch
            }
            val addOns = runCatching { repository.listShopAddOns() }
            if (addOns.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true) {
                _uiState.update { it.copy(isCatalogLoading = false) }
                onUnauthorized()
                return@launch
            }
            _uiState.update {
                it.copy(
                    services = services.getOrDefault(it.services),
                    addOns = addOns.getOrDefault(it.addOns),
                    isCatalogLoading = false
                )
            }
        }
    }

    private fun fetchDetail(refreshing: Boolean = false, silent: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.getShopOrder(orderId) }
                .onSuccess { response ->
                    _uiState.update { current ->
                        current.copy(
                            detail = response,
                            liveStageOverride = OrderStageProgression.retainOverride(
                                response.order?.stage,
                                current.liveStageOverride
                            ),
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else if (!silent) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = AuthErrorMapper.toUserMessage(error)
                            )
                        }
                    } else if (refreshing) {
                        _uiState.update { it.copy(isRefreshing = false) }
                    }
                }
        }
    }

    private fun buildEditForm(detail: StaffOrderDetailResponse?, order: StaffOrderSummaryDto): StaffEditForm {
        val rows = detail?.invoice?.addOns.orEmpty()
            .filter { !it.id.isNullOrBlank() }
            .map { StaffEditAddOnRow(addOnId = it.id.orEmpty(), quantity = it.quantity.toString()) }
        return StaffEditForm(
            customerName = order.customerName,
            mobile = order.mobile,
            serviceId = order.serviceId.orEmpty(),
            quantity = quantityInput(order.effectiveQuantity),
            actualWeightKg = quantityInput(order.actualWeightKg),
            addOns = rows,
            notes = order.notes.orEmpty()
        )
    }

    private fun quantityInput(value: Double?): String {
        if (value == null || !value.isFinite()) return ""
        return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
    }

    override fun onCleared() {
        super.onCleared()
        cooldownJob?.cancel()
        stopPollingFallback()
        realtimeTracker.dispose()
    }

    companion object {
        const val FALLBACK_POLL_INTERVAL_MS = 10_000L
        const val ADVANCE_COOLDOWN_MS = 700L
        const val MAX_DELETE_REASON = 300

        fun provideFactory(
            orderId: String,
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StaffOrderDetailViewModel(orderId, repository, onUnauthorized) as T
            }
        }
    }
}
