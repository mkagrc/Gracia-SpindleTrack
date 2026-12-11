package com.example.spindletrack_android.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.data.api.ApiClient
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object CheckingSession : AuthUiState

    data class Unauthenticated(
        val email: String = "",
        val password: String = "",
        val isLoading: Boolean = false,
        val errorMessage: String? = null
    ) : AuthUiState

    data class Authenticated(
        val session: AuthSessionResponse,
        val role: UserRole
    ) : AuthUiState
}

class AuthViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        checkExistingSession()
    }

    fun onEmailChanged(email: String) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        _uiState.value = current.copy(email = email, errorMessage = null)
    }

    fun onPasswordChanged(password: String) {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        _uiState.value = current.copy(password = password, errorMessage = null)
    }

    fun signIn() {
        val current = _uiState.value as? AuthUiState.Unauthenticated ?: return
        if (current.isLoading) return

        val trimmedEmail = current.email.trim()
        val validationError = validateCredentials(trimmedEmail, current.password)
        if (validationError != null) {
            _uiState.value = current.copy(errorMessage = validationError)
            return
        }

        _uiState.value = current.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            runCatching { repository.signIn(trimmedEmail, current.password) }
                .onSuccess { session ->
                    val role = UserRole.fromApiValue(session.role)
                    if (role == null) {
                        repository.signOut()
                        _uiState.value = current.copy(
                            isLoading = false,
                            errorMessage = AuthErrorMapper.toUserMessage(UnsupportedRoleException(session.role))
                        )
                    } else {
                        _uiState.value = AuthUiState.Authenticated(session = session, role = role)
                    }
                }
                .onFailure { error ->
                    _uiState.value = current.copy(
                        isLoading = false,
                        errorMessage = AuthErrorMapper.toUserMessage(error)
                    )
                }
        }
    }

    fun signOut() {
        repository.signOut()
        _uiState.value = AuthUiState.Unauthenticated()
    }

    private fun checkExistingSession() {
        if (!repository.hasSignedInUser()) {
            _uiState.value = AuthUiState.Unauthenticated()
            return
        }

        val cachedEmail = repository.currentUserEmail().orEmpty()
        viewModelScope.launch {
            runCatching { repository.restoreSession() }
                .onSuccess { session ->
                    if (session == null) {
                        _uiState.value = AuthUiState.Unauthenticated()
                    } else {
                        val role = UserRole.fromApiValue(session.role)
                        if (role == null) {
                            repository.signOut()
                            _uiState.value = AuthUiState.Unauthenticated(
                                email = cachedEmail,
                                errorMessage = AuthErrorMapper.toUserMessage(UnsupportedRoleException(session.role))
                            )
                        } else {
                            _uiState.value = AuthUiState.Authenticated(session = session, role = role)
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.value = AuthUiState.Unauthenticated(
                        email = cachedEmail,
                        errorMessage = AuthErrorMapper.toUserMessage(error)
                    )
                }
        }
    }

    private fun validateCredentials(email: String, password: String): String? {
        if (email.isBlank()) return "Enter your email address."
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return "Enter a valid email address."
        if (password.isBlank()) return "Enter your password."
        return null
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val firebaseAuth = FirebaseAuth.getInstance()
                val firebaseDatabase = FirebaseDatabase.getInstance()
                val authApi = ApiClient.createAuthApi(firebaseAuth)
                val repository = AuthRepository(firebaseAuth, authApi, firebaseDatabase)
                return AuthViewModel(repository) as T
            }
        }
    }
}
