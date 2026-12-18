package com.example.spindletrack_android.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthValidation
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.auth.PhilippineMobile
import com.example.spindletrack_android.data.profile.PendingProfileDraft
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class CreateAccountField {
    FULL_NAME,
    MOBILE,
    STREET,
    MUNICIPALITY,
    PROVINCE,
    EMAIL,
    PASSWORD,
    CONFIRM_PASSWORD
}

data class CreateAccountUiState(
    val fullName: String = "",
    val mobile: String = "",
    val street: String = "",
    val municipality: String = "",
    val province: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val fieldErrors: Map<CreateAccountField, String> = emptyMap(),
    val isLoading: Boolean = false,
    val snackbarMessage: String? = null
)

class CreateAccountViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateAccountUiState(
            fullName = savedStateHandle[KEY_FULL_NAME] ?: "",
            mobile = savedStateHandle[KEY_MOBILE] ?: "",
            street = savedStateHandle[KEY_STREET] ?: "",
            municipality = savedStateHandle[KEY_MUNICIPALITY] ?: "",
            province = savedStateHandle[KEY_PROVINCE] ?: "",
            email = savedStateHandle[KEY_EMAIL] ?: "",
            password = savedStateHandle[KEY_PASSWORD] ?: "",
            confirmPassword = savedStateHandle[KEY_CONFIRM_PASSWORD] ?: ""
        )
    )
    val uiState: StateFlow<CreateAccountUiState> = _uiState.asStateFlow()

    fun updateField(field: CreateAccountField, value: String) {
        val key = storageKey(field)
        savedStateHandle[key] = value
        val current = _uiState.value
        val updatedErrors = current.fieldErrors.toMutableMap().apply { remove(field) }
        _uiState.value = when (field) {
            CreateAccountField.FULL_NAME -> current.copy(fullName = value, fieldErrors = updatedErrors)
            CreateAccountField.MOBILE -> current.copy(mobile = value, fieldErrors = updatedErrors)
            CreateAccountField.STREET -> current.copy(street = value, fieldErrors = updatedErrors)
            CreateAccountField.MUNICIPALITY -> current.copy(municipality = value, fieldErrors = updatedErrors)
            CreateAccountField.PROVINCE -> current.copy(province = value, fieldErrors = updatedErrors)
            CreateAccountField.EMAIL -> current.copy(email = value, fieldErrors = updatedErrors)
            CreateAccountField.PASSWORD -> current.copy(password = value, fieldErrors = updatedErrors)
            CreateAccountField.CONFIRM_PASSWORD -> current.copy(confirmPassword = value, fieldErrors = updatedErrors)
        }
    }

    fun validateOnBlur(field: CreateAccountField) {
        val state = _uiState.value
        val error = validateSingleField(state, field)
        val nextErrors = state.fieldErrors.toMutableMap()
        if (error != null) {
            nextErrors[field] = error
        } else {
            nextErrors.remove(field)
        }
        _uiState.value = state.copy(fieldErrors = nextErrors)
    }

    fun consumeSnackbar() {
        if (_uiState.value.snackbarMessage != null) {
            _uiState.value = _uiState.value.copy(snackbarMessage = null)
        }
    }

    fun submit(
        authViewModel: AuthViewModel,
        onFirstError: (CreateAccountField) -> Unit,
        onSuccess: (createdEmail: String) -> Unit
    ) {
        val state = _uiState.value
        if (state.isLoading) return

        val errors = validateAll(state)
        if (errors.isNotEmpty()) {
            _uiState.value = state.copy(fieldErrors = errors)
            val firstField = CreateAccountField.entries.first { errors.containsKey(it) }
            onFirstError(firstField)
            return
        }

        val normalizedMobile = PhilippineMobile.normalize(state.mobile)
        if (normalizedMobile == null) {
            val mobileErrors = mapOf(CreateAccountField.MOBILE to PhilippineMobile.ERROR_MESSAGE)
            _uiState.value = state.copy(fieldErrors = mobileErrors)
            onFirstError(CreateAccountField.MOBILE)
            return
        }

        val composedAddress = AuthValidation.composeAddress(
            state.street,
            state.municipality,
            state.province
        )
        val trimmedEmail = state.email.trim()
        val draft = PendingProfileDraft(
            fullName = state.fullName.trim(),
            mobileNumber = normalizedMobile,
            address = composedAddress
        )

        _uiState.value = state.copy(isLoading = true, fieldErrors = emptyMap(), snackbarMessage = null)
        viewModelScope.launch {
            runCatching {
                authViewModel.createAccount(trimmedEmail, state.password, draft)
            }.onSuccess {
                clearSavedFields()
                _uiState.value = CreateAccountUiState()
                onSuccess(trimmedEmail)
            }.onFailure { error ->
                val message = AuthErrorMapper.toUserMessage(error)
                val nextErrors = mutableMapOf<CreateAccountField, String>()
                when (error) {
                    is FirebaseAuthUserCollisionException,
                    is FirebaseAuthInvalidCredentialsException -> {
                        nextErrors[CreateAccountField.EMAIL] = message
                    }
                    is FirebaseAuthWeakPasswordException -> {
                        nextErrors[CreateAccountField.PASSWORD] = message
                    }
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    fieldErrors = nextErrors,
                    snackbarMessage = message
                )
                if (nextErrors.isNotEmpty()) {
                    onFirstError(nextErrors.keys.first())
                }
            }
        }
    }

    private fun validateAll(state: CreateAccountUiState): Map<CreateAccountField, String> {
        val errors = linkedMapOf<CreateAccountField, String>()
        CreateAccountField.entries.forEach { field ->
            validateSingleField(state, field)?.let { errors[field] = it }
        }
        if (!errors.containsKey(CreateAccountField.STREET) &&
            !errors.containsKey(CreateAccountField.MUNICIPALITY) &&
            !errors.containsKey(CreateAccountField.PROVINCE)
        ) {
            val composed = AuthValidation.composeAddress(state.street, state.municipality, state.province)
            AuthValidation.validateComposedAddress(composed)?.let {
                errors[CreateAccountField.STREET] = it
            }
        }
        return errors
    }

    private fun validateSingleField(state: CreateAccountUiState, field: CreateAccountField): String? {
        return when (field) {
            CreateAccountField.FULL_NAME -> AuthValidation.validateFullName(state.fullName)
            CreateAccountField.MOBILE -> AuthValidation.validateMobile(state.mobile, required = true)
            CreateAccountField.STREET -> AuthValidation.validateAddressPart(state.street, "Street / Barangay")
            CreateAccountField.MUNICIPALITY -> AuthValidation.validateAddressPart(state.municipality, "Municipality / City")
            CreateAccountField.PROVINCE -> AuthValidation.validateAddressPart(state.province, "Province")
            CreateAccountField.EMAIL -> AuthValidation.validateEmail(state.email)
            CreateAccountField.PASSWORD -> AuthValidation.validateNewPassword(state.password)
            CreateAccountField.CONFIRM_PASSWORD -> AuthValidation.validateConfirmPassword(state.password, state.confirmPassword)
        }
    }

    private fun clearSavedFields() {
        CreateAccountField.entries.forEach { savedStateHandle.remove<String>(storageKey(it)) }
    }

    private fun storageKey(field: CreateAccountField): String = when (field) {
        CreateAccountField.FULL_NAME -> KEY_FULL_NAME
        CreateAccountField.MOBILE -> KEY_MOBILE
        CreateAccountField.STREET -> KEY_STREET
        CreateAccountField.MUNICIPALITY -> KEY_MUNICIPALITY
        CreateAccountField.PROVINCE -> KEY_PROVINCE
        CreateAccountField.EMAIL -> KEY_EMAIL
        CreateAccountField.PASSWORD -> KEY_PASSWORD
        CreateAccountField.CONFIRM_PASSWORD -> KEY_CONFIRM_PASSWORD
    }

    private companion object {
        const val KEY_FULL_NAME = "create_full_name"
        const val KEY_MOBILE = "create_mobile"
        const val KEY_STREET = "create_street"
        const val KEY_MUNICIPALITY = "create_municipality"
        const val KEY_PROVINCE = "create_province"
        const val KEY_EMAIL = "create_email"
        const val KEY_PASSWORD = "create_password"
        const val KEY_CONFIRM_PASSWORD = "create_confirm_password"
    }
}
