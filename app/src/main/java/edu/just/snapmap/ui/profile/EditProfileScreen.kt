package edu.just.snapmap.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.Avatar
import edu.just.snapmap.core.designsystem.component.ErrorState
import edu.just.snapmap.core.designsystem.component.LoadingState
import edu.just.snapmap.core.designsystem.component.PrimaryButton
import edu.just.snapmap.core.designsystem.component.SnapmapTextField
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.ui.auth.AuthValidation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    onClose: () -> Unit,
    viewModel: EditProfileViewModel = viewModel(factory = EditProfileViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { viewModel.onAvatarPicked(it?.toString()) }
    val openPicker = { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(state.saved) { if (state.saved) onClose() }
    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(error.messageRes()))
        viewModel.onErrorShown()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_profile_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose, enabled = !state.isSaving) {
                        Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = state.canSave) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            state.isLoading -> LoadingState(Modifier.padding(padding))
            state.loadError != null -> ErrorState(
                message = stringResource(state.loadError!!.messageRes()),
                onRetry = viewModel::load,
                modifier = Modifier.padding(padding),
            )
            else -> Box(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = Spacing.formMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    Box(Modifier.clickable(enabled = !state.isSaving, onClick = openPicker)) {
                        Avatar(
                            imageModel = state.newAvatar ?: state.currentAvatarUrl,
                            name = state.displayName,
                            size = 112.dp,
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.align(Alignment.BottomEnd).size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    TextButton(onClick = openPicker, enabled = !state.isSaving) {
                        Text(stringResource(R.string.edit_profile_change_photo))
                    }
                    SnapmapTextField(
                        value = state.displayName,
                        onValueChange = viewModel::onDisplayNameChange,
                        label = stringResource(R.string.field_display_name),
                        error = state.displayNameError?.let { stringResource(it, AuthValidation.MAX_DISPLAY_NAME) },
                        maxLength = AuthValidation.MAX_DISPLAY_NAME,
                        enabled = !state.isSaving,
                    )
                    SnapmapTextField(
                        value = state.bio,
                        onValueChange = viewModel::onBioChange,
                        label = stringResource(R.string.field_bio),
                        singleLine = false,
                        minLines = 3,
                        maxLength = EditProfileViewModel.MAX_BIO,
                        imeAction = ImeAction.Default,
                        enabled = !state.isSaving,
                    )
                    PrimaryButton(
                        text = stringResource(R.string.action_save),
                        onClick = viewModel::save,
                        loading = state.isSaving,
                        enabled = state.canSave,
                    )
                }
            }
        }
    }
}
