package com.example.spindletrack_android.ui.registration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ShopRegistrationResultDto
import com.example.spindletrack_android.data.registration.PendingDocument
import com.example.spindletrack_android.data.registration.PickedRegistrationFile
import com.example.spindletrack_android.data.registration.RegistrationMultipart
import com.example.spindletrack_android.data.registration.ShopRegistrationDraftCodec
import com.example.spindletrack_android.data.registration.ShopRegistrationDraftStore
import com.example.spindletrack_android.data.registration.ShopRegistrationFieldErrors
import com.example.spindletrack_android.data.registration.ShopRegistrationForm
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShopRegistrationUiState(
    val form: ShopRegistrationForm = ShopRegistrationForm(),
    val documents: List<PendingDocument> = emptyList(),
    val currentStep: Int = 0,
    val fieldErrors: ShopRegistrationFieldErrors = ShopRegistrationFieldErrors(),
    val showMap: Boolean = false,
    val geoStatus: String = "",
    val isBusy: Boolean = false,
    val submitError: String? = null,
    val submitted: ShopRegistrationResultDto? = null
)

class ShopRegistrationViewModel(
    private val repository: AuthRepository,
    private val draftStore: ShopRegistrationDraftStore,
    defaultName: String,
    defaultEmail: String,
    private val onUnauthorized: () -> Unit,
    private val refreshSession: suspend () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ShopRegistrationUiState(
            form = ShopRegistrationDraftCodec.restore(
                draftStore.read(),
                defaultName = defaultName,
                defaultEmail = defaultEmail
            )
        )
    )
    val uiState: StateFlow<ShopRegistrationUiState> = _uiState.asStateFlow()

    init {
        persistDraft(_uiState.value.form)
    }

    private fun persistDraft(form: ShopRegistrationForm) {
        draftStore.write(form)
    }

    private fun updateForm(transform: (ShopRegistrationForm) -> ShopRegistrationForm) {
        val updated = transform(_uiState.value.form)
        _uiState.update { it.copy(form = updated) }
        persistDraft(updated)
    }

    fun onShopNameChanged(value: String) = updateForm { it.copy(shopName = value) }
    fun onBusinessTypeChanged(value: String) = updateForm { it.copy(businessType = value) }
    fun onDescriptionChanged(value: String) = updateForm { it.copy(description = value) }
    fun onContactNumberChanged(value: String) = updateForm { it.copy(contactNumber = value) }
    fun onBusinessEmailChanged(value: String) = updateForm { it.copy(businessEmail = value) }
    fun onAddressChanged(value: String) = updateForm { it.copy(address = value) }
    fun onMunicipalityChanged(value: String) = updateForm {
        ShopRegistrationRules.updateMunicipality(it, value)
    }
    fun onProvinceChanged(value: String) = updateForm { it.copy(province = value) }
    fun onOwnerFullNameChanged(value: String) = updateForm { it.copy(ownerFullName = value) }
    fun onAcceptedTermsChanged(value: Boolean) = updateForm { it.copy(acceptedTerms = value) }

    fun onLatitudeChanged(value: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(latitude = value),
                fieldErrors = it.fieldErrors.copy(latitude = null)
            )
        }
        persistDraft(_uiState.value.form)
    }

    fun onLongitudeChanged(value: String) {
        _uiState.update {
            it.copy(
                form = it.form.copy(longitude = value),
                fieldErrors = it.fieldErrors.copy(latitude = null)
            )
        }
        persistDraft(_uiState.value.form)
    }

    fun toggleMap() {
        _uiState.update { it.copy(showMap = !it.showMap) }
    }

    fun onLocationRequested() {
        _uiState.update { it.copy(geoStatus = ShopRegistrationRules.GEOLOCATION_REQUESTING) }
    }

    fun onLocationUnsupported() {
        _uiState.update { it.copy(geoStatus = ShopRegistrationRules.GEOLOCATION_UNSUPPORTED) }
    }

    fun onLocationPermissionDenied() {
        _uiState.update { it.copy(geoStatus = ShopRegistrationRules.GEOLOCATION_DENIED) }
    }

    fun onLocationFailed() {
        _uiState.update { it.copy(geoStatus = ShopRegistrationRules.GEOLOCATION_FAILED) }
    }

    fun onLocationResolved(latitude: Double, longitude: Double) {
        val lat = ShopRegistrationRules.formatCoordinateFromDevice(latitude)
        val lng = ShopRegistrationRules.formatCoordinateFromDevice(longitude)
        _uiState.update {
            it.copy(
                form = it.form.copy(latitude = lat, longitude = lng),
                showMap = true,
                geoStatus = ShopRegistrationRules.GEOLOCATION_SUCCESS,
                fieldErrors = it.fieldErrors.copy(latitude = null)
            )
        }
        persistDraft(_uiState.value.form)
    }

    fun onDocumentSelected(documentType: String, picked: PickedRegistrationFile) {
        val problem = ShopRegistrationRules.validateSelectedFile(
            picked.name,
            picked.mimeType,
            picked.sizeBytes
        )
        if (problem != null) {
            _uiState.update {
                it.copy(fieldErrors = it.fieldErrors.copy(documents = problem))
            }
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
                documents = state.documents.filter { it.documentType != documentType } + document,
                fieldErrors = state.fieldErrors.copy(documents = null)
            )
        }
    }

    fun onDocumentSelectionFailed() {
        _uiState.update {
            it.copy(fieldErrors = it.fieldErrors.copy(documents = ShopRegistrationRules.FILE_READ_ERROR))
        }
    }

    fun onDocumentCleared(documentType: String) {
        _uiState.update { state ->
            state.copy(documents = state.documents.filter { it.documentType != documentType })
        }
    }

    fun next() {
        val state = _uiState.value
        if (state.isBusy || state.submitted != null) return
        val errors = ShopRegistrationRules.validateStep(
            state.currentStep,
            state.form,
            state.documents
        )
        _uiState.update {
            it.copy(
                fieldErrors = errors,
                currentStep = if (errors.hasErrors) {
                    it.currentStep
                } else {
                    ShopRegistrationRules.nextStep(it.currentStep)
                }
            )
        }
    }

    fun back() {
        val state = _uiState.value
        if (state.isBusy || state.submitted != null || state.currentStep <= 0) {
            _uiState.update { it.copy(fieldErrors = ShopRegistrationFieldErrors()) }
            return
        }
        _uiState.update {
            it.copy(
                fieldErrors = ShopRegistrationFieldErrors(),
                currentStep = ShopRegistrationRules.previousStep(it.currentStep)
            )
        }
    }

    fun editStep(index: Int) {
        val state = _uiState.value
        if (state.isBusy || state.submitted != null) return
        if (index < 0 || index >= state.currentStep) return
        _uiState.update { it.copy(currentStep = index) }
    }

    fun submit() {
        val state = _uiState.value
        if (state.isBusy || state.submitted != null) return
        val invalidStep = ShopRegistrationRules.firstInvalidStep(
            state.form,
            state.documents
        )
        if (invalidStep != null) {
            val errors = ShopRegistrationRules.validateStep(
                invalidStep,
                state.form,
                state.documents
            )
            _uiState.update {
                it.copy(currentStep = invalidStep, fieldErrors = errors)
            }
            return
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                submitError = null,
                fieldErrors = ShopRegistrationFieldErrors()
            )
        }
        viewModelScope.launch {
            try {
                val payload = ShopRegistrationRules.buildRegisterPayload(state.form)
                val parts = RegistrationMultipart.registerParts(payload, state.documents)
                val result = repository.registerShop(parts)
                refreshSession()
                draftStore.clear()
                _uiState.update { it.copy(isBusy = false, submitted = result) }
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
                        submitError = ShopRegistrationRules.apiErrorMessage(
                            error,
                            ShopRegistrationRules.SUBMIT_FALLBACK
                        )
                    )
                }
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            draftStore: ShopRegistrationDraftStore,
            defaultName: String,
            defaultEmail: String,
            onUnauthorized: () -> Unit,
            refreshSession: suspend () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ShopRegistrationViewModel(
                    repository = repository,
                    draftStore = draftStore,
                    defaultName = defaultName,
                    defaultEmail = defaultEmail,
                    onUnauthorized = onUnauthorized,
                    refreshSession = refreshSession
                ) as T
        }
    }
}
