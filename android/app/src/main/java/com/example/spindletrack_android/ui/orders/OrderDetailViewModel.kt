package com.example.spindletrack_android.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.api.OrderRatingDto
import com.example.spindletrack_android.data.api.OrderRatingRequest
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.orders.CustomerPayPalRules
import com.example.spindletrack_android.data.orders.InvoicePdfRules
import com.example.spindletrack_android.data.orders.OrderRatingRules
import com.example.spindletrack_android.data.orders.OrderStageProgression
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import com.example.spindletrack_android.data.orders.PayPalRedirectKind
import com.example.spindletrack_android.data.orders.PayPalReturnParser
import com.example.spindletrack_android.data.orders.RatingEditState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class OrderDetailUiState(
    val detail: CustomerOrderDetailResponse? = null,
    val profile: ProfileResponse? = null,
    val liveStageOverride: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val realtimeFallbackPolling: Boolean = false,
    val isStartingPayPal: Boolean = false,
    val isConfirmingPayPal: Boolean = false,
    val isSyncingPayment: Boolean = false,
    val paypalCheckoutUrl: String? = null,
    val paypalOrderId: String? = null,
    val paypalMessage: String? = null,
    val paypalMessageIsError: Boolean = false,
    val rating: OrderRatingDto? = null,
    val ratingLoaded: Boolean = false,
    val ratingSaving: Boolean = false,
    val ratingEdit: RatingEditState = RatingEditState(),
    val ratingNotice: String? = null,
    val invoiceActionBusy: Boolean = false,
    val invoiceNotice: String? = null
) {
    val effectiveStage: String?
        get() = liveStageOverride ?: detail?.order?.stage

    val ratingEligible: Boolean
        get() = OrderRatingRules.isEligible(effectiveStage)
}

class OrderDetailViewModel(
    private val orderId: String,
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrderDetailUiState())
    val uiState: StateFlow<OrderDetailUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var ratingJob: Job? = null
    private var clientRequestId: String? = null
    private var lastPaymentSyncAtMs: Long = 0L

    val realtimeTracker = OrderStatusChangeTracker(
        scope = viewModelScope,
        onStageChange = { id, stage ->
            if (id == orderId) {
                _uiState.update { it.copy(liveStageOverride = stage) }
                syncRatingForStage()
                silentRefresh()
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
        loadProfile()
    }

    fun load() {
        _uiState.update {
            it.copy(isLoading = it.detail == null, errorMessage = null)
        }
        fetchDetail(fromRefresh = false)
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        fetchDetail(fromRefresh = true)
        if (_uiState.value.ratingEligible) {
            fetchRating(force = true)
        }
    }

    fun startRatingEdit() {
        val state = _uiState.value
        if (!state.ratingEligible || state.rating == null) return
        _uiState.update {
            it.copy(ratingEdit = OrderRatingRules.beginEdit(state.rating))
        }
    }

    fun selectRatingStars(stars: Int) {
        _uiState.update {
            it.copy(ratingEdit = OrderRatingRules.selectStars(it.ratingEdit, stars))
        }
    }

    fun hoverRatingStars(stars: Int) {
        _uiState.update {
            it.copy(ratingEdit = OrderRatingRules.hoverStars(it.ratingEdit, stars))
        }
    }

    fun onRatingCommentChange(value: String) {
        _uiState.update {
            it.copy(ratingEdit = OrderRatingRules.updateComment(it.ratingEdit, value))
        }
    }

    fun cancelRatingEdit() {
        _uiState.update { it.copy(ratingEdit = OrderRatingRules.cancelEdit()) }
    }

    fun submitRating() {
        val state = _uiState.value
        if (state.ratingSaving || !state.ratingEligible) return
        val validation = OrderRatingRules.submitError(state.ratingEdit)
        if (validation != null) {
            _uiState.update {
                it.copy(ratingEdit = it.ratingEdit.copy(error = validation))
            }
            return
        }
        val stars = state.ratingEdit.stars
        val comment = state.ratingEdit.comment
        val request = OrderRatingRules.buildRequest(stars, comment)
        _uiState.update {
            it.copy(
                ratingSaving = true,
                ratingEdit = it.ratingEdit.copy(error = null)
            )
        }
        viewModelScope.launch {
            runCatching { repository.putOrderRating(orderId, request) }
                .onSuccess { saved ->
                    val normalized = OrderRatingRules.normalizeRating(saved)
                        ?: OrderRatingDto(stars = stars, comment = request.comment)
                    _uiState.update {
                        it.copy(
                            rating = normalized,
                            ratingLoaded = true,
                            ratingSaving = false,
                            ratingEdit = RatingEditState(),
                            ratingNotice = OrderRatingRules.SUCCESS_MESSAGE
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(ratingSaving = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update { current ->
                            current.copy(
                                ratingSaving = false,
                                ratingEdit = current.ratingEdit.copy(
                                    error = OrderRatingRules.errorMessage(error)
                                )
                            )
                        }
                    }
                }
        }
    }

    fun consumeRatingNotice() {
        _uiState.update { it.copy(ratingNotice = null) }
    }

    fun runInvoiceAction(fallbackError: String, action: suspend () -> String?) {
        if (_uiState.value.invoiceActionBusy) return
        _uiState.update { it.copy(invoiceActionBusy = true, invoiceNotice = null) }
        viewModelScope.launch {
            val notice = try {
                action()
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (AuthErrorMapper.isUnauthorized(error)) {
                    onUnauthorized()
                    null
                } else {
                    InvoicePdfRules.errorMessage(error, fallbackError)
                }
            }
            _uiState.update { it.copy(invoiceActionBusy = false, invoiceNotice = notice) }
        }
    }

    fun reportInvoiceNotice(message: String) {
        _uiState.update { it.copy(invoiceNotice = message) }
    }

    fun consumeInvoiceNotice() {
        _uiState.update { it.copy(invoiceNotice = null) }
    }

    fun silentRefresh() {
        fetchDetail(fromRefresh = false, silent = true)
    }

    fun onScreenResumed() {
        val order = _uiState.value.detail?.order ?: return
        if (CustomerPayPalRules.shouldSyncPayment(order)) {
            syncPayment(manual = false)
        }
    }

    fun enablePollingFallback() {
        if (_uiState.value.realtimeFallbackPolling) return
        _uiState.update { it.copy(realtimeFallbackPolling = true) }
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

    fun startPayPalPayment() {
        val state = _uiState.value
        val order = state.detail?.order ?: return
        if (state.isStartingPayPal || state.isConfirmingPayPal) return
        if (!CustomerPayPalRules.canPay(order)) return

        val sharedLink = CustomerPayPalRules.sharedLinkUrl(order)
        if (sharedLink != null) {
            _uiState.update {
                it.copy(
                    paypalCheckoutUrl = sharedLink,
                    paypalOrderId = order.paypalOrderId,
                    paypalMessage = null,
                    paypalMessageIsError = false
                )
            }
            return
        }

        val requestId = clientRequestId ?: UUID.randomUUID().toString().also { clientRequestId = it }
        _uiState.update {
            it.copy(
                isStartingPayPal = true,
                paypalMessage = null,
                paypalMessageIsError = false
            )
        }
        viewModelScope.launch {
            runCatching { repository.createPayPalOrder(orderId, requestId) }
                .onSuccess { response ->
                    val approvalUrl = response.effectiveApprovalUrl
                    val paypalOrderId = response.effectivePayPalOrderId
                    if (approvalUrl.isNullOrBlank()) {
                        clientRequestId = null
                        _uiState.update {
                            it.copy(
                                isStartingPayPal = false,
                                paypalMessage = "PayPal checkout link is unavailable. Please try again.",
                                paypalMessageIsError = true
                            )
                        }
                        return@onSuccess
                    }
                    _uiState.update { current ->
                        val updatedDetail = current.detail?.let { detail ->
                            val updatedOrder = detail.order?.copy(paypalOrderId = paypalOrderId ?: detail.order.paypalOrderId)
                            detail.copy(order = updatedOrder)
                        }
                        current.copy(
                            detail = updatedDetail,
                            isStartingPayPal = false,
                            paypalCheckoutUrl = approvalUrl,
                            paypalOrderId = paypalOrderId,
                            paypalMessage = null,
                            paypalMessageIsError = false
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isStartingPayPal = false) }
                        onUnauthorized()
                    } else {
                        clientRequestId = null
                        _uiState.update {
                            it.copy(
                                isStartingPayPal = false,
                                paypalMessage = AuthErrorMapper.toUserMessage(error),
                                paypalMessageIsError = true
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
        val expectedOrderId = redirect.orderId
        if (!expectedOrderId.isNullOrBlank() && expectedOrderId != orderId) {
            _uiState.update {
                it.copy(
                    paypalCheckoutUrl = null,
                    paypalMessage = "This PayPal result belongs to a different order.",
                    paypalMessageIsError = true
                )
            }
            return true
        }

        if (redirect.kind == PayPalRedirectKind.CANCEL) {
            _uiState.update {
                it.copy(
                    paypalCheckoutUrl = null,
                    isConfirmingPayPal = false,
                    paypalMessage = "PayPal checkout was cancelled. No payment was taken.",
                    paypalMessageIsError = false
                )
            }
            return true
        }

        if (_uiState.value.isConfirmingPayPal) return true

        val token = redirect.token
        if (token.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    paypalCheckoutUrl = null,
                    paypalMessage = "PayPal did not return a payment reference. Refresh the payment status instead.",
                    paypalMessageIsError = true
                )
            }
            return true
        }

        val expectedToken = _uiState.value.paypalOrderId
        if (!expectedToken.isNullOrBlank() && token != expectedToken) {
            _uiState.update {
                it.copy(
                    paypalCheckoutUrl = null,
                    paypalMessage = "PayPal returned an unexpected payment reference.",
                    paypalMessageIsError = true
                )
            }
            return true
        }

        _uiState.update { it.copy(paypalCheckoutUrl = null) }
        confirmPayPalCapture(token)
        return true
    }

    fun closePayPalCheckout() {
        if (_uiState.value.paypalCheckoutUrl == null) return
        _uiState.update {
            it.copy(
                paypalCheckoutUrl = null,
                paypalMessage = "PayPal checkout was closed. If you completed the payment, refresh the payment status.",
                paypalMessageIsError = false
            )
        }
        syncPayment(manual = false)
    }

    fun syncPayment(manual: Boolean = true) {
        val state = _uiState.value
        val order = state.detail?.order ?: return
        if (state.isSyncingPayment || state.isConfirmingPayPal) return
        if (order.paymentStatus?.trim()?.uppercase() == "PAID") {
            if (manual) {
                _uiState.update {
                    it.copy(paypalMessage = "This order is already paid.", paypalMessageIsError = false)
                }
            }
            return
        }
        if (!manual && System.currentTimeMillis() - lastPaymentSyncAtMs < MIN_SYNC_INTERVAL_MS) return
        if (order.paypalOrderId.isNullOrBlank() && order.paymentLinkUrl.isNullOrBlank()) {
            silentRefresh()
            if (manual) {
                _uiState.update {
                    it.copy(
                        paypalMessage = "No PayPal payment has been started for this order yet.",
                        paypalMessageIsError = false
                    )
                }
            }
            return
        }

        lastPaymentSyncAtMs = System.currentTimeMillis()
        _uiState.update { it.copy(isSyncingPayment = true) }
        viewModelScope.launch {
            runCatching { repository.syncPayPalPayment(orderId) }
                .onSuccess { result ->
                    val paid = result.paymentStatus?.trim()?.uppercase() == "PAID"
                    _uiState.update { current ->
                        current.copy(
                            isSyncingPayment = false,
                            paypalMessage = when {
                                paid -> "Payment received."
                                manual -> "Payment is still pending with PayPal."
                                else -> current.paypalMessage
                            },
                            paypalMessageIsError = false
                        )
                    }
                    silentRefresh()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isSyncingPayment = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update { current ->
                            current.copy(
                                isSyncingPayment = false,
                                paypalMessage = if (manual) {
                                    AuthErrorMapper.toUserMessage(error)
                                } else {
                                    current.paypalMessage
                                },
                                paypalMessageIsError = manual
                            )
                        }
                        silentRefresh()
                    }
                }
        }
    }

    fun loadProfile() {
        viewModelScope.launch {
            runCatching { repository.getProfile() }
                .onSuccess { profile ->
                    _uiState.update { it.copy(profile = profile) }
                }
        }
    }

    private fun confirmPayPalCapture(token: String) {
        _uiState.update {
            it.copy(
                isConfirmingPayPal = true,
                paypalMessage = "Confirming your PayPal payment…",
                paypalMessageIsError = false
            )
        }
        viewModelScope.launch {
            runCatching { repository.capturePayPalOrder(orderId, token) }
                .onSuccess { result ->
                    val paid = result.paymentStatus?.trim()?.uppercase() == "PAID"
                    _uiState.update {
                        it.copy(
                            isConfirmingPayPal = false,
                            paypalMessage = if (paid) {
                                "Payment received."
                            } else {
                                "Payment is still processing with PayPal."
                            },
                            paypalMessageIsError = false
                        )
                    }
                    silentRefresh()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isConfirmingPayPal = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isConfirmingPayPal = false,
                                paypalMessage = AuthErrorMapper.toUserMessage(error),
                                paypalMessageIsError = true
                            )
                        }
                        silentRefresh()
                    }
                }
        }
    }

    private fun fetchDetail(fromRefresh: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.getMyOrder(orderId) }
                .onSuccess { response ->
                    _uiState.update { current ->
                        val override = OrderStageProgression.retainOverride(
                            response.order?.stage,
                            current.liveStageOverride
                        )
                        current.copy(
                            detail = response,
                            liveStageOverride = override,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                    syncRatingForStage(force = fromRefresh && !silent)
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
                    } else if (fromRefresh) {
                        _uiState.update { it.copy(isRefreshing = false) }
                    }
                }
        }
    }

    private fun syncRatingForStage(force: Boolean = false) {
        val state = _uiState.value
        if (!state.ratingEligible) {
            ratingJob?.cancel()
            ratingJob = null
            _uiState.update {
                it.copy(
                    rating = null,
                    ratingLoaded = false,
                    ratingSaving = false,
                    ratingEdit = RatingEditState()
                )
            }
            return
        }
        if (force || !state.ratingLoaded) {
            fetchRating(force = force || !state.ratingLoaded)
        }
    }

    private fun fetchRating(force: Boolean = false) {
        if (ratingJob?.isActive == true) return
        val alreadyLoaded = _uiState.value.ratingLoaded
        if (!alreadyLoaded) {
            _uiState.update { it.copy(ratingLoaded = false) }
        }
        ratingJob = viewModelScope.launch {
            runCatching { repository.getOrderRating(orderId) }
                .onSuccess { dto ->
                    _uiState.update { current ->
                        current.copy(
                            rating = OrderRatingRules.normalizeRating(dto),
                            ratingLoaded = true,
                            ratingEdit = if (current.ratingEdit.editing) {
                                current.ratingEdit
                            } else {
                                RatingEditState()
                            }
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(ratingLoaded = true) }
                        onUnauthorized()
                    } else {
                        _uiState.update { current ->
                            current.copy(
                                rating = if (alreadyLoaded && !force) current.rating else null,
                                ratingLoaded = true
                            )
                        }
                    }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPollingFallback()
        ratingJob?.cancel()
        realtimeTracker.dispose()
    }

    companion object {
        const val FALLBACK_POLL_INTERVAL_MS = 10_000L
        const val MIN_SYNC_INTERVAL_MS = 3_000L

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
