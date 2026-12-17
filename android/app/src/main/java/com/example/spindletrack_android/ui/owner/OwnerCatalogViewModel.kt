package com.example.spindletrack_android.ui.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.owner.OwnerAddOnForm
import com.example.spindletrack_android.data.owner.OwnerCatalogKind
import com.example.spindletrack_android.data.owner.OwnerCatalogRules
import com.example.spindletrack_android.data.owner.OwnerCatalogStatus
import com.example.spindletrack_android.data.owner.OwnerServiceErrorField
import com.example.spindletrack_android.data.owner.OwnerServiceForm
import com.example.spindletrack_android.data.owner.OwnerToggleTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OwnerCatalogUiState(
    val services: List<ShopServiceDto> = emptyList(),
    val addOns: List<ShopAddOnDto> = emptyList(),
    val section: OwnerCatalogKind = OwnerCatalogKind.SERVICES,
    val searchQuery: String = "",
    val status: OwnerCatalogStatus = OwnerCatalogStatus.ALL,
    val selectedCategory: String = OwnerCatalogRules.ALL_CATEGORY,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val serviceForm: OwnerServiceForm? = null,
    val serviceOrigin: OwnerServiceForm? = null,
    val addOnForm: OwnerAddOnForm? = null,
    val addOnOrigin: OwnerAddOnForm? = null,
    val editingId: String? = null,
    val isSaving: Boolean = false,
    val serviceCapacityError: String? = null,
    val serviceMinimumError: String? = null,
    val formError: String? = null,
    val showDiscardConfirm: Boolean = false,
    val toggleTarget: OwnerToggleTarget? = null,
    val isToggling: Boolean = false,
    val toggleError: String? = null,
    val notice: String? = null
) {
    val isFormOpen: Boolean get() = serviceForm != null || addOnForm != null
    val isEditing: Boolean get() = editingId != null
    val isDirty: Boolean
        get() = (serviceForm != null && serviceForm != serviceOrigin) ||
            (addOnForm != null && addOnForm != addOnOrigin)
}

class OwnerCatalogViewModel(
    private val repository: AuthRepository,
    private val onUnauthorized: () -> Unit,
    private val onCatalogChanged: () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerCatalogUiState())
    val uiState: StateFlow<OwnerCatalogUiState> = _uiState.asStateFlow()

    private var loadInFlight = false
    private var reloadRequested = false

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

    fun selectSection(section: OwnerCatalogKind) {
        if (_uiState.value.section == section) return
        _uiState.update {
            it.copy(
                section = section,
                searchQuery = "",
                status = OwnerCatalogStatus.ALL,
                selectedCategory = OwnerCatalogRules.ALL_CATEGORY
            )
        }
    }

    fun openSection(section: OwnerCatalogKind) {
        _uiState.update {
            it.copy(
                section = section,
                searchQuery = "",
                status = OwnerCatalogStatus.ALL,
                selectedCategory = OwnerCatalogRules.ALL_CATEGORY
            )
        }
    }

    private fun reloadAfterMutation() {
        if (loadInFlight) {
            reloadRequested = true
        } else {
            fetch(refreshing = false)
        }
    }

    fun onSearchChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectStatus(status: OwnerCatalogStatus) {
        _uiState.update { it.copy(status = status) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun openAddService() {
        val form = OwnerCatalogRules.blankServiceForm()
        _uiState.update {
            it.copy(
                serviceForm = form,
                serviceOrigin = form,
                addOnForm = null,
                addOnOrigin = null,
                editingId = null,
                serviceCapacityError = null,
                serviceMinimumError = null,
                formError = null,
                showDiscardConfirm = false
            )
        }
    }

    fun openEditService(service: ShopServiceDto) {
        val form = OwnerCatalogRules.serviceFormFrom(service)
        _uiState.update {
            it.copy(
                serviceForm = form,
                serviceOrigin = form,
                addOnForm = null,
                addOnOrigin = null,
                editingId = service.id,
                serviceCapacityError = null,
                serviceMinimumError = null,
                formError = null,
                showDiscardConfirm = false
            )
        }
    }

    fun openAddAddOn() {
        val form = OwnerCatalogRules.blankAddOnForm()
        _uiState.update {
            it.copy(
                serviceForm = null,
                serviceOrigin = null,
                addOnForm = form,
                addOnOrigin = form,
                editingId = null,
                serviceCapacityError = null,
                serviceMinimumError = null,
                formError = null,
                showDiscardConfirm = false
            )
        }
    }

    fun openEditAddOn(addOn: ShopAddOnDto) {
        val form = OwnerCatalogRules.addOnFormFrom(addOn)
        _uiState.update {
            it.copy(
                serviceForm = null,
                serviceOrigin = null,
                addOnForm = form,
                addOnOrigin = form,
                editingId = addOn.id,
                serviceCapacityError = null,
                serviceMinimumError = null,
                formError = null,
                showDiscardConfirm = false
            )
        }
    }

    fun onServiceFormChanged(form: OwnerServiceForm) {
        _uiState.update { current ->
            val previous = current.serviceForm
            current.copy(
                serviceForm = form,
                formError = null,
                serviceCapacityError = if (previous?.capacityKg == form.capacityKg) {
                    current.serviceCapacityError
                } else {
                    null
                },
                serviceMinimumError = if (previous?.minimumKg == form.minimumKg) {
                    current.serviceMinimumError
                } else {
                    null
                }
            )
        }
    }

    fun onAddOnFormChanged(form: OwnerAddOnForm) {
        _uiState.update { it.copy(addOnForm = form, formError = null) }
    }

    fun requestCloseForm() {
        val state = _uiState.value
        if (state.isSaving || !state.isFormOpen) return
        if (state.isDirty) {
            _uiState.update { it.copy(showDiscardConfirm = true) }
        } else {
            _uiState.update { closeForm(it) }
        }
    }

    fun dismissDiscardConfirm() {
        _uiState.update { it.copy(showDiscardConfirm = false) }
    }

    fun discardAndCloseForm() {
        _uiState.update { closeForm(it) }
    }

    fun submitServiceForm() {
        val state = _uiState.value
        if (state.isSaving) return
        val form = state.serviceForm ?: return
        val validation = OwnerCatalogRules.validateServiceForm(form)
        if (!validation.isValid) {
            _uiState.update {
                it.copy(
                    serviceCapacityError = validation.capacityError,
                    serviceMinimumError = validation.minimumError,
                    formError = validation.formError
                )
            }
            return
        }
        val payload = validation.payload ?: return
        val editingId = state.editingId
        _uiState.update {
            it.copy(
                isSaving = true,
                serviceCapacityError = null,
                serviceMinimumError = null,
                formError = null
            )
        }
        viewModelScope.launch {
            runCatching {
                if (editingId != null) {
                    repository.updateShopService(editingId, payload)
                } else {
                    repository.createShopService(payload)
                }
            }.onSuccess {
                _uiState.update { current ->
                    closeForm(current).copy(
                        isSaving = false,
                        notice = if (editingId != null) "Service updated." else "Service created."
                    )
                }
                onCatalogChanged()
                reloadAfterMutation()
            }.onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isSaving = false) }
                    onUnauthorized()
                    return@onFailure
                }
                val message = OwnerCatalogRules.errorMessage(error)
                val field = OwnerCatalogRules.serviceErrorField(message)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        formError = if (field == null) message else null,
                        serviceCapacityError = if (field == OwnerServiceErrorField.CAPACITY) message else null,
                        serviceMinimumError = if (field == OwnerServiceErrorField.MINIMUM) message else null
                    )
                }
            }
        }
    }

    fun submitAddOnForm() {
        val state = _uiState.value
        if (state.isSaving) return
        val form = state.addOnForm ?: return
        val validation = OwnerCatalogRules.validateAddOnForm(form)
        if (!validation.isValid) {
            _uiState.update { it.copy(formError = validation.formError) }
            return
        }
        val payload = validation.payload ?: return
        val editingId = state.editingId
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            runCatching {
                if (editingId != null) {
                    repository.updateShopAddOn(editingId, payload)
                } else {
                    repository.createShopAddOn(payload)
                }
            }.onSuccess {
                _uiState.update { current ->
                    closeForm(current).copy(
                        isSaving = false,
                        notice = if (editingId != null) "Add-on updated." else "Add-on created."
                    )
                }
                onCatalogChanged()
                reloadAfterMutation()
            }.onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update { it.copy(isSaving = false) }
                    onUnauthorized()
                    return@onFailure
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        formError = OwnerCatalogRules.errorMessage(error)
                    )
                }
            }
        }
    }

    fun requestToggleService(service: ShopServiceDto) {
        if (_uiState.value.isToggling) return
        _uiState.update {
            it.copy(
                toggleTarget = OwnerCatalogRules.toggleTarget(OwnerCatalogKind.SERVICES, service),
                toggleError = null
            )
        }
    }

    fun requestToggleAddOn(addOn: ShopAddOnDto) {
        if (_uiState.value.isToggling) return
        _uiState.update {
            it.copy(
                toggleTarget = OwnerCatalogRules.toggleTarget(OwnerCatalogKind.ADD_ONS, addOn),
                toggleError = null
            )
        }
    }

    fun dismissToggleDialog() {
        if (_uiState.value.isToggling) return
        _uiState.update { it.copy(toggleTarget = null, toggleError = null) }
    }

    fun confirmToggle() {
        val state = _uiState.value
        if (state.isToggling) return
        val target = state.toggleTarget ?: return
        _uiState.update { it.copy(isToggling = true, toggleError = null) }
        viewModelScope.launch {
            val result: Result<Any> = runCatching {
                when (target.kind) {
                    OwnerCatalogKind.SERVICES -> if (target.active) {
                        repository.deactivateShopService(target.id)
                    } else {
                        repository.activateShopService(target.id)
                    }
                    OwnerCatalogKind.ADD_ONS -> if (target.active) {
                        repository.deactivateShopAddOn(target.id)
                    } else {
                        repository.activateShopAddOn(target.id)
                    }
                }
            }
            result.onSuccess { updated ->
                val copy = OwnerCatalogRules.toggleCopy(target)
                _uiState.update { current ->
                    val withServices = when (updated) {
                        is ShopServiceDto -> OwnerCatalogRules.replaceService(current.services, updated)
                        else -> current.services
                    }
                    val withAddOns = when (updated) {
                        is ShopAddOnDto -> OwnerCatalogRules.replaceAddOn(current.addOns, updated)
                        else -> current.addOns
                    }
                    current.copy(
                        services = withServices,
                        addOns = withAddOns,
                        isToggling = false,
                        toggleTarget = null,
                        toggleError = null,
                        notice = copy.successMessage
                    )
                }
                onCatalogChanged()
                reloadAfterMutation()
            }.onFailure { error ->
                if (AuthErrorMapper.isUnauthorized(error)) {
                    _uiState.update {
                        it.copy(isToggling = false, toggleTarget = null, toggleError = null)
                    }
                    onUnauthorized()
                    return@onFailure
                }
                _uiState.update {
                    it.copy(
                        isToggling = false,
                        toggleError = OwnerCatalogRules.errorMessage(error)
                    )
                }
            }
        }
    }

    private fun closeForm(state: OwnerCatalogUiState): OwnerCatalogUiState =
        state.copy(
            serviceForm = null,
            serviceOrigin = null,
            addOnForm = null,
            addOnOrigin = null,
            editingId = null,
            serviceCapacityError = null,
            serviceMinimumError = null,
            formError = null,
            showDiscardConfirm = false
        )

    private fun fetch(refreshing: Boolean) {
        loadInFlight = true
        _uiState.update {
            it.copy(
                isLoading = it.services.isEmpty() && it.addOns.isEmpty(),
                isRefreshing = refreshing,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val servicesTask = async { runCatching { repository.listShopServices() } }
            val addOnsTask = async { runCatching { repository.listShopAddOns() } }
            val servicesResult = servicesTask.await()
            val addOnsResult = addOnsTask.await()
            loadInFlight = false
            val shouldReload = reloadRequested
            reloadRequested = false

            val results = listOf(servicesResult, addOnsResult)
            if (results.any { result ->
                    result.exceptionOrNull()?.let(AuthErrorMapper::isUnauthorized) == true
                }
            ) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                onUnauthorized()
                return@launch
            }

            val error = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (error != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = OwnerCatalogRules.errorMessage(
                            error,
                            OwnerCatalogRules.CATALOG_LOAD_ERROR
                        )
                    )
                }
                if (shouldReload) fetch(refreshing = false)
                return@launch
            }

            _uiState.update {
                it.copy(
                    services = servicesResult.getOrDefault(emptyList()),
                    addOns = addOnsResult.getOrDefault(emptyList()),
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null
                )
            }
            if (shouldReload) fetch(refreshing = false)
        }
    }

    companion object {
        fun provideFactory(
            repository: AuthRepository,
            onUnauthorized: () -> Unit,
            onCatalogChanged: () -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OwnerCatalogViewModel(
                    repository = repository,
                    onUnauthorized = onUnauthorized,
                    onCatalogChanged = onCatalogChanged
                ) as T
            }
        }
    }
}
