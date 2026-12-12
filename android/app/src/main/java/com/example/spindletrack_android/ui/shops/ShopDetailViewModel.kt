package com.example.spindletrack_android.ui.shops

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.ShopRatingSummaryDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

sealed interface ShopDetailUiState {
    data object Loading : ShopDetailUiState
    data class Loaded(val shop: PublicShopDetailDto) : ShopDetailUiState
    data object NotFound : ShopDetailUiState
    data class Error(val message: String) : ShopDetailUiState
}

data class ShopReviewsUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val summary: ShopRatingSummaryDto? = null
)

class ShopDetailViewModel(
    private val repository: AuthRepository,
    private val shopId: String
) : ViewModel() {

    private val _detail = MutableStateFlow<ShopDetailUiState>(ShopDetailUiState.Loading)
    val detail: StateFlow<ShopDetailUiState> = _detail.asStateFlow()

    private val _reviews = MutableStateFlow(ShopReviewsUiState())
    val reviews: StateFlow<ShopReviewsUiState> = _reviews.asStateFlow()

    init {
        load()
    }

    fun load() {
        _detail.value = ShopDetailUiState.Loading
        viewModelScope.launch {
            runCatching { repository.getPublicShop(shopId) }
                .onSuccess { shop -> _detail.value = ShopDetailUiState.Loaded(shop) }
                .onFailure { error ->
                    _detail.value = if (error is HttpException && error.code() == 404) {
                        ShopDetailUiState.NotFound
                    } else {
                        ShopDetailUiState.Error(AuthErrorMapper.toUserMessage(error))
                    }
                }
        }
    }

    fun loadReviews(force: Boolean = false) {
        val current = _reviews.value
        if (current.loading) return
        if (!force && current.summary != null) return
        _reviews.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.getPublicShopRatings(shopId) }
                .onSuccess { summary ->
                    _reviews.value = ShopReviewsUiState(loading = false, summary = summary)
                }
                .onFailure { error ->
                    _reviews.value = ShopReviewsUiState(
                        loading = false,
                        error = AuthErrorMapper.toUserMessage(error)
                    )
                }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            shopId: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ShopDetailViewModel(repository, shopId) as T
            }
        }
    }
}
