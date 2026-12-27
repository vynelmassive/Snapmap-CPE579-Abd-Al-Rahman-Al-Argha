package edu.just.snapmap.data.repository

import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.core.util.map
import edu.just.snapmap.data.remote.SupabaseGateway
import edu.just.snapmap.data.remote.dto.ProfileDto
import edu.just.snapmap.data.remote.dto.toDomain
import edu.just.snapmap.domain.model.Profile
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val userId: String, val email: String?) : AuthState
}

interface AuthRepository {
    val authState: StateFlow<AuthState>

    suspend fun signIn(email: String, password: String): AppResult<Unit>

    suspend fun signUp(email: String, password: String, displayName: String): AppResult<Unit>

    suspend fun signOut(): AppResult<Unit>

    suspend fun myProfile(): AppResult<Profile>

    suspend fun completeOnboarding(displayName: String): AppResult<Unit>
}

val AuthRepository.isSignedIn: Boolean get() = authState.value is AuthState.SignedIn

class SupabaseAuthRepository(
    private val gateway: SupabaseGateway,
    scope: CoroutineScope,
) : AuthRepository {

    override val authState: StateFlow<AuthState> = gateway.client?.auth?.sessionStatus
        ?.map { status ->
            when (status) {
                is SessionStatus.Initializing -> AuthState.Loading
                is SessionStatus.Authenticated -> status.session.user
                    ?.let { AuthState.SignedIn(it.id, it.email) } ?: AuthState.Loading
                is SessionStatus.NotAuthenticated -> AuthState.SignedOut
                is SessionStatus.RefreshFailure -> gateway.client.auth.currentUserOrNull()
                    ?.let { AuthState.SignedIn(it.id, it.email) } ?: AuthState.SignedOut
            }
        }
        ?.stateIn(scope, SharingStarted.Eagerly, AuthState.Loading)
        ?: MutableStateFlow(AuthState.SignedOut)

    override suspend fun signIn(email: String, password: String): AppResult<Unit> = gateway.call {
        auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signUp(email: String, password: String, displayName: String): AppResult<Unit> = gateway.call {
        auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject { put("display_name", displayName.trim()) }
        }
        Unit
    }

    override suspend fun signOut(): AppResult<Unit> = gateway.call { auth.signOut() }

    override suspend fun myProfile(): AppResult<Profile> {
        val userId = (authState.value as? AuthState.SignedIn)?.userId
            ?: return AppResult.Failure(AppError.SessionExpired)
        return gateway.call {
            from("profiles").select { filter { eq("id", userId) } }.decodeSingle<ProfileDto>()
        }.map { it.toDomain() }
    }

    override suspend fun completeOnboarding(displayName: String): AppResult<Unit> {
        val userId = (authState.value as? AuthState.SignedIn)?.userId
            ?: return AppResult.Failure(AppError.SessionExpired)
        return gateway.call {
            from("profiles").update({
                set("display_name", displayName.trim())
                set("onboarded", true)
            }) { filter { eq("id", userId) } }
            Unit
        }
    }
}
