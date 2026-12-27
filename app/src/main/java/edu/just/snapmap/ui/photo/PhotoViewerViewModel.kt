package edu.just.snapmap.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.domain.model.GalleryPhoto
import edu.just.snapmap.domain.model.toGallery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PhotoViewerUiState(
    val gallery: List<GalleryPhoto> = emptyList(),
    val isLoading: Boolean = true,
    val error: AppError? = null,
)

class PhotoViewerViewModel(
    private val poiId: String,
    private val postRepository: PostRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PhotoViewerUiState())
    val state: StateFlow<PhotoViewerUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            _state.value = when (val r = postRepository.postsForPoi(poiId, forceRefresh = false)) {
                is AppResult.Success -> PhotoViewerUiState(gallery = r.data.toGallery(), isLoading = false)
                is AppResult.Failure -> PhotoViewerUiState(isLoading = false, error = r.error)
            }
        }
    }

    companion object {
        fun factory(poiId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PhotoViewerViewModel(poiId, (this[APPLICATION_KEY] as SnapmapApp).container.postRepository)
            }
        }
    }
}
