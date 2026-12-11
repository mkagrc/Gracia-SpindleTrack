package com.example.spindletrack_android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.spindletrack_android.auth.AuthUiState
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.ui.home.CustomerHomeScreen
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
                onSignInClick = authViewModel::signIn
            )
        }

        composable(AppRoute.CUSTOMER_HOME) {
            val session = (uiState as? AuthUiState.Authenticated)?.session ?: return@composable
            CustomerHomeScreen(
                fullName = session.fullName,
                onSignOut = authViewModel::signOut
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
