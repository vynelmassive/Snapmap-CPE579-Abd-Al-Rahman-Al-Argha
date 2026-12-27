package edu.just.snapmap.ui.map

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.just.snapmap.R
import edu.just.snapmap.core.designsystem.theme.Spacing
import edu.just.snapmap.core.util.messageRes
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.Poi

private val SheetPeekHeight = 168.dp

@Composable
fun MapRoute(
    onOpenProfile: () -> Unit,
    onCreatePoiAt: (GeoPoint) -> Unit,
    onOpenPoi: (poiId: String) -> Unit,
    viewModel: MapViewModel = viewModel(factory = MapViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> viewModel.onLocationPermissionResult(result.values.any { it }) }
    val requestLocation = {
        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    var askedForLocation by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (state.hasLocationPermission) {
            if (state.userLocation == null) viewModel.onLocationPermissionResult(true)
        } else if (!askedForLocation) {
            askedForLocation = true
            requestLocation()
        }
    }

    MapScreen(
        state = state,
        viewModel = viewModel,
        onOpenProfile = onOpenProfile,
        onCreatePoiAt = onCreatePoiAt,
        onOpenPoi = onOpenPoi,
        onMyLocationClick = { if (!viewModel.onMyLocationClick()) requestLocation() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapScreen(
    state: MapUiState,
    viewModel: MapViewModel,
    onOpenProfile: () -> Unit,
    onCreatePoiAt: (GeoPoint) -> Unit,
    onOpenPoi: (String) -> Unit,
    onMyLocationClick: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scaffoldState = rememberBottomSheetScaffoldState(snackbarHostState = snackbarHostState)
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val navBarPx = WindowInsets.navigationBars.getBottom(density)
    val peekPx = with(density) { SheetPeekHeight.roundToPx() } + navBarPx

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val (text, retry) = when (message) {
            is MapMessage.Error -> context.getString(message.error.messageRes()) to message.retryable
            MapMessage.LocationUnavailable -> context.getString(R.string.location_unavailable) to false
            MapMessage.MapLoadFailed -> context.getString(R.string.map_load_failed) to false
        }
        val result = snackbarHostState.showSnackbar(
            message = text,
            actionLabel = if (retry) context.getString(R.string.action_retry) else null,
            duration = if (retry) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.retry()
        viewModel.onMessageShown()
    }

    LaunchedEffect(state.selectedPoi?.id) {
        if (state.selectedPoi != null) scaffoldState.bottomSheetState.expand()
        else if (scaffoldState.bottomSheetState.currentValue == SheetValue.Expanded) scaffoldState.bottomSheetState.partialExpand()
    }

    BackHandler(enabled = state.selectedPoi != null || state.isSearchActive) {
        if (state.selectedPoi != null) viewModel.onSelectionCleared() else viewModel.onClearSearch()
    }

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = SheetPeekHeight + with(density) { navBarPx.toDp() },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        sheetContent = {
            Box(
                Modifier
                    .heightIn(min = SheetPeekHeight)
                    .padding(bottom = with(density) { navBarPx.toDp() }),
            ) {
                val selected = state.selectedPoi
                if (selected != null) {
                    PoiSummary(poi = selected, onClose = viewModel::onSelectionCleared, onOpen = { onOpenPoi(selected.id) })
                } else {
                    PoiListSheet(
                        state = state,
                        onModeSelected = viewModel::onListModeSelected,
                        onPoiClick = { poi: Poi ->
                            focusManager.clearFocus()
                            viewModel.onPoiChosenFromList(poi)
                        },
                    )
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            SnapmapMap(
                markers = state.markers,
                selectedPoiId = state.selectedPoi?.id,
                initialCamera = viewModel.lastCamera,
                showUserLocation = state.hasLocationPermission,
                cameraCommands = viewModel.cameraCommands,
                onCameraIdle = viewModel::onCameraIdle,
                onPoiClick = { id ->
                    focusManager.clearFocus()
                    viewModel.onPoiSelected(id)
                },
                onMapClick = {
                    focusManager.clearFocus()
                    viewModel.onSelectionCleared()
                },
                onMapLongClick = onCreatePoiAt,
                onMapLoadFailed = viewModel::onMapLoadFailed,
                topInsetPx = topBarHeightPx,
                bottomInsetPx = peekPx,
                modifier = Modifier.fillMaxSize(),
            )
            MapTopBar(
                query = state.query,
                isSearching = state.isSearching,
                categories = state.categories,
                selectedCategoryId = state.selectedCategoryId,
                isLocating = state.isLocating,
                onQueryChange = viewModel::onQueryChange,
                onSearchSubmit = viewModel::onSearchSubmit,
                onClearSearch = viewModel::onClearSearch,
                onCategorySelected = viewModel::onCategorySelected,
                onProfileClick = onOpenProfile,
                onMyLocationClick = onMyLocationClick,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = Spacing.sm)
                    .onGloballyPositioned { topBarHeightPx = it.size.height },
            )
        }
    }
}
