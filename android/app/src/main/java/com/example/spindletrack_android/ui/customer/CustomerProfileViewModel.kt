package com.example.spindletrack_android.ui.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ProfileResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CustomerProfileUiState {
    data object Loading : CustomerProfileUiState
    data class Loaded(val profile: ProfileResponse) : CustomerProfileUiState
    data class Error(val message: String) : CustomerProfileUiState
}

class CustomerProfileViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow<CustomerProfileUiState>(CustomerProfileUiState.Loading)
    val uiState: StateFlow<CustomerProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        _uiState.value = CustomerProfileUiState.Loading
        viewModelScope.launch {
            runCatching { repository.getProfile() }
                .onSuccess { profile ->
                    _uiState.value = CustomerProfileUiState.Loaded(profile)
                }
                .onFailure { error ->
                    if (AuthErrorMapper.isUnauthorized(error)) {
                        onUnauthorized()
                    } else {
                        _uiState.value = CustomerProfileUiState.Error(
                            AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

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
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CustomerProfileViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
