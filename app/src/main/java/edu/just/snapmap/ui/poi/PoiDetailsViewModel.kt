package edu.just.snapmap.ui.poi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.location.LocationProvider
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.ContentEvent
import edu.just.snapmap.data.repository.PoiRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.domain.model.GalleryPhoto
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.Poi
import edu.just.snapmap.domain.model.toGallery
import edu.just.snapmap.domain.model.withDistanceFrom
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PoiDetailsUiState(
    val poi: Poi? = null,
    val gallery: List<GalleryPhoto> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val photosError: AppError? = null,
    val message: AppError? = null,
)

class PoiDetailsViewModel(
    private val poiId: String,
    private val poiRepository: PoiRepository,
    private val postRepository: PostRepository,
    private val locationProvider: LocationProvider,
    contentEvents: Flow<ContentEvent> = emptyFlow(),
) : ViewModel() {

    private val _state = MutableStateFlow(PoiDetailsUiState(poi = poiRepository.cachedPoi(poiId)))
    val state: StateFlow<PoiDetailsUiState> = _state.asStateFlow()

    private var userLocation: GeoPoint? = null

    init {
        load(showSpinner = true)
        loadDistance()
        viewModelScope.launch {
            contentEvents.collect { if (it is ContentEvent.PostCreated && it.poiId == poiId) refresh() }
        }
    }

    fun retry() = load(showSpinner = true)

    fun refresh() = load(showSpinner = false)

    fun onMessageShown() = _state.update { it.copy(message = null) }

    private fun load(showSpinner: Boolean) {
        viewModelScope.launch {
            _state.update {
                if (showSpinner) it.copy(isLoading = true, error = null) else it.copy(isRefreshing = true)
            }
            val poiCall = async { poiRepository.poiById(poiId) }
            val postsCall = async { postRepository.postsForPoi(poiId, forceRefresh = true) }
            val poiResult = poiCall.await()
            val postsResult = postsCall.await()

            _state.update { s ->
                when (poiResult) {
                    is AppResult.Failure ->
                        if (s.poi == null) s.copy(isLoading = false, isRefreshing = false, error = poiResult.error)
                        else s.copy(isLoading = false, isRefreshing = false, message = poiResult.error)
                    is AppResult.Success -> s.copy(
                        poi = poiResult.data.withDistanceFrom(userLocation),
                        gallery = (postsResult as? AppResult.Success)?.data?.toGallery() ?: s.gallery,
                        photosError = (postsResult as? AppResult.Failure)?.error,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
            }
        }
    }

    private fun loadDistance() {
        if (!locationProvider.hasPermission()) return
        viewModelScope.launch {
            val here = locationProvider.currentLocation() ?: return@launch
            userLocation = here
            _state.update { it.copy(poi = it.poi?.withDistanceFrom(here)) }
        }
    }

    companion object {
        fun factory(poiId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as SnapmapApp).container
                PoiDetailsViewModel(poiId, container.poiRepository, container.postRepository, container.locationProvider, container.contentEvents.events)
            }
        }
    }
}
