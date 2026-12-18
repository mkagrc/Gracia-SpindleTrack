package com.example.spindletrack_android.ui.registration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.api.ShopHistoryEntryDto
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import com.example.spindletrack_android.data.registration.DownloadedRegistrationDocument
import com.example.spindletrack_android.data.registration.PendingDocument
import com.example.spindletrack_android.data.registration.PickedRegistrationFile
import com.example.spindletrack_android.data.registration.RegistrationMultipart
import com.example.spindletrack_android.data.registration.RegistrationToast
import com.example.spindletrack_android.data.registration.RegistrationToastType
import com.example.spindletrack_android.data.registration.ShopRegistrationFieldErrors
import com.example.spindletrack_android.data.registration.ShopRegistrationForm
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ShopRegistrationStatusUiState(
    val isLoading: Boolean = true,
    val registration: ShopRegistrationStatusDto? = null,
    val history: List<ShopHistoryEntryDto> = emptyList(),
    val editForm: ShopRegistrationForm = ShopRegistrationForm(),
    val editErrors: ShopRegistrationFieldErrors = ShopRegistrationFieldErrors(),
    val newDocuments: List<PendingDocument> = emptyList(),
    val isBusy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val toast: RegistrationToast? = null,
    val pendingRemoval: ShopDocumentDto? = null,
    val pendingWithdraw: Boolean = false,
    val dialogError: String? = null,
    val downloadRequest: DownloadedRegistrationDocument? = null,
    val downloadingDocumentId: String? = null,
    val navigateHomeSignal: Int = 0,
    val navigateRegisterSignal: Int = 0
)

class ShopRegistrationStatusViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val refreshSession: suspend () -> AuthSessionResponse,
    private val isCustomerSession: () -> Boolean
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShopRegistrationStatusUiState())
    val uiState: StateFlow<ShopRegistrationStatusUiState> = _uiState.asStateFlow()

    private var lastStatus: String? = null
    private var roleRefreshRequested = false
    private var pageVisible = true
    private var pollJob: Job? = null
    private var toastCounter = 0L

    init {
        viewModelScope.launch { loadRegistrationAndHistory() }
    }

    fun setPageVisible(visible: Boolean) {
        pageVisible = visible
        if (!visible) {
            pollJob?.cancel()
            pollJob = null
        } else {
            updatePolling()
        }
    }

    private fun nextToast(type: RegistrationToastType, message: String): RegistrationToast {
        toastCounter += 1
        return RegistrationToast(toastCounter, type, message)
    }

    private fun showToast(type: RegistrationToastType, message: String) {
        val toast = nextToast(type, message)
        _uiState.update { it.copy(toast = toast) }
    }

    fun consumeToast(id: Long) {
        _uiState.update { state ->
            if (state.toast?.id == id) state.copy(toast = null) else state
        }
    }

    fun reload() {
        viewModelScope.launch { loadRegistrationAndHistory() }
    }

    private suspend fun loadRegistrationAndHistory() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        val registrationResult = runCatching { repository.getShopRegistration() }
        registrationResult.onSuccess { data ->
            val previousStatus = lastStatus
            val currentStatus = data.status
            _uiState.update {
                it.copy(
                    registration = data,
                    editForm = ShopRegistrationRules.formFromRegistration(data),
                    editErrors = ShopRegistrationFieldErrors(),
                    isLoading = false
                )
            }
            if (previousStatus != null && previousStatus != currentStatus) {
                val message = ShopRegistrationRules.statusChangeToastMessage(currentStatus)
                if (message != null) {
                    showToast(
                        if (currentStatus == "ACTIVE") {
                            RegistrationToastType.SUCCESS
                        } else {
                            RegistrationToastType.ERROR
                        },
                        message
                    )
                }
            }
            lastStatus = currentStatus
            maybeRefreshRole(currentStatus)
            updatePolling()
        }.onFailure { error ->
            if (AuthErrorMapper.isUnauthorized(error)) {
                _uiState.update { it.copy(isLoading = false) }
                onUnauthorized()
                return
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = ShopRegistrationRules.apiErrorMessage(error)
                )
            }
        }

        val historyResult = runCatching { repository.getShopRegistrationHistory() }
        historyResult.onSuccess { entries ->
            _uiState.update { it.copy(history = entries) }
        }.onFailure {
            _uiState.update { it.copy(history = emptyList()) }
        }
    }

    private fun maybeRefreshRole(status: String?) {
        if (status != "ACTIVE" || !isCustomerSession() || roleRefreshRequested) return
        roleRefreshRequested = true
        viewModelScope.launch {
            runCatching { refreshSession() }
        }
    }

    private fun updatePolling() {
        pollJob?.cancel()
        pollJob = null
        val status = _uiState.value.registration?.status
        val shouldPoll = pageVisible && (status == "PENDING" || status == "CHANGES_REQUESTED")
        if (!shouldPoll) return
        pollJob = viewModelScope.launch {
            while (isActive && pageVisible) {
                delay(45_000)
                val currentStatus = _uiState.value.registration?.status
                if (pageVisible && (currentStatus == "PENDING" || currentStatus == "CHANGES_REQUESTED")) {
                    loadRegistrationAndHistory()
                }
            }
        }
    }

    private fun updateEditForm(
        transform: (ShopRegistrationForm) -> ShopRegistrationForm,
        clearErrors: (ShopRegistrationFieldErrors) -> ShopRegistrationFieldErrors = { it }
    ) {
        _uiState.update {
            it.copy(
                editForm = transform(it.editForm),
                editErrors = clearErrors(it.editErrors)
            )
        }
    }

    fun onEditShopNameChanged(value: String) = updateEditForm(
        { it.copy(shopName = value) },
        { it.copy(shopName = null) }
    )

    fun onEditBusinessTypeChanged(value: String) = updateEditForm(
        { it.copy(businessType = value) },
        { it.copy(businessType = null) }
    )

    fun onEditDescriptionChanged(value: String) = updateEditForm(
        { it.copy(description = value) },
        { it.copy(description = null) }
    )

    fun onEditAddressChanged(value: String) = updateEditForm(
        { it.copy(address = value) },
        { it.copy(address = null) }
    )

    fun onEditMunicipalityChanged(value: String) = updateEditForm(
        { ShopRegistrationRules.updateMunicipality(it, value) },
        { it.copy(municipality = null, province = null) }
    )

    fun onEditProvinceChanged(value: String) = updateEditForm(
        { it.copy(province = value) },
        { it.copy(province = null) }
    )

    fun onEditContactNumberChanged(value: String) = updateEditForm(
        { it.copy(contactNumber = value) },
        { it.copy(contactNumber = null) }
    )

    fun onEditBusinessEmailChanged(value: String) = updateEditForm(
        { it.copy(businessEmail = value) },
        { it.copy(businessEmail = null) }
    )

    fun onEditOwnerFullNameChanged(value: String) = updateEditForm(
        { it.copy(ownerFullName = value) },
        { it.copy(ownerFullName = null) }
    )

    fun onEditLatitudeChanged(value: String) = updateEditForm(
        { it.copy(latitude = value) },
        { it.copy(latitude = null) }
    )

    fun onEditLongitudeChanged(value: String) = updateEditForm(
        { it.copy(longitude = value) },
        { it.copy(latitude = null) }
    )

    fun onDocumentSelected(documentType: String, picked: PickedRegistrationFile) {
        val problem = ShopRegistrationRules.validateSelectedFile(
            picked.name,
            picked.mimeType,
            picked.sizeBytes
        )
        if (problem != null) {
            _uiState.update { it.copy(error = problem) }
            return
        }
        val document = PendingDocument(
            documentType = documentType,
            fileName = picked.name,
            mimeType = picked.mimeType,
            sizeBytes = picked.sizeBytes,
            bytes = picked.bytes
        )
        _uiState.update { state ->
            state.copy(
                error = null,
                newDocuments = state.newDocuments
                    .filter { it.documentType != documentType } + document
            )
        }
    }

    fun onDocumentSelectionFailed() {
        _uiState.update { it.copy(error = ShopRegistrationRules.FILE_READ_ERROR) }
    }

    fun onDocumentCleared(documentType: String) {
        _uiState.update { state ->
            state.copy(newDocuments = state.newDocuments.filter { it.documentType != documentType })
        }
    }

    fun downloadDocument(doc: ShopDocumentDto) {
        if (_uiState.value.downloadingDocumentId != null) return
        _uiState.update { it.copy(error = null, downloadingDocumentId = doc.id) }
        viewModelScope.launch {
            try {
                val bytes = repository.downloadShopDocument(doc.id)
                val fileName = doc.originalFilename?.takeIf { it.isNotBlank() }
                    ?: "verification-document"
                val mime = doc.contentType?.takeIf { it.isNotBlank() }
                    ?: "application/octet-stream"
                _uiState.update {
                    it.copy(
                        downloadingDocumentId = null,
                        downloadRequest = DownloadedRegistrationDocument(
                            documentId = doc.id,
                            fileName = fileName,
                            mimeType = mime,
                            bytes = bytes
                        )
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(downloadingDocumentId = null) }
                    onUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        downloadingDocumentId = null,
                        error = ShopRegistrationRules.apiErrorMessage(
                            error,
                            ShopRegistrationRules.DOCUMENT_OPEN_FALLBACK
                        )
                    )
                }
            }
        }
    }

    fun consumeDownloadRequest() {
        _uiState.update { it.copy(downloadRequest = null) }
    }

    fun onDownloadSaveFailed() {
        _uiState.update { it.copy(error = ShopRegistrationRules.DOCUMENT_OPEN_FALLBACK) }
    }

    fun resubmit() {
        val state = _uiState.value
        if (state.isBusy) return
        val registration = state.registration ?: return
        val fieldErrors = ShopRegistrationRules.validateFieldRules(state.editForm)
        if (fieldErrors.hasErrors) {
            _uiState.update { it.copy(editErrors = fieldErrors) }
            return
        }
        val existing = registration.documents.orEmpty()
        val documentProblem = ShopRegistrationRules.validateResubmitDocuments(existing, state.newDocuments)
        if (documentProblem != null) {
            _uiState.update { it.copy(error = documentProblem) }
            return
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                error = null,
                notice = null,
                editErrors = ShopRegistrationFieldErrors()
            )
        }
        viewModelScope.launch {
            try {
                val payload = ShopRegistrationRules.buildResubmitPayload(
                    state.editForm,
                    registration.termsVersion
                )
                val parts = RegistrationMultipart.resubmitParts(payload, state.newDocuments)
                repository.resubmitShopRegistration(parts)
                _uiState.update {
                    it.copy(
                        newDocuments = emptyList(),
                        notice = ShopRegistrationRules.RESUBMIT_SUCCESS
                    )
                }
                loadRegistrationAndHistory()
                _uiState.update { it.copy(isBusy = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isBusy = false) }
                    onUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = ShopRegistrationRules.apiErrorMessage(
                            error,
                            ShopRegistrationRules.RESUBMIT_FALLBACK
                        )
                    )
                }
            }
        }
    }

    fun replaceDocument(doc: ShopDocumentDto, picked: PickedRegistrationFile) {
        val problem = ShopRegistrationRules.validateSelectedFile(
            picked.name,
            picked.mimeType,
            picked.sizeBytes
        )
        if (problem != null) {
            _uiState.update { it.copy(error = problem) }
            return
        }
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                val parts = RegistrationMultipart.replacementParts(
                    doc.documentType.orEmpty(),
                    picked
                )
                repository.replaceShopRegistrationDocument(doc.id, parts)
                val replaced = doc.originalFilename.orEmpty()
                val toast = nextToast(
                    RegistrationToastType.SUCCESS,
                    "Replaced $replaced with ${picked.name}."
                )
                _uiState.update { it.copy(isBusy = false, toast = toast) }
                loadRegistrationAndHistory()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isBusy = false) }
                    onUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = ShopRegistrationRules.apiErrorMessage(
                            error,
                            ShopRegistrationRules.REPLACE_FALLBACK
                        )
                    )
                }
            }
        }
    }

    fun requestRemoveDocument(doc: ShopDocumentDto) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(pendingRemoval = doc, dialogError = null) }
    }

    fun dismissRemoveDialog() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(pendingRemoval = null, dialogError = null) }
    }

    fun confirmRemoveDocument() {
        val state = _uiState.value
        val doc = state.pendingRemoval ?: return
        if (state.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null, notice = null, dialogError = null) }
        viewModelScope.launch {
            try {
                repository.deleteShopRegistrationDocument(doc.id)
                val shopName = state.registration?.shopName.orEmpty()
                val toast = nextToast(
                    RegistrationToastType.SUCCESS,
                    "Removed ${doc.originalFilename.orEmpty()} from $shopName."
                )
                _uiState.update {
                    it.copy(
                        pendingRemoval = null,
                        isBusy = false,
                        toast = toast
                    )
                }
                loadRegistrationAndHistory()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isBusy = false, pendingRemoval = null) }
                    onUnauthorized()
                    return@launch
                }
                val message = ShopRegistrationRules.apiErrorMessage(error)
                val toast = nextToast(RegistrationToastType.ERROR, message)
                _uiState.update {
                    it.copy(isBusy = false, dialogError = message, toast = toast)
                }
            }
        }
    }

    fun requestWithdraw() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(pendingWithdraw = true, dialogError = null) }
    }

    fun dismissWithdrawDialog() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(pendingWithdraw = false, dialogError = null) }
    }

    fun confirmWithdraw() {
        val state = _uiState.value
        if (state.isBusy || !state.pendingWithdraw) return
        _uiState.update { it.copy(isBusy = true, error = null, dialogError = null) }
        viewModelScope.launch {
            try {
                repository.withdrawShopRegistration()
                _uiState.update { it.copy(pendingWithdraw = false) }
                refreshSession()
                val toast = nextToast(RegistrationToastType.SUCCESS, ShopRegistrationRules.WITHDRAW_SUCCESS)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        toast = toast,
                        navigateHomeSignal = it.navigateHomeSignal + 1
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isBusy = false, pendingWithdraw = false) }
                    onUnauthorized()
                    return@launch
                }
                val message = ShopRegistrationRules.apiErrorMessage(
                    error,
                    ShopRegistrationRules.WITHDRAW_FALLBACK
                )
                val toast = nextToast(RegistrationToastType.ERROR, message)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingWithdraw = false,
                        toast = toast
                    )
                }
            }
        }
    }

    fun startNewApplication() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                repository.startNewShopApplication()
                refreshSession()
                val toast = nextToast(RegistrationToastType.SUCCESS, ShopRegistrationRules.START_NEW_SUCCESS)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        toast = toast,
                        navigateRegisterSignal = it.navigateRegisterSignal + 1
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isBusy = false) }
                    onUnauthorized()
                    return@launch
                }
                val toast = nextToast(
                    RegistrationToastType.ERROR,
                    ShopRegistrationRules.apiErrorMessage(
                        error,
                        ShopRegistrationRules.START_NEW_FALLBACK
                    )
                )
                _uiState.update { it.copy(isBusy = false, toast = toast) }
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            refreshSession: suspend () -> AuthSessionResponse,
            isCustomerSession: () -> Boolean
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ShopRegistrationStatusViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    refreshSession = refreshSession,
                    isCustomerSession = isCustomerSession
                ) as T
        }
    }
}
