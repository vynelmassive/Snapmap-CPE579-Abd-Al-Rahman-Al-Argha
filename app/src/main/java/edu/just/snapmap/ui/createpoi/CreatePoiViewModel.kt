package edu.just.snapmap.ui.createpoi

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.R
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.CategoryRepository
import edu.just.snapmap.data.repository.PoiRepository
import edu.just.snapmap.domain.model.Category
import edu.just.snapmap.domain.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatePoiUiState(
    val location: GeoPoint,
    val title: String = "",
    val description: String = "",
    val categories: List<Category> = emptyList(),
    val categoryId: Int? = null,
    val categoriesError: AppError? = null,
    @StringRes val titleError: Int? = null,
    @StringRes val categoryError: Int? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
    val createdPoiId: String? = null,
)

class CreatePoiViewModel(
    location: GeoPoint,
    private val categoryRepository: CategoryRepository,
    private val poiRepository: PoiRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CreatePoiUiState(location = location))
    val state: StateFlow<CreatePoiUiState> = _state.asStateFlow()

    init { loadCategories() }

    fun loadCategories() {
        viewModelScope.launch {
            when (val result = categoryRepository.categories()) {
                is AppResult.Success -> _state.update { it.copy(categories = result.data, categoriesError = null) }
                is AppResult.Failure -> _state.update { it.copy(categoriesError = result.error) }
            }
        }
    }

    fun onTitleChange(value: String) = _state.update { it.copy(title = value, titleError = null) }
    fun onDescriptionChange(value: String) = _state.update { it.copy(description = value.take(MAX_DESCRIPTION)) }
    fun onCategorySelected(id: Int) = _state.update { it.copy(categoryId = id, categoryError = null) }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun save() {
        val s = _state.value
        if (s.isSaving || s.createdPoiId != null) return
        val title = s.title.trim()
        val titleError = when {
            title.isEmpty() -> R.string.create_poi_error_title_required
            title.length < MIN_TITLE -> R.string.create_poi_error_title_short
            title.length > MAX_TITLE -> R.string.create_poi_error_title_long
            else -> null
        }
        val categoryError = if (s.categoryId == null) R.string.create_poi_error_category else null
        if (titleError != null || categoryError != null) {
            _state.update { it.copy(titleError = titleError, categoryError = categoryError) }
            return
        }
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            when (val result = poiRepository.createPoi(title, s.description, s.categoryId!!, s.location)) {
                is AppResult.Success -> _state.update { it.copy(isSaving = false, createdPoiId = result.data) }
                is AppResult.Failure -> _state.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    companion object {
        const val MIN_TITLE = 3
        const val MAX_TITLE = 80
        const val MAX_DESCRIPTION = 1000

        fun factory(location: GeoPoint): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as SnapmapApp).container
                CreatePoiViewModel(location, c.categoryRepository, c.poiRepository)
            }
        }
    }
}
