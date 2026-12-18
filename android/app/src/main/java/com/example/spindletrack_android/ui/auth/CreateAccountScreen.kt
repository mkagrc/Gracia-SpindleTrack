package com.example.spindletrack_android.ui.auth

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthViewModel
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTextField
import kotlinx.coroutines.launch
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun CreateAccountScreen(
    authViewModel: AuthViewModel,
    onNavigateBack: () -> Unit,
    onAccountCreated: (createdEmail: String) -> Unit,
    modifier: Modifier = Modifier,
    createAccountViewModel: CreateAccountViewModel = viewModel()
) {
    val state by createAccountViewModel.uiState.collectAsState()
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmVisible by rememberSaveable { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var scrollContainerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val fieldYOffsets = remember { mutableStateMapOf<CreateAccountField, Int>() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            createAccountViewModel.consumeSnackbar()
        }
    }

    val trackPosition: (CreateAccountField) -> Modifier = { field ->
        Modifier.onGloballyPositioned { coords ->
            val container = scrollContainerCoords
            if (container != null && container.isAttached && coords.isAttached) {
                fieldYOffsets[field] = container.localPositionOf(coords, Offset.Zero).y.toInt()
            }
        }
    }

    val scrollToField: (CreateAccountField) -> Unit = { field ->
        coroutineScope.launch {
            val y = fieldYOffsets[field]
            if (y != null) {
                scrollState.animateScrollTo(max(0, y - 32))
            }
        }
    }

    val submitForm = {
        focusManager.clearFocus()
        keyboardController?.hide()
        createAccountViewModel.submit(
            authViewModel = authViewModel,
            onFirstError = scrollToField,
            onSuccess = onAccountCreated
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                })
            },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.create_account_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onNavigateBack()
                        },
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .onGloballyPositioned { scrollContainerCoords = it }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.create_account_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SpindleTrackCard {
                Text(
                    text = stringResource(R.string.section_personal_details),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                SpindleTrackTextField(
                    value = state.fullName,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.FULL_NAME, it) },
                    label = stringResource(R.string.full_name_label),
                    placeholder = stringResource(R.string.full_name_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.FULL_NAME],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.FULL_NAME) },
                    modifier = trackPosition(CreateAccountField.FULL_NAME),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )

                SpindleTrackTextField(
                    value = state.mobile,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.MOBILE, it) },
                    label = stringResource(R.string.mobile_label),
                    placeholder = stringResource(R.string.mobile_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.MOBILE],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.MOBILE) },
                    modifier = trackPosition(CreateAccountField.MOBILE),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )
            }

            SpindleTrackCard {
                Text(
                    text = stringResource(R.string.section_address),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                SpindleTrackTextField(
                    value = state.street,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.STREET, it) },
                    label = stringResource(R.string.street_label),
                    placeholder = stringResource(R.string.street_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.STREET],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.STREET) },
                    modifier = trackPosition(CreateAccountField.STREET),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )

                SpindleTrackTextField(
                    value = state.municipality,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.MUNICIPALITY, it) },
                    label = stringResource(R.string.municipality_label),
                    placeholder = stringResource(R.string.municipality_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.MUNICIPALITY],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.MUNICIPALITY) },
                    modifier = trackPosition(CreateAccountField.MUNICIPALITY),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )

                SpindleTrackTextField(
                    value = state.province,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.PROVINCE, it) },
                    label = stringResource(R.string.province_label),
                    placeholder = stringResource(R.string.province_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.PROVINCE],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.PROVINCE) },
                    modifier = trackPosition(CreateAccountField.PROVINCE),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )
            }

            SpindleTrackCard {
                Text(
                    text = stringResource(R.string.section_security),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                SpindleTrackTextField(
                    value = state.email,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.EMAIL, it) },
                    label = stringResource(R.string.email_label),
                    placeholder = stringResource(R.string.email_placeholder),
                    errorText = state.fieldErrors[CreateAccountField.EMAIL],
                    enabled = !state.isLoading,
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.EMAIL) },
                    modifier = trackPosition(CreateAccountField.EMAIL),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )

                SpindleTrackTextField(
                    value = state.password,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.PASSWORD, it) },
                    label = stringResource(R.string.password_label),
                    errorText = state.fieldErrors[CreateAccountField.PASSWORD],
                    enabled = !state.isLoading,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.PASSWORD) },
                    modifier = trackPosition(CreateAccountField.PASSWORD),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                )

                SpindleTrackTextField(
                    value = state.confirmPassword,
                    onValueChange = { createAccountViewModel.updateField(CreateAccountField.CONFIRM_PASSWORD, it) },
                    label = stringResource(R.string.confirm_password_label),
                    errorText = state.fieldErrors[CreateAccountField.CONFIRM_PASSWORD],
                    enabled = !state.isLoading,
                    isPassword = true,
                    passwordVisible = confirmVisible,
                    onTogglePasswordVisibility = { confirmVisible = !confirmVisible },
                    onFocusLost = { createAccountViewModel.validateOnBlur(CreateAccountField.CONFIRM_PASSWORD) },
                    modifier = trackPosition(CreateAccountField.CONFIRM_PASSWORD),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { submitForm() }
                    )
                )
            }

            Button(
                onClick = submitForm,
                enabled = !state.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.create_account_button),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.already_have_account),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onNavigateBack()
                    },
                    enabled = !state.isLoading,
                    modifier = Modifier.height(48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sign_in_link),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
