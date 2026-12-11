package com.example.spindletrack_android.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.UserRole
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill

@Composable
fun StaffHomeScreen(
    fullName: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    RoleHomePlaceholder(
        role = UserRole.STAFF,
        fullName = fullName,
        onSignOut = onSignOut,
        modifier = modifier
    )
}

@Composable
fun OwnerHomeScreen(
    fullName: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    RoleHomePlaceholder(
        role = UserRole.OWNER,
        fullName = fullName,
        onSignOut = onSignOut,
        modifier = modifier
    )
}

@Composable
fun PlatformAdminHomeScreen(
    fullName: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    RoleHomePlaceholder(
        role = UserRole.PLATFORM_ADMIN,
        fullName = fullName,
        onSignOut = onSignOut,
        modifier = modifier
    )
}

@Composable
private fun RoleHomePlaceholder(
    role: UserRole,
    fullName: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            SpindleTrackCard(contentPadding = 24.dp) {
                StatusPill(
                    text = role.apiValue,
                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )

                Text(
                    text = fullName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.sign_out_button),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
