package com.example.spindletrack_android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthUiState
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.ui.auth.CreateAccountScreen
import com.example.spindletrack_android.ui.auth.ForgotPasswordScreen
import com.example.spindletrack_android.ui.customer.CustomerShellScreen
import com.example.spindletrack_android.ui.home.OwnerHomeScreen
import com.example.spindletrack_android.ui.home.PlatformAdminHomeScreen
import com.example.spindletrack_android.ui.home.StaffHomeScreen
import com.example.spindletrack_android.ui.login.LoginScreen
import com.example.spindletrack_android.ui.login.SessionCheckingScreen

@Composable
fun SpindleTrackNavHost(
    authViewModel: AuthViewModel,
    navController: NavHostController = rememberNavController()
) {
    val uiState by authViewModel.uiState.collectAsState()
    val context = LocalContext.current

    val targetRoute = when (val state = uiState) {
        AuthUiState.CheckingSession -> AppRoute.CHECKING
        is AuthUiState.Unauthenticated -> AppRoute.LOGIN
        is AuthUiState.Authenticated -> AppRoute.routeFor(state.role)
    }

    LaunchedEffect(targetRoute) {
        val currentRoute = navController.currentDestination?.route
        if (currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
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
                    navController.popBackStack()
                }
            )
        }

        composable(AppRoute.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                authViewModel = authViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.CUSTOMER_HOME) {
            if (uiState !is AuthUiState.Authenticated) return@composable
            CustomerShellScreen(
                repository = authViewModel.repository,
                onSignOut = authViewModel::signOut,
                onSessionExpired = authViewModel::expireSession
            )
        }

        composable(AppRoute.STAFF_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            StaffHomeScreen(
                fullName = session.fullName,
                onSignOut = authViewModel::signOut
            )
        }

        composable(AppRoute.OWNER_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            OwnerHomeScreen(
                fullName = session.fullName,
                onSignOut = authViewModel::signOut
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
