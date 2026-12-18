package com.example.spindletrack_android.ui.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ReceiptLong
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.owner.OwnerCatalogKind
import com.example.spindletrack_android.ui.components.SpindleTrackTopBarBrand
import com.example.spindletrack_android.ui.staff.StaffOrdersTab
import com.example.spindletrack_android.ui.staff.StaffOrdersViewModel
import com.example.spindletrack_android.ui.staff.StaffQueueTab
import com.example.spindletrack_android.ui.staff.StaffQueueViewModel
import com.google.firebase.database.FirebaseDatabase

enum class OwnerTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(
        labelRes = R.string.owner_tab_dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    ORDERS(
        labelRes = R.string.owner_tab_orders,
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong
    ),
    QUEUE(
        labelRes = R.string.owner_tab_queue,
        selectedIcon = Icons.Filled.LocalLaundryService,
        unselectedIcon = Icons.Outlined.LocalLaundryService
    ),
    MORE(
        labelRes = R.string.owner_tab_more,
        selectedIcon = Icons.Filled.MoreHoriz,
        unselectedIcon = Icons.Outlined.MoreHoriz
    )
}

private enum class OwnerMoreDestination {
    HOME,
    CATALOG,
    STAFF,
    REPORTS,
    PROFILE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerShellScreen(
    repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    shopName: String,
    onOrderClick: (orderId: String) -> Unit,
    onSignOut: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    dashboardViewModel: OwnerDashboardViewModel = viewModel(
        factory = OwnerDashboardViewModel.provideFactory(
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
    queueViewModel: StaffQueueViewModel = viewModel(
        factory = StaffQueueViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    catalogViewModel: OwnerCatalogViewModel = viewModel(
        factory = OwnerCatalogViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired,
            onCatalogChanged = dashboardViewModel::refreshCatalog
        )
    ),
    staffViewModel: OwnerStaffViewModel = viewModel(
        factory = OwnerStaffViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired,
            onStaffChanged = dashboardViewModel::refreshStaff
        )
    ),
    reportsViewModel: OwnerReportsViewModel = viewModel(
        factory = OwnerReportsViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    ),
    profileViewModel: OwnerShopProfileViewModel = viewModel(
        factory = OwnerShopProfileViewModel.provideFactory(
            repository = repository,
            onUnauthorized = onSessionExpired,
            onProfileChanged = dashboardViewModel::refreshProfile
        )
    )
) {
    var selectedTab by rememberSaveable { mutableStateOf(OwnerTab.DASHBOARD) }
    var moreDestination by rememberSaveable {
        mutableStateOf(OwnerMoreDestination.HOME)
    }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    val saveableStateHolder = rememberSaveableStateHolder()

    BackHandler(enabled = selectedTab != OwnerTab.DASHBOARD) {
        if (
            selectedTab == OwnerTab.MORE &&
            (
                moreDestination == OwnerMoreDestination.CATALOG ||
                    moreDestination == OwnerMoreDestination.STAFF ||
                    moreDestination == OwnerMoreDestination.REPORTS ||
                    moreDestination == OwnerMoreDestination.PROFILE
                )
        ) {
            moreDestination = OwnerMoreDestination.HOME
        } else {
            selectedTab = OwnerTab.DASHBOARD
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
                    OwnerTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        val label = stringResource(tab.labelRes)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                selectedTab = tab
                                moreDestination = OwnerMoreDestination.HOME
                            },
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
                    OwnerTab.DASHBOARD -> OwnerDashboardTab(
                        viewModel = dashboardViewModel,
                        firebaseDatabase = firebaseDatabase,
                        onOrderClick = onOrderClick,
                        onOpenOrders = { selectedTab = OwnerTab.ORDERS },
                        onOpenQueue = { selectedTab = OwnerTab.QUEUE },
                        onOpenMore = { selectedTab = OwnerTab.MORE },
                        onOpenServices = {
                            catalogViewModel.openSection(OwnerCatalogKind.SERVICES)
                            selectedTab = OwnerTab.MORE
                            moreDestination = OwnerMoreDestination.CATALOG
                        },
                        onOpenProfile = {
                            selectedTab = OwnerTab.MORE
                            moreDestination = OwnerMoreDestination.PROFILE
                        }
                    )

                    OwnerTab.ORDERS -> StaffOrdersTab(
                        viewModel = ordersViewModel,
                        onOrderClick = onOrderClick
                    )

                    OwnerTab.QUEUE -> StaffQueueTab(
                        viewModel = queueViewModel,
                        onOrderClick = onOrderClick
                    )

                    OwnerTab.MORE -> when (moreDestination) {
                        OwnerMoreDestination.HOME -> OwnerMoreTab(
                            onOpenCatalog = {
                                catalogViewModel.openSection(OwnerCatalogKind.SERVICES)
                                moreDestination = OwnerMoreDestination.CATALOG
                            },
                            onOpenStaff = {
                                moreDestination = OwnerMoreDestination.STAFF
                            },
                            onOpenReports = {
                                moreDestination = OwnerMoreDestination.REPORTS
                            },
                            onOpenProfile = {
                                moreDestination = OwnerMoreDestination.PROFILE
                            }
                        )
                        OwnerMoreDestination.CATALOG -> OwnerCatalogScreen(
                            viewModel = catalogViewModel,
                            onBack = { moreDestination = OwnerMoreDestination.HOME }
                        )
                        OwnerMoreDestination.STAFF -> OwnerStaffScreen(
                            viewModel = staffViewModel,
                            onBack = { moreDestination = OwnerMoreDestination.HOME }
                        )
                        OwnerMoreDestination.REPORTS -> OwnerReportsScreen(
                            viewModel = reportsViewModel,
                            shopName = shopName,
                            onBack = { moreDestination = OwnerMoreDestination.HOME }
                        )
                        OwnerMoreDestination.PROFILE -> OwnerShopProfileScreen(
                            viewModel = profileViewModel,
                            onBack = { moreDestination = OwnerMoreDestination.HOME }
                        )
                    }
                }
            }
        }
    }
}
