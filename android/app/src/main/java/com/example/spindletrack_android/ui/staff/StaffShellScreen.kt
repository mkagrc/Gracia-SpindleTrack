package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTopBarBrand
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.google.firebase.database.FirebaseDatabase

enum class StaffTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        labelRes = R.string.staff_tab_dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    ORDERS(
        labelRes = R.string.staff_tab_orders,
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
    ),
    NEW_ORDER(
        labelRes = R.string.staff_tab_new_order,
        selectedIcon = Icons.Filled.AddCircle,
        unselectedIcon = Icons.Outlined.AddCircle
    ),
    QUEUE(
        labelRes = R.string.staff_tab_queue,
        selectedIcon = Icons.Filled.LocalLaundryService,
        unselectedIcon = Icons.Outlined.LocalLaundryService
    ),
    SERVICES(
        labelRes = R.string.staff_tab_services,
        selectedIcon = Icons.Filled.Storefront,
        unselectedIcon = Icons.Outlined.Storefront
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffShellScreen(
    staffFullName: String,
    repository: AuthRepository,
    shopId: String?,
    firebaseDatabase: FirebaseDatabase,
    onOrderClick: (orderId: String) -> Unit,
    onOrderCreated: (orderId: String, message: String) -> Unit,
    onSignOut: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    refreshSignal: Int = 0,
    dashboardViewModel: StaffDashboardViewModel = viewModel(
        factory = StaffDashboardViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    ordersViewModel: StaffOrdersViewModel = viewModel(
        factory = StaffOrdersViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    newOrderViewModel: StaffNewOrderViewModel = viewModel(
        factory = StaffNewOrderViewModel.provideFactory(
            repository = repository,
            firebaseDatabase = firebaseDatabase,
            shopId = shopId,
            onUnauthorized = onSessionExpired
        )
    )
) {
    var selectedTab by rememberSaveable { mutableStateOf(StaffTab.DASHBOARD) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var pendingTab by rememberSaveable { mutableStateOf<StaffTab?>(null) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val newOrderState by newOrderViewModel.uiState.collectAsState()

    val requestTab: (StaffTab) -> Unit = { tab ->
        if (tab != selectedTab && selectedTab == StaffTab.NEW_ORDER &&
            newOrderState.draft == null && newOrderState.isDirty
        ) {
            pendingTab = tab
            showDiscardDialog = true
        } else {
            selectedTab = tab
        }
    }

    LaunchedEffect(refreshSignal) {
        if (refreshSignal > 0) {
            dashboardViewModel.refresh()
            ordersViewModel.refresh()
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(stringResource(R.string.sign_out_dialog_title)) },
            text = { Text(stringResource(R.string.sign_out_dialog_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.height(48.dp),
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

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = {
                showDiscardDialog = false
                pendingTab = null
            },
            title = { Text(stringResource(R.string.staff_new_order_discard_title)) },
            text = { Text(stringResource(R.string.staff_new_order_discard_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pendingTab
                        showDiscardDialog = false
                        pendingTab = null
                        newOrderViewModel.discardAndClear()
                        if (target != null) selectedTab = target
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.staff_new_order_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        pendingTab = null
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.staff_new_order_keep_editing))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { SpindleTrackTopBarBrand() },
                    actions = {
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Logout,
                                contentDescription = stringResource(R.string.sign_out_button),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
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
                    StaffTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { requestTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = label
                                )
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
                    StaffTab.DASHBOARD -> StaffDashboardTab(
                        staffFullName = staffFullName,
                        viewModel = dashboardViewModel,
                        onOrderClick = onOrderClick,
                        onNewOrderClick = { requestTab(StaffTab.NEW_ORDER) },
                        onOpenQueueClick = { requestTab(StaffTab.QUEUE) },
                        onOpenOrdersClick = { requestTab(StaffTab.ORDERS) }
                    )

                    StaffTab.ORDERS -> StaffOrdersTab(
                        viewModel = ordersViewModel,
                        onOrderClick = onOrderClick
                    )

                    StaffTab.NEW_ORDER -> StaffNewOrderTab(
                        viewModel = newOrderViewModel,
                        onOpenOrders = { requestTab(StaffTab.ORDERS) },
                        onOrderCreated = onOrderCreated
                    )

                    StaffTab.QUEUE -> StaffComingNextPlaceholder(
                        titleRes = R.string.staff_queue_placeholder_title,
                        bodyRes = R.string.staff_queue_placeholder_body,
                        onGoDashboard = { selectedTab = StaffTab.DASHBOARD }
                    )

                    StaffTab.SERVICES -> StaffComingNextPlaceholder(
                        titleRes = R.string.staff_services_placeholder_title,
                        bodyRes = R.string.staff_services_placeholder_body,
                        onGoDashboard = { selectedTab = StaffTab.DASHBOARD }
                    )
                }
            }
        }
    }
}

@Composable
private fun StaffComingNextPlaceholder(
    titleRes: Int,
    bodyRes: Int,
    onGoDashboard: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SpindleTrackCard(contentPadding = 24.dp) {
            StatusPill(
                text = stringResource(R.string.staff_coming_next),
                backgroundColor = BrandBlueLight,
                contentColor = BrandNavy
            )
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onGoDashboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    text = stringResource(R.string.staff_placeholder_go_dashboard),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
