package edu.just.snapmap.ui.upload

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.R
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.image.CompressedImage
import edu.just.snapmap.core.image.ImageCompressor
import edu.just.snapmap.core.location.LocationProvider
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.PoiRepository
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.domain.model.Poi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UploadProgress(val preparing: Boolean, val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
}

data class UploadPostUiState(
    val place: Poi? = null,
    val placeLocked: Boolean = false,
    val isLoadingPlace: Boolean = false,
    val placeQuery: String = "",
    val placeResults: List<Poi> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val placesError: AppError? = null,
    val photos: List<String> = emptyList(),
    val caption: String = "",
    @StringRes val placeError: Int? = null,
    @StringRes val photosError: Int? = null,
    @StringRes val notice: Int? = null,
    val progress: UploadProgress? = null,
    val error: AppError? = null,
    val createdPostId: String? = null,
) {
    val isUploading: Boolean get() = progress != null
    val canAddPhotos: Boolean get() = photos.size < UploadPostViewModel.MAX_PHOTOS && !isUploading
}

@OptIn(FlowPreview::class)
class UploadPostViewModel(
    initialPoiId: String?,
    private val poiRepository: PoiRepository,
    private val postRepository: PostRepository,
    private val locationProvider: LocationProvider,
    private val compress: suspend (uri: String) -> CompressedImage?,
) : ViewModel() {
    private val _state = MutableStateFlow(UploadPostUiState(placeLocked = initialPoiId != null))
    val state: StateFlow<UploadPostUiState> = _state.asStateFlow()

    private val placeQuery = MutableStateFlow("")
    private var uploadJob: Job? = null

    init {
        if (initialPoiId != null) loadPlace(initialPoiId) else loadNearbyPlaces()
        viewModelScope.launch {
            placeQuery.drop(1).debounce(SEARCH_DEBOUNCE_MS).distinctUntilChanged().collect { q ->
                if (q.isBlank()) loadNearbyPlaces() else searchPlaces(q.trim())
            }
        }
    }

    private fun loadPlace(poiId: String) {
        poiRepository.cachedPoi(poiId)?.let { cached -> return _state.update { it.copy(place = cached) } }
        _state.update { it.copy(isLoadingPlace = true) }
        viewModelScope.launch {
            when (val result = poiRepository.poiById(poiId)) {
                is AppResult.Success -> _state.update { it.copy(place = result.data, isLoadingPlace = false) }
                is AppResult.Failure -> _state.update { it.copy(isLoadingPlace = false, error = result.error) }
            }
        }
    }

    private fun loadNearbyPlaces() {
        if (!locationProvider.hasPermission()) {
            return _state.update { it.copy(placeResults = emptyList(), isSearchingPlaces = false) }
        }
        _state.update { it.copy(isSearchingPlaces = true, placesError = null) }
        viewModelScope.launch {
            val here = locationProvider.currentLocation()
            if (here == null) return@launch _state.update { it.copy(placeResults = emptyList(), isSearchingPlaces = false) }
            val result = poiRepository.nearbyPois(here)
            if (_state.value.placeQuery.isNotBlank()) return@launch
            applyPlaceResults(result)
        }
    }

    private suspend fun searchPlaces(query: String) {
        _state.update { it.copy(isSearchingPlaces = true, placesError = null) }
        applyPlaceResults(poiRepository.searchPois(query))
    }

    private fun applyPlaceResults(result: AppResult<List<Poi>>) = _state.update {
        when (result) {
            is AppResult.Success -> it.copy(placeResults = result.data.take(MAX_PLACE_RESULTS), isSearchingPlaces = false)
            is AppResult.Failure -> it.copy(placesError = result.error, isSearchingPlaces = false)
        }
    }

    fun onPlaceQueryChange(value: String) {
        _state.update { it.copy(placeQuery = value) }
        placeQuery.value = value
    }

    fun onPlaceChosen(poi: Poi) = _state.update { it.copy(place = poi, placeError = null) }

    fun onChangePlace() {
        if (!_state.value.placeLocked && !_state.value.isUploading) _state.update { it.copy(place = null) }
    }

    fun onPhotosPicked(uris: List<String>) {
        if (uris.isEmpty()) return
        _state.update { s ->
            val merged = (s.photos + uris).distinct()
            val kept = merged.take(MAX_PHOTOS)
            s.copy(
                photos = kept,
                photosError = null,
                notice = if (merged.size > kept.size) R.string.upload_notice_limit else s.notice,
            )
        }
    }

    fun onRemovePhoto(uri: String) {
        if (!_state.value.isUploading) _state.update { it.copy(photos = it.photos - uri) }
    }

    fun onCaptionChange(value: String) = _state.update { it.copy(caption = value.take(MAX_CAPTION)) }
    fun onNoticeShown() = _state.update { it.copy(notice = null) }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun submit() {
        val s = _state.value
        if (s.isUploading || s.createdPostId != null) return
        val placeError = if (s.place == null) R.string.upload_error_place else null
        val photosError = if (s.photos.isEmpty()) R.string.upload_error_no_photos else null
        if (placeError != null || photosError != null) {
            return _state.update { it.copy(placeError = placeError, photosError = photosError) }
        }
        val place = s.place!!
        uploadJob = viewModelScope.launch {
            val total = s.photos.size
            val prepared = ArrayList<CompressedImage>(total)
            for ((index, uri) in s.photos.withIndex()) {
                _state.update { it.copy(progress = UploadProgress(preparing = true, done = index, total = total), error = null) }
                val image = compress(uri)
                    ?: return@launch _state.update { it.copy(progress = null, error = AppError.UnsupportedFile) }
                if (image.bytes.size > MAX_UPLOAD_BYTES) {
                    return@launch _state.update { it.copy(progress = null, error = AppError.FileTooLarge) }
                }
                prepared += image
            }
            val result = postRepository.createPost(place.id, s.caption, prepared) { done, all ->
                _state.update { it.copy(progress = UploadProgress(preparing = false, done = done, total = all)) }
            }
            when (result) {
                is AppResult.Success -> _state.update { it.copy(progress = null, createdPostId = result.data) }
                is AppResult.Failure -> _state.update { it.copy(progress = null, error = result.error) }
            }
        }
    }

    companion object {
        const val MAX_PHOTOS = 10
        const val MAX_CAPTION = 500
        const val MAX_SIDE_PX = 2048
        const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024
        const val MAX_PLACE_RESULTS = 20
        const val SEARCH_DEBOUNCE_MS = 350L

        fun factory(poiId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SnapmapApp
                val c = app.container
                UploadPostViewModel(poiId, c.poiRepository, c.postRepository, c.locationProvider) { uri ->
                    ImageCompressor.compress(app, Uri.parse(uri), maxSide = MAX_SIDE_PX)
                }
            }
        }
    }
}
