package com.example.spindletrack_android.ui.shops

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.NearbyResultDto
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopSummaryDto
import com.example.spindletrack_android.data.shops.ShopRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShopsUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val shops: List<PublicShopSummaryDto> = emptyList(),
    val page: Int = 0,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val details: Map<String, PublicShopDetailDto> = emptyMap(),
    val callerLat: Double? = null,
    val callerLng: Double? = null,
    val nearMeList: List<PublicShopSummaryDto> = emptyList(),
    val nearMeListMode: Boolean = false,
    val nearby: NearbyResultDto? = null,
    val nearbyLoading: Boolean = false,
    val geoBusy: Boolean = false,
    val geoStatus: String? = null,
    val showMunicipalityPicker: Boolean = false,
    val selectedMunicipality: String = ""
) {
    val nearMeActive: Boolean
        get() = callerLat != null || nearby != null || showMunicipalityPicker || nearMeListMode

    val nearByGroupsVisible: Boolean
        get() = nearby != null

    val isLastPage: Boolean
        get() = shops.size < ShopRules.PAGE_SIZE

    val isBusy: Boolean
        get() = loading || nearbyLoading
}

class ShopsViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShopsUiState(loading = true))
    val uiState: StateFlow<ShopsUiState> = _uiState.asStateFlow()

    private val detailsCache = mutableMapOf<String, PublicShopDetailDto>()
    private val pendingDetails = mutableSetOf<String>()
    private var fetchJob: Job? = null
    private var nearMeJob: Job? = null
    private var nearbyJob: Job? = null

    init {
        fetchPage(page = 0)
    }

    fun onQueryChanged(value: String) {
        _uiState.update { it.copy(query = value) }
    }

    fun submitSearch() {
        val submitted = _uiState.value.query.trim()
        stopNearMe()
        _uiState.update {
            it.copy(
                submittedQuery = submitted,
                query = submitted,
                page = 0,
                geoStatus = null,
                error = null
            )
        }
        fetchPage(page = 0, search = submitted)
    }

    fun refresh() {
        val state = _uiState.value
        when {
            state.nearByGroupsVisible -> loadNearby(
                lat = state.callerLat,
                lng = state.callerLng,
                municipality = state.selectedMunicipality,
                showPicker = state.showMunicipalityPicker,
                refreshing = true
            )
            state.nearMeListMode -> fetchNearMeList(state.callerLat, state.callerLng, state.selectedMunicipality)
            else -> fetchPage(page = state.page, search = state.submittedQuery, refreshing = true)
        }
    }

    fun retry() {
        val state = _uiState.value
        when {
            state.nearByGroupsVisible -> loadNearby(
                lat = state.callerLat,
                lng = state.callerLng,
                municipality = state.selectedMunicipality,
                showPicker = state.showMunicipalityPicker
            )
            state.nearMeListMode -> fetchNearMeList(state.callerLat, state.callerLng, state.selectedMunicipality)
            else -> fetchPage(page = state.page, search = state.submittedQuery)
        }
    }

    fun previousPage() {
        val state = _uiState.value
        if (state.page <= 0 || state.loading || state.nearMeActive) return
        fetchPage(page = state.page - 1, search = state.submittedQuery)
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.isLastPage || state.loading || state.nearMeActive) return
        fetchPage(page = state.page + 1, search = state.submittedQuery)
    }

    fun onGeoRequestStarted() {
        _uiState.update {
            it.copy(geoBusy = true, geoStatus = "Requesting your location…", error = null)
        }
    }

    fun onGeoPermissionDenied() {
        _uiState.update {
            it.copy(
                geoBusy = false,
                showMunicipalityPicker = true,
                geoStatus = "Location permission was denied. Select your municipality below to find nearby shops."
            )
        }
    }

    fun onGeoUnavailable(timedOut: Boolean) {
        _uiState.update {
            it.copy(
                geoBusy = false,
                showMunicipalityPicker = true,
                geoStatus = if (timedOut) {
                    "Location request timed out. Select your municipality below to find nearby shops."
                } else {
                    "Your location could not be determined. Select your municipality below to find nearby shops."
                }
            )
        }
    }

    fun onLocationOutsidePhilippines() {
        _uiState.update {
            it.copy(
                callerLat = null,
                callerLng = null,
                nearby = null,
                nearMeList = emptyList(),
                nearMeListMode = false,
                geoBusy = false,
                showMunicipalityPicker = true,
                geoStatus = "Your location appears to be outside the Philippines. Choose your municipality below to browse shops."
            )
        }
    }

    fun onLocationResolved(lat: Double, lng: Double) {
        if (!ShopRules.isValidPhCoordinate(lat, lng)) {
            onLocationOutsidePhilippines()
            return
        }
        nearMeJob?.cancel()
        _uiState.update {
            it.copy(
                callerLat = lat,
                callerLng = lng,
                nearby = null,
                nearMeList = emptyList(),
                nearMeListMode = false,
                error = null,
                showMunicipalityPicker = false,
                selectedMunicipality = "",
                geoStatus = "Requesting your location…"
            )
        }
        nearMeJob = viewModelScope.launch {
            val municipality = runCatching { repository.reverseGeocode(lat, lng).municipality }
                .getOrNull()
                ?.trim()
                .orEmpty()
            if (municipality.isEmpty()) {
                _uiState.update { it.copy(geoBusy = false) }
                loadNearby(
                    lat = lat,
                    lng = lng,
                    municipality = "",
                    showPicker = true,
                    statusOverride = "Could not detect your municipality automatically. " +
                        "Showing nearby shops — select your municipality below for grouped results.",
                    keepGeoBusy = false
                )
                return@launch
            }
            val results = runCatching { repository.searchPublicShops("", lat, lng, 0) }
            _uiState.update { it.copy(geoBusy = false, selectedMunicipality = municipality) }
            results.onSuccess { shops ->
                val hasOwnMunicipality = shops.any { ShopRules.sameMunicipality(it.municipality, municipality) }
                if (hasOwnMunicipality) {
                    _uiState.update {
                        it.copy(
                            nearMeList = shops,
                            nearMeListMode = true,
                            geoStatus = "Showing shops near $municipality.",
                            showMunicipalityPicker = false
                        )
                    }
                    cacheDetails(shops)
                } else {
                    loadNearby(lat, lng, municipality, showPicker = true)
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        nearMeListMode = true,
                        error = AuthErrorMapper.toUserMessage(error),
                        geoStatus = "Showing shops near $municipality."
                    )
                }
            }
        }
    }

    fun onMunicipalitySelected(name: String) {
        val selected = name.trim()
        _uiState.update { it.copy(selectedMunicipality = selected) }
        if (selected.isEmpty()) return
        loadNearby(
            lat = _uiState.value.callerLat,
            lng = _uiState.value.callerLng,
            municipality = selected,
            showPicker = true
        )
    }

    fun clearNearMe() {
        nearMeJob?.cancel()
        stopNearMe()
        _uiState.update {
            it.copy(
                page = 0,
                geoStatus = null,
                error = null
            )
        }
        fetchPage(page = 0, search = _uiState.value.submittedQuery)
    }

    private fun stopNearMe() {
        nearMeJob?.cancel()
        nearbyJob?.cancel()
        _uiState.update {
            it.copy(
                callerLat = null,
                callerLng = null,
                nearMeList = emptyList(),
                nearMeListMode = false,
                nearby = null,
                showMunicipalityPicker = false,
                selectedMunicipality = "",
                geoBusy = false
            )
        }
    }

    private fun fetchPage(page: Int, search: String = "", refreshing: Boolean = false) {
        fetchJob?.cancel()
        _uiState.update {
            it.copy(
                loading = !refreshing,
                refreshing = refreshing,
                error = null,
                page = page,
                nearMeListMode = false
            )
        }
        fetchJob = viewModelScope.launch {
            runCatching { repository.searchPublicShops(search, null, null, page) }
                .onSuccess { shops ->
                    _uiState.update {
                        it.copy(
                            shops = shops,
                            page = page,
                            loading = false,
                            refreshing = false,
                            error = null
                        )
                    }
                    cacheDetails(shops)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    private fun fetchNearMeList(lat: Double?, lng: Double?, municipality: String) {
        if (lat == null || lng == null) {
            loadNearby(lat, lng, municipality, showPicker = true)
            return
        }
        nearMeJob?.cancel()
        _uiState.update { it.copy(nearbyLoading = true, error = null) }
        nearMeJob = viewModelScope.launch {            runCatching { repository.searchPublicShops("", lat, lng, 0) }
                .onSuccess { shops ->
                    _uiState.update {
                        it.copy(
                            nearMeList = shops,
                            nearMeListMode = true,
                            nearbyLoading = false,
                            error = null,
                            geoStatus = municipality.takeIf { value -> value.isNotBlank() }
                                ?.let { value -> "Showing shops near $value." }
                                ?: "Showing nearby shops."
                        )
                    }
                    cacheDetails(shops)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            nearbyLoading = false,
                            error = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    private fun loadNearby(
        lat: Double?,
        lng: Double?,
        municipality: String,
        showPicker: Boolean,
        refreshing: Boolean = false,
        statusOverride: String? = null,
        keepGeoBusy: Boolean = true
    ) {
        nearbyJob?.cancel()
        _uiState.update {
            it.copy(
                nearbyLoading = !refreshing,
                refreshing = refreshing,
                error = null,
                geoBusy = if (keepGeoBusy) it.geoBusy else false
            )
        }
        nearbyJob = viewModelScope.launch {
            runCatching { repository.getNearbyShops(lat, lng, municipality) }
                .onSuccess { result ->
                    val resolvedMunicipality = result.customerMunicipality
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: municipality.trim().takeIf { it.isNotEmpty() }
                    _uiState.update {
                        it.copy(
                            nearby = result,
                            nearMeList = emptyList(),
                            nearMeListMode = false,
                            nearbyLoading = false,
                            refreshing = false,
                            geoBusy = false,
                            showMunicipalityPicker = showPicker,
                            selectedMunicipality = resolvedMunicipality.orEmpty(),
                            geoStatus = statusOverride
                                ?: resolvedMunicipality?.let { value -> "Showing shops near $value." }
                                ?: "Showing nearby shops.",
                            error = null
                        )
                    }
                    cacheDetails(result.allShops)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            nearbyLoading = false,
                            refreshing = false,
                            geoBusy = false,
                            error = AuthErrorMapper.toUserMessage(error)
                        )
                    }
                }
        }
    }

    private fun cacheDetails(shops: List<PublicShopSummaryDto>) {
        val missing = shops.mapNotNull { it.shopId?.takeIf { id -> id.isNotBlank() } }
            .filter { detailsCache[it] == null && pendingDetails.add(it) }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            missing.map { id ->
                async {
                    runCatching { repository.getPublicShop(id) }
                        .onSuccess { detail -> detailsCache[id] = detail }
                    pendingDetails.remove(id)
                }
            }.awaitAll()
            _uiState.update { it.copy(details = detailsCache.toMap()) }
        }
    }

    companion object {
        fun provideFactory(repository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ShopsViewModel(repository) as T
                }
            }
    }
}
