package com.example.spindletrack_android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.navigation.SpindleTrackNavHost
import com.example.spindletrack_android.ui.theme.SpindleTrackAndroidTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SpindleTrackAndroidTheme {
                val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory)
                SpindleTrackNavHost(authViewModel = authViewModel)
            }
        }
    }
}
