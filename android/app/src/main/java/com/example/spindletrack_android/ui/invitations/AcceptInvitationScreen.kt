package com.example.spindletrack_android.ui.invitations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthUiState
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight

private val RoseBg = Color(0xFFFFF1F2)
private val RoseText = Color(0xFFBE123C)
private val RoseBorder = Color(0xFFFECDD3)
private val EmeraldBg = Color(0xFFECFDF5)
private val EmeraldText = Color(0xFF065F46)

@Composable
fun AcceptInvitationScreen(
    authState: AuthUiState,
    token: String,
    viewModel: AcceptInvitationViewModel,
    onSignIn: () -> Unit,
    onCreateAccount: () -> Unit,
    modifier: Modifier = Modifier,
    authSnackbarMessage: String? = null,
    onAuthSnackbarShown: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(token) {
        viewModel.syncToken(token)
    }

    LaunchedEffect(authSnackbarMessage) {
        val message = authSnackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onAuthSnackbarShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                authState is AuthUiState.Unauthenticated && authState.needsVerification -> {
                    WaitingVerificationContent(
                        state = state,
                        onResend = viewModel::resendVerification,
                        onCheck = viewModel::checkVerification
                    )
                }

                authState is AuthUiState.Authenticated -> {
                    SignedInInvitationContent(
                        email = authState.session.email,
                        token = token,
                        state = state,
                        onAccept = { viewModel.accept(token) }
                    )
                }

                else -> {
                    SignedOutInvitationContent(
                        token = token,
                        onSignIn = onSignIn,
                        onCreateAccount = onCreateAccount
                    )
                }
            }
        }
    }
}

@Composable
private fun SignedOutInvitationContent(
    token: String,
    onSignIn: () -> Unit,
    onCreateAccount: () -> Unit
) {
    Box(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        SpindleTrackCard(contentPadding = 24.dp) {
            InvitationHeading(
                eyebrow = stringResource(R.string.invitation_eyebrow),
                title = stringResource(R.string.invitation_unsigned_title),
                description = stringResource(R.string.invitation_unsigned_description)
            )
            if (token.isEmpty()) {
                InvitationErrorBox(stringResource(R.string.invitation_missing_token))
            }
            Button(
                onClick = onSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.invitation_sign_in_button))
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            OutlinedButton(
                onClick = onCreateAccount,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(stringResource(R.string.invitation_create_account_button))
            }
        }
    }
}

@Composable
private fun WaitingVerificationContent(
    state: AcceptInvitationUiState,
    onResend: () -> Unit,
    onCheck: () -> Unit
) {
    Box(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        SpindleTrackCard(contentPadding = 24.dp) {
            InvitationHeading(
                eyebrow = stringResource(R.string.invitation_eyebrow),
                title = stringResource(R.string.invitation_waiting_title),
                description = stringResource(R.string.invitation_waiting_description)
            )
            if (!state.waitingError.isNullOrBlank()) {
                InvitationErrorBox(state.waitingError)
            }
            if (!state.waitingNotice.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldBg
                ) {
                    Text(
                        text = state.waitingNotice,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldText
                    )
                }
            }
            OutlinedButton(
                onClick = onResend,
                enabled = !state.isWaitingBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                if (state.isWaitingBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Mail,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.invitation_waiting_resend))
            }
            Button(
                onClick = onCheck,
                enabled = !state.isWaitingBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (state.isWaitingBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.invitation_waiting_check))
            }
        }
    }
}

@Composable
private fun SignedInInvitationContent(
    email: String,
    token: String,
    state: AcceptInvitationUiState,
    onAccept: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        InvitationHeading(
            eyebrow = stringResource(R.string.invitation_eyebrow),
            title = stringResource(R.string.invitation_accept_title),
            description = stringResource(R.string.invitation_accept_description)
        )
        SpindleTrackCard(contentPadding = 20.dp) {
            if (!state.errorMessage.isNullOrBlank()) {
                InvitationErrorBox(state.errorMessage)
            }
            if (token.isEmpty()) {
                InvitationErrorBox(stringResource(R.string.invitation_missing_token))
            }
            Text(
                text = stringResource(R.string.invitation_signed_in_as, email),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onAccept,
                enabled = !state.isBusy && token.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (state.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.invitation_accept_button))
            }
        }
    }
}

@Composable
private fun InvitationHeading(
    eyebrow: String,
    title: String,
    description: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = BrandBlueLight
        ) {
            Text(
                text = eyebrow,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = BrandBlue
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InvitationErrorBox(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = RoseBg,
        border = BorderStroke(1.dp, RoseBorder)
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = RoseText
        )
    }
}
