package edu.just.snapmap.data.remote

import edu.just.snapmap.core.util.AppError
import io.github.jan.supabase.auth.exception.AuthErrorCode
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorMappingTest {
    @Test
    fun ioException_isNetwork() {
        assertEquals(AppError.Network, IOException("timeout").toAppError())
    }

    @Test
    fun unknownException_isUnknown() {
        assertEquals(AppError.Unknown, IllegalStateException("boom").toAppError())
    }

    @Test
    fun authCodes_mapToFriendlyErrors() {
        assertEquals(AppError.InvalidCredentials, authErrorCodeToAppError(AuthErrorCode.InvalidCredentials))
        assertEquals(AppError.EmailTaken, authErrorCodeToAppError(AuthErrorCode.UserAlreadyExists))
        assertEquals(AppError.EmailTaken, authErrorCodeToAppError(AuthErrorCode.EmailExists))
        assertEquals(AppError.EmailNotConfirmed, authErrorCodeToAppError(AuthErrorCode.EmailNotConfirmed))
        assertEquals(AppError.RateLimited, authErrorCodeToAppError(AuthErrorCode.OverRequestRateLimit))
        assertEquals(AppError.Unknown, authErrorCodeToAppError(null))
    }

    @Test
    fun postgrestCodes_mapToFriendlyErrors() {
        assertEquals(AppError.PermissionDenied, postgrestCodeToAppError("42501", 403))
        assertEquals(AppError.NotFound, postgrestCodeToAppError("PGRST116", 406))
        assertEquals(AppError.SessionExpired, postgrestCodeToAppError("PGRST301", 401))
        assertEquals(AppError.Unknown, postgrestCodeToAppError("XX000", 500))
    }

    @Test
    fun statusCodes_mapToFriendlyErrors() {
        assertEquals(AppError.FileTooLarge, statusCodeToAppError(413))
        assertEquals(AppError.RateLimited, statusCodeToAppError(429))
        assertEquals(AppError.Unknown, statusCodeToAppError(500))
    }
}
