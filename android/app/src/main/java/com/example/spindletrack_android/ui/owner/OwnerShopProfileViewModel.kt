package com.example.spindletrack_android.ui.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.BuildConfig
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ShopProfileDto
import com.example.spindletrack_android.data.owner.OwnerProfileDiscardAction
import com.example.spindletrack_android.data.owner.OwnerProfileFieldErrors
import com.example.spindletrack_android.data.owner.OwnerProfilePendingImage
import com.example.spindletrack_android.data.owner.OwnerProfileSnapshot
import com.example.spindletrack_android.data.owner.OwnerProfileCropSource
import com.example.spindletrack_android.data.owner.OwnerProfileRules
import com.example.spindletrack_android.data.owner.ShopProfileForm
import com.example.spindletrack_android.data.owner.WeekdayHours
import com.example.spindletrack_android.data.shops.ShopRules
import com.example.spindletrack_android.ui.shops.ShopLocationOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OwnerShopProfileUiState(
    val profile: ShopProfileDto? = null,
    val form: ShopProfileForm = ShopProfileForm(),
    val hours: List<WeekdayHours> = OwnerProfileRules.defaultSchedule(),
    val hoursConfigured: Boolean = false,
    val baseline: OwnerProfileSnapshot = OwnerProfileSnapshot(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val loadError: String? = null,
    val fieldErrors: OwnerProfileFieldErrors = OwnerProfileFieldErrors(),
    val generalError: String? = null,
    val notice: String? = null,
    val isSaving: Boolean = false,
    val isRemovingImage: Boolean = false,
    val isLoadingCrop: Boolean = false,
    val isLoadingCropSource: Boolean = false,
    val isGeoBusy: Boolean = false,
    val geoStatus: String = "",
    val pinPlace: String = "",
    val pinWarning: String = "",
    val pendingImage: OwnerProfilePendingImage? = null,
    val cropSource: OwnerProfileCropSource? = null,
    val isCropping: Boolean = false,
    val cropError: String? = null,
    val cropZoom: Float = 1f,
    val cropRotation: Int = 0,
    val cropOffsetX: Float = 0f,
    val cropOffsetY: Float = 0f,
    val discardAction: OwnerProfileDiscardAction? = null,
    val leaveApproved: Boolean = false
) {
    val isDirty: Boolean
        get() = OwnerProfileRules.isDirty(
            form = form,
            hours = hours,
            hoursConfigured = hoursConfigured,
            hasPendingImage = pendingImage != null,
            baseline = baseline
        )

    val isBusy: Boolean get() = isSaving || isRemovingImage || isCropping || isLoadingCropSource
}

class OwnerShopProfileViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val onProfileChanged: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerShopProfileUiState())
    val uiState: StateFlow<OwnerShopProfileUiState> = _uiState.asStateFlow()

    private var loadInFlight = false
    private var reverseGeocodeJob: Job? = null

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (loadInFlight) return
        fetch(refreshing = false)
    }

    fun refresh() {
        if (loadInFlight) return
        fetch(refreshing = true)
    }

    fun requestRefresh() {
        val state = _uiState.value
        if (loadInFlight || state.isSaving || state.isRemovingImage || state.isCropping) return
        if (state.isDirty) {
            _uiState.update { it.copy(discardAction = OwnerProfileDiscardAction.REFRESH) }
        } else {
            fetch(refreshing = true)
        }
    }

    fun requestLeave() {
        val state = _uiState.value
        if (state.isSaving || state.isRemovingImage || state.isCropping) return
        if (state.isDirty) {
            _uiState.update { it.copy(discardAction = OwnerProfileDiscardAction.LEAVE) }
        } else {
            _uiState.update { it.copy(leaveApproved = true) }
        }
    }

    fun dismissDiscard() {
        _uiState.update { it.copy(discardAction = null) }
    }

    fun confirmDiscard() {
        val action = _uiState.value.discardAction ?: return
        _uiState.update { current ->
            current.copy(
                discardAction = null,
                form = current.baseline.form,
                hours = current.baseline.hours,
                hoursConfigured = current.baseline.hoursConfigured,
                pendingImage = null,
                cropSource = null,
                cropError = null,
                fieldErrors = OwnerProfileFieldErrors(),
                generalError = null
            )
        }
        when (action) {
            OwnerProfileDiscardAction.LEAVE -> _uiState.update { it.copy(leaveApproved = true) }
            OwnerProfileDiscardAction.REFRESH -> fetch(refreshing = true)
        }
    }

    fun consumeLeaveApproval() {
        _uiState.update { it.copy(leaveApproved = false) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun onNameChanged(value: String) {
        updateForm { it.copy(name = value) }
        _uiState.update { it.copy(fieldErrors = it.fieldErrors.copy(name = null), generalError = null) }
    }

    fun onContactNumberChanged(value: String) {
        updateForm { it.copy(contactNumber = value) }
        _uiState.update {
            it.copy(fieldErrors = it.fieldErrors.copy(contactNumber = null), generalError = null)
        }
    }

    fun onAddressChanged(value: String) {
        updateForm { it.copy(address = value) }
        _uiState.update { it.copy(fieldErrors = it.fieldErrors.copy(address = null), generalError = null) }
    }

    fun onProvinceChanged(value: String) {
        updateForm { it.copy(province = value) }
        _uiState.update { it.copy(fieldErrors = it.fieldErrors.copy(province = null), generalError = null) }
    }

    fun onMunicipalityChanged(value: String) {
        _uiState.update { current ->
            val province = current.form.province.ifEmpty { OwnerProfileRules.DEFAULT_PROVINCE }
            current.copy(
                form = current.form.copy(municipality = value, province = province),
                fieldErrors = current.fieldErrors.copy(municipality = null),
                generalError = null
            )
        }
        scheduleReverseGeocode()
    }

    fun onLatitudeChanged(value: String) {
        updateForm { it.copy(latitude = value) }
        _uiState.update {
            it.copy(fieldErrors = it.fieldErrors.copy(coordinates = null), generalError = null)
        }
        scheduleReverseGeocode()
    }

    fun onLongitudeChanged(value: String) {
        updateForm { it.copy(longitude = value) }
        _uiState.update {
            it.copy(fieldErrors = it.fieldErrors.copy(coordinates = null), generalError = null)
        }
        scheduleReverseGeocode()
    }

    fun clearCoordinates() {
        updateForm { it.copy(latitude = "", longitude = "") }
        _uiState.update {
            it.copy(fieldErrors = it.fieldErrors.copy(coordinates = null), generalError = null)
        }
        scheduleReverseGeocode()
    }

    fun toggleHoursDay(day: Int) {
        _uiState.update { current ->
            current.copy(
                hours = OwnerProfileRules.toggleDay(current.hours, day),
                hoursConfigured = true,
                fieldErrors = current.fieldErrors.copy(hours = null),
                generalError = null
            )
        }
    }

    fun setHoursTime(day: Int, opening: Boolean, value: String) {
        _uiState.update { current ->
            current.copy(
                hours = OwnerProfileRules.setTime(current.hours, day, opening, value),
                hoursConfigured = true,
                fieldErrors = current.fieldErrors.copy(hours = null),
                generalError = null
            )
        }
    }

    fun copyHoursToAllDays() {
        _uiState.update { current ->
            current.copy(
                hours = OwnerProfileRules.copyToAllDays(current.hours),
                hoursConfigured = true,
                fieldErrors = current.fieldErrors.copy(hours = null),
                generalError = null
            )
        }
    }

    fun openAllDay() {
        _uiState.update { current ->
            current.copy(
                hours = OwnerProfileRules.openAllDay(current.hours),
                hoursConfigured = true,
                fieldErrors = current.fieldErrors.copy(hours = null),
                generalError = null
            )
        }
    }

    fun clearHours() {
        _uiState.update { current ->
            current.copy(
                hours = OwnerProfileRules.clearHours(),
                hoursConfigured = false,
                fieldErrors = current.fieldErrors.copy(hours = null),
                generalError = null
            )
        }
    }

    fun useMyLocationRequested() {
        _uiState.update { it.copy(geoStatus = "Requesting location…") }
    }

    fun onLocationPermissionDenied() {
        _uiState.update {
            it.copy(
                geoStatus = "Location permission was denied. Enable it in your browser settings, or enter coordinates manually."
            )
        }
    }

    fun onLocationOutcome(outcome: ShopLocationOutcome) {
        when (outcome) {
            is ShopLocationOutcome.Success -> {
                val lat = OwnerProfileRules.roundTo7(outcome.latitude)
                val lng = OwnerProfileRules.roundTo7(outcome.longitude)
                if (!ShopRules.isValidPhCoordinate(lat, lng)) {
                    _uiState.update {
                        it.copy(
                            geoStatus = "Your current location is outside the Philippines. Pick the shop pin on the map or enter coordinates manually."
                        )
                    }
                    return
                }
                val form = _uiState.value.form.copy(
                    latitude = OwnerProfileRules.formatFixedTrimmed(lat, 7),
                    longitude = OwnerProfileRules.formatFixedTrimmed(lng, 7)
                )
                _uiState.update { current ->
                    current.copy(
                        form = form,
                        geoStatus = "Location set from your device.",
                        fieldErrors = current.fieldErrors.copy(coordinates = null),
                        generalError = null
                    )
                }
                scheduleReverseGeocode()
            }

            ShopLocationOutcome.TimedOut,
            ShopLocationOutcome.Unavailable -> {
                _uiState.update {
                    it.copy(
                        geoStatus = "Your location could not be determined. Enter coordinates manually or pick on the map."
                    )
                }
            }
        }
    }

    fun findAddressOnMap() {
        val state = _uiState.value
        if (state.isGeoBusy) return
        if (state.form.municipality.isEmpty()) {
            _uiState.update {
                it.copy(geoStatus = "Choose a municipality or city first, then look up the address.")
            }
            return
        }
        val query = OwnerProfileRules.geocodeQuery(state.form)
        _uiState.update {
            it.copy(
                isGeoBusy = true,
                geoStatus = "Looking up the address on the map…"
            )
        }
        viewModelScope.launch {
            val result = runCatching { repository.geocodeShopAddress(query) }
            result.onSuccess { data ->
                val lat = data.latitude
                val lng = data.longitude
                if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite()) {
                    _uiState.update {
                        it.copy(
                            isGeoBusy = false,
                            geoStatus = "No map match was found. Click the map or enter coordinates manually."
                        )
                    }
                    return@onSuccess
                }
                if (!ShopRules.isValidPhCoordinate(lat, lng)) {
                    _uiState.update {
                        it.copy(
                            isGeoBusy = false,
                            geoStatus = "The address lookup found a point outside the Philippines. Choose a Philippine municipality or place the pin manually."
                        )
                    }
                    return@onSuccess
                }
                val form = _uiState.value.form.copy(
                    latitude = OwnerProfileRules.formatFixedTrimmed(lat, 7),
                    longitude = OwnerProfileRules.formatFixedTrimmed(lng, 7)
                )
                _uiState.update { current ->
                    current.copy(
                        form = form,
                        isGeoBusy = false,
                        geoStatus = "Address found on the map. Drag the pin to fine-tune the exact shop location.",
                        fieldErrors = current.fieldErrors.copy(coordinates = null),
                        generalError = null
                    )
                }
                scheduleReverseGeocode()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isGeoBusy = false) }
                    onUnauthorized()
                    return@onFailure
                }
                _uiState.update {
                    it.copy(
                        isGeoBusy = false,
                        geoStatus = "Address lookup is unavailable. Click the map or enter coordinates manually."
                    )
                }
            }
        }
    }

    fun onImagePicked(name: String, mimeType: String?, size: Long, bytes: ByteArray?) {
        val validationError = OwnerProfileRules.imageValidationError(name, mimeType, size)
        if (validationError != null) {
            _uiState.update { it.copy(generalError = validationError) }
            return
        }
        if (bytes == null || bytes.isEmpty()) {
            onImagePickFailed()
            return
        }
        openCropSource(bytes, name)
        _uiState.update { it.copy(generalError = null) }
    }

    fun onImagePickFailed() {
        _uiState.update { it.copy(generalError = OwnerProfileRules.IMAGE_LOAD_ERROR) }
    }

    fun adjustCurrentImage() {
        val state = _uiState.value
        if (state.isBusy) return
        val pending = state.pendingImage
        if (pending != null) {
            openCropSource(pending.bytes, pending.name)
            return
        }
        val resolved = ShopRules.resolveImageUrl(state.profile?.profileImageUrl, BuildConfig.API_BASE_URL)
            ?: return
        _uiState.update { it.copy(isLoadingCropSource = true, generalError = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { ProfileImageStore.downloadBytes(resolved) }
            }
            result.onSuccess { bytes ->
                if (bytes.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoadingCropSource = false,
                            generalError = "This image could not be loaded. Choose a new file instead."
                        )
                    }
                    return@onSuccess
                }
                openCropSource(bytes, OwnerProfileRules.CURRENT_IMAGE_NAME)
                _uiState.update { it.copy(isLoadingCropSource = false) }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        isLoadingCropSource = false,
                        generalError = "This image could not be loaded. Choose a new file instead."
                    )
                }
            }
        }
    }

    private fun openCropSource(bytes: ByteArray, name: String) {
        _uiState.update {
            it.copy(
                cropSource = OwnerProfileCropSource(bytes, name),
                cropZoom = 1f,
                cropRotation = 0,
                cropOffsetX = 0f,
                cropOffsetY = 0f,
                cropError = null,
                isCropping = false
            )
        }
    }

    fun onCropStateChange(zoom: Float, rotation: Int, offsetX: Float, offsetY: Float) {
        _uiState.update {
            it.copy(
                cropZoom = zoom,
                cropRotation = rotation,
                cropOffsetX = offsetX,
                cropOffsetY = offsetY
            )
        }
    }

    fun cancelCrop() {
        _uiState.update {
            it.copy(
                cropSource = null,
                cropError = null,
                isCropping = false,
                cropZoom = 1f,
                cropRotation = 0,
                cropOffsetX = 0f,
                cropOffsetY = 0f
            )
        }
    }

    fun applyCrop(viewportPx: Float) {
        val state = _uiState.value
        val source = state.cropSource ?: return
        if (state.isCropping) return
        _uiState.update { it.copy(isCropping = true, cropError = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    ProfileImageProcessor.cropToEncodedImage(
                        bytes = source.bytes,
                        zoom = state.cropZoom,
                        rotation = state.cropRotation,
                        offsetX = state.cropOffsetX,
                        offsetY = state.cropOffsetY,
                        viewport = viewportPx
                    )
                }
            }
            result.onSuccess { encoded ->
                _uiState.update { current ->
                    current.copy(
                        pendingImage = OwnerProfilePendingImage(
                            bytes = encoded.bytes,
                            name = source.name,
                            mimeType = encoded.mimeType
                        ),
                        cropSource = null,
                        isCropping = false,
                        cropError = null,
                        cropZoom = 1f,
                        cropRotation = 0,
                        cropOffsetX = 0f,
                        cropOffsetY = 0f,
                        generalError = null
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        isCropping = false,
                        cropError = error.message?.takeIf { message -> message.isNotBlank() }
                            ?: OwnerProfileRules.IMAGE_CROP_ERROR
                    )
                }
            }
        }
    }

    fun removeProfileImage() {
        val state = _uiState.value
        if (state.isSaving || state.isRemovingImage) return
        _uiState.update {
            it.copy(isRemovingImage = true, generalError = null, notice = null)
        }
        viewModelScope.launch {
            val result = runCatching { repository.deleteShopProfileImage() }
            result.onSuccess { data ->
                _uiState.update { current ->
                    current.copy(
                        profile = data,
                        pendingImage = null,
                        isRemovingImage = false,
                        notice = OwnerProfileRules.IMAGE_REMOVED_NOTICE
                    )
                }
                onProfileChanged()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isRemovingImage = false) }
                    onUnauthorized()
                    return@onFailure
                }
                _uiState.update {
                    it.copy(
                        isRemovingImage = false,
                        generalError = OwnerProfileRules.errorMessage(
                            error,
                            OwnerProfileRules.IMAGE_REMOVE_ERROR
                        )
                    )
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isRemovingImage || state.isCropping) return
        val validation = OwnerProfileRules.validateForSave(
            form = state.form,
            hours = state.hours,
            hoursConfigured = state.hoursConfigured
        )
        if (!validation.isValid) {
            _uiState.update {
                it.copy(fieldErrors = validation.fieldErrors, generalError = null)
            }
            return
        }
        val payload = validation.payload ?: return
        _uiState.update {
            it.copy(
                isSaving = true,
                generalError = null,
                fieldErrors = OwnerProfileFieldErrors()
            )
        }
        viewModelScope.launch {
            val putResult = runCatching { repository.updateShopProfile(payload) }
            val putFailure = putResult.exceptionOrNull()
            if (putFailure != null) {
                if (putFailure is CancellationException) throw putFailure
                if (AuthErrorMapper.isUnauthorized(putFailure)) {
                    _uiState.update { it.copy(isSaving = false) }
                    onUnauthorized()
                    return@launch
                }
                val mapped = OwnerProfileRules.mapError(putFailure)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        fieldErrors = mapped.fieldErrors,
                        generalError = mapped.generalError
                    )
                }
                return@launch
            }
            var savedProfile = putResult.getOrThrow()
            var uploadError: String? = null
            val pending = _uiState.value.pendingImage
            if (pending != null) {
                val uploadResult = runCatching {
                    repository.uploadShopProfileImage(
                        bytes = pending.bytes,
                        fileName = pending.name,
                        contentType = pending.mimeType
                    )
                }
                val uploadFailure = uploadResult.exceptionOrNull()
                if (uploadFailure != null) {
                    if (uploadFailure is CancellationException) throw uploadFailure
                    if (AuthErrorMapper.isUnauthorized(uploadFailure)) {
                        _uiState.update { it.copy(isSaving = false) }
                        onUnauthorized()
                        return@launch
                    }
                    uploadError = OwnerProfileRules.errorMessage(
                        uploadFailure,
                        OwnerProfileRules.IMAGE_UPLOAD_ERROR
                    )
                } else {
                    savedProfile = uploadResult.getOrThrow()
                    _uiState.update { it.copy(pendingImage = null) }
                }
            }
            val form = OwnerProfileRules.formFromSavedProfile(savedProfile)
            val hours = OwnerProfileRules.normalizeSchedule(savedProfile.openHours)
            val hoursConfigured = !savedProfile.openHours.isNullOrEmpty()
            _uiState.update { current ->
                current.copy(
                    profile = savedProfile,
                    form = form,
                    hours = hours,
                    hoursConfigured = hoursConfigured,
                    baseline = OwnerProfileRules.snapshot(form, hours, hoursConfigured),
                    isSaving = false,
                    notice = OwnerProfileRules.PROFILE_SAVED_NOTICE,
                    generalError = uploadError,
                    fieldErrors = OwnerProfileFieldErrors(),
                    cropSource = null,
                    cropError = null,
                    cropZoom = 1f,
                    cropRotation = 0,
                    cropOffsetX = 0f,
                    cropOffsetY = 0f
                )
            }
            onProfileChanged()
            scheduleReverseGeocode()
        }
    }

    private fun updateForm(transform: (ShopProfileForm) -> ShopProfileForm) {
        _uiState.update { it.copy(form = transform(it.form)) }
    }

    private fun scheduleReverseGeocode() {
        reverseGeocodeJob?.cancel()
        val state = _uiState.value
        val lat = OwnerProfileRules.previewLatitude(state.form)
        val lng = OwnerProfileRules.previewLongitude(state.form)
        if (!ShopRules.isValidPhCoordinate(lat, lng) || lat == null || lng == null) {
            _uiState.update { it.copy(pinPlace = "", pinWarning = "") }
            return
        }
        val municipality = state.form.municipality
        reverseGeocodeJob = viewModelScope.launch {
            delay(700)
            val result = runCatching { repository.reverseGeocode(lat, lng) }
            result.onSuccess { geo ->
                val detected = geo.municipality?.trim().orEmpty()
                _uiState.update { current ->
                    current.copy(
                        pinPlace = detected,
                        pinWarning = OwnerProfileRules.pinWarning(municipality, detected)
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _uiState.update { it.copy(pinPlace = "", pinWarning = "") }
            }
        }
    }

    private fun fetch(refreshing: Boolean) {
        if (loadInFlight) return
        loadInFlight = true
        _uiState.update {
            it.copy(
                isLoading = !refreshing,
                isRefreshing = refreshing,
                loadError = null,
                generalError = if (refreshing) it.generalError else null
            )
        }
        viewModelScope.launch {
            val result = runCatching { repository.getShopProfile() }
            loadInFlight = false
            result.onSuccess { profile ->
                val form = OwnerProfileRules.formFromProfile(profile)
                val hours = OwnerProfileRules.normalizeSchedule(profile.openHours)
                val hoursConfigured = !profile.openHours.isNullOrEmpty()
                _uiState.update {
                    it.copy(
                        profile = profile,
                        form = form,
                        hours = hours,
                        hoursConfigured = hoursConfigured,
                        baseline = OwnerProfileRules.snapshot(form, hours, hoursConfigured),
                        isLoading = false,
                        isRefreshing = false,
                        loadError = null,
                        fieldErrors = OwnerProfileFieldErrors(),
                        generalError = null,
                        notice = null,
                        pendingImage = null,
                        cropSource = null,
                        cropError = null,
                        cropZoom = 1f,
                        cropRotation = 0,
                        cropOffsetX = 0f,
                        cropOffsetY = 0f,
                        geoStatus = "",
                        pinPlace = "",
                        pinWarning = ""
                    )
                }
                scheduleReverseGeocode()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false)
                    }
                    onUnauthorized()
                    return@onFailure
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        loadError = OwnerProfileRules.errorMessage(error)
                    )
                }
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            onProfileChanged: () -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OwnerShopProfileViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    onProfileChanged = onProfileChanged
                ) as T
            }
        }
    }
}
