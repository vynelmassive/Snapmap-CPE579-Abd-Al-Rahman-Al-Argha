package edu.just.snapmap.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.location.LocationProvider
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.CategoryRepository
import edu.just.snapmap.data.repository.ContentEvent
import edu.just.snapmap.data.repository.PoiRepository
import kotlinx.coroutines.flow.emptyFlow
import edu.just.snapmap.domain.model.Category
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.withDistanceFrom
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Poi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ListMode { Nearby, Area }

sealed interface MapMessage {
    data class Error(val error: AppError, val retryable: Boolean = true) : MapMessage
    data object LocationUnavailable : MapMessage
    data object MapLoadFailed : MapMessage
}

data class MapUiState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Int? = null,
    val areaPois: List<Poi> = emptyList(),
    val nearbyPois: List<Poi> = emptyList(),
    val listMode: ListMode = ListMode.Area,
    val query: String = "",
    val searchResults: List<Poi>? = null,
    val userLocation: GeoPoint? = null,
    val hasLocationPermission: Boolean = false,
    val selectedPoi: Poi? = null,
    val isLoadingArea: Boolean = false,
    val isLoadingNearby: Boolean = false,
    val isSearching: Boolean = false,
    val isLocating: Boolean = false,
    val hasLoadedArea: Boolean = false,
    val message: MapMessage? = null,
) {
    val isSearchActive: Boolean get() = query.isNotBlank()

    val markers: List<Poi> get() = if (isSearchActive) searchResults.orEmpty() else areaPois

    val listItems: List<Poi>
        get() = when {
            isSearchActive -> searchResults.orEmpty()
            listMode == ListMode.Nearby && userLocation != null -> nearbyPois
            else -> areaPois
        }

    val isListLoading: Boolean
        get() = when {
            isSearchActive -> isSearching
            listMode == ListMode.Nearby && userLocation != null -> isLoadingNearby
            else -> isLoadingArea
        }
}

@OptIn(FlowPreview::class)
class MapViewModel(
    private val poiRepository: PoiRepository,
    private val categoryRepository: CategoryRepository,
    private val locationProvider: LocationProvider,
    contentEvents: Flow<ContentEvent> = emptyFlow(),
) : ViewModel() {

    private val _state = MutableStateFlow(MapUiState(hasLocationPermission = locationProvider.hasPermission()))
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private val cameraChannel = Channel<CameraCommand>(Channel.BUFFERED)
    val cameraCommands: Flow<CameraCommand> = cameraChannel.receiveAsFlow()

    var lastCamera: CameraSnapshot = CameraSnapshot.World
        private set

    private val bounds = MutableStateFlow<MapBounds?>(null)
    private val query = MutableStateFlow("")
    private var centeredOnUser = false
    private var nearbyJob: Job? = null

    init {
        loadCategories()
        viewModelScope.launch {
            combine(bounds.filterNotNull(), categoryFlow()) { b, c -> b to c }
                .debounce(BOUNDS_DEBOUNCE_MS)
                .collectLatest { (b, c) -> loadArea(b, c) }
        }
        viewModelScope.launch {
            combine(query, categoryFlow()) { q, c -> q.trim() to c }
                .distinctUntilChanged()
                .debounce(SEARCH_DEBOUNCE_MS)
                .collectLatest { (q, c) -> search(q, c) }
        }
        viewModelScope.launch {
            contentEvents.collect { event ->
                refresh()
                if (event is ContentEvent.PoiCreated) showCreatedPoi(event.poiId)
            }
        }
    }

    private suspend fun showCreatedPoi(poiId: String) {
        val poi = (poiRepository.poiById(poiId) as? AppResult.Success)?.data ?: return
        _state.update { it.copy(selectedPoi = poi.withDistanceFrom(it.userLocation)) }
        cameraChannel.trySend(CameraCommand.MoveTo(poi.location, zoom = maxOf(lastCamera.zoom, 15.0)))
    }

    private fun categoryFlow() = _state.map { it.selectedCategoryId }.distinctUntilChanged()

    fun onCameraIdle(visible: MapBounds, camera: CameraSnapshot) {
        lastCamera = camera
        bounds.value = visible
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _state.update { it.copy(hasLocationPermission = granted) }
        if (granted) refreshLocation(centerCamera = !centeredOnUser)
    }

    fun onMyLocationClick(): Boolean {
        if (!locationProvider.hasPermission()) return false
        refreshLocation(centerCamera = true)
        return true
    }

    fun onCategorySelected(categoryId: Int?) {
        _state.update { it.copy(selectedCategoryId = categoryId) }
        loadNearby()
    }

    fun onListModeSelected(mode: ListMode) {
        _state.update { it.copy(listMode = mode) }
    }

    fun onQueryChange(text: String) {
        _state.update { it.copy(query = text, isSearching = text.isNotBlank()) }
        query.value = text
    }

    fun onSearchSubmit() {
        val results = _state.value.searchResults ?: return
        if (results.isNotEmpty()) cameraChannel.trySend(CameraCommand.FitPoints(results.map { it.location }))
    }

    fun onClearSearch() = onQueryChange("")

    fun onPoiSelected(poiId: String) {
        val s = _state.value
        val poi = (s.markers + s.listItems + s.nearbyPois).firstOrNull { it.id == poiId } ?: return
        _state.update { it.copy(selectedPoi = poi.withDistanceFrom(it.userLocation)) }
    }

    fun onPoiChosenFromList(poi: Poi) {
        _state.update { it.copy(selectedPoi = poi.withDistanceFrom(it.userLocation)) }
        cameraChannel.trySend(CameraCommand.MoveTo(poi.location, zoom = maxOf(lastCamera.zoom, 14.0)))
    }

    fun onSelectionCleared() = _state.update { it.copy(selectedPoi = null) }

    fun onMapLoadFailed() = _state.update { it.copy(message = MapMessage.MapLoadFailed) }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    fun retry() {
        loadCategories()
        bounds.value?.let { b -> viewModelScope.launch { loadArea(b, _state.value.selectedCategoryId) } }
        loadNearby()
        if (_state.value.isSearchActive) {
            viewModelScope.launch { search(_state.value.query.trim(), _state.value.selectedCategoryId) }
        }
    }

    fun refresh() = retry()

    private fun loadCategories() {
        if (_state.value.categories.isNotEmpty()) return
        viewModelScope.launch {
            when (val r = categoryRepository.categories()) {
                is AppResult.Success -> _state.update { it.copy(categories = r.data) }
                is AppResult.Failure -> showError(r.error)
            }
        }
    }

    private suspend fun loadArea(b: MapBounds, categoryId: Int?) {
        _state.update { it.copy(isLoadingArea = true) }
        when (val r = poiRepository.poisInBounds(b, categoryId)) {
            is AppResult.Success -> _state.update { s ->
                s.copy(areaPois = r.data.withDistanceFrom(s.userLocation), isLoadingArea = false, hasLoadedArea = true, selectedPoi = s.selectedPoi.refreshedFrom(r.data.withDistanceFrom(s.userLocation)))
            }
            is AppResult.Failure -> {
                _state.update { it.copy(isLoadingArea = false) }
                showError(r.error)
            }
        }
    }

    private fun loadNearby() {
        val origin = _state.value.userLocation ?: return
        nearbyJob?.cancel()
        nearbyJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingNearby = true) }
            when (val r = poiRepository.nearbyPois(origin, _state.value.selectedCategoryId)) {
                is AppResult.Success -> _state.update { it.copy(nearbyPois = r.data, isLoadingNearby = false) }
                is AppResult.Failure -> {
                    _state.update { it.copy(isLoadingNearby = false) }
                    showError(r.error)
                }
            }
        }
    }

    private suspend fun search(text: String, categoryId: Int?) {
        if (text.isEmpty()) {
            _state.update { it.copy(searchResults = null, isSearching = false) }
            return
        }
        _state.update { it.copy(isSearching = true) }
        when (val r = poiRepository.searchPois(text, categoryId, _state.value.userLocation)) {
            is AppResult.Success -> _state.update { it.copy(searchResults = r.data.withDistanceFrom(it.userLocation), isSearching = false) }
            is AppResult.Failure -> {
                _state.update { it.copy(isSearching = false) }
                showError(r.error)
            }
        }
    }

    private fun refreshLocation(centerCamera: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(isLocating = true) }
            val location = locationProvider.currentLocation()
            if (location == null) {
                _state.update { it.copy(isLocating = false, message = MapMessage.LocationUnavailable) }
                return@launch
            }
            val firstFix = _state.value.userLocation == null
            _state.update {
                it.copy(
                    isLocating = false,
                    userLocation = location,
                    listMode = if (firstFix) ListMode.Nearby else it.listMode,
                    areaPois = it.areaPois.withDistanceFrom(location),
                    selectedPoi = it.selectedPoi?.withDistanceFrom(location),
                )
            }
            if (centerCamera) {
                centeredOnUser = true
                cameraChannel.send(CameraCommand.MoveTo(location, zoom = USER_ZOOM))
            }
            loadNearby()
        }
    }

    private fun showError(error: AppError) {
        _state.update { it.copy(message = MapMessage.Error(error, retryable = error != AppError.NotConfigured)) }
    }

    private fun Poi?.refreshedFrom(list: List<Poi>): Poi? = this?.let { sel -> list.firstOrNull { it.id == sel.id } ?: sel }

    companion object {
        const val BOUNDS_DEBOUNCE_MS = 300L
        const val SEARCH_DEBOUNCE_MS = 350L
        const val USER_ZOOM = 13.0

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as SnapmapApp).container
                MapViewModel(container.poiRepository, container.categoryRepository, container.locationProvider, container.contentEvents.events)
            }
        }
    }
}
