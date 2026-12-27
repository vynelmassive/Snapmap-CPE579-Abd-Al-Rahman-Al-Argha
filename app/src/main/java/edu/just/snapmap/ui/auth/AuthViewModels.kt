package edu.just.snapmap.ui.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthOutcome { Finished, NeedsOnboarding }

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    val isSubmitting: Boolean = false,
    val error: AppError? = null,
    val outcome: AuthOutcome? = null,
)

class LoginViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, emailError = null, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, passwordError = null, error = null) }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun submit() {
        val s = _state.value
        if (s.isSubmitting) return
        val emailError = AuthValidation.emailError(s.email)
        val passwordError = if (s.password.isEmpty()) AuthValidation.passwordError(s.password) else null
        if (emailError != null || passwordError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.signIn(s.email, s.password)) {
                is AppResult.Failure -> _state.update { it.copy(isSubmitting = false, error = result.error) }
                is AppResult.Success -> {
                    val outcome = auth.onboardingOutcome()
                    _state.update { it.copy(isSubmitting = false, outcome = outcome) }
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { LoginViewModel((this[APPLICATION_KEY] as SnapmapApp).container.authRepository) }
        }
    }
}

data class RegisterUiState(
    val displayName: String = "",
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    @StringRes val displayNameError: Int? = null,
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    @StringRes val confirmError: Int? = null,
    val isSubmitting: Boolean = false,
    val error: AppError? = null,
    val outcome: AuthOutcome? = null,
)

class RegisterViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()

    fun onDisplayNameChange(value: String) = _state.update { it.copy(displayName = value, displayNameError = null, error = null) }
    fun onEmailChange(value: String) = _state.update { it.copy(email = value, emailError = null, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, passwordError = null, error = null) }
    fun onConfirmChange(value: String) = _state.update { it.copy(confirm = value, confirmError = null, error = null) }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun submit() {
        val s = _state.value
        if (s.isSubmitting) return
        val errors = s.copy(
            displayNameError = AuthValidation.displayNameError(s.displayName),
            emailError = AuthValidation.emailError(s.email),
            passwordError = AuthValidation.passwordError(s.password),
            confirmError = AuthValidation.confirmError(s.password, s.confirm),
        )
        if (listOf(errors.displayNameError, errors.emailError, errors.passwordError, errors.confirmError).any { it != null }) {
            _state.value = errors
            return
        }
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.signUp(s.email, s.password, s.displayName)) {
                is AppResult.Failure -> _state.update { it.copy(isSubmitting = false, error = result.error) }
                is AppResult.Success -> _state.update { it.copy(isSubmitting = false, outcome = AuthOutcome.NeedsOnboarding) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { RegisterViewModel((this[APPLICATION_KEY] as SnapmapApp).container.authRepository) }
        }
    }
}

data class OnboardingUiState(
    val displayName: String = "",
    @StringRes val displayNameError: Int? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
    val done: Boolean = false,
)

class OnboardingViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = auth.myProfile()
            if (profile is AppResult.Success && _state.value.displayName.isEmpty()) {
                _state.update { it.copy(displayName = profile.data.displayName) }
            }
        }
    }

    fun onDisplayNameChange(value: String) = _state.update { it.copy(displayName = value, displayNameError = null, error = null) }
    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun finish() {
        val s = _state.value
        if (s.isSaving) return
        val nameError = AuthValidation.displayNameError(s.displayName)
        if (nameError != null) {
            _state.update { it.copy(displayNameError = nameError) }
            return
        }
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.completeOnboarding(s.displayName)) {
                is AppResult.Failure -> _state.update { it.copy(isSaving = false, error = result.error) }
                is AppResult.Success -> _state.update { it.copy(isSaving = false, done = true) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { OnboardingViewModel((this[APPLICATION_KEY] as SnapmapApp).container.authRepository) }
        }
    }
}

private suspend fun AuthRepository.onboardingOutcome(): AuthOutcome = when (val profile = myProfile()) {
    is AppResult.Success -> if (profile.data.onboarded) AuthOutcome.Finished else AuthOutcome.NeedsOnboarding
    is AppResult.Failure -> AuthOutcome.Finished
}
