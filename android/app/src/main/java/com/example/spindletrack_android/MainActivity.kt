package com.example.spindletrack_android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.spindletrack_android.auth.AuthUiState
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.navigation.SpindleTrackNavHost
import com.example.spindletrack_android.ui.theme.SpindleTrackAndroidTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val authViewModel: AuthViewModel by viewModels { AuthViewModel.Factory }
    private var minSplashElapsed = false

    private val processObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            authViewModel.onAppForegroundChanged(true)
        }

        override fun onStop(owner: LifecycleOwner) {
            authViewModel.onAppForegroundChanged(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            authViewModel.handleDeepLinkIntent(intent?.dataString)
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)

        lifecycleScope.launch {
            delay(MIN_SPLASH_DURATION_MS)
            minSplashElapsed = true
        }

        splashScreen.setKeepOnScreenCondition {
            !minSplashElapsed || authViewModel.uiState.value is AuthUiState.CheckingSession
        }

        setContent {
            SpindleTrackAndroidTheme {
                SpindleTrackNavHost(authViewModel = authViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authViewModel.handleDeepLinkIntent(intent.dataString)
    }

    override fun onDestroy() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        super.onDestroy()
    }

    private companion object {
        const val MIN_SPLASH_DURATION_MS = 800L
    }
}
