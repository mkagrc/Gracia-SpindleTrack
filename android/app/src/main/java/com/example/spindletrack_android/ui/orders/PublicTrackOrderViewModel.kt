package com.example.spindletrack_android.ui.orders

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthValidation
import com.example.spindletrack_android.auth.PhilippineMobile
import com.example.spindletrack_android.data.api.ApiClient
import com.example.spindletrack_android.data.api.PublicOrderLookupResponse
import com.example.spindletrack_android.data.api.PublicOrdersApi
import com.example.spindletrack_android.data.orders.LaundryStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.util.Locale

data class PublicTrackOrderUiState(
    val orderCode: String = "",
    val mobile: String = "",
    val orderCodeError: String? = null,
    val mobileError: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val result: PublicOrderLookupResponse? = null
)

class PublicTrackOrderViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val publicOrdersApi: PublicOrdersApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PublicTrackOrderUiState(
            orderCode = savedStateHandle[KEY_ORDER_CODE] ?: "",
            mobile = savedStateHandle[KEY_MOBILE] ?: ""
        )
    )
    val uiState: StateFlow<PublicTrackOrderUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    fun onOrderCodeChanged(value: String) {
        savedStateHandle[KEY_ORDER_CODE] = value
        _uiState.value = _uiState.value.copy(
            orderCode = value,
            orderCodeError = null,
            errorMessage = null
        )
    }

    fun onMobileChanged(value: String) {
        savedStateHandle[KEY_MOBILE] = value
        _uiState.value = _uiState.value.copy(
            mobile = value,
            mobileError = null,
            errorMessage = null
        )
    }

    fun validateOrderCodeOnBlur() {
        val code = _uiState.value.orderCode.trim()
        val error = if (code.isEmpty()) "Enter your order code." else null
        _uiState.value = _uiState.value.copy(orderCodeError = error)
    }

    fun validateMobileOnBlur() {
        val error = AuthValidation.validateMobile(_uiState.value.mobile, required = true)
        _uiState.value = _uiState.value.copy(mobileError = error)
    }

    fun lookup() {
        val current = _uiState.value
        if (current.isLoading) return

        val trimmedCode = current.orderCode.trim().uppercase(Locale.ROOT)
        val codeError = if (trimmedCode.isEmpty()) "Enter your order code." else null
        val mobileError = AuthValidation.validateMobile(current.mobile, required = true)
        val normalizedMobile = PhilippineMobile.normalize(current.mobile)

        if (codeError != null || mobileError != null || normalizedMobile == null) {
            _uiState.value = current.copy(
                orderCodeError = codeError,
                mobileError = mobileError ?: PhilippineMobile.ERROR_MESSAGE
            )
            return
        }

        _uiState.value = current.copy(
            isLoading = true,
            orderCodeError = null,
            mobileError = null,
            errorMessage = null
        )
        viewModelScope.launch {
            runCatching { publicOrdersApi.lookupOrder(trimmedCode, normalizedMobile) }
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = null,
                        result = response
                    )
                    startPollingIfNeeded(trimmedCode, normalizedMobile, response.currentStage)
                }
                .onFailure { error ->
                    stopPolling()
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        result = null,
                        errorMessage = mapPublicLookupError(error)
                    )
                }
        }
    }

    fun clearResult() {
        stopPolling()
        _uiState.value = _uiState.value.copy(result = null, errorMessage = null)
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun startPollingIfNeeded(
        orderCode: String,
        mobile: String,
        currentStage: String?
    ) {
        stopPolling()
        if (LaundryStage.fromApiValue(currentStage) == LaundryStage.CLAIMED) return
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                runCatching { publicOrdersApi.lookupOrder(orderCode, mobile) }
                    .onSuccess { response ->
                        _uiState.value = _uiState.value.copy(result = response)
                        if (LaundryStage.fromApiValue(response.currentStage) == LaundryStage.CLAIMED) {
                            stopPolling()
                        }
                    }
            }
        }
    }

    private fun mapPublicLookupError(error: Throwable): String {
        if (error is HttpException && (error.code() == 404 || error.code() == 400)) {
            return GENERIC_NOT_FOUND_MESSAGE
        }
        return AuthErrorMapper.toUserMessage(error)
    }

    override fun onCleared() {
        super.onCleared()
        stopPolling()
    }

    companion object {
        const val POLL_INTERVAL_MS = 10_000L
        const val GENERIC_NOT_FOUND_MESSAGE =
            "We couldn't find that order. Check the code and mobile number."

        private const val KEY_ORDER_CODE = "track_order_code"
        private const val KEY_MOBILE = "track_mobile"

        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return PublicTrackOrderViewModel(
                    savedStateHandle = extras.createSavedStateHandle(),
                    publicOrdersApi = ApiClient.createPublicOrdersApi()
                ) as T
            }
        }
    }
}
