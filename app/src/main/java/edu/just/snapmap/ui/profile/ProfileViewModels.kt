package edu.just.snapmap.ui.profile

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.image.ImageCompressor
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.AuthRepository
import edu.just.snapmap.data.repository.AuthState
import edu.just.snapmap.data.repository.PostRepository
import edu.just.snapmap.data.repository.ProfileRepository
import edu.just.snapmap.domain.model.Post
import edu.just.snapmap.domain.model.Profile
import edu.just.snapmap.ui.auth.AuthValidation
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val profile: Profile? = null,
    val posts: List<Post> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val postsError: AppError? = null,
    val message: AppError? = null,
) {
    val photoCount: Int get() = posts.sumOf { it.photos.size }
}

class ProfileViewModel(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val posts: PostRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    fun load(userRefresh: Boolean = false) {
        if (loadJob?.isActive == true) return
        val userId = (auth.authState.value as? AuthState.SignedIn)?.userId ?: run {
            _state.update { it.copy(isLoading = false, error = AppError.SessionExpired) }
            return
        }
        _state.update { it.copy(isLoading = it.profile == null, isRefreshing = userRefresh, error = null) }
        loadJob = viewModelScope.launch {
            val profileCall = async { profiles.profile(userId) }
            val postsCall = async { posts.postsByUser(userId) }
            val profile = profileCall.await()
            val userPosts = postsCall.await()
            _state.update { s ->
                val hadContent = s.profile != null
                var next = s.copy(isLoading = false, isRefreshing = false)
                next = when (profile) {
                    is AppResult.Success -> next.copy(profile = profile.data)
                    is AppResult.Failure -> if (hadContent) next.copy(message = profile.error) else next.copy(error = profile.error)
                }
                when (userPosts) {
                    is AppResult.Success -> next.copy(posts = userPosts.data, postsError = null)
                    is AppResult.Failure -> if (hadContent && s.postsError == null) next.copy(message = userPosts.error)
                    else next.copy(postsError = userPosts.error)
                }
            }
        }
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as SnapmapApp).container
                ProfileViewModel(c.authRepository, c.profileRepository, c.postRepository)
            }
        }
    }
}

data class EditProfileUiState(
    val isLoading: Boolean = true,
    val loadError: AppError? = null,
    val currentAvatarUrl: String? = null,
    val newAvatar: String? = null,
    val displayName: String = "",
    val bio: String = "",
    @StringRes val displayNameError: Int? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
    val saved: Boolean = false,
) {
    val canSave: Boolean get() = !isLoading && loadError == null && !isSaving
}

class EditProfileViewModel(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val compressAvatar: suspend (uri: String) -> ByteArray?,
) : ViewModel() {
    private val _state = MutableStateFlow(EditProfileUiState())
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()

    private val userId: String? get() = (auth.authState.value as? AuthState.SignedIn)?.userId

    init { load() }

    fun load() {
        val id = userId ?: return _state.update { it.copy(isLoading = false, loadError = AppError.SessionExpired) }
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            when (val result = profiles.profile(id)) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        isLoading = false,
                        currentAvatarUrl = result.data.avatarUrl,
                        displayName = result.data.displayName,
                        bio = result.data.bio.orEmpty(),
                    )
                }
                is AppResult.Failure -> _state.update { it.copy(isLoading = false, loadError = result.error) }
            }
        }
    }

    fun onDisplayNameChange(value: String) = _state.update { it.copy(displayName = value, displayNameError = null) }
    fun onBioChange(value: String) = _state.update { it.copy(bio = value.take(MAX_BIO)) }
    fun onAvatarPicked(uri: String?) { if (uri != null) _state.update { it.copy(newAvatar = uri) } }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        val id = userId ?: return _state.update { it.copy(error = AppError.SessionExpired) }
        val nameError = AuthValidation.displayNameError(s.displayName)
        if (nameError != null) return _state.update { it.copy(displayNameError = nameError) }
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val avatarBytes = s.newAvatar?.let { uri ->
                compressAvatar(uri) ?: return@launch _state.update { it.copy(isSaving = false, error = AppError.UnsupportedFile) }
            }
            when (val result = profiles.updateProfile(id, s.displayName, s.bio, avatarBytes)) {
                is AppResult.Success -> _state.update { it.copy(isSaving = false, saved = true) }
                is AppResult.Failure -> _state.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    companion object {
        const val MAX_BIO = 300
        const val AVATAR_SIZE_PX = 512

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SnapmapApp
                val c = app.container
                EditProfileViewModel(c.authRepository, c.profileRepository) { uri ->
                    ImageCompressor.compress(app, Uri.parse(uri), maxSide = AVATAR_SIZE_PX, squareCrop = true)?.bytes
                }
            }
        }
    }
}
