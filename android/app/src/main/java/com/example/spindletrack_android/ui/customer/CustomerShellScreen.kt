package com.example.spindletrack_android.ui.customer

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.invitations.InvitationRules
import com.example.spindletrack_android.data.profile.CustomerPasswordRules
import com.example.spindletrack_android.data.profile.CustomerProfileForm
import com.example.spindletrack_android.data.profile.CustomerProfileRules
import com.example.spindletrack_android.data.shops.ShopRules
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
import com.example.spindletrack_android.ui.shops.ShopLocationProvider
import com.example.spindletrack_android.ui.shops.ShopsTab
import com.example.spindletrack_android.ui.shops.ShopsViewModel
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.ErrorRed
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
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
    refreshSessionForProfile: suspend () -> Unit = {},
    ordersViewModel: CustomerOrdersViewModel = viewModel(
        factory = CustomerOrdersViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    profileViewModel: CustomerProfileViewModel = viewModel(
        factory = CustomerProfileViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired,
            sessionFullName = customerFullName,
            refreshSession = refreshSessionForProfile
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

    LaunchedEffect(profileUiState.notice) {
        val notice = profileUiState.notice ?: return@LaunchedEffect
        profileViewModel.consumeNotice()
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
                        viewModel = profileViewModel,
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

private val ProfileSuccessText = Color(0xFF047857)
private val ProfileWarningText = Color(0xFF92400E)

@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun CustomerProfileTab(
    uiState: CustomerProfileUiState,
    pendingShopId: String?,
    onRegistrationClick: () -> Unit,
    viewModel: CustomerProfileViewModel,
    onSignOut: () -> Unit
) {
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val pullRefreshState = rememberPullRefreshState(
        refreshing = uiState.isRefreshing,
        onRefresh = viewModel::refreshProfile
    )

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
        if (!uiState.locating && !uiState.saving) {
            viewModel.requestCurrentLocation()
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
    }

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

    if (uiState.deletionDialogOpen) {
        AccountDeletionDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }

    if (uiState.passwordDialogOpen) {
        ChangePasswordDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 16.dp,
                vertical = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val profile = uiState.profile
            if (uiState.isLoading && profile == null) {
                item(key = "registration_loading") {
                    RegistrationEntryCard(
                        pendingShopId = pendingShopId,
                        onClick = onRegistrationClick
                    )
                }
                item(key = "profile_loading") {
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
            } else if (profile == null && !uiState.loadError.isNullOrBlank()) {
                item(key = "registration_error") {
                    RegistrationEntryCard(
                        pendingShopId = pendingShopId,
                        onClick = onRegistrationClick
                    )
                }
                item(key = "profile_error") {
                    SpindleTrackCard {
                        Text(
                            text = stringResource(R.string.profile_error_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = uiState.loadError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = viewModel::loadProfile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text(stringResource(R.string.retry_button))
                        }
                    }
                }
                item(key = "profile_error_signout") {
                    SignOutOutlinedButton(onClick = { showSignOutDialog = true })
                }
            } else if (profile == null) {
                item(key = "registration_blank") {
                    RegistrationEntryCard(
                        pendingShopId = pendingShopId,
                        onClick = onRegistrationClick
                    )
                }
            } else {
                item(key = "profile_banner") {
                    ProfileBanner(uiState = uiState)
                }

                if (!uiState.errorMessage.isNullOrBlank() && !uiState.editing) {
                    item(key = "profile_error_banner") {
                        ProfileErrorSurface(message = uiState.errorMessage.orEmpty())
                    }
                }

                item(key = "personal_details") {
                    PersonalDetailsCard(
                        uiState = uiState,
                        viewModel = viewModel,
                        onRequestLocation = requestDeviceLocation
                    )
                }

                item(key = "account_summary") {
                    AccountSummaryCard(uiState = uiState)
                }

                item(key = "account_actions") {
                    AccountActionsCard(
                        uiState = uiState,
                        onRequestDeletion = viewModel::openDeletionDialog
                    )
                }

                item(key = "registration_entry") {
                    RegistrationEntryCard(
                        pendingShopId = pendingShopId,
                        onClick = onRegistrationClick
                    )
                }

                item(key = "sign_out") {
                    SignOutOutlinedButton(onClick = { showSignOutDialog = true })
                }
            }
        }

        PullRefreshIndicator(
            refreshing = uiState.isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            contentColor = BrandBlue
        )
    }
}

@Composable
private fun ProfileBanner(uiState: CustomerProfileUiState) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0A2342),
            Color(0xFF0F3358),
            Color(0xFF1593A6)
        )
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = CustomerProfileViewModel.initialsFor(
                            uiState.displayName,
                            uiState.email
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val eyebrow = CustomerProfileRules.roleEyebrow(uiState.role)
                    .takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.profile_your_account)
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFFBAE6FD)
                )
                Text(
                    text = uiState.displayName.ifBlank {
                        stringResource(R.string.profile_your_profile)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileBannerPill(
                        text = CustomerProfileRules.prettyRole(
                            uiState.role ?: "CUSTOMER"
                        )
                    )
                    ProfileBannerPill(
                        text = stringResource(R.string.profile_active)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileBannerPill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.16f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
private fun ProfileErrorSurface(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ErrorContainerLight,
        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.25f))
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = ErrorOnContainerLight
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalDetailsCard(
    uiState: CustomerProfileUiState,
    viewModel: CustomerProfileViewModel,
    onRequestLocation: () -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.section_personal_details),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (uiState.editing) {
                Text(
                    text = stringResource(R.string.profile_editing),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
            }
        }

        if (uiState.editing) {
            ProfileEditForm(
                uiState = uiState,
                viewModel = viewModel,
                onRequestLocation = onRequestLocation
            )
        } else {
            ProfileReadOnlyDetails(uiState = uiState)
            Divider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = viewModel::startEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_edit_details))
                }
                Button(
                    onClick = viewModel::openPasswordDialog,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_change_password))
                }
            }
        }
    }
}

@Composable
private fun ProfileReadOnlyDetails(uiState: CustomerProfileUiState) {
    val form = uiState.form
    val addressText = CustomerProfileRules.composeCustomerAddress(form)
        .ifBlank { stringResource(R.string.not_set) }
    val pinSaved = ShopRules.isValidPhCoordinate(form.latitude, form.longitude)
    val memberSince = uiState.profile?.createdAt?.takeIf { it.isNotBlank() }
        ?.let { CustomerProfileRules.formatDisplayDate(it) }
        ?: CustomerProfileRules.formatDisplayDateFromMillis(uiState.createdAtMs)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ProfileValueTile(
            label = stringResource(R.string.full_name_label),
            value = uiState.displayName.ifBlank { stringResource(R.string.not_set) }
        )
        ProfileValueTile(
            label = stringResource(R.string.profile_email_label),
            value = uiState.email ?: stringResource(R.string.profile_not_available),
            badge = if (uiState.emailVerified) {
                stringResource(R.string.profile_email_verified_badge)
            } else {
                null
            }
        )
        ProfileValueTile(
            label = stringResource(R.string.profile_role_label),
            value = CustomerProfileRules.prettyRole(uiState.role ?: "CUSTOMER")
        )
        ProfileValueTile(
            label = stringResource(R.string.profile_mobile_short_label),
            value = form.mobileNumber.ifBlank { stringResource(R.string.not_set) }
        )
        ProfileValueTile(
            label = stringResource(R.string.profile_address_label),
            value = addressText,
            secondary = if (pinSaved) {
                stringResource(R.string.profile_pin_saved)
            } else {
                stringResource(R.string.profile_no_pin)
            },
            secondaryHighlighted = pinSaved
        )
        ProfileValueTile(
            label = stringResource(R.string.profile_member_since_label),
            value = memberSince
        )
    }
}

@Composable
private fun ProfileValueTile(
    label: String,
    value: String,
    secondary: String? = null,
    secondaryHighlighted: Boolean = false,
    badge: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateMuted
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = StatusReadyBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = ProfileSuccessText,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ProfileSuccessText
                        )
                    }
                }
            }
        }
        if (!secondary.isNullOrBlank()) {
            Text(
                text = secondary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (secondaryHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                color = if (secondaryHighlighted) BrandBlue else SlateMuted
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditForm(
    uiState: CustomerProfileUiState,
    viewModel: CustomerProfileViewModel,
    onRequestLocation: () -> Unit
) {
    val form = uiState.form
    val saving = uiState.saving

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!uiState.errorMessage.isNullOrBlank()) {
            ProfileErrorSurface(message = uiState.errorMessage.orEmpty())
        }

        ProfileTextField(
            value = form.fullName,
            onValueChange = viewModel::onFullNameChange,
            label = stringResource(R.string.full_name_label),
            enabled = !saving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ProfileTextField(
                value = form.mobileNumber,
                onValueChange = viewModel::onMobileNumberChange,
                label = stringResource(R.string.profile_mobile_label),
                enabled = !saving,
                placeholder = stringResource(R.string.mobile_placeholder),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
            Text(
                text = stringResource(R.string.profile_mobile_helper),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }

        ProfileTextField(
            value = form.street,
            onValueChange = viewModel::onStreetChange,
            label = stringResource(R.string.profile_street_label),
            enabled = !saving,
            placeholder = stringResource(R.string.profile_street_placeholder)
        )

        ProfileMunicipalityDropdown(
            municipality = form.municipality,
            enabled = !saving,
            onSelect = viewModel::onMunicipalityChange
        )

        ProfileTextField(
            value = form.province,
            onValueChange = viewModel::onProvinceChange,
            label = stringResource(R.string.profile_province_label),
            enabled = !saving,
            placeholder = stringResource(R.string.profile_province_placeholder)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRequestLocation,
                enabled = !saving && !uiState.locating,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (uiState.locating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_finding_location))
                } else {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_use_current_location))
                }
            }
        }
        if (uiState.locationStatus.isNotBlank()) {
            Text(
                text = uiState.locationStatus,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }

        Divider(color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = viewModel::cancelEdit,
                enabled = !saving,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
            Button(
                onClick = viewModel::saveProfile,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_saving))
                } else {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.profile_save_changes))
                }
            }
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
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let {
            {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        },
        singleLine = true,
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
private fun ProfileMunicipalityDropdown(
    municipality: String,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(municipality) {
        CustomerProfileRules.municipalityOptions(municipality)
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
            label = { Text(stringResource(R.string.profile_municipality_label)) },
            placeholder = {
                Text(
                    text = stringResource(R.string.profile_municipality_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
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
private fun AccountSummaryCard(uiState: CustomerProfileUiState) {
    val lastSignIn = CustomerProfileRules.formatDisplayDateTimeFromMillis(
        uiState.lastSignInMs
    )
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.profile_account_summary),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        SummaryRow(label = stringResource(R.string.profile_status_label)) {
            StatusPill(
                text = stringResource(R.string.profile_active),
                backgroundColor = StatusReadyBg,
                contentColor = ProfileSuccessText
            )
        }
        SummaryRow(label = stringResource(R.string.profile_email_verified_label)) {
            Text(
                text = stringResource(
                    if (uiState.emailVerified) {
                        R.string.profile_verified
                    } else {
                        R.string.profile_not_verified
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (uiState.emailVerified) ProfileSuccessText else ProfileWarningText
            )
        }
        SummaryRow(label = stringResource(R.string.profile_last_sign_in)) {
            Text(
                text = lastSignIn,
                style = MaterialTheme.typography.labelMedium,
                color = SlateMuted
            )
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun AccountActionsCard(
    uiState: CustomerProfileUiState,
    onRequestDeletion: () -> Unit
) {
    val request = uiState.accountRequest
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.profile_account_actions),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (request?.status == "PENDING") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StatusPendingBg,
                border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.profile_request_pending_title,
                            CustomerProfileRules.requestTypeLabel(request.type)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ProfileWarningText
                    )
                    Text(
                        text = stringResource(
                            R.string.profile_request_submitted,
                            CustomerProfileRules.formatDisplayDateTime(request.createdAt)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = ProfileWarningText
                    )
                }
            }
        } else {
            if (request != null) {
                Text(
                    text = stringResource(
                        R.string.profile_last_request,
                        CustomerProfileRules.requestStatusLabel(request.status).lowercase(),
                        CustomerProfileRules.formatDisplayDateTime(request.decidedAt)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            Text(
                text = stringResource(R.string.profile_request_deletion_body),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            OutlinedButton(
                onClick = onRequestDeletion,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.profile_request_deletion_button))
            }
        }
    }
}

@Composable
private fun AccountDeletionDialog(
    uiState: CustomerProfileUiState,
    viewModel: CustomerProfileViewModel
) {
    val deletion = uiState.deletionState
    val needsPassword = uiState.emailPasswordUser
    val recentLogin = CustomerProfileRules.isRecentLogin(
        uiState.lastSignInMs,
        System.currentTimeMillis()
    )
    val blocked = !needsPassword && !recentLogin

    AlertDialog(
        onDismissRequest = { viewModel.closeDeletionDialog() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.deletion_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.deletion_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = ErrorContainerLight,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = CustomerProfileRules.ACCOUNT_REQUEST_MESSAGE,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorOnContainerLight
                    )
                }
                if (needsPassword) {
                    ProfilePasswordField(
                        label = stringResource(R.string.deletion_password_label),
                        value = deletion.password,
                        onValueChange = viewModel::onDeletionPasswordChange,
                        visible = deletion.passwordVisible,
                        onToggle = viewModel::toggleDeletionPasswordVisibility,
                        enabled = !deletion.busy
                    )
                }
                if (!needsPassword && !recentLogin) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = StatusPendingBg
                    ) {
                        Text(
                            text = CustomerProfileRules.ACCOUNT_REQUEST_STALE_NOTICE,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = ProfileWarningText
                        )
                    }
                }
                if (!needsPassword && recentLogin) {
                    Text(
                        text = CustomerProfileRules.ACCOUNT_REQUEST_RECENT_NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                OutlinedTextField(
                    value = deletion.reason,
                    onValueChange = viewModel::onDeletionReasonChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !deletion.busy,
                    label = { Text(stringResource(R.string.deletion_reason_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.deletion_reason_placeholder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    supportingText = {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(
                                    R.string.deletion_reason_counter,
                                    deletion.reason.length
                                ),
                                modifier = Modifier.align(Alignment.CenterEnd),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                if (!deletion.error.isNullOrBlank()) {
                    ProfileErrorSurface(message = deletion.error.orEmpty())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = viewModel::submitAccountDeletion,
                enabled = !deletion.busy && !blocked,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorRed,
                    contentColor = Color.White
                )
            ) {
                if (deletion.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.deletion_submitting))
                } else {
                    Text(stringResource(R.string.deletion_submit))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = viewModel::closeDeletionDialog,
                enabled = !deletion.busy,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    uiState: CustomerProfileUiState,
    viewModel: CustomerProfileViewModel
) {
    val pwd = uiState.passwordState
    val googleOnly = !uiState.emailPasswordUser
    val valid = CustomerPasswordRules.isFormValid(pwd.current, pwd.next, pwd.confirm)
    val checks = CustomerPasswordRules.passwordChecks(pwd.next)
    val passed = CustomerPasswordRules.passedCount(pwd.next)
    val strength = CustomerPasswordRules.strength(pwd.next)
    val strengthColor = when (strength) {
        "Strong" -> ProfileSuccessText
        "Fair" -> Color(0xFFB45309)
        else -> ErrorRed
    }

    AlertDialog(
        onDismissRequest = { viewModel.closePasswordDialog() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.password_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.password_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (googleOnly) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = BrandBlueLight
                    ) {
                        Text(
                            text = CustomerPasswordRules.GOOGLE_ONLY_PASSWORD_MESSAGE,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandNavy
                        )
                    }
                    OutlinedButton(
                        onClick = viewModel::sendSetPasswordEmail,
                        enabled = !pwd.resetBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        if (pwd.resetBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.password_sending))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Mail,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.password_send_set_email))
                        }
                    }
                    if (!pwd.resetMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = StatusReadyBg
                        ) {
                            Text(
                                text = pwd.resetMessage.orEmpty(),
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = ProfileSuccessText
                            )
                        }
                    }
                    if (!pwd.resetError.isNullOrBlank()) {
                        ProfileErrorSurface(message = pwd.resetError.orEmpty())
                    }
                } else {
                    if (!pwd.error.isNullOrBlank()) {
                        ProfileErrorSurface(message = pwd.error.orEmpty())
                    }
                    ProfilePasswordField(
                        label = stringResource(R.string.password_current_label),
                        value = pwd.current,
                        onValueChange = viewModel::onCurrentPasswordChange,
                        visible = pwd.visibleCurrent,
                        onToggle = viewModel::toggleCurrentPasswordVisibility,
                        enabled = !pwd.busy
                    )
                    ProfilePasswordField(
                        label = stringResource(R.string.password_new_label),
                        value = pwd.next,
                        onValueChange = viewModel::onNewPasswordChange,
                        visible = pwd.visibleNext,
                        onToggle = viewModel::toggleNewPasswordVisibility,
                        enabled = !pwd.busy
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.password_strength_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SlateMuted
                            )
                            Text(
                                text = strength,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = strengthColor
                            )
                        }
                        LinearProgressIndicator(
                            progress = passed / 4f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = strengthColor,
                            trackColor = CardBorder
                        )
                        checks.forEach { check ->
                            val label = when (check.key) {
                                "length" -> stringResource(R.string.password_check_length)
                                "upper" -> stringResource(R.string.password_check_upper)
                                "number" -> stringResource(R.string.password_check_number)
                                else -> stringResource(R.string.password_check_symbol)
                            }
                            PasswordRequirementRow(label = label, ok = check.ok)
                        }
                        PasswordRequirementRow(
                            label = stringResource(R.string.password_check_match),
                            ok = CustomerPasswordRules.passwordsMatch(pwd.next, pwd.confirm)
                        )
                    }
                    ProfilePasswordField(
                        label = stringResource(R.string.password_confirm_label),
                        value = pwd.confirm,
                        onValueChange = viewModel::onConfirmPasswordChange,
                        visible = pwd.visibleConfirm,
                        onToggle = viewModel::toggleConfirmPasswordVisibility,
                        enabled = !pwd.busy
                    )
                }
            }
        },
        confirmButton = {
            if (!googleOnly) {
                Button(
                    onClick = viewModel::submitPasswordChange,
                    enabled = valid && !pwd.busy,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    if (pwd.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.password_updating))
                    } else {
                        Text(stringResource(R.string.password_update_button))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = viewModel::closePasswordDialog,
                enabled = !pwd.busy,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@Composable
private fun PasswordRequirementRow(label: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = if (ok) ProfileSuccessText else SlateMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) ProfileSuccessText else SlateMuted
        )
    }
}

@Composable
private fun ProfilePasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggle: () -> Unit,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        label = { Text(label) },
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(
                onClick = onToggle,
                enabled = enabled,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.hide_password else R.string.show_password
                    ),
                    tint = SlateMuted
                )
            }
        },
        shape = RoundedCornerShape(14.dp)
    )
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
