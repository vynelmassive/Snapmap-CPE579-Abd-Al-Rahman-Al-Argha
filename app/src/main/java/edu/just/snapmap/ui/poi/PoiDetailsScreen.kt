package edu.just.snapmap.ui.poi

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.component.CategoryLabel
import edu.just.snapmap.core.designsystem.component.EmptyState
import edu.just.snapmap.core.designsystem.component.ErrorState
import edu.just.snapmap.core.designsystem.component.LoadingState
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.formatDate
import edu.just.snapmap.core.util.formatDistance
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.domain.model.GalleryPhoto
import edu.just.snapmap.domain.model.Poi

@Composable
fun PoiDetailsScreen(
    poiId: String,
    onBack: () -> Unit,
    onOpenPhoto: (index: Int) -> Unit,
    onAddPhotos: () -> Unit,
    onReport: () -> Unit = {},
    viewModel: PoiDetailsViewModel = viewModel(factory = PoiDetailsViewModel.factory(poiId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PoiDetailsContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onMessageShown = viewModel::onMessageShown,
        onOpenPhoto = onOpenPhoto,
        onAddPhotos = onAddPhotos,
        onReport = onReport,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoiDetailsContent(
    state: PoiDetailsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onMessageShown: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onAddPhotos: () -> Unit,
    onReport: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val headerScrolledAway by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    LaunchedEffect(state.message) {
        val error = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(error.messageRes()))
        onMessageShown()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AnimatedVisibility(headerScrolledAway, enter = fadeIn(), exit = fadeOut()) {
                        Text(state.poi?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                scrollBehavior = scrollBehavior,
                actions = {
                    if (state.poi != null) {
                        var menuOpen by remember { mutableStateOf(false) }
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, stringResource(R.string.cd_more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.report_place)) },
                                onClick = {
                                    menuOpen = false
                                    onReport()
                                },
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.poi != null) {
                ExtendedFloatingActionButton(
                    onClick = onAddPhotos,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.poi_add_photos)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { padding ->
        val poi = state.poi
        when {
            poi == null && state.isLoading -> LoadingState(Modifier.padding(padding))
            poi == null -> ErrorState(
                message = stringResource((state.error ?: edu.just.snapmap.core.util.AppError.Unknown).messageRes()),
                onRetry = onRetry,
                modifier = Modifier.padding(padding),
            )
            else -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    fullWidth("header") { PoiHeader(poi, photoCount = if (state.isLoading || state.photosError != null) poi.photoCount else state.gallery.size) }
                    when {
                        state.photosError != null -> fullWidth("photos-error") {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.photos_load_failed), style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                            }
                        }
                        state.isLoading && state.gallery.isEmpty() -> fullWidth("loading") {
                            LoadingState(Modifier.height(160.dp))
                        }
                        state.gallery.isEmpty() -> fullWidth("empty") {
                            EmptyState(
                                title = stringResource(R.string.poi_no_photos),
                                body = stringResource(R.string.poi_empty_photos_body),
                            )
                        }
                        else -> itemsIndexed(state.gallery, key = { _, item -> item.photo.id }) { index, item ->
                            PhotoCell(item, index, state.gallery.size) { onOpenPhoto(index) }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun PoiHeader(poi: Poi, photoCount: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.padding(bottom = Spacing.md)) {
        Text(poi.title, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            CategoryLabel(poi.categoryName)
            poi.distanceMeters?.let {
                Text(formatDistance(it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        poi.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        val added = listOfNotNull(
            poi.creatorName?.let { stringResource(R.string.poi_added_by, it) },
            poi.createdAt?.let { formatDate(it) },
        ).joinToString(" · ")
        if (added.isNotEmpty()) {
            Text(added, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            if (photoCount == 0) stringResource(R.string.poi_photos_title)
            else pluralStringResource(R.plurals.photo_count, photoCount, photoCount),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun PhotoCell(item: GalleryPhoto, index: Int, total: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.photo.url,
            contentDescription = item.post.caption ?: stringResource(R.string.cd_photo, index + 1, total),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
