package com.example.spindletrack_android.ui.registration

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.registration.DocumentPickerReader
import com.example.spindletrack_android.data.registration.ShopRegistrationFieldErrors
import com.example.spindletrack_android.data.registration.ShopRegistrationForm
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTopBarBrand
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.shops.ShopLocationOutcome
import com.example.spindletrack_android.ui.shops.ShopLocationProvider
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandTeal
import com.example.spindletrack_android.ui.theme.BrandTealTint
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DocumentMimeTypes = arrayOf("image/jpeg", "image/png", "application/pdf")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopRegistrationScreen(
    viewModel: ShopRegistrationViewModel,
    onNavigateBack: () -> Unit,
    onViewStatus: () -> Unit,
    onBackToOrders: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDocumentType by rememberSaveable { mutableStateOf<String?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val documentType = pendingDocumentType
        pendingDocumentType = null
        if (uri == null || documentType == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                DocumentPickerReader.read(context, uri)
            }
            if (picked != null) {
                viewModel.onDocumentSelected(documentType, picked)
            } else {
                viewModel.onDocumentSelectionFailed()
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            ShopLocationProvider.request(context) { outcome ->
                when (outcome) {
                    is ShopLocationOutcome.Success ->
                        viewModel.onLocationResolved(outcome.latitude, outcome.longitude)
                    ShopLocationOutcome.TimedOut,
                    ShopLocationOutcome.Unavailable -> viewModel.onLocationFailed()
                }
            }
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    val requestDeviceLocation: () -> Unit = {
        viewModel.onLocationRequested()
        if (context.getSystemService(Context.LOCATION_SERVICE) == null) {
            viewModel.onLocationUnsupported()
        } else if (ShopLocationProvider.hasPermission(context)) {
            ShopLocationProvider.request(context) { outcome ->
                when (outcome) {
                    is ShopLocationOutcome.Success ->
                        viewModel.onLocationResolved(outcome.latitude, outcome.longitude)
                    ShopLocationOutcome.TimedOut,
                    ShopLocationOutcome.Unavailable -> viewModel.onLocationFailed()
                }
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val handleBack: () -> Unit = {
        if (state.submitted == null && state.currentStep > 0) {
            if (!state.isBusy) viewModel.back()
        } else {
            onNavigateBack()
        }
    }

    BackHandler(
        enabled = state.submitted == null && state.currentStep > 0
    ) {
        if (!state.isBusy) viewModel.back()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = handleBack,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.navigate_back),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    title = { SpindleTrackTopBarBrand() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Divider(color = MaterialTheme.colorScheme.outline)
            }
        }
    ) { innerPadding ->
        if (state.submitted != null) {
            SubmittedContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                onViewStatus = onViewStatus,
                onBackToOrders = onBackToOrders
            )
        } else {
            WizardContent(
                state = state,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                onShopNameChanged = viewModel::onShopNameChanged,
                onBusinessTypeChanged = viewModel::onBusinessTypeChanged,
                onDescriptionChanged = viewModel::onDescriptionChanged,
                onContactNumberChanged = viewModel::onContactNumberChanged,
                onBusinessEmailChanged = viewModel::onBusinessEmailChanged,
                onAddressChanged = viewModel::onAddressChanged,
                onMunicipalityChanged = viewModel::onMunicipalityChanged,
                onProvinceChanged = viewModel::onProvinceChanged,
                onLatitudeChanged = viewModel::onLatitudeChanged,
                onLongitudeChanged = viewModel::onLongitudeChanged,
                onOwnerFullNameChanged = viewModel::onOwnerFullNameChanged,
                onAcceptedTermsChanged = viewModel::onAcceptedTermsChanged,
                onUseMyLocation = requestDeviceLocation,
                onToggleMap = viewModel::toggleMap,
                onChooseDocument = { type ->
                    pendingDocumentType = type
                    documentPicker.launch(DocumentMimeTypes)
                },
                onClearDocument = viewModel::onDocumentCleared,
                onEditStep = viewModel::editStep,
                onBack = viewModel::back,
                onNext = viewModel::next,
                onSubmit = viewModel::submit
            )
        }
    }
}

@Composable
private fun SubmittedContent(
    modifier: Modifier,
    onViewStatus: () -> Unit,
    onBackToOrders: () -> Unit
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SpindleTrackCard(contentPadding = 24.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusReadyBg
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = StatusReady,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.registration_app_submitted_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.registration_app_submitted_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onViewStatus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.registration_view_status))
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = onBackToOrders,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.registration_back_to_orders))
                }
            }
        }
    }
}

@Composable
private fun WizardContent(
    state: ShopRegistrationUiState,
    modifier: Modifier,
    onShopNameChanged: (String) -> Unit,
    onBusinessTypeChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onContactNumberChanged: (String) -> Unit,
    onBusinessEmailChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onMunicipalityChanged: (String) -> Unit,
    onProvinceChanged: (String) -> Unit,
    onLatitudeChanged: (String) -> Unit,
    onLongitudeChanged: (String) -> Unit,
    onOwnerFullNameChanged: (String) -> Unit,
    onAcceptedTermsChanged: (Boolean) -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleMap: () -> Unit,
    onChooseDocument: (String) -> Unit,
    onClearDocument: (String) -> Unit,
    onEditStep: (Int) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.registration_eyebrow),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = BrandBlue
            )
            Text(
                text = stringResource(R.string.registration_page_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.registration_page_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!state.submitError.isNullOrBlank()) {
            RegistrationErrorBanner(message = state.submitError)
        }

        SpindleTrackCard(contentPadding = 16.dp) {
            StepIndicator(
                currentStep = state.currentStep,
                enabled = !state.isBusy,
                onStepClick = onEditStep
            )
            Divider(color = MaterialTheme.colorScheme.outline)
            when (state.currentStep) {
                0 -> BusinessStep(
                    form = state.form,
                    errors = state.fieldErrors,
                    enabled = !state.isBusy,
                    onShopNameChanged = onShopNameChanged,
                    onBusinessTypeChanged = onBusinessTypeChanged,
                    onDescriptionChanged = onDescriptionChanged
                )

                1 -> ContactStep(
                    form = state.form,
                    errors = state.fieldErrors,
                    enabled = !state.isBusy,
                    onContactNumberChanged = onContactNumberChanged,
                    onBusinessEmailChanged = onBusinessEmailChanged
                )

                2 -> LocationStep(
                    form = state.form,
                    errors = state.fieldErrors,
                    showMap = state.showMap,
                    geoStatus = state.geoStatus,
                    enabled = !state.isBusy,
                    onAddressChanged = onAddressChanged,
                    onMunicipalityChanged = onMunicipalityChanged,
                    onProvinceChanged = onProvinceChanged,
                    onLatitudeChanged = onLatitudeChanged,
                    onLongitudeChanged = onLongitudeChanged,
                    onUseMyLocation = onUseMyLocation,
                    onToggleMap = onToggleMap
                )

                3 -> OwnerStep(
                    form = state.form,
                    errors = state.fieldErrors,
                    enabled = !state.isBusy,
                    onOwnerFullNameChanged = onOwnerFullNameChanged
                )

                4 -> DocumentsStep(
                    state = state,
                    enabled = !state.isBusy,
                    onChooseDocument = onChooseDocument,
                    onClearDocument = onClearDocument
                )

                else -> ReviewStep(
                    state = state,
                    enabled = !state.isBusy,
                    onAcceptedTermsChanged = onAcceptedTermsChanged,
                    onEditStep = onEditStep
                )
            }
            Divider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = state.currentStep > 0 && !state.isBusy,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.registration_back))
                }
                Spacer(modifier = Modifier.weight(1f))
                if (state.currentStep < ShopRegistrationRules.STEPS.lastIndex) {
                    Button(
                        onClick = onNext,
                        enabled = !state.isBusy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.registration_next))
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = onSubmit,
                        enabled = !state.isBusy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.registration_submitting))
                        } else {
                            Text(stringResource(R.string.registration_submit_for_review))
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepIndicator(
    currentStep: Int,
    enabled: Boolean,
    onStepClick: (Int) -> Unit
) {
    val stepLabels = listOf(
        stringResource(R.string.registration_step_business),
        stringResource(R.string.registration_step_contact),
        stringResource(R.string.registration_step_location),
        stringResource(R.string.registration_step_owner),
        stringResource(R.string.registration_step_documents),
        stringResource(R.string.registration_step_review)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        stepLabels.forEachIndexed { index, label ->
            val isCurrent = index == currentStep
            val isDone = index < currentStep
            val clickable = isDone && enabled
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        enabled = clickable,
                        role = Role.Button,
                        onClick = { onStepClick(index) }
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(24.dp),
                    shape = CircleShape,
                    color = when {
                        isCurrent -> BrandBlue
                        isDone -> BrandTeal
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Text(
                                text = (index + 1).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isCurrent -> MaterialTheme.colorScheme.onSurface
                        isDone -> BrandBlue
                        else -> SlateMuted
                    }
                )
            }
        }
    }
}

@Composable
private fun BusinessStep(
    form: ShopRegistrationForm,
    errors: ShopRegistrationFieldErrors,
    enabled: Boolean,
    onShopNameChanged: (String) -> Unit,
    onBusinessTypeChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RegistrationTextField(
            value = form.shopName,
            onValueChange = { if (it.length <= 160) onShopNameChanged(it) },
            label = stringResource(R.string.registration_shop_name_label) +
                stringResource(R.string.registration_required_marker),
            placeholder = stringResource(R.string.registration_shop_name_placeholder),
            error = errors.shopName,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )
        BusinessTypeSelectField(
            value = form.businessType,
            onSelect = onBusinessTypeChanged,
            error = errors.businessType,
            enabled = enabled
        )
        RegistrationTextField(
            value = form.description,
            onValueChange = { if (it.length <= 300) onDescriptionChanged(it) },
            label = stringResource(R.string.registration_short_description_label),
            placeholder = stringResource(R.string.registration_description_placeholder),
            error = errors.description,
            enabled = enabled,
            singleLine = false,
            minLines = 3,
            maxLines = 5,
            counter = stringResource(R.string.registration_description_counter, form.description.length)
        )
    }
}

@Composable
private fun ContactStep(
    form: ShopRegistrationForm,
    errors: ShopRegistrationFieldErrors,
    enabled: Boolean,
    onContactNumberChanged: (String) -> Unit,
    onBusinessEmailChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RegistrationTextField(
            value = form.contactNumber,
            onValueChange = { if (it.length <= 32) onContactNumberChanged(it) },
            label = stringResource(R.string.registration_contact_label) +
                stringResource(R.string.registration_required_marker),
            placeholder = stringResource(R.string.registration_contact_placeholder),
            error = errors.contactNumber,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next
            )
        )
        RegistrationTextField(
            value = form.businessEmail,
            onValueChange = { if (it.length <= 254) onBusinessEmailChanged(it) },
            label = stringResource(R.string.registration_business_email_label) +
                stringResource(R.string.registration_required_marker),
            placeholder = stringResource(R.string.registration_business_email_placeholder),
            error = errors.businessEmail,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done
            )
        )
        RegistrationHelperNote(text = stringResource(R.string.registration_business_email_helper))
    }
}

@Composable
private fun LocationStep(
    form: ShopRegistrationForm,
    errors: ShopRegistrationFieldErrors,
    showMap: Boolean,
    geoStatus: String,
    enabled: Boolean,
    onAddressChanged: (String) -> Unit,
    onMunicipalityChanged: (String) -> Unit,
    onProvinceChanged: (String) -> Unit,
    onLatitudeChanged: (String) -> Unit,
    onLongitudeChanged: (String) -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleMap: () -> Unit
) {
    val coordsValid = ShopRegistrationRules.coordinatesValid(form)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RegistrationTextField(
            value = form.address,
            onValueChange = { if (it.length <= 500) onAddressChanged(it) },
            label = stringResource(R.string.registration_address_label) +
                stringResource(R.string.registration_required_marker),
            placeholder = stringResource(R.string.registration_address_placeholder),
            error = errors.address,
            enabled = enabled,
            singleLine = false,
            minLines = 3,
            maxLines = 5
        )
        MunicipalityFields(
            municipality = form.municipality,
            province = form.province,
            municipalityError = errors.municipality,
            provinceError = errors.province,
            enabled = enabled,
            onMunicipalityChange = onMunicipalityChanged,
            onProvinceChange = { value ->
                if (value.length <= 160) onProvinceChanged(value)
            }
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.registration_map_pin_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                    Text(
                        text = stringResource(R.string.registration_map_pin_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onUseMyLocation,
                        enabled = enabled,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.registration_use_my_location),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    OutlinedButton(
                        onClick = onToggleMap,
                        enabled = enabled,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                    ) {
                        Text(
                            text = stringResource(
                                if (showMap) R.string.registration_hide_map
                                else R.string.registration_pick_on_map
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (geoStatus.isNotBlank()) {
                    Text(
                        text = geoStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                StatusPill(
                    text = stringResource(
                        if (coordsValid) R.string.registration_pin_set
                        else R.string.registration_pin_not_set
                    ),
                    backgroundColor = if (coordsValid) StatusReadyBg else StatusPendingBg,
                    contentColor = if (coordsValid) StatusReady else StatusPending
                )
                if (!errors.latitude.isNullOrBlank()) {
                    Text(
                        text = errors.latitude,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (showMap) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.registration_map_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                        RegistrationTextField(
                            value = form.latitude,
                            onValueChange = onLatitudeChanged,
                            label = stringResource(R.string.registration_latitude_label),
                            enabled = enabled,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        RegistrationTextField(
                            value = form.longitude,
                            onValueChange = onLongitudeChanged,
                            label = stringResource(R.string.registration_longitude_label),
                            enabled = enabled,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerStep(
    form: ShopRegistrationForm,
    errors: ShopRegistrationFieldErrors,
    enabled: Boolean,
    onOwnerFullNameChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RegistrationTextField(
            value = form.ownerFullName,
            onValueChange = { if (it.length <= 160) onOwnerFullNameChanged(it) },
            label = stringResource(R.string.registration_owner_label) +
                stringResource(R.string.registration_required_marker),
            placeholder = stringResource(R.string.registration_owner_placeholder),
            error = errors.ownerFullName,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
        )
        RegistrationHelperNote(text = stringResource(R.string.registration_owner_helper))
    }
}

@Composable
private fun DocumentsStep(
    state: ShopRegistrationUiState,
    enabled: Boolean,
    onChooseDocument: (String) -> Unit,
    onClearDocument: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        DocumentSlotsSection(
            documents = state.documents,
            existingDocuments = emptyList(),
            onChoose = { if (enabled) onChooseDocument(it) },
            onClear = onClearDocument
        )
        if (!state.fieldErrors.documents.isNullOrBlank()) {
            Text(
                text = state.fieldErrors.documents,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        RegistrationInfoCard(
            title = stringResource(R.string.registration_documents_private_title),
            body = stringResource(R.string.registration_documents_private_body)
        )
    }
}

@Composable
private fun ReviewStep(
    state: ShopRegistrationUiState,
    enabled: Boolean,
    onAcceptedTermsChanged: (Boolean) -> Unit,
    onEditStep: (Int) -> Unit
) {
    val form = state.form
    val municipalityProvince = listOf(form.municipality, form.province)
        .filter { it.isNotEmpty() }
        .joinToString(", ")
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReviewSectionCard(
            title = stringResource(R.string.registration_review_business),
            onEdit = { if (enabled) onEditStep(0) }
        ) {
            ReviewRow(
                label = stringResource(R.string.registration_shop_name_label),
                value = form.shopName
            )
            ReviewRow(
                label = stringResource(R.string.registration_business_type_label),
                value = ShopRegistrationRules.businessTypeLabel(form.businessType)
            )
            if (form.description.trim().isNotEmpty()) {
                ReviewRow(
                    label = stringResource(R.string.registration_review_description),
                    value = form.description
                )
            }
        }
        ReviewSectionCard(
            title = stringResource(R.string.registration_review_contact_location),
            onEdit = { if (enabled) onEditStep(1) }
        ) {
            ReviewRow(
                label = stringResource(R.string.registration_contact_label),
                value = form.contactNumber
            )
            ReviewRow(
                label = stringResource(R.string.registration_business_email_label),
                value = form.businessEmail
            )
            ReviewRow(
                label = stringResource(R.string.registration_details_address),
                value = form.address
            )
            ReviewRow(
                label = stringResource(R.string.registration_review_municipality_province),
                value = municipalityProvince
            )
            ReviewRow(
                label = stringResource(R.string.registration_review_map_pin),
                value = ShopRegistrationRules.mapPinLabel(form)
            )
        }
        ReviewSectionCard(
            title = stringResource(R.string.registration_review_owner_documents),
            onEdit = { if (enabled) onEditStep(3) }
        ) {
            ReviewRow(
                label = stringResource(R.string.registration_owner_label),
                value = form.ownerFullName
            )
            ReviewRow(
                label = stringResource(R.string.registration_review_documents),
                value = ShopRegistrationRules.reviewDocumentsSummary(0, state.documents)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = form.acceptedTerms,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = onAcceptedTermsChanged
                ),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = form.acceptedTerms,
                    onCheckedChange = null,
                    enabled = enabled
                )
                Text(
                    text = stringResource(
                        R.string.registration_terms_text,
                        ShopRegistrationRules.TERMS_VERSION
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (!state.fieldErrors.acceptedTerms.isNullOrBlank()) {
            Text(
                text = state.fieldErrors.acceptedTerms,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun ReviewSectionCard(
    title: String,
    onEdit: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.registration_edit),
                        color = BrandBlue,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Divider(color = MaterialTheme.colorScheme.outline)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
