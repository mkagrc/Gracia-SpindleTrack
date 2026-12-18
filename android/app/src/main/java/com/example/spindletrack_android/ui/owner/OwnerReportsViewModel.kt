package com.example.spindletrack_android.ui.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.owner.OwnerReportPreset
import com.example.spindletrack_android.data.owner.OwnerReportsRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class OwnerReportsViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerReportsStateRules.initial())
    val uiState: StateFlow<OwnerReportsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(refreshing = false)
    }

    fun refresh() {
        if (_uiState.value.isBusy) return
        load(refreshing = _uiState.value.data != null)
    }

    fun retry() {
        if (_uiState.value.isLoading) return
        load(refreshing = false)
    }

    fun selectPreset(preset: OwnerReportPreset) {
        if (preset == OwnerReportPreset.CUSTOM) return
        val period = OwnerReportsRules.applyPreset(preset)
        _uiState.update { OwnerReportsStateRules.periodApplied(it, period) }
        load(refreshing = false)
    }

    fun setFrom(value: String) {
        if (_uiState.value.from == value) return
        _uiState.update { OwnerReportsStateRules.fromChanged(it, value) }
        load(refreshing = false)
    }

    fun setTo(value: String) {
        if (_uiState.value.to == value) return
        _uiState.update { OwnerReportsStateRules.toChanged(it, value) }
        load(refreshing = false)
    }

    fun setYearText(raw: String) {
        val filtered = raw.filter(Char::isDigit).take(4)
        if (_uiState.value.yearText == filtered) return
        _uiState.update { OwnerReportsStateRules.yearTextChanged(it, filtered) }
        load(refreshing = false)
    }

    private fun load(refreshing: Boolean) {
        val current = _uiState.value
        loadJob?.cancel()
        _uiState.update { OwnerReportsStateRules.loadStarted(it, refreshing) }
        val from = current.from
        val to = current.to
        val year = current.year
        loadJob = viewModelScope.launch {
            val report = try {
                repository.getOwnerReport(
                    from = from,
                    to = to,
                    year = year,
                    timezone = OwnerReportsRules.TIMEZONE
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { OwnerReportsStateRules.unauthorizedReset(it) }
                    onUnauthorized()
                    return@launch
                }
                _uiState.update {
                    OwnerReportsStateRules.loadFailed(it, OwnerReportsRules.errorMessage(error))
                }
                return@launch
            }
            _uiState.update { OwnerReportsStateRules.loadSucceeded(it, report) }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OwnerReportsViewModel(repository, onUnauthorized) as T
            }
        }
    }
}
