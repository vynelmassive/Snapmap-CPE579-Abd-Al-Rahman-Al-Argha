package edu.just.snapmap.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.PrimaryButton
import edu.just.snapmap.core.designsystem.component.SnapmapTextField
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.messageRes

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onCreateAccount: () -> Unit,
    onSignedIn: (AuthOutcome) -> Unit,
    viewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.outcome) { state.outcome?.let(onSignedIn) }

    AuthScaffold(title = stringResource(R.string.login_title), onBack = onBack, error = state.error, onErrorShown = viewModel::onErrorShown) {
        Text(
            stringResource(R.string.login_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SnapmapTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = stringResource(R.string.field_email),
            error = state.emailError?.let { stringResource(it) },
            keyboardType = KeyboardType.Email,
            enabled = !state.isSubmitting,
        )
        SnapmapTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = stringResource(R.string.field_password),
            error = state.passwordError?.let { stringResource(it) },
            isPassword = true,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                viewModel.submit()
            }),
            enabled = !state.isSubmitting,
        )
        PrimaryButton(
            text = stringResource(R.string.login_action),
            onClick = {
                focusManager.clearFocus()
                viewModel.submit()
            },
            loading = state.isSubmitting,
        )
        SwitchPrompt(
            question = stringResource(R.string.login_no_account),
            action = stringResource(R.string.register_action),
            onClick = onCreateAccount,
            enabled = !state.isSubmitting,
        )
    }
}

@Composable
fun RegisterScreen(
    onBack: () -> Unit,
    onHaveAccount: () -> Unit,
    onRegistered: (AuthOutcome) -> Unit,
    viewModel: RegisterViewModel = viewModel(factory = RegisterViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.outcome) { state.outcome?.let(onRegistered) }

    AuthScaffold(title = stringResource(R.string.register_title), onBack = onBack, error = state.error, onErrorShown = viewModel::onErrorShown) {
        Text(
            stringResource(R.string.register_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SnapmapTextField(
            value = state.displayName,
            onValueChange = viewModel::onDisplayNameChange,
            label = stringResource(R.string.field_display_name),
            error = state.displayNameError?.let { stringResource(it, AuthValidation.MAX_DISPLAY_NAME) },
            maxLength = AuthValidation.MAX_DISPLAY_NAME,
            enabled = !state.isSubmitting,
        )
        SnapmapTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = stringResource(R.string.field_email),
            error = state.emailError?.let { stringResource(it) },
            keyboardType = KeyboardType.Email,
            enabled = !state.isSubmitting,
        )
        SnapmapTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = stringResource(R.string.field_password),
            error = state.passwordError?.let { stringResource(it, AuthValidation.MIN_PASSWORD) },
            supportingText = stringResource(R.string.password_hint, AuthValidation.MIN_PASSWORD),
            isPassword = true,
            enabled = !state.isSubmitting,
        )
        SnapmapTextField(
            value = state.confirm,
            onValueChange = viewModel::onConfirmChange,
            label = stringResource(R.string.field_confirm_password),
            error = state.confirmError?.let { stringResource(it) },
            isPassword = true,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                viewModel.submit()
            }),
            enabled = !state.isSubmitting,
        )
        PrimaryButton(
            text = stringResource(R.string.register_action),
            onClick = {
                focusManager.clearFocus()
                viewModel.submit()
            },
            loading = state.isSubmitting,
        )
        SwitchPrompt(
            question = stringResource(R.string.register_have_account),
            action = stringResource(R.string.login_action),
            onClick = onHaveAccount,
            enabled = !state.isSubmitting,
        )
    }
}

@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.done) { if (state.done) onDone() }

    AuthScaffold(title = null, onBack = null, error = state.error, onErrorShown = viewModel::onErrorShown) {
        Text(
            stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = Spacing.xl),
        )
        Text(
            stringResource(R.string.onboarding_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FeatureRow(Icons.Filled.Search, R.string.onboarding_feature_discover_title, R.string.onboarding_feature_discover_body)
        FeatureRow(Icons.Filled.LocationOn, R.string.onboarding_feature_add_title, R.string.onboarding_feature_add_body)
        FeatureRow(Icons.Filled.Share, R.string.onboarding_feature_share_title, R.string.onboarding_feature_share_body)
        SnapmapTextField(
            value = state.displayName,
            onValueChange = viewModel::onDisplayNameChange,
            label = stringResource(R.string.onboarding_name_label),
            error = state.displayNameError?.let { stringResource(it, AuthValidation.MAX_DISPLAY_NAME) },
            supportingText = stringResource(R.string.onboarding_name_hint),
            maxLength = AuthValidation.MAX_DISPLAY_NAME,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            enabled = !state.isSaving,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        PrimaryButton(
            text = stringResource(R.string.onboarding_action),
            onClick = {
                focusManager.clearFocus()
                viewModel.finish()
            },
            loading = state.isSaving,
        )
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, titleRes: Int, bodyRes: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.Top) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthScaffold(
    title: String?,
    onBack: (() -> Unit)?,
    error: AppError?,
    onErrorShown: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(context.getString(error.messageRes()))
            onErrorShown()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (title != null) Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Spacing.formMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                content = content,
            )
        }
    }
}

@Composable
private fun SwitchPrompt(question: String, action: String, onClick: () -> Unit, enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(question, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        TextButton(onClick = onClick, enabled = enabled) { Text(action) }
    }
}
