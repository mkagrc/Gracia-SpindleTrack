package com.example.spindletrack_android.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.invitations.InvitationRules
import com.example.spindletrack_android.ui.checkout.CheckoutDraftSheet
import com.example.spindletrack_android.ui.checkout.CheckoutDraftViewModel
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTopBarBrand
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsTab
import com.example.spindletrack_android.ui.invitations.CustomerInvitationsViewModel
import com.example.spindletrack_android.ui.orders.CustomerOrdersTab
import com.example.spindletrack_android.ui.orders.CustomerOrdersViewModel
import com.example.spindletrack_android.ui.orders.PayPalCheckoutDialog
import com.example.spindletrack_android.ui.shops.ShopsTab
import com.example.spindletrack_android.ui.shops.ShopsViewModel
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.google.firebase.database.FirebaseDatabase

enum class CustomerTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    ORDERS(
        labelRes = R.string.tab_orders,
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
    ),
    SHOPS(
        labelRes = R.string.tab_shops,
        selectedIcon = Icons.Filled.Storefront,
        unselectedIcon = Icons.Outlined.Storefront
    ),
    INVITATIONS(
        labelRes = R.string.tab_invitations,
        selectedIcon = Icons.Filled.Mail,
        unselectedIcon = Icons.Outlined.Mail
    ),
    PROFILE(
        labelRes = R.string.tab_profile,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerShellScreen(
    customerFullName: String,
    repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    customerUid: String?,
    onOrderClick: (orderId: String) -> Unit,
    onShopClick: (shopId: String) -> Unit,
    onTrackOrderClick: () -> Unit,
    savedLatitude: Double? = null,
    savedLongitude: Double? = null,
    pendingShopId: String? = null,
    onRegisterShop: () -> Unit = {},
    onRegistrationStatus: () -> Unit = {},
    onSignOut: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    refreshSessionForInvitation: suspend (String) -> Unit = {},
    ordersViewModel: CustomerOrdersViewModel = viewModel(
        factory = CustomerOrdersViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    profileViewModel: CustomerProfileViewModel = viewModel(
        factory = CustomerProfileViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    checkoutDraftViewModel: CheckoutDraftViewModel = viewModel(
        factory = CheckoutDraftViewModel.provideFactory(
            repository = repository,
            firebaseDatabase = firebaseDatabase,
            customerUid = customerUid,
            onUnauthorized = onSessionExpired
        )
    ),
    shopsViewModel: ShopsViewModel = viewModel(
        factory = ShopsViewModel.provideFactory(repository = repository)
    ),
    invitationsViewModel: CustomerInvitationsViewModel = viewModel(
        factory = CustomerInvitationsViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired,
            refreshSessionWithNotice = refreshSessionForInvitation
        )
    )
) {
    var selectedTab by rememberSaveable { mutableStateOf(CustomerTab.ORDERS) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val profileUiState by profileViewModel.uiState.collectAsState()
    val checkoutState by checkoutDraftViewModel.uiState.collectAsState()
    val invitationsState by invitationsViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val visibleTabs = CustomerTab.entries.filter { tab ->
        tab != CustomerTab.INVITATIONS ||
            InvitationRules.hasPendingInvitations(invitationsState.invitations) ||
            selectedTab == CustomerTab.INVITATIONS
    }

    LaunchedEffect(invitationsState.shouldRedirectEmpty, selectedTab) {
        if (selectedTab == CustomerTab.INVITATIONS && invitationsState.shouldRedirectEmpty) {
            selectedTab = CustomerTab.ORDERS
        }
    }

    DisposableEffect(lifecycleOwner, checkoutDraftViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkoutDraftViewModel.onForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(checkoutState.notice) {
        val notice = checkoutState.notice ?: return@LaunchedEffect
        checkoutDraftViewModel.consumeNotice()
        snackbarHostState.showSnackbar(notice)
    }

    LaunchedEffect(checkoutState.orderToOpen) {
        val orderId = checkoutState.orderToOpen ?: return@LaunchedEffect
        checkoutDraftViewModel.consumeOrderToOpen()
        selectedTab = CustomerTab.ORDERS
        onOrderClick(orderId)
    }

    LaunchedEffect(checkoutState.ordersRefreshSignal) {
        if (checkoutState.ordersRefreshSignal > 0) {
            ordersViewModel.refresh()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = { SpindleTrackTopBarBrand() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Divider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Column {
                Divider(color = MaterialTheme.colorScheme.outline)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    visibleTabs.forEach { tab ->
                        val selected = selectedTab == tab
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                if (
                                    tab == CustomerTab.INVITATIONS &&
                                    invitationsState.pendingCount > 0
                                ) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(
                                                    InvitationRules.badgeLabel(
                                                        invitationsState.pendingCount
                                                    )
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            saveableStateHolder.SaveableStateProvider(key = selectedTab.name) {
                when (selectedTab) {
                    CustomerTab.ORDERS -> CustomerOrdersTab(
                        customerFullName = customerFullName,
                        viewModel = ordersViewModel,
                        firebaseDatabase = firebaseDatabase,
                        onOrderClick = onOrderClick,
                        onTrackOrderClick = onTrackOrderClick
                    )

                    CustomerTab.SHOPS -> ShopsTab(
                        viewModel = shopsViewModel,
                        onShopClick = onShopClick,
                        savedLatitude = savedLatitude,
                        savedLongitude = savedLongitude
                    )

                    CustomerTab.PROFILE -> CustomerProfileTab(
                        uiState = profileUiState,
                        pendingShopId = pendingShopId,
                        onRegistrationClick = if (pendingShopId == null) {
                            onRegisterShop
                        } else {
                            onRegistrationStatus
                        },
                        onRetry = profileViewModel::loadProfile,
                        onSignOut = onSignOut
                    )

                    CustomerTab.INVITATIONS -> CustomerInvitationsTab(
                        viewModel = invitationsViewModel
                    )
                }
            }
        }
    }

    if (checkoutState.sheetVisible && checkoutState.draft != null && checkoutState.paypalCheckoutUrl == null) {
        CheckoutDraftSheet(
            state = checkoutState,
            onPay = checkoutDraftViewModel::startPayPal,
            onSync = checkoutDraftViewModel::syncPayment,
            onDecline = checkoutDraftViewModel::decline,
            onGoToOrders = {
                checkoutDraftViewModel.closeSheet()
                selectedTab = CustomerTab.ORDERS
            },
            onDismiss = checkoutDraftViewModel::closeSheet
        )
    }

    checkoutState.paypalCheckoutUrl?.let { checkoutUrl ->
        PayPalCheckoutDialog(
            url = checkoutUrl,
            onRedirect = checkoutDraftViewModel::handlePayPalRedirect,
            onDismiss = checkoutDraftViewModel::onPayPalDialogClosed
        )
    }
}

@Composable
private fun CustomerProfileTab(
    uiState: CustomerProfileUiState,
    pendingShopId: String?,
    onRegistrationClick: () -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sign_out_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sign_out_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.sign_out_button))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    when (uiState) {
        CustomerProfileUiState.Loading -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RegistrationEntryCard(
                    pendingShopId = pendingShopId,
                    onClick = onRegistrationClick
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.profile_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is CustomerProfileUiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RegistrationEntryCard(
                    pendingShopId = pendingShopId,
                    onClick = onRegistrationClick
                )
                SpindleTrackCard {
                    Text(
                        text = stringResource(R.string.profile_error_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = uiState.message,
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

                SignOutOutlinedButton(onClick = { showSignOutDialog = true })
            }
        }

        is CustomerProfileUiState.Loaded -> {
            ProfileDetailsContent(
                profile = uiState.profile,
                pendingShopId = pendingShopId,
                onRegistrationClick = onRegistrationClick,
                onSignOutClick = { showSignOutDialog = true }
            )
        }
    }
}

@Composable
private fun RegistrationEntryCard(
    pendingShopId: String?,
    onClick: () -> Unit
) {
    val titleRes = if (pendingShopId == null) {
        R.string.registration_entry_register_title
    } else {
        R.string.registration_entry_status_title
    }
    val bodyRes = if (pendingShopId == null) {
        R.string.registration_entry_register_body
    } else {
        R.string.registration_entry_status_body
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandBlueLight
            ) {
                Icon(
                    imageVector = if (pendingShopId == null) {
                        Icons.Filled.Storefront
                    } else {
                        Icons.Filled.Description
                    },
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = stringResource(R.string.registration_entry_action),
                tint = SlateMuted,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun ProfileDetailsContent(
    profile: ProfileResponse,
    pendingShopId: String?,
    onRegistrationClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SpindleTrackCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = BrandBlueLight
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = CustomerProfileViewModel.initialsFor(profile.fullName, profile.email),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = BrandNavy
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.fullName.ifBlank { profile.email },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusPill(
                        text = formatRoleLabel(profile.role),
                        backgroundColor = BrandBlueLight,
                        contentColor = BrandBlue
                    )
                }
            }

            Divider(color = MaterialTheme.colorScheme.outline)

            ProfileFieldRow(
                icon = Icons.Outlined.Email,
                label = stringResource(R.string.profile_email_label),
                value = profile.email.ifBlank { stringResource(R.string.not_set) }
            )
            ProfileFieldRow(
                icon = Icons.Outlined.Phone,
                label = stringResource(R.string.profile_mobile_label),
                value = profile.mobileNumber?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.not_set)
            )
            ProfileFieldRow(
                icon = Icons.Outlined.LocationOn,
                label = stringResource(R.string.profile_address_label),
                value = profile.address?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.not_set)
            )
        }

        RegistrationEntryCard(
            pendingShopId = pendingShopId,
            onClick = onRegistrationClick
        )

        SignOutOutlinedButton(onClick = onSignOutClick)
    }
}

@Composable
private fun ProfileFieldRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SignOutOutlinedButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(25.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error
        )
    ) {
        Text(
            text = stringResource(R.string.sign_out_button),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatRoleLabel(rawRole: String): String {
    return rawRole
        .trim()
        .replace('_', ' ')
        .lowercase()
        .split(' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercase() }
        }
        .ifBlank { "Customer" }
}
