package com.example.spindletrack_android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthUiState
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.ui.auth.CreateAccountScreen
import com.example.spindletrack_android.ui.auth.ForgotPasswordScreen
import com.example.spindletrack_android.ui.customer.CustomerShellScreen
import com.example.spindletrack_android.ui.home.PlatformAdminHomeScreen
import com.example.spindletrack_android.ui.invitations.AcceptInvitationScreen
import com.example.spindletrack_android.ui.invitations.AcceptInvitationViewModel
import com.example.spindletrack_android.ui.login.LoginScreen
import com.example.spindletrack_android.ui.login.SessionCheckingScreen
import com.example.spindletrack_android.ui.orders.OrderDetailScreen
import com.example.spindletrack_android.ui.orders.PublicTrackOrderScreen
import com.example.spindletrack_android.ui.owner.OwnerShellScreen
import com.example.spindletrack_android.ui.shops.ShopDetailScreen
import com.example.spindletrack_android.ui.staff.StaffOrderDetailScreen
import com.example.spindletrack_android.ui.staff.StaffShellScreen
import com.google.firebase.auth.FirebaseAuth

private val AUTH_FLOW_ROUTES = setOf(
    AppRoute.LOGIN,
    AppRoute.CREATE_ACCOUNT,
    AppRoute.FORGOT_PASSWORD,
    AppRoute.PUBLIC_TRACK_ORDER
)

@Composable
fun SpindleTrackNavHost(
    authViewModel: AuthViewModel,
    navController: NavHostController = rememberNavController()
) {
    val uiState by authViewModel.uiState.collectAsState()
    val pendingInvitation by authViewModel.pendingInvitation.collectAsState()
    val invitationNavigationSignal by authViewModel.invitationNavigationSignal.collectAsState()
    val staffHomeNotice by authViewModel.staffHomeNotice.collectAsState()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val context = LocalContext.current
    var staffOrdersRefreshSignal by rememberSaveable { mutableIntStateOf(0) }
    var staffOrderNotice by rememberSaveable { mutableStateOf<String?>(null) }

    val targetRoute = when (val state = uiState) {
        AuthUiState.CheckingSession -> AppRoute.CHECKING
        is AuthUiState.Unauthenticated -> when {
            pendingInvitation == null -> AppRoute.LOGIN
            state.needsVerification -> AppRoute.ACCEPT_INVITATION
            currentRoute != null && currentRoute in AUTH_FLOW_ROUTES -> currentRoute
            else -> AppRoute.ACCEPT_INVITATION
        }
        is AuthUiState.Authenticated -> {
            if (pendingInvitation != null) AppRoute.ACCEPT_INVITATION
            else AppRoute.routeFor(state.role)
        }
    }
    val authPhase = when (val state = uiState) {
        AuthUiState.CheckingSession -> 0
        is AuthUiState.Unauthenticated -> if (state.needsVerification) 2 else 1
        is AuthUiState.Authenticated -> 3
    }

    LaunchedEffect(targetRoute) {
        val destinationRoute = navController.currentDestination?.route
        if (destinationRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(invitationNavigationSignal, authPhase) {
        if (invitationNavigationSignal > 0 && uiState !is AuthUiState.CheckingSession) {
            authViewModel.consumeInvitationNavigationSignal()
            if (navController.currentDestination?.route != AppRoute.ACCEPT_INVITATION) {
                navController.navigate(AppRoute.ACCEPT_INVITATION) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoute.CHECKING
    ) {
        composable(AppRoute.CHECKING) {
            SessionCheckingScreen()
        }

        composable(AppRoute.LOGIN) {
            val state = uiState as? AuthUiState.Unauthenticated ?: AuthUiState.Unauthenticated()
            LoginScreen(
                state = state,
                onEmailChanged = authViewModel::onEmailChanged,
                onPasswordChanged = authViewModel::onPasswordChanged,
                onSignInClick = authViewModel::signIn,
                onResendVerificationClick = authViewModel::resendVerificationEmail,
                onForgotPasswordClick = {
                    navController.navigate(AppRoute.FORGOT_PASSWORD) {
                        launchSingleTop = true
                    }
                },
                onCreateAccountClick = {
                    navController.navigate(AppRoute.CREATE_ACCOUNT) {
                        launchSingleTop = true
                    }
                },
                onTrackOrderClick = {
                    navController.navigate(AppRoute.PUBLIC_TRACK_ORDER) {
                        launchSingleTop = true
                    }
                },
                onSnackbarShown = authViewModel::consumeSnackbarMessage
            )
        }

        composable(AppRoute.CREATE_ACCOUNT) {
            CreateAccountScreen(
                authViewModel = authViewModel,
                onNavigateBack = { navController.popBackStack() },
                onAccountCreated = { createdEmail ->
                    val message = context.getString(
                        R.string.verification_sent_for_email,
                        createdEmail
                    )
                    authViewModel.showUnauthenticatedNotice(
                        message = message,
                        prefillEmail = createdEmail
                    )
                    if (navController.previousBackStackEntry?.destination?.route ==
                        AppRoute.ACCEPT_INVITATION
                    ) {
                        navController.navigate(AppRoute.LOGIN) {
                            popUpTo(AppRoute.CREATE_ACCOUNT) { inclusive = true }
                            launchSingleTop = true
                        }
                    } else {
                        navController.popBackStack()
                    }
                }
            )
        }

        composable(AppRoute.ACCEPT_INVITATION) {
            val acceptInvitationViewModel: AcceptInvitationViewModel = viewModel(
                key = "accept_invitation",
                factory = AcceptInvitationViewModel.provideFactory(authViewModel)
            )
            val invitation = pendingInvitation
            if (invitation != null) {
                val unauthenticated = uiState as? AuthUiState.Unauthenticated
                AcceptInvitationScreen(
                    authState = uiState,
                    token = invitation.token,
                    viewModel = acceptInvitationViewModel,
                    onSignIn = {
                        navController.navigate(AppRoute.LOGIN) {
                            launchSingleTop = true
                        }
                    },
                    onCreateAccount = {
                        navController.navigate(AppRoute.CREATE_ACCOUNT) {
                            launchSingleTop = true
                        }
                    },
                    authSnackbarMessage = unauthenticated?.snackbarMessage,
                    onAuthSnackbarShown = authViewModel::consumeSnackbarMessage
                )
            }
        }

        composable(AppRoute.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                authViewModel = authViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.PUBLIC_TRACK_ORDER) {
            PublicTrackOrderScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.CUSTOMER_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            CustomerShellScreen(
                customerFullName = session.fullName,
                repository = authViewModel.repository,
                firebaseDatabase = authViewModel.firebaseDatabase,
                customerUid = FirebaseAuth.getInstance().currentUser?.uid,
                onOrderClick = { orderId ->
                    navController.navigate(AppRoute.orderDetailRoute(orderId)) {
                        launchSingleTop = true
                    }
                },
                onShopClick = { shopId ->
                    navController.navigate(AppRoute.shopDetailRoute(shopId)) {
                        launchSingleTop = true
                    }
                },
                onTrackOrderClick = {
                    navController.navigate(AppRoute.PUBLIC_TRACK_ORDER) {
                        launchSingleTop = true
                    }
                },
                savedLatitude = session.latitude,
                savedLongitude = session.longitude,
                onSignOut = authViewModel::signOut,
                onSessionExpired = authViewModel::expireSession,
                refreshSessionForInvitation = { notice ->
                    authViewModel.refreshSessionAfterInvitation(staffHomeNotice = notice)
                }
            )
        }

        composable(
            route = AppRoute.ORDER_DETAIL,
            arguments = listOf(navArgument("orderId") { type = NavType.StringType })
        ) { backStackEntry ->
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            val orderId = backStackEntry.arguments?.getString("orderId") ?: return@composable
            OrderDetailScreen(
                orderId = orderId,
                repository = authViewModel.repository,
                firebaseDatabase = authViewModel.firebaseDatabase,
                onNavigateBack = { navController.popBackStack() },
                onSessionExpired = authViewModel::expireSession,
                customerFullName = session.fullName
            )
        }

        composable(
            route = AppRoute.SHOP_DETAIL,
            arguments = listOf(navArgument("shopId") { type = NavType.StringType })
        ) { backStackEntry ->
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            val shopId = backStackEntry.arguments?.getString("shopId") ?: return@composable
            ShopDetailScreen(
                shopId = shopId,
                repository = authViewModel.repository,
                onNavigateBack = { navController.popBackStack() },
                onTrackOrder = {
                    navController.navigate(AppRoute.PUBLIC_TRACK_ORDER) {
                        launchSingleTop = true
                    }
                },
                savedLatitude = session.latitude,
                savedLongitude = session.longitude
            )
        }

        composable(AppRoute.STAFF_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            StaffShellScreen(
                staffFullName = session.fullName,
                repository = authViewModel.repository,
                shopId = session.shopId ?: session.shop?.id,
                firebaseDatabase = authViewModel.firebaseDatabase,
                onOrderClick = { orderId ->
                    staffOrderNotice = null
                    navController.navigate(AppRoute.staffOrderDetailRoute(orderId)) {
                        launchSingleTop = true
                    }
                },
                onOrderCreated = { orderId, message ->
                    staffOrdersRefreshSignal++
                    staffOrderNotice = message
                    navController.navigate(AppRoute.staffOrderDetailRoute(orderId)) {
                        launchSingleTop = true
                    }
                },
                onSignOut = authViewModel::signOut,
                onSessionExpired = authViewModel::expireSession,
                refreshSignal = staffOrdersRefreshSignal,
                noticeMessage = staffHomeNotice,
                onNoticeShown = authViewModel::consumeStaffHomeNotice
            )
        }

        composable(
            route = AppRoute.STAFF_ORDER_DETAIL,
            arguments = listOf(navArgument("orderId") { type = NavType.StringType })
        ) { backStackEntry ->
            val orderId = backStackEntry.arguments?.getString("orderId") ?: return@composable
            StaffOrderDetailScreen(
                orderId = orderId,
                repository = authViewModel.repository,
                firebaseDatabase = authViewModel.firebaseDatabase,
                onNavigateBack = { navController.popBackStack() },
                onSessionExpired = authViewModel::expireSession,
                onOrderChanged = { staffOrdersRefreshSignal++ },
                startNotice = staffOrderNotice,
                onStartNoticeShown = { staffOrderNotice = null }
            )
        }

        composable(AppRoute.OWNER_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session
            OwnerShellScreen(
                repository = authViewModel.repository,
                firebaseDatabase = authViewModel.firebaseDatabase,
                shopName = session?.shop?.name ?: context.getString(R.string.owner_reports_shop_fallback),
                onOrderClick = { orderId ->
                    navController.navigate(AppRoute.ownerOrderDetailRoute(orderId)) {
                        launchSingleTop = true
                    }
                },
                onSignOut = authViewModel::signOut,
                onSessionExpired = authViewModel::expireSession
            )
        }

        composable(
            route = AppRoute.OWNER_ORDER_DETAIL,
            arguments = listOf(navArgument("orderId") { type = NavType.StringType })
        ) { backStackEntry ->
            val orderId = backStackEntry.arguments?.getString("orderId") ?: return@composable
            StaffOrderDetailScreen(
                orderId = orderId,
                repository = authViewModel.repository,
                firebaseDatabase = authViewModel.firebaseDatabase,
                onNavigateBack = { navController.popBackStack() },
                onSessionExpired = authViewModel::expireSession,
                onOrderChanged = {},
                readOnly = true
            )
        }

        composable(AppRoute.PLATFORM_ADMIN_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            PlatformAdminHomeScreen(
                fullName = session.fullName,
                onSignOut = authViewModel::signOut
            )
        }
    }
}
