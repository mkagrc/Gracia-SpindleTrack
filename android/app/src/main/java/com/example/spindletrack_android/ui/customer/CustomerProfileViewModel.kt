package com.example.spindletrack_android.ui.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.AccountRequestDto
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.profile.CustomerGps
import com.example.spindletrack_android.data.profile.CustomerPasswordRules
import com.example.spindletrack_android.data.profile.CustomerProfileForm
import com.example.spindletrack_android.data.profile.CustomerProfileRules
import com.example.spindletrack_android.data.profile.ResolvedCoordinates
import com.example.spindletrack_android.ui.shops.ShopLocationOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

data class ChangePasswordUiState(
    val current: String = "",
    val next: String = "",
    val confirm: String = "",
    val visibleCurrent: Boolean = false,
    val visibleNext: Boolean = false,
    val visibleConfirm: Boolean = false,
    val error: String? = null,
    val busy: Boolean = false,
    val resetBusy: Boolean = false,
    val resetError: String? = null,
    val resetMessage: String? = null
)

data class AccountDeletionUiState(
    val reason: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val error: String? = null,
    val busy: Boolean = false
)

data class CustomerProfileUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val profile: ProfileResponse? = null,
    val loadError: String? = null,
    val form: CustomerProfileForm = CustomerProfileForm(),
    val editing: Boolean = false,
    val saving: Boolean = false,
    val errorMessage: String? = null,
    val notice: String? = null,
    val locating: Boolean = false,
    val locationStatus: String = "",
    val accountRequest: AccountRequestDto? = null,
    val sessionEmail: String? = null,
    val emailVerified: Boolean = false,
    val lastSignInMs: Long? = null,
    val createdAtMs: Long? = null,
    val emailPasswordUser: Boolean = true,
    val passwordDialogOpen: Boolean = false,
    val passwordState: ChangePasswordUiState = ChangePasswordUiState(),
    val deletionDialogOpen: Boolean = false,
    val deletionState: AccountDeletionUiState = AccountDeletionUiState()
) {
    val displayName: String
        get() = form.fullName.ifBlank { profile?.fullName.orEmpty() }

    val role: String?
        get() = profile?.role

    val email: String?
        get() = profile?.email?.takeIf { it.isNotBlank() } ?: sessionEmail
}

class CustomerProfileViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val sessionFullName: String = "",
    private val refreshSession: suspend () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CustomerProfileUiState(
            sessionEmail = repository.currentUserEmail(),
            emailVerified = repository.currentUserEmailVerified(),
            lastSignInMs = repository.currentUserLastSignInMs(),
            createdAtMs = repository.currentUserCreatedAtMs(),
            emailPasswordUser = repository.isEmailPasswordUser()
        )
    )
    val uiState: StateFlow<CustomerProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
        loadAccountRequest()
    }

    fun loadProfile() {
        val hasProfile = _uiState.value.profile != null
        _uiState.update {
            it.copy(
                isLoading = !hasProfile,
                isRefreshing = hasProfile,
                loadError = null,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            runCatching { repository.getProfile() }
                .onSuccess { profile ->
                    _uiState.update { current ->
                        current.copy(
                            profile = profile,
                            form = CustomerProfileRules.formFromProfile(profile, sessionFullName),
                            editing = false,
                            isLoading = false,
                            isRefreshing = false,
                            loadError = null,
                            errorMessage = null,
                            locationStatus = ""
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                        onUnauthorized()
                    } else {
                        val message = CustomerProfileRules.profileErrorMessage(
                            error,
                            CustomerProfileRules.PROFILE_LOAD_FALLBACK
                        )
                        _uiState.update { current ->
                            if (current.profile == null) {
                                current.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    loadError = message
                                )
                            } else {
                                current.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    errorMessage = message
                                )
                            }
                        }
                    }
                }
        }
    }

    fun refreshProfile() {
        val state = _uiState.value
        if (state.saving || state.isRefreshing || state.isLoading) return
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { repository.getProfile() }
                .onSuccess { profile ->
                    _uiState.update { current ->
                        current.copy(
                            profile = profile,
                            form = if (current.editing) {
                                current.form
                            } else {
                                CustomerProfileRules.formFromProfile(profile, sessionFullName)
                            },
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                    loadAccountRequest()
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(isRefreshing = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                isRefreshing = false,
                                errorMessage = CustomerProfileRules.profileErrorMessage(
                                    error,
                                    CustomerProfileRules.PROFILE_LOAD_FALLBACK
                                )
                            )
                        }
                    }
                }
        }
    }

    private fun loadAccountRequest() {
        viewModelScope.launch {
            runCatching { repository.getMyAccountRequest() }
                .onSuccess { request ->
                    _uiState.update { it.copy(accountRequest = request) }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    }
                }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun startEdit() {
        _uiState.update {
            it.copy(
                editing = true,
                errorMessage = null,
                locationStatus = ""
            )
        }
    }

    fun cancelEdit() {
        _uiState.update { current ->
            current.copy(
                form = CustomerProfileRules.formFromProfile(current.profile, sessionFullName),
                editing = false,
                errorMessage = null,
                locating = false,
                locationStatus = ""
            )
        }
    }

    fun onFullNameChange(value: String) {
        _uiState.update {
            it.copy(form = it.form.copy(fullName = value.take(CustomerProfileRules.MAX_FULL_NAME_LENGTH)))
        }
    }

    fun onMobileNumberChange(value: String) {
        _uiState.update {
            it.copy(form = it.form.copy(mobileNumber = value.take(CustomerProfileRules.MAX_MOBILE_LENGTH)))
        }
    }

    fun onStreetChange(value: String) {
        _uiState.update {
            it.copy(form = it.form.copy(street = value.take(CustomerProfileRules.MAX_STREET_LENGTH)))
        }
    }

    fun onMunicipalityChange(value: String) {
        _uiState.update { it.copy(form = it.form.copy(municipality = value)) }
    }

    fun onProvinceChange(value: String) {
        _uiState.update {
            it.copy(form = it.form.copy(province = value.take(CustomerProfileRules.MAX_PROVINCE_LENGTH)))
        }
    }

    fun requestCurrentLocation() {
        if (_uiState.value.locating) return
        _uiState.update {
            it.copy(
                locating = true,
                locationStatus = CustomerProfileRules.GPS_REQUESTING_MESSAGE,
                errorMessage = null
            )
        }
    }

    fun onLocationOutcome(outcome: ShopLocationOutcome) {
        when (outcome) {
            is ShopLocationOutcome.Success -> {
                val gps = CustomerGps(
                    latitude = roundTo7(outcome.latitude),
                    longitude = roundTo7(outcome.longitude)
                )
                viewModelScope.launch {
                    runCatching { repository.reverseGeocode(gps.latitude, gps.longitude) }
                        .onSuccess { result ->
                            _uiState.update { current ->
                                val municipality = result.municipality.orEmpty().trim()
                                val province = result.province.orEmpty().trim()
                                val next = current.form.copy(
                                    municipality = municipality,
                                    province = province,
                                    gps = gps
                                )
                                current.copy(
                                    form = next.copy(
                                        addressAtGps = CustomerProfileRules.composeCustomerAddress(next)
                                    ),
                                    locating = false,
                                    locationStatus = CustomerProfileRules.GPS_FILLED_MESSAGE
                                )
                            }
                        }
                        .onFailure { error ->
                            if (AuthErrorMapper.isUnauthorized(error)) {
                                _uiState.update { it.copy(locating = false) }
                                onUnauthorized()
                            } else {
                                _uiState.update { current ->
                                    current.copy(
                                        form = current.form.copy(gps = gps, addressAtGps = null),
                                        locating = false,
                                        locationStatus = CustomerProfileRules.GPS_CAPTURED_MESSAGE
                                    )
                                }
                            }
                        }
                }
            }

            ShopLocationOutcome.TimedOut,
            ShopLocationOutcome.Unavailable -> {
                _uiState.update { current ->
                    current.copy(
                        form = current.form.copy(gps = null, addressAtGps = null),
                        locating = false,
                        locationStatus = CustomerProfileRules.gpsFailureMessage(permissionDenied = false)
                    )
                }
            }
        }
    }

    fun onLocationPermissionDenied() {
        _uiState.update { current ->
            current.copy(
                form = current.form.copy(gps = null, addressAtGps = null),
                locating = false,
                locationStatus = CustomerProfileRules.GPS_DENIED_MESSAGE
            )
        }
    }

    fun saveProfile() {
        val state = _uiState.value
        if (state.saving || !state.editing) return
        val form = state.form
        val validation = CustomerProfileRules.validateForSave(form)
        if (validation != null) {
            _uiState.update { it.copy(errorMessage = validation) }
            return
        }
        val address = CustomerProfileRules.composeCustomerAddress(form)
        _uiState.update { it.copy(saving = true, errorMessage = null) }
        viewModelScope.launch {
            val coordinates = CustomerProfileRules.resolveProfileCoordinates(
                form = form,
                address = address,
                geocode = { query -> repository.forwardGeocode(query) }
            )
            val request = CustomerProfileRules.buildProfileRequest(form, coordinates)
            runCatching { repository.updateProfile(request) }
                .onSuccess { saved ->
                    val newForm = CustomerProfileRules.formAfterSave(saved, request, coordinates)
                    _uiState.update {
                        it.copy(
                            profile = saved,
                            form = newForm,
                            editing = false,
                            saving = false,
                            errorMessage = null,
                            notice = CustomerProfileRules.saveToastMessage(address, coordinates)
                        )
                    }
                    runCatching { refreshSession() }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update { it.copy(saving = false) }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                saving = false,
                                errorMessage = CustomerProfileRules.profileErrorMessage(
                                    error,
                                    CustomerProfileRules.PROFILE_UPDATE_FALLBACK
                                )
                            )
                        }
                    }
                }
        }
    }

    fun openPasswordDialog() {
        _uiState.update {
            it.copy(
                passwordDialogOpen = true,
                passwordState = ChangePasswordUiState()
            )
        }
    }

    fun closePasswordDialog() {
        if (_uiState.value.passwordState.busy) return
        _uiState.update {
            it.copy(passwordDialogOpen = false, passwordState = ChangePasswordUiState())
        }
    }

    fun onCurrentPasswordChange(value: String) {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(current = value, error = null))
        }
    }

    fun onNewPasswordChange(value: String) {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(next = value, error = null))
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(confirm = value, error = null))
        }
    }

    fun toggleCurrentPasswordVisibility() {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(visibleCurrent = !it.passwordState.visibleCurrent))
        }
    }

    fun toggleNewPasswordVisibility() {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(visibleNext = !it.passwordState.visibleNext))
        }
    }

    fun toggleConfirmPasswordVisibility() {
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(visibleConfirm = !it.passwordState.visibleConfirm))
        }
    }

    fun submitPasswordChange() {
        val state = _uiState.value
        val form = state.passwordState
        if (form.busy || !state.emailPasswordUser) return
        val validation = CustomerPasswordRules.validateChangePasswordSubmit(
            currentPassword = form.current,
            newPassword = form.next,
            confirmPassword = form.confirm
        )
        if (validation != null) {
            _uiState.update { it.copy(passwordState = it.passwordState.copy(error = validation)) }
            return
        }
        _uiState.update {
            it.copy(passwordState = it.passwordState.copy(busy = true, error = null))
        }
        viewModelScope.launch {
            runCatching { repository.changePassword(form.current, form.next) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            passwordDialogOpen = false,
                            passwordState = ChangePasswordUiState(),
                            notice = CustomerPasswordRules.PASSWORD_UPDATED_MESSAGE
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update {
                            it.copy(passwordState = it.passwordState.copy(busy = false))
                        }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                passwordState = it.passwordState.copy(
                                    busy = false,
                                    error = CustomerPasswordRules.friendlyPasswordError(error)
                                )
                            )
                        }
                    }
                }
        }
    }

    fun sendSetPasswordEmail() {
        val state = _uiState.value
        if (state.passwordState.resetBusy || state.emailPasswordUser) return
        val email = repository.currentUserEmail()?.trim()
        if (email.isNullOrEmpty()) {
            _uiState.update {
                it.copy(
                    passwordState = it.passwordState.copy(
                        resetError = CustomerPasswordRules.NO_EMAIL_ERROR
                    )
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                passwordState = it.passwordState.copy(
                    resetBusy = true,
                    resetError = null,
                    resetMessage = null
                )
            )
        }
        viewModelScope.launch {
            runCatching { repository.sendPasswordReset(email) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            passwordState = it.passwordState.copy(
                                resetBusy = false,
                                resetMessage = CustomerPasswordRules.PASSWORD_RESET_MESSAGE
                            )
                        )
                    }
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        _uiState.update {
                            it.copy(passwordState = it.passwordState.copy(resetBusy = false))
                        }
                        onUnauthorized()
                    } else {
                        _uiState.update {
                            it.copy(
                                passwordState = it.passwordState.copy(
                                    resetBusy = false,
                                    resetError = CustomerPasswordRules.friendlyPasswordError(
                                        error,
                                        CustomerPasswordRules.PASSWORD_EMAIL_FALLBACK
                                    )
                                )
                            )
                        }
                    }
                }
        }
    }

    fun openDeletionDialog() {
        _uiState.update {
            it.copy(
                deletionDialogOpen = true,
                deletionState = AccountDeletionUiState()
            )
        }
    }

    fun closeDeletionDialog() {
        if (_uiState.value.deletionState.busy) return
        _uiState.update {
            it.copy(deletionDialogOpen = false, deletionState = AccountDeletionUiState())
        }
    }

    fun onDeletionReasonChange(value: String) {
        _uiState.update {
            it.copy(
                deletionState = it.deletionState.copy(
                    reason = CustomerProfileRules.clampReasonInput(value),
                    error = null
                )
            )
        }
    }

    fun onDeletionPasswordChange(value: String) {
        _uiState.update {
            it.copy(deletionState = it.deletionState.copy(password = value, error = null))
        }
    }

    fun toggleDeletionPasswordVisibility() {
        _uiState.update {
            it.copy(
                deletionState = it.deletionState.copy(
                    passwordVisible = !it.deletionState.passwordVisible
                )
            )
        }
    }

    fun submitAccountDeletion() {
        val state = _uiState.value
        val deletion = state.deletionState
        if (deletion.busy) return
        val needsPassword = state.emailPasswordUser
        val recent = CustomerProfileRules.isRecentLogin(state.lastSignInMs, System.currentTimeMillis())
        if (!needsPassword && !recent) {
            _uiState.update {
                it.copy(
                    deletionState = it.deletionState.copy(
                        error = CustomerProfileRules.ACCOUNT_REQUEST_BLOCKED_MESSAGE
                    )
                )
            }
            return
        }
        if (needsPassword && deletion.password.isEmpty()) {
            _uiState.update {
                it.copy(
                    deletionState = it.deletionState.copy(
                        error = CustomerProfileRules.ACCOUNT_REQUEST_PASSWORD_REQUIRED
                    )
                )
            }
            return
        }
        _uiState.update {
            it.copy(deletionState = it.deletionState.copy(busy = true, error = null))
        }
        viewModelScope.launch {
            runCatching {
                if (needsPassword) {
                    repository.reauthenticateWithPassword(deletion.password)
                }
                repository.submitAccountRequest(
                    type = "DELETE",
                    reason = deletion.reason.trim().ifEmpty { null }
                )
            }.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        accountRequest = created,
                        deletionDialogOpen = false,
                        deletionState = AccountDeletionUiState(),
                        notice = CustomerProfileRules.ACCOUNT_REQUEST_SUCCESS
                    )
                }
            }.onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update {
                        it.copy(deletionState = it.deletionState.copy(busy = false))
                    }
                    onUnauthorized()
                } else {
                    _uiState.update {
                        it.copy(
                            deletionState = it.deletionState.copy(
                                busy = false,
                                error = CustomerProfileRules.profileErrorMessage(
                                    error,
                                    CustomerProfileRules.ACCOUNT_REQUEST_FALLBACK
                                )
                            )
                        )
                    }
                }
            }
        }
    }

    private fun roundTo7(value: Double): Double =
        BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP).toDouble()

    companion object {
        fun initialsFor(fullName: String?, email: String?): String {
            val source = fullName?.trim().takeIf { !it.isNullOrEmpty() }
                ?: email?.trim().takeIf { !it.isNullOrEmpty() }
                ?: "Account"
            val parts = source.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.isEmpty()) return "A"
            if (parts.size == 1) return parts[0].take(2).uppercase()
            return "${parts.first().first()}${parts.last().first()}".uppercase()
        }

        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            sessionFullName: String = "",
            refreshSession: suspend () -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CustomerProfileViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    sessionFullName = sessionFullName,
                    refreshSession = refreshSession
                ) as T
            }
        }
    }
}
