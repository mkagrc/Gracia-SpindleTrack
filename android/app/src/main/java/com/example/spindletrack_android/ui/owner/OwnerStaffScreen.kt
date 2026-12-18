package com.example.spindletrack_android.ui.owner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.owner.OwnerStaffConfirmCopy
import com.example.spindletrack_android.data.owner.OwnerStaffInvitationTab
import com.example.spindletrack_android.data.owner.OwnerStaffRules
import com.example.spindletrack_android.data.owner.OwnerStaffState
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTextField
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import kotlinx.coroutines.launch

private val RoseBg = Color(0xFFFFF1F2)
private val RoseText = Color(0xFFBE123C)
private val RoseBorder = Color(0xFFFECDD3)
private val RoseDot = Color(0xFFFB7185)
private val EmeraldBg = Color(0xFFECFDF5)
private val EmeraldText = Color(0xFF047857)
private val EmeraldDot = Color(0xFF10B981)
private val SlateDot = Color(0xFF94A3B8)
private val AmberBg = Color(0xFFFFFBEB)
private val AmberText = Color(0xFF92400E)
private val StatusNeutralBg = Color(0xFFF1F5F9)
private val StatusNeutralText = Color(0xFF475569)
private val AvatarStart = Color(0xFF14B8C4)
private val AvatarEnd = Color(0xFF1593A6)

@OptIn(
    ExperimentalMaterialApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun OwnerStaffScreen(
    viewModel: OwnerStaffViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::requestRefresh
    )
    val hasError = !state.errorMessage.isNullOrBlank()
    val inviteIndex = if (hasError) 2 else 1
    val invitations = state.invitations.orEmpty()
    val pendingCount = OwnerStaffRules.pendingInvitations(invitations).size
    val historyCount = OwnerStaffRules.historyInvitations(invitations).size
    val visibleInvitations = OwnerStaffRules.visibleInvitations(
        invitations = invitations,
        tab = state.invitationTab,
        showHistory = state.showHistory
    )
    val hasMore = OwnerStaffRules.hasMoreInvitations(
        invitations = invitations,
        tab = state.invitationTab,
        showHistory = state.showHistory
    )

    val writeClipboard: (String) -> Boolean = remember(context) {
        { link ->
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@runCatching false
                clipboard.setPrimaryClip(
                    ClipData.newPlainText(
                        context.getString(R.string.owner_staff_clip_label),
                        link
                    )
                )
                true
            }.getOrDefault(false)
        }
    }

    LaunchedEffect(state.toast?.id) {
        val toast = state.toast ?: return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(toast.message)
        } finally {
            viewModel.clearToast(toast.id)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                StaffHeader(
                    onBack = onBack,
                    onInviteAction = {
                        scope.launch {
                            runCatching { listState.animateScrollToItem(inviteIndex) }
                            runCatching { focusRequester.requestFocus() }
                        }
                    }
                )
            }

            if (hasError) {
                item(key = "error") {
                    StaffErrorCard(
                        message = state.errorMessage.orEmpty(),
                        onRetry = viewModel::loadInitial
                    )
                }
            }

            item(key = "invite") {
                InvitePanel(
                    email = state.email,
                    emailError = state.emailError,
                    isBusy = state.isBusy,
                    focusRequester = focusRequester,
                    onEmailChanged = viewModel::onEmailChanged,
                    onSubmit = {
                        keyboardController?.hide()
                        viewModel.submitInvite()
                    }
                )
            }

            item(key = "staff") {
                ShopStaffPanel(
                    staff = state.staff,
                    isLoading = state.isLoading,
                    isBusy = state.isBusy,
                    onDeactivate = viewModel::openDeactivateConfirm,
                    onRemove = viewModel::openRemoveConfirm
                )
            }

            item(key = "invitations") {
                InvitationsPanel(
                    invitations = state.invitations,
                    visibleInvitations = visibleInvitations,
                    pendingCount = pendingCount,
                    historyCount = historyCount,
                    selectedTab = state.invitationTab,
                    hasMore = hasMore,
                    isLoading = state.isLoading,
                    isBusy = state.isBusy,
                    inviteLinks = state.inviteLinks,
                    onSelectTab = viewModel::selectInvitationTab,
                    onShowMore = viewModel::showMoreInvitations,
                    onCopyLink = { invitation ->
                        keyboardController?.hide()
                        viewModel.copyInvitationLink(invitation, writeClipboard)
                    },
                    onRevoke = viewModel::openRevokeConfirm
                )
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

    state.confirmTarget?.let { target ->
        StaffConfirmDialog(
            copy = OwnerStaffRules.confirmCopy(target.type, target.email, target.name),
            isBusy = state.isBusy,
            errorMessage = state.confirmError,
            onDismiss = viewModel::dismissConfirm,
            onConfirm = viewModel::confirmAction
        )
    }
}

@Composable
private fun StaffHeader(
    onBack: () -> Unit,
    onInviteAction: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    text = stringResource(R.string.owner_staff_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
                Text(
                    text = stringResource(R.string.owner_staff_page_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.owner_staff_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = onInviteAction,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Mail,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.owner_staff_invite_action))
        }
    }
}

@Composable
private fun StaffErrorCard(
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
            Text(stringResource(R.string.owner_staff_try_again))
        }
    }
}

@Composable
private fun InvitePanel(
    email: String,
    emailError: String?,
    isBusy: Boolean,
    focusRequester: FocusRequester,
    onEmailChanged: (String) -> Unit,
    onSubmit: () -> Unit
) {
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.owner_staff_invite_panel_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        SpindleTrackTextField(
            value = email,
            onValueChange = onEmailChanged,
            label = stringResource(R.string.owner_staff_email_label),
            placeholder = stringResource(R.string.owner_staff_email_placeholder),
            errorText = emailError,
            enabled = !isBusy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.focusRequester(focusRequester)
        )
        Text(
            text = stringResource(R.string.owner_staff_invite_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onSubmit,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Mail,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.owner_staff_create_invitation))
        }
    }
}

@Composable
private fun PanelHeading(
    title: String,
    countText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = countText,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PanelLoading(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = BrandBlue
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PanelEmpty(
    icon: ImageVector,
    title: String,
    body: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BrandBlue,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ShopStaffPanel(
    staff: List<StaffMemberDto>?,
    isLoading: Boolean,
    isBusy: Boolean,
    onDeactivate: (StaffMemberDto) -> Unit,
    onRemove: (StaffMemberDto) -> Unit
) {
    SpindleTrackCard {
        PanelHeading(
            title = stringResource(R.string.owner_staff_panel_title),
            countText = staff?.size?.toString() ?: "…"
        )
        when {
            isLoading -> PanelLoading(stringResource(R.string.owner_staff_loading_staff))
            staff.isNullOrEmpty() -> PanelEmpty(
                icon = Icons.Outlined.Group,
                title = stringResource(R.string.owner_staff_members_empty_title),
                body = stringResource(R.string.owner_staff_members_empty_body)
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                staff.forEach { member ->
                    StaffMemberRow(
                        member = member,
                        isBusy = isBusy,
                        onDeactivate = { onDeactivate(member) },
                        onRemove = { onRemove(member) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StaffMemberRow(
    member: StaffMemberDto,
    isBusy: Boolean,
    onDeactivate: () -> Unit,
    onRemove: () -> Unit
) {
    val state = OwnerStaffRules.staffState(member)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(AvatarStart, AvatarEnd))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = OwnerStaffRules.staffInitial(member),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = OwnerStaffRules.staffDisplayName(member),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = member.email.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = OwnerStaffRules.staffPresenceText(member),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }
            StaffStatePill(state)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (member.active) {
                    OutlinedButton(
                        onClick = onDeactivate,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, RoseBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseText)
                    ) {
                        Text(stringResource(R.string.owner_staff_action_deactivate))
                    }
                }
                OutlinedButton(
                    onClick = onRemove,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(stringResource(R.string.owner_staff_action_remove))
                }
            }
        }
    }
}

@Composable
private fun StaffStatePill(state: OwnerStaffState) {
    val bg: Color
    val content: Color
    val dot: Color
    val label: String
    when (state) {
        OwnerStaffState.DEACTIVATED -> {
            bg = RoseBg
            content = RoseText
            dot = RoseDot
            label = stringResource(R.string.owner_staff_state_deactivated)
        }
        OwnerStaffState.ONLINE -> {
            bg = EmeraldBg
            content = EmeraldText
            dot = EmeraldDot
            label = stringResource(R.string.owner_staff_state_online)
        }
        OwnerStaffState.OFFLINE -> {
            bg = StatusNeutralBg
            content = MaterialTheme.colorScheme.onSurfaceVariant
            dot = SlateDot
            label = stringResource(R.string.owner_staff_state_offline)
        }
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = content
            )
        }
    }
}

@Composable
private fun InvitationsPanel(
    invitations: List<StaffInvitationDto>?,
    visibleInvitations: List<StaffInvitationDto>,
    pendingCount: Int,
    historyCount: Int,
    selectedTab: OwnerStaffInvitationTab,
    hasMore: Boolean,
    isLoading: Boolean,
    isBusy: Boolean,
    inviteLinks: Map<String, String>,
    onSelectTab: (OwnerStaffInvitationTab) -> Unit,
    onShowMore: () -> Unit,
    onCopyLink: (StaffInvitationDto) -> Unit,
    onRevoke: (StaffInvitationDto) -> Unit
) {
    SpindleTrackCard {
        PanelHeading(
            title = stringResource(R.string.owner_staff_invitations_title),
            countText = invitations?.size?.toString() ?: "…"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InvitationTabChip(
                label = stringResource(R.string.owner_staff_tab_pending),
                count = pendingCount,
                selected = selectedTab == OwnerStaffInvitationTab.PENDING,
                onClick = { onSelectTab(OwnerStaffInvitationTab.PENDING) }
            )
            InvitationTabChip(
                label = stringResource(R.string.owner_staff_tab_history),
                count = historyCount,
                selected = selectedTab == OwnerStaffInvitationTab.HISTORY,
                onClick = { onSelectTab(OwnerStaffInvitationTab.HISTORY) }
            )
        }
        when {
            isLoading -> PanelLoading(stringResource(R.string.owner_staff_loading_invitations))
            visibleInvitations.isEmpty() -> PanelEmpty(
                icon = Icons.Outlined.Mail,
                title = stringResource(
                    if (selectedTab == OwnerStaffInvitationTab.PENDING) {
                        R.string.owner_staff_empty_pending_title
                    } else {
                        R.string.owner_staff_empty_history_title
                    }
                ),
                body = stringResource(R.string.owner_staff_empty_invitations_body)
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleInvitations.forEach { invitation ->
                    InvitationCard(
                        invitation = invitation,
                        isBusy = isBusy,
                        link = inviteLinks[invitation.id],
                        onCopyLink = { onCopyLink(invitation) },
                        onRevoke = { onRevoke(invitation) }
                    )
                }
            }
        }
        if (hasMore) {
            TextButton(
                onClick = onShowMore,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.owner_staff_show_more))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvitationTabChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) BrandBlueLight else StatusNeutralBg
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) BrandBlue else StatusNeutralText
                    )
                }
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = BrandBlueLight,
            selectedLabelColor = BrandBlue
        )
    )
}

@Composable
private fun InvitationCard(
    invitation: StaffInvitationDto,
    isBusy: Boolean,
    link: String?,
    onCopyLink: () -> Unit,
    onRevoke: () -> Unit
) {
    val pending = invitation.status == "PENDING"
    val statusBg: Color
    val statusText: Color
    when (invitation.status) {
        "PENDING" -> {
            statusBg = AmberBg
            statusText = AmberText
        }
        "ACCEPTED" -> {
            statusBg = EmeraldBg
            statusText = EmeraldText
        }
        else -> {
            statusBg = StatusNeutralBg
            statusText = StatusNeutralText
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = invitation.email.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            if (pending) {
                                R.string.owner_staff_invitation_expires
                            } else {
                                R.string.owner_staff_invitation_updated
                            },
                            OwnerStaffRules.formatInvitationDate(invitation)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                StatusPill(
                    text = invitation.status,
                    backgroundColor = statusBg,
                    contentColor = statusText
                )
            }
            if (pending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCopyLink,
                        enabled = !isBusy,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.owner_staff_copy_link))
                    }
                    OutlinedButton(
                        onClick = onRevoke,
                        enabled = !isBusy,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, RoseBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseText)
                    ) {
                        Text(stringResource(R.string.owner_staff_action_revoke))
                    }
                }
            }
            if (!link.isNullOrEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    SelectionContainer {
                        Text(
                            text = link,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffConfirmDialog(
    copy: OwnerStaffConfirmCopy,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(copy.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(copy.message)
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                modifier = Modifier.height(48.dp),
                colors = if (copy.danger) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (isBusy) {
                        stringResource(R.string.owner_staff_please_wait)
                    } else {
                        copy.confirmLabel
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
