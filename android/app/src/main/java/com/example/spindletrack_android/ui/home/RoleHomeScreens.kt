package com.example.spindletrack_android.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.auth.UserRole

@Composable
fun CustomerHomeScreen(
    fullName: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    RoleHomePlaceholder(
        role = UserRole.CUSTOMER,
        fullName = fullName,
        onSignOut = onSignOut,
        modifier = modifier
    )
}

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
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = role.apiValue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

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
                            text = "Sign out",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
