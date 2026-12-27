package edu.just.snapmap.ui.upload

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.CategoryLabel
import edu.just.snapmap.core.designsystem.component.PrimaryButton
import edu.just.snapmap.core.designsystem.component.SnapmapTextField
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.formatDistance
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.domain.model.Poi

private val ThumbSize = 96.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadPostScreen(
    poiId: String?,
    onClose: () -> Unit,
    onPosted: () -> Unit,
    viewModel: UploadPostViewModel = viewModel(factory = UploadPostViewModel.factory(poiId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(UploadPostViewModel.MAX_PHOTOS),
    ) { uris -> viewModel.onPhotosPicked(uris.map { it.toString() }) }
    val openPicker = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    BackHandler(enabled = state.isUploading) {}
    LaunchedEffect(state.createdPostId) { if (state.createdPostId != null) onPosted() }
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(notice, UploadPostViewModel.MAX_PHOTOS))
        viewModel.onNoticeShown()
    }
    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = context.getString(error.messageRes()),
            actionLabel = if (state.place != null && state.photos.isNotEmpty()) context.getString(R.string.action_retry) else null,
            duration = SnackbarDuration.Long,
        )
        viewModel.onErrorShown()
        if (result == SnackbarResult.ActionPerformed) viewModel.submit()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.upload_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose, enabled = !state.isUploading) {
                        Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { SubmitBar(state, onSubmit = viewModel::submit) },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Spacing.formMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                SectionTitle(stringResource(R.string.upload_section_place))
                val place = state.place
                when {
                    place != null -> PlaceCard(place, canChange = !state.placeLocked && !state.isUploading, onChange = viewModel::onChangePlace)
                    state.isLoadingPlace -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    else -> PlaceChooser(state, viewModel::onPlaceQueryChange, viewModel::onPlaceChosen)
                }
                state.placeError?.let { ErrorText(stringResource(it)) }

                SectionTitle(stringResource(R.string.upload_section_photos, state.photos.size, UploadPostViewModel.MAX_PHOTOS))
                PhotoGrid(
                    photos = state.photos,
                    canAdd = state.canAddPhotos,
                    canRemove = !state.isUploading,
                    onAdd = openPicker,
                    onRemove = viewModel::onRemovePhoto,
                )
                state.photosError?.let { ErrorText(stringResource(it)) }

                SnapmapTextField(
                    value = state.caption,
                    onValueChange = viewModel::onCaptionChange,
                    label = stringResource(R.string.upload_field_caption),
                    singleLine = false,
                    minLines = 2,
                    maxLength = UploadPostViewModel.MAX_CAPTION,
                    imeAction = ImeAction.Default,
                    enabled = !state.isUploading,
                )
            }
        }
    }
}

@Composable
private fun SubmitBar(state: UploadPostUiState, onSubmit: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            state.progress?.let { p ->
                Text(
                    if (p.preparing) stringResource(R.string.upload_progress_preparing, p.done + 1, p.total)
                    else stringResource(R.string.upload_progress_sending, p.done, p.total),
                    style = MaterialTheme.typography.labelLarge,
                )
                if (p.preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth())
            }
            PrimaryButton(text = stringResource(R.string.upload_action), onClick = onSubmit, loading = state.isUploading)
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun ErrorText(text: String) =
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

@Composable
private fun PlaceCard(place: Poi, canChange: Boolean, onChange: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, top = Spacing.md, bottom = Spacing.md, end = Spacing.sm),
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(place.title, style = MaterialTheme.typography.titleMedium)
                CategoryLabel(place.categoryName)
            }
            if (canChange) TextButton(onClick = onChange) { Text(stringResource(R.string.upload_change_place)) }
        }
    }
}

@Composable
private fun PlaceChooser(state: UploadPostUiState, onQueryChange: (String) -> Unit, onChosen: (Poi) -> Unit) {
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            value = state.placeQuery,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.upload_place_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = { if (state.isSearchingPlaces) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
            singleLine = true,
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            state.placesError != null -> ErrorText(stringResource(state.placesError.messageRes()))
            state.placeResults.isEmpty() && !state.isSearchingPlaces -> Text(
                stringResource(if (state.placeQuery.isBlank()) R.string.upload_place_hint else R.string.upload_place_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Column {
                state.placeResults.forEachIndexed { index, poi ->
                    if (index > 0) HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(poi.title) },
                        supportingContent = {
                            Text(listOfNotNull(poi.categoryName, poi.distanceMeters?.let { formatDistance(it) }).joinToString(" · "))
                        },
                        modifier = Modifier.clickable {
                            focusManager.clearFocus()
                            onChosen(poi)
                        },
                    )
                }
            }
        }
        Text(
            stringResource(R.string.upload_place_new_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoGrid(
    photos: List<String>,
    canAdd: Boolean,
    canRemove: Boolean,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        photos.forEachIndexed { index, uri ->
            Box(Modifier.size(ThumbSize).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                AsyncImage(
                    model = uri,
                    contentDescription = stringResource(R.string.cd_photo, index + 1, photos.size),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (canRemove) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.xs).size(28.dp).clickable { onRemove(uri) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, stringResource(R.string.upload_remove_photo), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        if (canAdd) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = Color.Transparent,
                modifier = Modifier.size(ThumbSize).clickable(onClick = onAdd),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(R.string.upload_add_photos), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
