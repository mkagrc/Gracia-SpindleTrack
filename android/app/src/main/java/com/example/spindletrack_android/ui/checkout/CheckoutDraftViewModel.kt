package com.example.spindletrack_android.ui.checkout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.checkout.CheckoutDraftRealtimeListener
import com.example.spindletrack_android.data.checkout.CheckoutDraftRules
import com.example.spindletrack_android.data.orders.PayPalReturnParser
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.util.UUID

data class CheckoutDraftUiState(
    val draft: CheckoutDraftDto? = null,
    val sheetVisible: Boolean = false,
    val paid: Boolean = false,
    val awaitingFinalOrder: Boolean = false,
    val isStartingPayPal: Boolean = false,
    val isCapturing: Boolean = false,
    val isSyncing: Boolean = false,
    val isDeclining: Boolean = false,
    val paypalCheckoutUrl: String? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val notice: String? = null,
    val orderToOpen: String? = null,
    val ordersRefreshSignal: Int = 0
) {
    val isBusy: Boolean
        get() = isStartingPayPal || isCapturing || isSyncing || isDeclining
}

class CheckoutDraftViewModel(
    private val repository: AuthRepository,
    private val firebaseDatabase: FirebaseDatabase,
    private val customerUid: String?,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(CheckoutDraftUiState())
    val uiState: StateFlow<CheckoutDraftUiState> = _uiState.asStateFlow()

    private val realtimeListener: CheckoutDraftRealtimeListener?
    private var fallbackPollJob: Job? = null
    private var finalOrderPollJob: Job? = null
    private var finalOrderPollDraftId: String? = null
    private var dismissedDraftId: String? = null
    private var payRequestDraftId: String? = null
    private var payRequestId: String? = null
    private var pendingPaypalOrderId: String? = null
    private val openedOrderIds = mutableSetOf<String>()

    init {
        realtimeListener = customerUid?.takeIf { it.isNotBlank() }?.let { uid ->
            CheckoutDraftRealtimeListener(
                firebaseDatabase = firebaseDatabase,
                customerUid = uid,
                onChanged = { refreshActive() },
                onPermissionError = { enableFallbackPolling() }
            ).also { it.subscribe() }
        }
        refreshActive()
    }

    fun onForeground() {
        refreshActive()
    }

    fun startPayPal() {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.isBusy || state.paypalCheckoutUrl != null) return
        if (!CheckoutDraftRules.canPay(draft)) return

        val requestId = payRequestId?.takeIf { payRequestDraftId == draft.id }
            ?: UUID.randomUUID().toString().also {
                payRequestDraftId = draft.id
                payRequestId = it
            }
        _uiState.update { it.copy(isStartingPayPal = true, message = null, messageIsError = false) }
        viewModelScope.launch {
            runCatching { repository.createCheckoutDraftPayPalOrder(draft.id, requestId) }
                .onSuccess { result ->
                    val approvalUrl = result.effectiveApprovalUrl?.trim().orEmpty()
                    val paypalOrderId = result.effectivePayPalOrderId?.trim().orEmpty()
                    if (approvalUrl.isEmpty()) {
                        clearPayRequest(draft.id)
                        _uiState.update {
                            it.copy(
                                isStartingPayPal = false,
                                message = "PayPal checkout link is unavailable. Please try again.",
                                messageIsError = true
                            )
                        }
                        return@onSuccess
                    }
                    pendingPaypalOrderId = paypalOrderId.ifEmpty { null }
                    val updatedDraft = result.draft ?: draft.copy(
                        status = CheckoutDraftRules.PAYMENT_PENDING,
                        paypalOrderId = pendingPaypalOrderId,
                        approvalUrl = approvalUrl
                    )
                    _uiState.update {
                        it.copy(
                            draft = updatedDraft,
                            isStartingPayPal = false,
                            paypalCheckoutUrl = approvalUrl,
                            message = null,
                            messageIsError = false
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isStartingPayPal = false) }
                        onUnauthorized()
                    } else {
                        clearPayRequest(draft.id)
                        _uiState.update {
                            it.copy(
                                isStartingPayPal = false,
                                message = AuthErrorMapper.toUserMessage(error),
                                messageIsError = true
                            )
                        }
                    }
                }
        }
    }

    /**
     * Returns true when the URL is a PayPal return/cancel URL and the WebView should stop loading.
     */
    fun handlePayPalRedirect(rawUrl: String): Boolean {
        val redirect = PayPalReturnParser.parse(rawUrl) ?: return false
        val draft = _uiState.value.draft
        if (draft == null) {
            _uiState.update { it.copy(paypalCheckoutUrl = null) }
            return true
        }
        val token = pendingPaypalOrderId ?: draft.paypalOrderId
        return when (val decision = CheckoutDraftRules.redirectDecision(draft.id, token, redirect)) {
            CheckoutDraftRules.RedirectDecision.Ignore -> false

            is CheckoutDraftRules.RedirectDecision.Rejected -> {
                _uiState.update {
                    it.copy(paypalCheckoutUrl = null, message = decision.message, messageIsError = true)
                }
                true
            }

            CheckoutDraftRules.RedirectDecision.Cancelled -> {
                _uiState.update {
                    it.copy(
                        paypalCheckoutUrl = null,
                        message = "PayPal checkout was cancelled. No payment was taken.",
                        messageIsError = false
                    )
                }
                refreshDraftById(draft.id)
                true
            }

            is CheckoutDraftRules.RedirectDecision.Capture -> {
                _uiState.update { it.copy(paypalCheckoutUrl = null) }
                capturePayment(draft.id, decision.token)
                true
            }
        }
    }

    fun onPayPalDialogClosed() {
        val state = _uiState.value
        if (state.paypalCheckoutUrl == null) return
        _uiState.update {
            it.copy(
                paypalCheckoutUrl = null,
                message = "PayPal checkout was closed. If you completed the payment, refresh the payment status.",
                messageIsError = false
            )
        }
        state.draft?.let { refreshDraftById(it.id) }
    }

    fun syncPayment() {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.isBusy) return
        if (!CheckoutDraftRules.canSync(draft)) return
        _uiState.update { it.copy(isSyncing = true, message = null, messageIsError = false) }
        viewModelScope.launch {
            runCatching { repository.syncCheckoutDraftPayment(draft.id) }
                .onSuccess { result ->
                    val paid = result.status?.trim()?.uppercase() == CheckoutDraftRules.PAID
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            ordersRefreshSignal = if (paid) it.ordersRefreshSignal + 1 else it.ordersRefreshSignal
                        )
                    }
                    refreshDraftById(draft.id)
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isSyncing = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isSyncing = false,
                                message = AuthErrorMapper.toUserMessage(error),
                                messageIsError = true
                            )
                        }
                    }
                }
        }
    }

    fun decline() {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.isBusy) return
        _uiState.update { it.copy(isDeclining = true, message = null, messageIsError = false) }
        viewModelScope.launch {
            runCatching { repository.declineCheckoutDraft(draft.id) }
                .onSuccess {
                    dismissedDraftId = draft.id
                    stopFinalOrderPolling()
                    _uiState.update {
                        it.copy(
                            isDeclining = false,
                            draft = null,
                            sheetVisible = false,
                            paid = false,
                            awaitingFinalOrder = false,
                            paypalCheckoutUrl = null,
                            message = null,
                            notice = "Checkout declined. The shop has been notified."
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isDeclining = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isDeclining = false,
                                message = AuthErrorMapper.toUserMessage(error),
                                messageIsError = true
                            )
                        }
                    }
                }
        }
    }

    fun closeSheet() {
        _uiState.value.draft?.let { dismissedDraftId = it.id }
        _uiState.update { it.copy(sheetVisible = false) }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun consumeOrderToOpen() {
        _uiState.update { it.copy(orderToOpen = null) }
    }

    fun refresh() {
        refreshActive()
    }

    private fun refreshActive() {
        viewModelScope.launch {
            runCatching { repository.getActiveCheckoutDraft() }
                .onSuccess { draft ->
                    if (draft == null) {
                        onNoActiveDraft()
                    } else {
                        applyDraft(draft)
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) onUnauthorized()
                }
        }
    }

    private fun onNoActiveDraft() {
        val current = _uiState.value.draft
        if (current != null) {
            // The active lock can clear before payment (staff cancel/expiry) or after finalizing.
            // Fetch by id to learn the terminal status or the real order id.
            refreshDraftById(current.id)
        } else {
            hideSheetAndClear()
        }
    }

    private fun refreshDraftById(draftId: String, fromPoll: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.getCheckoutDraft(draftId) }
                .onSuccess { applyDraft(it) }
                .onFailure { error ->
                    when {
                        AuthErrorMapper.isUnauthorized(error) -> onUnauthorized()
                        isDraftGone(error) -> hideSheetAndClear()
                        !fromPoll -> Unit
                    }
                }
        }
    }

    private fun applyDraft(draft: CheckoutDraftDto) {
        if (!CheckoutDraftRules.isVisible(draft)) {
            onDraftNoLongerActive(draft)
            return
        }
        val finalOrderId = CheckoutDraftRules.finalOrderId(draft)
        if (finalOrderId != null) {
            openFinalOrder(draft, finalOrderId)
            return
        }
        val paid = CheckoutDraftRules.isPaid(draft)
        val dismissed = dismissedDraftId == draft.id
        _uiState.update {
            it.copy(
                draft = draft,
                sheetVisible = !dismissed,
                paid = paid,
                awaitingFinalOrder = paid,
                message = if (paid) null else it.message
            )
        }
        if (paid) {
            startFinalOrderPolling(draft.id)
        } else {
            stopFinalOrderPolling()
        }
    }

    private fun onDraftNoLongerActive(draft: CheckoutDraftDto) {
        val wasTracked = _uiState.value.draft != null
        dismissedDraftId = draft.id
        stopFinalOrderPolling()
        val status = CheckoutDraftRules.status(draft)
        val notice = when (status) {
            CheckoutDraftRules.EXPIRED -> "This checkout expired. Ask the shop to create a new checkout."
            CheckoutDraftRules.CANCELLED -> "This checkout is no longer active."
            CheckoutDraftRules.COMPLETED -> "This checkout was already completed."
            else -> "This checkout is no longer active."
        }
        _uiState.update {
            it.copy(
                draft = null,
                sheetVisible = false,
                paid = false,
                awaitingFinalOrder = false,
                paypalCheckoutUrl = null,
                message = null,
                notice = if (wasTracked) notice else it.notice
            )
        }
    }

    private fun openFinalOrder(draft: CheckoutDraftDto, orderId: String) {
        dismissedDraftId = draft.id
        stopFinalOrderPolling()
        val alreadyOpened = orderId in openedOrderIds
        openedOrderIds += orderId
        _uiState.update {
            it.copy(
                draft = draft,
                sheetVisible = false,
                paid = true,
                awaitingFinalOrder = false,
                paypalCheckoutUrl = null,
                message = null,
                orderToOpen = if (alreadyOpened) it.orderToOpen else orderId,
                ordersRefreshSignal = if (alreadyOpened) it.ordersRefreshSignal else it.ordersRefreshSignal + 1
            )
        }
    }

    private fun hideSheetAndClear() {
        stopFinalOrderPolling()
        _uiState.update {
            it.copy(
                draft = null,
                sheetVisible = false,
                paid = false,
                awaitingFinalOrder = false,
                paypalCheckoutUrl = null
            )
        }
    }

    private fun capturePayment(draftId: String, paypalOrderId: String) {
        if (_uiState.value.isCapturing) return
        _uiState.update {
            it.copy(
                isCapturing = true,
                message = "Confirming your PayPal payment…",
                messageIsError = false
            )
        }
        viewModelScope.launch {
            runCatching { repository.captureCheckoutDraftPayPalOrder(draftId, paypalOrderId) }
                .onSuccess { updated ->
                    val paid = CheckoutDraftRules.isPaid(updated)
                    _uiState.update {
                        it.copy(
                            isCapturing = false,
                            ordersRefreshSignal = if (paid) it.ordersRefreshSignal + 1 else it.ordersRefreshSignal
                        )
                    }
                    applyDraft(updated)
                    if (!paid) {
                        _uiState.update {
                            it.copy(
                                message = "Payment is still processing with PayPal. You can tap “I already paid” to check again.",
                                messageIsError = false
                            )
                        }
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isCapturing = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isCapturing = false,
                                message = AuthErrorMapper.toUserMessage(error),
                                messageIsError = true
                            )
                        }
                        refreshDraftById(draftId)
                    }
                }
        }
    }

    private fun enableFallbackPolling() {
        if (fallbackPollJob?.isActive == true) return
        fallbackPollJob = viewModelScope.launch {
            while (isActive) {
                delay(ACTIVE_POLL_INTERVAL_MS)
                refreshActive()
            }
        }
    }

    private fun startFinalOrderPolling(draftId: String) {
        if (finalOrderPollDraftId == draftId && finalOrderPollJob?.isActive == true) return
        finalOrderPollJob?.cancel()
        finalOrderPollDraftId = draftId
        finalOrderPollJob = viewModelScope.launch {
            while (isActive) {
                delay(FINAL_ORDER_POLL_INTERVAL_MS)
                refreshDraftById(draftId, fromPoll = true)
            }
        }
    }

    private fun stopFinalOrderPolling() {
        finalOrderPollJob?.cancel()
        finalOrderPollJob = null
        finalOrderPollDraftId = null
    }

    private fun clearPayRequest(draftId: String) {
        if (payRequestDraftId == draftId) {
            payRequestDraftId = null
            payRequestId = null
        }
    }

    private fun isDraftGone(error: Throwable): Boolean =
        error is HttpException && (error.code() == 404 || error.code() == 403)

    override fun onCleared() {
        super.onCleared()
        realtimeListener?.dispose()
        fallbackPollJob?.cancel()
        stopFinalOrderPolling()
    }

    companion object {
        const val ACTIVE_POLL_INTERVAL_MS = 10_000L
        const val FINAL_ORDER_POLL_INTERVAL_MS = 10_000L

        fun provideFactory(
            repository: AuthRepository,
            firebaseDatabase: FirebaseDatabase,
            customerUid: String?,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CheckoutDraftViewModel(
                    repository = repository,
                    firebaseDatabase = firebaseDatabase,
                    customerUid = customerUid,
                    onUnauthorized = onUnauthorized
                ) as T
            }
        }
    }
}
