package com.example.spindletrack_android.ui.owner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.spindletrack_android.BuildConfig
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.owner.OwnerProfileDiscardAction
import com.example.spindletrack_android.data.owner.OwnerProfileRules
import com.example.spindletrack_android.data.owner.ShopProfileForm
import com.example.spindletrack_android.data.shops.ShopRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.shops.ShopLocationProvider
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandTealTint
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val ProfileWarningBg = Color(0xFFFFFBEB)
private val ProfileWarningBorder = Color(0xFFFDE68A)
private val ProfileWarningText = Color(0xFF92400E)
private val ProfileSuccessText = Color(0xFF047857)

@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OwnerShopProfileScreen(
    viewModel: OwnerShopProfileViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::requestRefresh
    )

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                ProfileImageStore.readPickedImage(context, uri, OwnerProfileRules.MAX_IMAGE_BYTES)
            }
            if (picked == null) {
                viewModel.onImagePickFailed()
            } else {
                viewModel.onImagePicked(
                    name = picked.name,
                    mimeType = picked.mimeType,
                    size = picked.size,
                    bytes = picked.bytes
                )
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
                viewModel.onLocationOutcome(outcome)
            }
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    val requestDeviceLocation: () -> Unit = {
        viewModel.useMyLocationRequested()
        if (ShopLocationProvider.hasPermission(context)) {
            ShopLocationProvider.request(context) { outcome ->
                viewModel.onLocationOutcome(outcome)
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

    BackHandler {
        viewModel.requestLeave()
    }

    LaunchedEffect(state.leaveApproved) {
        if (state.leaveApproved) {
            viewModel.consumeLeaveApproval()
            onBack()
        }
    }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                OwnerProfileHeader(onBack = viewModel::requestLeave)
            }

            if (!state.loadError.isNullOrBlank()) {
                item(key = "load_error") {
                    OwnerProfileErrorCard(
                        message = state.loadError.orEmpty(),
                        onRetry = viewModel::loadInitial
                    )
                }
            }

            if (!state.generalError.isNullOrBlank()) {
                item(key = "general_error") {
                    OwnerProfileErrorCard(
                        message = state.generalError.orEmpty(),
                        onRetry = viewModel::loadInitial
                    )
                }
            }

            when {
                state.isLoading -> item(key = "loading") {
                    OwnerProfileLoading()
                }

                state.profile == null -> {
                    if (state.loadError.isNullOrBlank()) {
                        item(key = "empty") {
                            SpindleTrackCard(contentPadding = 24.dp) {
                                Text(
                                    text = stringResource(R.string.owner_profile_empty_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = stringResource(R.string.owner_profile_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                else -> item(key = "profile") {
                    OwnerProfileContent(
                        state = state,
                        viewModel = viewModel,
                        context = context,
                        onChooseImage = { imagePicker.launch("image/*") },
                        onUseMyLocation = requestDeviceLocation
                    )
                }
            }
        }

        PullRefreshIndicator(
            refreshing = state.isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            contentColor = BrandBlue
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    val discardAction = state.discardAction
    if (discardAction != null) {
        OwnerProfileDiscardDialog(
            action = discardAction,
            onDismiss = viewModel::dismissDiscard,
            onDiscard = viewModel::confirmDiscard
        )
    }

    if (state.cropSource != null) {
        OwnerImageCropDialog(
            state = state,
            viewModel = viewModel
        )
    }
}

@Composable
private fun OwnerProfileHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Top
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ArrowBack,
                contentDescription = stringResource(R.string.navigate_back),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.owner_profile_eyebrow),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = BrandBlue
            )
            Text(
                text = stringResource(R.string.owner_profile_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.owner_profile_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OwnerProfileLoading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.owner_profile_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OwnerProfileErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    SpindleTrackCard {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(stringResource(R.string.retry_button))
        }
    }
}

@Composable
private fun OwnerProfileContent(
    state: OwnerShopProfileUiState,
    viewModel: OwnerShopProfileViewModel,
    context: Context,
    onChooseImage: () -> Unit,
    onUseMyLocation: () -> Unit
) {
    val form = state.form
    val coordsValid = OwnerProfileRules.coordsValid(form)
    val municipalityMissing = form.municipality.isBlank()
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandBlueLight
            ) {
                Icon(
                    imageVector = Icons.Filled.Storefront,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner_profile_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.owner_profile_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            OwnerProfileStatusPill(status = state.profile?.status)
        }

        OwnerProfileImageSection(
            state = state,
            onChooseImage = onChooseImage,
            onAdjust = viewModel::adjustCurrentImage,
            onRemove = viewModel::removeProfileImage
        )

        if (municipalityMissing || !coordsValid) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ProfileWarningBg,
                border = BorderStroke(1.dp, ProfileWarningBorder)
            ) {
                Text(
                    text = stringResource(R.string.owner_profile_map_warning),
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = ProfileWarningText
                )
            }
        }

        ProfileSection(
            title = stringResource(R.string.owner_profile_section_identity),
            description = stringResource(R.string.owner_profile_section_identity_desc)
        ) {
            ProfileTextField(
                value = form.name,
                onValueChange = { value ->
                    if (value.length <= OwnerProfileRules.MAX_NAME_LENGTH) {
                        viewModel.onNameChanged(value)
                    }
                },
                label = stringResource(R.string.owner_profile_field_name),
                error = state.fieldErrors.name,
                enabled = !state.isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            ProfileTextField(
                value = form.contactNumber,
                onValueChange = { value ->
                    if (value.length <= OwnerProfileRules.MAX_CONTACT_LENGTH) {
                        viewModel.onContactNumberChanged(value)
                    }
                },
                label = stringResource(R.string.owner_profile_field_contact),
                error = state.fieldErrors.contactNumber,
                enabled = !state.isSaving,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                )
            )
        }

        ProfileSection(
            title = stringResource(R.string.owner_profile_section_address),
            description = stringResource(R.string.owner_profile_section_address_desc)
        ) {
            ProfileTextField(
                value = form.address,
                onValueChange = { value ->
                    if (value.length <= OwnerProfileRules.MAX_ADDRESS_LENGTH) {
                        viewModel.onAddressChanged(value)
                    }
                },
                label = stringResource(R.string.owner_profile_field_address),
                error = state.fieldErrors.address,
                enabled = !state.isSaving,
                singleLine = false,
                minLines = 3,
                maxLines = 5
            )
            OwnerMunicipalityDropdown(
                municipality = form.municipality,
                error = state.fieldErrors.municipality,
                enabled = !state.isSaving,
                onSelect = viewModel::onMunicipalityChanged
            )
            ProfileTextField(
                value = form.province,
                onValueChange = { value ->
                    if (value.length <= OwnerProfileRules.MAX_PROVINCE_LENGTH) {
                        viewModel.onProvinceChanged(value)
                    }
                },
                label = stringResource(R.string.owner_profile_field_province),
                placeholder = stringResource(R.string.owner_profile_province_placeholder),
                error = state.fieldErrors.province,
                enabled = !state.isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
        }

        OwnerMapSection(
            state = state,
            viewModel = viewModel,
            context = context,
            onUseMyLocation = onUseMyLocation
        )

        OwnerHoursSection(
            state = state,
            viewModel = viewModel
        )

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.owner_profile_footer_note),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            Button(
                onClick = viewModel::save,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.owner_profile_saving))
                } else {
                    Text(stringResource(R.string.owner_profile_save))
                }
            }
        }
    }
}

@Composable
private fun OwnerProfileStatusPill(status: String?) {
    if (status == null) return
    val text = when (status) {
        "ACTIVE" -> stringResource(R.string.owner_status_active)
        "PENDING" -> stringResource(R.string.owner_status_pending)
        "REJECTED" -> stringResource(R.string.owner_status_rejected)
        "DEACTIVATED" -> stringResource(R.string.owner_status_deactivated)
        else -> stringResource(R.string.owner_status_unknown)
    }
    when (status) {
        "ACTIVE" -> StatusPill(text, StatusReadyBg, ProfileSuccessText)
        "PENDING" -> StatusPill(text, StatusPendingBg, ProfileWarningText)
        "REJECTED", "DEACTIVATED" -> StatusPill(text, ErrorContainerLight, ErrorOnContainerLight)
        else -> StatusPill(
            text,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OwnerProfileImageSection(
    state: OwnerShopProfileUiState,
    onChooseImage: () -> Unit,
    onAdjust: () -> Unit,
    onRemove: () -> Unit
) {
    val savedUrl = remember(state.profile?.profileImageUrl) {
        ShopRules.resolveImageUrl(state.profile?.profileImageUrl, BuildConfig.API_BASE_URL)
    }
    val pendingBytes = state.pendingImage?.bytes
    val pendingPreview by produceState<Bitmap?>(initialValue = null, key1 = pendingBytes) {
        value = if (pendingBytes == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { ProfileImageProcessor.decodeBitmap(pendingBytes) }.getOrNull()
            }
        }
    }
    val hasPreview = state.pendingImage != null || savedUrl != null
    val canRemove = !state.profile?.profileImageUrl.isNullOrBlank()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = BrandTealTint,
        border = BorderStroke(1.dp, BrandBlueLight)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(BrandBlueLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(34.dp)
                    )
                    val previewBitmap = pendingPreview
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.owner_profile_image_content_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (state.pendingImage == null && savedUrl != null) {
                        AsyncImage(
                            model = savedUrl,
                            contentDescription = stringResource(R.string.owner_profile_image_content_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.owner_profile_image_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.owner_profile_image_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onChooseImage,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (hasPreview) R.string.owner_profile_image_replace else R.string.owner_profile_image_choose
                        )
                    )
                }
                if (hasPreview) {
                    OutlinedButton(
                        onClick = onAdjust,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        if (state.isLoadingCropSource) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.owner_profile_image_adjust))
                    }
                }
            }

            if (canRemove) {
                OutlinedButton(
                    onClick = onRemove,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    if (state.isRemovingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.owner_profile_image_remove))
                }
            }

            if (state.pendingImage != null) {
                Text(
                    text = stringResource(R.string.owner_profile_image_pending),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = BrandBlue
                )
            }
        }
    }
}

@Composable
private fun ProfileSection(
    title: String,
    description: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title.uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = BrandBlue
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            content()
        }
    }
}

@Composable
private fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    placeholder: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let {
            { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) }
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = !error.isNullOrBlank(),
        supportingText = if (!error.isNullOrBlank()) {
            {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            null
        },
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = MaterialTheme.colorScheme.error
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerMunicipalityDropdown(
    municipality: String,
    error: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(municipality) {
        OwnerProfileRules.municipalityOptions(municipality)
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it }
    ) {
        OutlinedTextField(
            value = municipality,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(stringResource(R.string.owner_profile_field_municipality)) },
            placeholder = {
                Text(
                    text = stringResource(R.string.owner_profile_municipality_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            isError = !error.isNullOrBlank(),
            supportingText = if (!error.isNullOrBlank()) {
                {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                null
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun OwnerMapSection(
    state: OwnerShopProfileUiState,
    viewModel: OwnerShopProfileViewModel,
    context: Context,
    onUseMyLocation: () -> Unit
) {
    val form = state.form
    val latText = form.latitude.trim()
    val lngText = form.longitude.trim()
    val hasAnyCoordinate = latText.isNotEmpty() || lngText.isNotEmpty()
    val coordsValid = OwnerProfileRules.coordsValid(form)
    val coordinatePreview = OwnerProfileRules.coordinateMessage(form)
    val coordinateError = state.fieldErrors.coordinates
        ?: coordinatePreview.takeIf { it.isNotBlank() }

    ProfileSection(
        title = stringResource(R.string.owner_profile_section_map),
        description = stringResource(R.string.owner_profile_section_map_desc)
    ) {
        val profile = state.profile
        val savedLat = profile?.latitude
        val savedLng = profile?.longitude
        if (savedLat != null && savedLng != null) {
            Text(
                text = stringResource(
                    R.string.owner_profile_saved_coords,
                    OwnerProfileRules.formatFixed(savedLat, 5),
                    OwnerProfileRules.formatFixed(savedLng, 5)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onUseMyLocation,
                enabled = !state.isBusy && !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.owner_profile_use_my_location))
            }
            OutlinedButton(
                onClick = viewModel::findAddressOnMap,
                enabled = !state.isGeoBusy && !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (state.isGeoBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.owner_profile_finding))
                } else {
                    Text(stringResource(R.string.owner_profile_find_on_map))
                }
            }
            if (hasAnyCoordinate || coordsValid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasAnyCoordinate) {
                        OutlinedButton(
                            onClick = viewModel::clearCoordinates,
                            enabled = !state.isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(stringResource(R.string.owner_profile_clear))
                        }
                    }
                    if (coordsValid) {
                        val lat = OwnerProfileRules.previewLatitude(form)
                        val lng = OwnerProfileRules.previewLongitude(form)
                        OutlinedButton(
                            onClick = {
                                if (lat != null && lng != null) {
                                    openShopPinInMaps(context, lat, lng, form.name)
                                }
                            },
                            enabled = lat != null && lng != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(stringResource(R.string.owner_profile_open_in_maps))
                        }
                    }
                }
            }
        }

        if (state.geoStatus.isNotBlank()) {
            Text(
                text = state.geoStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ProfileTextField(
            value = form.latitude,
            onValueChange = { value ->
                if (value.length <= 24) viewModel.onLatitudeChanged(value)
            },
            label = stringResource(R.string.owner_profile_field_latitude),
            placeholder = stringResource(R.string.owner_profile_latitude_placeholder),
            enabled = !state.isSaving,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )
        ProfileTextField(
            value = form.longitude,
            onValueChange = { value ->
                if (value.length <= 24) viewModel.onLongitudeChanged(value)
            },
            label = stringResource(R.string.owner_profile_field_longitude),
            placeholder = stringResource(R.string.owner_profile_longitude_placeholder),
            enabled = !state.isSaving,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
        )

        if (coordinateError != null) {
            Text(
                text = coordinateError,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (coordsValid) {
            Text(
                text = OwnerProfileRules.pinMessage(form, state.pinPlace),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = ProfileSuccessText
            )
            if (state.pinWarning.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = ProfileWarningBg,
                    border = BorderStroke(1.dp, ProfileWarningBorder)
                ) {
                    Text(
                        text = state.pinWarning,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = ProfileWarningText
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerHoursSection(
    state: OwnerShopProfileUiState,
    viewModel: OwnerShopProfileViewModel
) {
    ProfileSection(
        title = stringResource(R.string.owner_profile_section_hours),
        description = stringResource(R.string.owner_profile_section_hours_desc)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.hoursConfigured) {
                    OutlinedButton(
                        onClick = viewModel::clearHours,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(stringResource(R.string.owner_profile_clear_hours))
                    }
                }
                OutlinedButton(
                    onClick = viewModel::copyHoursToAllDays,
                    enabled = !state.isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(stringResource(R.string.owner_profile_copy_all_days))
                }
            }
            OutlinedButton(
                onClick = viewModel::openAllDay,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.owner_profile_open_24_hours))
            }
        }

        Text(
            text = stringResource(R.string.owner_profile_hours_helper),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )

        if (!state.hoursConfigured) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = stringResource(R.string.owner_profile_hours_unset),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        state.hours.forEachIndexed { index, row ->
            val isClosed = !state.hoursConfigured || row.closed
            val rowError = OwnerProfileRules.rowErrorMessage(row, state.hoursConfigured)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = dayLabel(row.day),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (isClosed) {
                                R.string.owner_profile_hours_status_closed
                            } else {
                                R.string.owner_profile_hours_status_open
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isClosed) SlateMuted else ProfileSuccessText
                    )
                    Switch(
                        checked = !isClosed,
                        onCheckedChange = { viewModel.toggleHoursDay(row.day) },
                        enabled = !state.isSaving
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = row.open,
                        onValueChange = { value ->
                            val filtered = value.filter { it.isDigit() || it == ':' }.take(5)
                            viewModel.setHoursTime(row.day, opening = true, value = filtered)
                        },
                        enabled = !isClosed && !state.isSaving,
                        label = { Text(stringResource(R.string.owner_profile_hours_open_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            errorBorderColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.owner_profile_hours_to),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    OutlinedTextField(
                        value = row.close,
                        onValueChange = { value ->
                            val filtered = value.filter { it.isDigit() || it == ':' }.take(5)
                            viewModel.setHoursTime(row.day, opening = false, value = filtered)
                        },
                        enabled = !isClosed && !state.isSaving,
                        label = { Text(stringResource(R.string.owner_profile_hours_close_label)) },
                        isError = rowError != null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            errorBorderColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowError != null) {
                    Text(
                        text = stringResource(R.string.owner_profile_hours_row_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (index < state.hours.lastIndex) {
                Divider(color = CardBorder)
            }
        }

        if (!state.fieldErrors.hours.isNullOrBlank()) {
            Text(
                text = state.fieldErrors.hours.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun dayLabel(day: Int): String = stringResource(
    when (day) {
        0 -> R.string.owner_profile_day_monday
        1 -> R.string.owner_profile_day_tuesday
        2 -> R.string.owner_profile_day_wednesday
        3 -> R.string.owner_profile_day_thursday
        4 -> R.string.owner_profile_day_friday
        5 -> R.string.owner_profile_day_saturday
        else -> R.string.owner_profile_day_sunday
    }
)

@Composable
private fun OwnerProfileDiscardDialog(
    action: OwnerProfileDiscardAction,
    onDismiss: () -> Unit,
    onDiscard: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.owner_profile_discard_title)) },
        text = {
            Text(
                stringResource(
                    if (action == OwnerProfileDiscardAction.REFRESH) {
                        R.string.owner_profile_discard_refresh_message
                    } else {
                        R.string.owner_profile_discard_leave_message
                    }
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onDiscard,
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.owner_profile_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.owner_profile_keep_editing))
            }
        }
    )
}

private fun openShopPinInMaps(
    context: Context,
    latitude: Double,
    longitude: Double,
    label: String
) {
    val encodedLabel = Uri.encode(label.trim().ifEmpty { "Shop" })
    val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
    val mapsIntent = Intent(Intent.ACTION_VIEW, uri)
        .setPackage("com.google.android.apps.maps")
    if (runCatching { context.startActivity(mapsIntent) }.isSuccess) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
