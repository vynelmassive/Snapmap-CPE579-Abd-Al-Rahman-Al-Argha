package edu.just.snapmap.data.remote

import edu.just.snapmap.core.util.AppError
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.exception.SessionRequiredException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.NotFoundRestException
import io.github.jan.supabase.exceptions.UnauthorizedRestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.storage.StorageRestException
import java.io.IOException

fun Throwable.toAppError(): AppError = when (this) {
    is AuthWeakPasswordException -> AppError.WeakPassword
    is AuthRestException -> authErrorCodeToAppError(errorCode)
    is PostgrestRestException -> postgrestCodeToAppError(code, statusCode)
    is StorageRestException -> statusCodeToAppError(statusCode)
    is UnauthorizedRestException -> AppError.SessionExpired
    is NotFoundRestException -> AppError.NotFound
    is SessionRequiredException -> AppError.SessionExpired
    is HttpRequestException -> AppError.Network
    is IOException -> AppError.Network
    else -> AppError.Unknown
}

internal fun authErrorCodeToAppError(code: AuthErrorCode?): AppError = when (code) {
    AuthErrorCode.InvalidCredentials -> AppError.InvalidCredentials
    AuthErrorCode.EmailExists, AuthErrorCode.UserAlreadyExists -> AppError.EmailTaken
    AuthErrorCode.WeakPassword -> AppError.WeakPassword
    AuthErrorCode.EmailNotConfirmed -> AppError.EmailNotConfirmed
    AuthErrorCode.OverRequestRateLimit, AuthErrorCode.OverEmailSendRateLimit -> AppError.RateLimited
    AuthErrorCode.SessionNotFound -> AppError.SessionExpired
    else -> AppError.Unknown
}

internal fun postgrestCodeToAppError(code: String?, statusCode: Int): AppError = when {
    code == "42501" -> AppError.PermissionDenied
    code == "PGRST116" -> AppError.NotFound
    code == "PGRST301" || code == "PGRST303" -> AppError.SessionExpired
    code == "23503" -> AppError.NotFound
    else -> statusCodeToAppError(statusCode)
}

internal fun statusCodeToAppError(statusCode: Int): AppError = when (statusCode) {
    401 -> AppError.SessionExpired
    403 -> AppError.PermissionDenied
    404 -> AppError.NotFound
    413 -> AppError.FileTooLarge
    415 -> AppError.UnsupportedFile
    429 -> AppError.RateLimited
    else -> AppError.Unknown
}
