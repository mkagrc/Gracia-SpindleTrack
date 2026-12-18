package com.example.spindletrack_android.ui.registration

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.api.ShopHistoryEntryDto
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import com.example.spindletrack_android.data.registration.DocumentPickerReader
import com.example.spindletrack_android.data.registration.DownloadedRegistrationDocument
import com.example.spindletrack_android.data.registration.HistoryTone
import com.example.spindletrack_android.data.registration.RegistrationToastType
import com.example.spindletrack_android.data.registration.ShopRegistrationForm
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import com.example.spindletrack_android.data.registration.StatusTone
import com.example.spindletrack_android.data.registration.TimelineStep
import com.example.spindletrack_android.data.registration.TimelineStepVisual
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandAccent
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.BrandNavyDark
import com.example.spindletrack_android.ui.theme.BrandTeal
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.ErrorRed
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusClaimed
import com.example.spindletrack_android.ui.theme.StatusClaimedBg
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val StatusDocumentMimeTypes = arrayOf("image/jpeg", "image/png", "application/pdf")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationStatusScreen(
    viewModel: ShopRegistrationStatusViewModel,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateNewApplication: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingReplaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSlot by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<DownloadedRegistrationDocument?>(null) }
    var editAnchorPx by remember { mutableIntStateOf(0) }
    var handledHomeSignal by rememberSaveable { mutableIntStateOf(state.navigateHomeSignal) }
    var handledRegisterSignal by rememberSaveable { mutableIntStateOf(state.navigateRegisterSignal) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setPageVisible(true)
                Lifecycle.Event.ON_STOP -> viewModel.setPageVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setPageVisible(false)
        }
    }

    LaunchedEffect(state.toast?.id) {
        val toast = state.toast ?: return@LaunchedEffect
        viewModel.consumeToast(toast.id)
        snackbarHostState.showSnackbar(toast.message)
    }

    LaunchedEffect(state.navigateHomeSignal) {
        if (state.navigateHomeSignal > handledHomeSignal) {
            delay(900)
            handledHomeSignal = state.navigateHomeSignal
            onNavigateHome()
        }
    }

    LaunchedEffect(state.navigateRegisterSignal) {
        if (state.navigateRegisterSignal > handledRegisterSignal) {
            delay(900)
            handledRegisterSignal = state.navigateRegisterSignal
            onNavigateNewApplication()
        }
    }

    val replacePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val docId = pendingReplaceId
        pendingReplaceId = null
        if (uri == null || docId == null) return@rememberLauncherForActivityResult
        val doc = state.registration?.documents.orEmpty().firstOrNull { it.id == docId }
        if (doc == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                DocumentPickerReader.read(context, uri)
            }
            if (picked != null) {
                viewModel.replaceDocument(doc, picked)
            } else {
                viewModel.onDocumentSelectionFailed()
            }
        }
    }

    val chooseNewDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val documentType = pendingSlot
        pendingSlot = null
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

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pending = pendingSave
        pendingSave = null
        if (uri != null && pending != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("No output stream")
                        stream.use { it.write(pending.bytes) }
                    }.isSuccess
                }
                if (!saved) viewModel.onDownloadSaveFailed()
            }
        }
    }

    LaunchedEffect(state.downloadRequest?.documentId, state.downloadRequest?.bytes?.size) {
        val request = state.downloadRequest ?: return@LaunchedEffect
        pendingSave = request
        viewModel.consumeDownloadRequest()
        saveDocumentLauncher.launch(request.fileName)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.navigate_back),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.registration_status_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Divider(color = MaterialTheme.colorScheme.outline)
            }
        }
    ) { innerPadding ->
        val registration = state.registration
        if (state.isLoading && registration == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = BrandBlue)
                    Text(
                        text = stringResource(R.string.registration_status_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.registration_status_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandBlue
                    )
                    Text(
                        text = stringResource(R.string.registration_status_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.registration_status_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.notice?.takeIf { it.isNotBlank() }?.let { notice ->
                    RegistrationNoticeCard(message = notice)
                }
                state.error?.takeIf { it.isNotBlank() }?.let { error ->
                    RegistrationErrorBanner(
                        message = error,
                        onRetry = viewModel::reload
                    )
                }

                if (registration == null) {
                    if (!state.isLoading) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = SlateMuted,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = stringResource(R.string.registration_status_not_found_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.registration_status_not_found_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                        }
                    }
                } else {
                    val canEdit = ShopRegistrationRules.canEdit(registration.status)
                    StatusHeroCard(registration = registration)
                    if (
                        (registration.status == "CHANGES_REQUESTED" ||
                            registration.status == "REJECTED") &&
                        !registration.rejectionReason.isNullOrBlank()
                    ) {
                        FeedbackCard(
                            registration = registration,
                            enabled = !state.isBusy,
                            onFixAndResubmit = {
                                scope.launch {
                                    val target = (editAnchorPx - 120).coerceAtLeast(0)
                                    scrollState.animateScrollTo(target)
                                }
                            },
                            onStartNew = viewModel::startNewApplication
                        )
                    }
                    DetailsCard(registration = registration)
                    DocumentsCard(
                        registration = registration,
                        canEdit = canEdit,
                        isBusy = state.isBusy,
                        downloadingDocumentId = state.downloadingDocumentId,
                        onOpen = viewModel::downloadDocument,
                        onReplace = { doc ->
                            pendingReplaceId = doc.id
                            replacePicker.launch(StatusDocumentMimeTypes)
                        },
                        onRemove = viewModel::requestRemoveDocument
                    )
                    if (canEdit) {
                        EditFormCard(
                            form = state.editForm,
                            errors = state.editErrors,
                            newDocuments = state.newDocuments,
                            existingDocuments = registration.documents.orEmpty(),
                            isBusy = state.isBusy,
                            modifier = Modifier.onGloballyPositioned { coordinates ->
                                val y = coordinates.positionInRoot().y + scrollState.value
                                editAnchorPx = y.toInt()
                            },
                            onShopNameChanged = viewModel::onEditShopNameChanged,
                            onBusinessTypeChanged = viewModel::onEditBusinessTypeChanged,
                            onDescriptionChanged = viewModel::onEditDescriptionChanged,
                            onAddressChanged = viewModel::onEditAddressChanged,
                            onMunicipalityChanged = viewModel::onEditMunicipalityChanged,
                            onProvinceChanged = viewModel::onEditProvinceChanged,
                            onContactNumberChanged = viewModel::onEditContactNumberChanged,
                            onBusinessEmailChanged = viewModel::onEditBusinessEmailChanged,
                            onOwnerFullNameChanged = viewModel::onEditOwnerFullNameChanged,
                            onLatitudeChanged = viewModel::onEditLatitudeChanged,
                            onLongitudeChanged = viewModel::onEditLongitudeChanged,
                            onChooseDocument = { type ->
                                pendingSlot = type
                                chooseNewDocument.launch(StatusDocumentMimeTypes)
                            },
                            onClearDocument = viewModel::onDocumentCleared,
                            onResubmit = viewModel::resubmit
                        )
                    }
                    if (ShopRegistrationRules.canWithdraw(registration.status)) {
                        WithdrawButton(
                            enabled = !state.isBusy,
                            onClick = viewModel::requestWithdraw
                        )
                    }
                    HistoryCard(history = state.history)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    val pendingRemoval = state.pendingRemoval
    if (pendingRemoval != null) {
        RemoveDocumentDialog(
            doc = pendingRemoval,
            shopName = state.registration?.shopName.orEmpty(),
            error = state.dialogError,
            isBusy = state.isBusy,
            onDismiss = viewModel::dismissRemoveDialog,
            onConfirm = viewModel::confirmRemoveDocument
        )
    }

    if (state.pendingWithdraw) {
        WithdrawDialog(
            shopName = state.registration?.shopName.orEmpty(),
            error = state.dialogError,
            isBusy = state.isBusy,
            onDismiss = viewModel::dismissWithdrawDialog,
            onConfirm = viewModel::confirmWithdraw
        )
    }
}

@Composable
private fun StatusPillColors(tone: StatusTone): Pair<Color, Color> = when (tone) {
    StatusTone.SUCCESS -> StatusReadyBg to StatusReady
    StatusTone.WARNING -> StatusPendingBg to StatusPending
    StatusTone.DANGER -> ErrorContainerLight to ErrorOnContainerLight
    StatusTone.NEUTRAL -> StatusClaimedBg to StatusClaimed
}

@Composable
private fun StatusHeroCard(registration: ShopRegistrationStatusDto) {
    val status = registration.status
    val (pillBg, pillText) = StatusPillColors(ShopRegistrationRules.statusTone(status))
    val timelineSteps = ShopRegistrationRules.timelineSteps(status, registration.registeredAt)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = BrandNavy
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.registration_status_hero_label),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = BrandBlueLight
                )
                StatusPill(
                    text = ShopRegistrationRules.statusLabel(status),
                    backgroundColor = pillBg,
                    contentColor = pillText
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = registration.shopName.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                ShopRegistrationRules.statusMessage(status, registration.rejectionReason)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
            Divider(color = Color(0xFF1E3A5F))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                timelineSteps.forEachIndexed { index, step ->
                    TimelineRow(
                        index = index,
                        step = step,
                        visual = ShopRegistrationRules.timelineVisual(index, status)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineRow(
    index: Int,
    step: TimelineStep,
    visual: TimelineStepVisual
) {
    val circleColor = when {
        visual.done -> BrandTeal
        visual.failed || visual.deactivated -> ErrorRed
        visual.warning -> StatusPending
        visual.current -> BrandAccent
        else -> BrandNavyDark
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(circleColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                visual.done -> Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )

                visual.failed -> Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )

                visual.deactivated -> Icon(
                    imageVector = Icons.Filled.Block,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )

                else -> Text(
                    text = (index + 1).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (visual.current || visual.warning) Color.White else Color(0xFF94A3B8)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (visual.done || visual.current) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                    visual.failed || visual.deactivated -> Color(0xFFFCA5A5)
                    visual.warning -> Color(0xFFFCD34D)
                    visual.current -> Color.White
                    visual.done -> Color.White
                    else -> Color(0xFF94A3B8)
                }
            )
            Text(
                text = step.hint,
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    visual.failed || visual.deactivated -> Color(0xFFFCA5A5)
                    visual.warning -> Color(0xFFFCD34D)
                    else -> Color(0xFF94A3B8)
                }
            )
        }
    }
}

@Composable
private fun FeedbackCard(
    registration: ShopRegistrationStatusDto,
    enabled: Boolean,
    onFixAndResubmit: () -> Unit,
    onStartNew: () -> Unit
) {
    val rejected = registration.status == "REJECTED"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ErrorContainerLight,
        border = BorderStroke(1.dp, ErrorOnContainerLight.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.registration_status_feedback_title) +
                    if (rejected) {
                        stringResource(R.string.registration_status_feedback_rejected_suffix)
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = ErrorOnContainerLight
            )
            Text(
                text = registration.rejectionReason.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = ErrorOnContainerLight
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onFixAndResubmit,
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandNavy,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = stringResource(R.string.registration_fix_resubmit),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (rejected) {
                    OutlinedButton(
                        onClick = onStartNew,
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorOnContainerLight.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = ErrorOnContainerLight
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.registration_start_new),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsCard(registration: ShopRegistrationStatusDto) {
    val municipality = registration.municipality.orEmpty()
    val province = registration.province.orEmpty()
    val hasLocation = municipality.isNotEmpty() || province.isNotEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.registration_details_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            DetailRow(
                label = stringResource(R.string.registration_details_address),
                value = registration.address.orEmpty()
            )
            if (hasLocation) {
                DetailRow(
                    label = stringResource(R.string.registration_details_municipality_province),
                    value = listOf(municipality, province)
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                )
            }
            DetailRow(
                label = stringResource(R.string.registration_details_contact),
                value = registration.contactNumber.orEmpty()
            )
            DetailRow(
                label = stringResource(R.string.registration_details_registered),
                value = ShopRegistrationRules.formatRegistrationDate(registration.registeredAt)
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = SlateMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DocumentsCard(
    registration: ShopRegistrationStatusDto,
    canEdit: Boolean,
    isBusy: Boolean,
    downloadingDocumentId: String?,
    onOpen: (ShopDocumentDto) -> Unit,
    onReplace: (ShopDocumentDto) -> Unit,
    onRemove: (ShopDocumentDto) -> Unit
) {
    val documents = registration.documents.orEmpty()
    val progress = ShopRegistrationRules.documentProgress(documents.size, 0)
    val missing = ShopRegistrationRules.missingRequiredTypes(documents, emptyList())
    val remaining = (ShopRegistrationRules.MAX_DOCUMENTS - documents.size).coerceAtLeast(0)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.registration_docs_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                    Text(
                        text = stringResource(R.string.registration_docs_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.registration_docs_count, documents.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SlateMuted
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(999.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress / 100f)
                        .height(8.dp)
                        .background(BrandTeal, RoundedCornerShape(999.dp))
                )
            }
            if (missing.isNotEmpty()) {
                val labels = missing.joinToString(", ") {
                    ShopRegistrationRules.documentTypeLabel(it)
                }
                val suffix = stringResource(
                    if (canEdit) R.string.registration_docs_missing_edit_suffix
                    else R.string.registration_docs_missing_nonedit_suffix
                )
                Text(
                    text = stringResource(R.string.registration_docs_missing, labels, suffix),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = ErrorRed
                )
            } else {
                Text(
                    text = stringResource(R.string.registration_docs_all_attached),
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusReady
                )
            }
            if (documents.isEmpty()) {
                Text(
                    text = stringResource(R.string.registration_docs_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            } else {
                documents.forEach { doc ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = doc.originalFilename.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = ShopRegistrationRules.documentMetaLine(doc),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val downloading = downloadingDocumentId == doc.id
                                OutlinedButton(
                                    onClick = { onOpen(doc) },
                                    enabled = downloadingDocumentId == null,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                                ) {
                                    if (downloading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = BrandBlue
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.registration_loading_document),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.registration_docs_open),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                if (canEdit && doc.documentType != "OTHER") {
                                    OutlinedButton(
                                        onClick = { onReplace(doc) },
                                        enabled = !isBusy && downloadingDocumentId == null,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SwapHoriz,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.registration_docs_replace),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                if (canEdit) {
                                    OutlinedButton(
                                        onClick = { onRemove(doc) },
                                        enabled = !isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = ErrorRed
                                        ),
                                        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.registration_remove),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (remaining > 0) {
                Text(
                    text = if (remaining == 1) {
                        stringResource(R.string.registration_docs_space_one, remaining)
                    } else {
                        stringResource(R.string.registration_docs_space_many, remaining)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            RegistrationHelperNote(
                text = stringResource(R.string.registration_docs_privacy_note)
            )
        }
    }
}

@Composable
private fun EditFormCard(
    form: ShopRegistrationForm,
    errors: com.example.spindletrack_android.data.registration.ShopRegistrationFieldErrors,
    newDocuments: List<com.example.spindletrack_android.data.registration.PendingDocument>,
    existingDocuments: List<ShopDocumentDto>,
    isBusy: Boolean,
    modifier: Modifier,
    onShopNameChanged: (String) -> Unit,
    onBusinessTypeChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onMunicipalityChanged: (String) -> Unit,
    onProvinceChanged: (String) -> Unit,
    onContactNumberChanged: (String) -> Unit,
    onBusinessEmailChanged: (String) -> Unit,
    onOwnerFullNameChanged: (String) -> Unit,
    onLatitudeChanged: (String) -> Unit,
    onLongitudeChanged: (String) -> Unit,
    onChooseDocument: (String) -> Unit,
    onClearDocument: (String) -> Unit,
    onResubmit: () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.registration_edit_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.registration_edit_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            RegistrationTextField(
                value = form.shopName,
                onValueChange = { if (it.length <= 160) onShopNameChanged(it) },
                label = stringResource(R.string.registration_shop_name_label) +
                    stringResource(R.string.registration_required_marker),
                error = errors.shopName,
                enabled = !isBusy
            )
            BusinessTypeSelectField(
                value = form.businessType,
                onSelect = onBusinessTypeChanged,
                error = errors.businessType,
                enabled = !isBusy
            )
            RegistrationTextField(
                value = form.description,
                onValueChange = { if (it.length <= 300) onDescriptionChanged(it) },
                label = stringResource(R.string.registration_short_description_label),
                error = errors.description,
                enabled = !isBusy,
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                counter = stringResource(R.string.registration_description_counter, form.description.length)
            )
            RegistrationTextField(
                value = form.address,
                onValueChange = { if (it.length <= 500) onAddressChanged(it) },
                label = stringResource(R.string.registration_address_label) +
                    stringResource(R.string.registration_required_marker),
                error = errors.address,
                enabled = !isBusy,
                singleLine = false,
                minLines = 3,
                maxLines = 5
            )
            MunicipalityFields(
                municipality = form.municipality,
                province = form.province,
                municipalityError = errors.municipality,
                provinceError = errors.province,
                enabled = !isBusy,
                onMunicipalityChange = onMunicipalityChanged,
                onProvinceChange = { if (it.length <= 160) onProvinceChanged(it) }
            )
            RegistrationTextField(
                value = form.contactNumber,
                onValueChange = { if (it.length <= 32) onContactNumberChanged(it) },
                label = stringResource(R.string.registration_contact_label) +
                    stringResource(R.string.registration_required_marker),
                error = errors.contactNumber,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
            RegistrationTextField(
                value = form.businessEmail,
                onValueChange = { if (it.length <= 254) onBusinessEmailChanged(it) },
                label = stringResource(R.string.registration_business_email_label) +
                    stringResource(R.string.registration_required_marker),
                error = errors.businessEmail,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            RegistrationTextField(
                value = form.ownerFullName,
                onValueChange = { if (it.length <= 160) onOwnerFullNameChanged(it) },
                label = stringResource(R.string.registration_owner_label) +
                    stringResource(R.string.registration_required_marker),
                error = errors.ownerFullName,
                enabled = !isBusy
            )
            RegistrationTextField(
                value = form.latitude,
                onValueChange = onLatitudeChanged,
                label = stringResource(R.string.registration_latitude_label),
                error = errors.latitude,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            RegistrationTextField(
                value = form.longitude,
                onValueChange = onLongitudeChanged,
                label = stringResource(R.string.registration_longitude_label),
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            DocumentSlotsSection(
                documents = newDocuments,
                existingDocuments = existingDocuments,
                onChoose = { if (!isBusy) onChooseDocument(it) },
                onClear = onClearDocument
            )
            Button(
                onClick = onResubmit,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandNavy,
                    contentColor = Color.White
                )
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.registration_resubmitting))
                } else {
                    Text(stringResource(R.string.registration_resubmit))
                }
            }
        }
    }
}

@Composable
private fun WithdrawButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
    ) {
        Text(
            text = stringResource(R.string.registration_withdraw),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun HistoryCard(history: List<ShopHistoryEntryDto>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.registration_history_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.registration_history_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            if (history.isEmpty()) {
                Text(
                    text = stringResource(R.string.registration_history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            } else {
                history.forEachIndexed { index, entry ->
                    if (index > 0) {
                        Divider(color = MaterialTheme.colorScheme.outline)
                    }
                    val dotColor = when (ShopRegistrationRules.historyTone(entry.action)) {
                        HistoryTone.DANGER -> ErrorRed
                        HistoryTone.WARNING -> StatusPending
                        HistoryTone.SUCCESS -> StatusReady
                        HistoryTone.INFO -> BrandBlue
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(10.dp)
                                .background(dotColor, CircleShape)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = ShopRegistrationRules.historyActionLabel(entry.action),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!entry.reason.isNullOrBlank()) {
                                Text(
                                    text = entry.reason.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = ShopRegistrationRules.formatRegistrationDate(entry.actedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveDocumentDialog(
    doc: ShopDocumentDto,
    shopName: String,
    error: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.registration_dialog_remove_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        R.string.registration_dialog_remove_message,
                        doc.originalFilename.orEmpty(),
                        shopName
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ErrorRed
                    )
                } else {
                    Text(
                        text = stringResource(R.string.registration_dialog_remove_confirm),
                        color = ErrorRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.registration_dialog_remove_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun WithdrawDialog(
    shopName: String,
    error: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.registration_dialog_withdraw_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        R.string.registration_dialog_withdraw_message,
                        shopName
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ErrorRed
                    )
                } else {
                    Text(
                        text = stringResource(R.string.registration_dialog_withdraw_confirm),
                        color = ErrorRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.registration_dialog_withdraw_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}
