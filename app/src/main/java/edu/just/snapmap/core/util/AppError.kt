package edu.just.snapmap.core.util

import androidx.annotation.StringRes
import edu.just.snapmap.R

sealed interface AppError {
    data object Network : AppError
    data object NotConfigured : AppError
    data object SessionExpired : AppError
    data object InvalidCredentials : AppError
    data object EmailTaken : AppError
    data object WeakPassword : AppError
    data object EmailNotConfirmed : AppError
    data object PermissionDenied : AppError
    data object NotFound : AppError
    data object FileTooLarge : AppError
    data object UnsupportedFile : AppError
    data object RateLimited : AppError
    data object Unknown : AppError
}

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.Network -> R.string.error_network
    AppError.NotConfigured -> R.string.error_not_configured
    AppError.SessionExpired -> R.string.error_session_expired
    AppError.InvalidCredentials -> R.string.error_invalid_credentials
    AppError.EmailTaken -> R.string.error_email_taken
    AppError.WeakPassword -> R.string.error_weak_password
    AppError.EmailNotConfirmed -> R.string.error_email_not_confirmed
    AppError.PermissionDenied -> R.string.error_permission_denied
    AppError.NotFound -> R.string.error_not_found
    AppError.FileTooLarge -> R.string.error_file_too_large
    AppError.UnsupportedFile -> R.string.error_unsupported_file
    AppError.RateLimited -> R.string.error_rate_limited
    AppError.Unknown -> R.string.error_unknown
}
