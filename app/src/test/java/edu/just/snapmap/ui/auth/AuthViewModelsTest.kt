package edu.just.snapmap.ui.auth

import edu.just.snapmap.R
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.testing.FakeAuthRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.testProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun `login with empty fields shows errors and does not call server`() = runTest {
        val auth = FakeAuthRepository()
        val vm = LoginViewModel(auth)
        vm.submit()
        advanceUntilIdle()
        assertEquals(R.string.auth_error_email_required, vm.state.value.emailError)
        assertEquals(R.string.auth_error_password_required, vm.state.value.passwordError)
        assertTrue(auth.signInCalls.isEmpty())
    }

    @Test fun `login success for onboarded account finishes`() = runTest {
        val auth = FakeAuthRepository()
        val vm = LoginViewModel(auth)
        vm.onEmailChange(" ana@example.com ")
        vm.onPasswordChange("secret123")
        vm.submit()
        advanceUntilIdle()
        assertEquals(AuthOutcome.Finished, vm.state.value.outcome)
        assertFalse(vm.state.value.isSubmitting)
    }

    @Test fun `login success for new account goes to onboarding`() = runTest {
        val auth = FakeAuthRepository().apply { profileResult = AppResult.Success(testProfile(onboarded = false)) }
        val vm = LoginViewModel(auth)
        vm.onEmailChange("ana@example.com")
        vm.onPasswordChange("secret123")
        vm.submit()
        advanceUntilIdle()
        assertEquals(AuthOutcome.NeedsOnboarding, vm.state.value.outcome)
    }

    @Test fun `login failure shows error and keeps user on screen`() = runTest {
        val auth = FakeAuthRepository().apply { signInResult = AppResult.Failure(AppError.InvalidCredentials) }
        val vm = LoginViewModel(auth)
        vm.onEmailChange("ana@example.com")
        vm.onPasswordChange("wrongpass")
        vm.submit()
        advanceUntilIdle()
        assertEquals(AppError.InvalidCredentials, vm.state.value.error)
        assertNull(vm.state.value.outcome)
        vm.onPasswordChange("x")
        assertNull("typing clears the error", vm.state.value.error)
    }

    @Test fun `register validates every field`() = runTest {
        val auth = FakeAuthRepository()
        val vm = RegisterViewModel(auth)
        vm.onEmailChange("not-an-email")
        vm.onPasswordChange("short")
        vm.onConfirmChange("different")
        vm.submit()
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals(R.string.auth_error_name_required, s.displayNameError)
        assertEquals(R.string.auth_error_email_invalid, s.emailError)
        assertEquals(R.string.auth_error_password_short, s.passwordError)
        assertEquals(R.string.auth_error_password_mismatch, s.confirmError)
        assertTrue(auth.signUpCalls.isEmpty())
    }

    @Test fun `register success always goes to onboarding`() = runTest {
        val auth = FakeAuthRepository()
        val vm = RegisterViewModel(auth)
        vm.onDisplayNameChange("Ana")
        vm.onEmailChange("ana@example.com")
        vm.onPasswordChange("secret123")
        vm.onConfirmChange("secret123")
        vm.submit()
        advanceUntilIdle()
        assertEquals(AuthOutcome.NeedsOnboarding, vm.state.value.outcome)
        assertEquals(Triple("ana@example.com", "secret123", "Ana"), auth.signUpCalls.single())
    }

    @Test fun `register with taken email shows error`() = runTest {
        val auth = FakeAuthRepository().apply { signUpResult = AppResult.Failure(AppError.EmailTaken) }
        val vm = RegisterViewModel(auth)
        vm.onDisplayNameChange("Ana")
        vm.onEmailChange("ana@example.com")
        vm.onPasswordChange("secret123")
        vm.onConfirmChange("secret123")
        vm.submit()
        advanceUntilIdle()
        assertEquals(AppError.EmailTaken, vm.state.value.error)
        assertNull(vm.state.value.outcome)
    }

    @Test fun `onboarding prefills name and saves it`() = runTest {
        val auth = FakeAuthRepository().apply { profileResult = AppResult.Success(testProfile(name = "ana", onboarded = false)) }
        val vm = OnboardingViewModel(auth)
        advanceUntilIdle()
        assertEquals("ana", vm.state.value.displayName)
        vm.onDisplayNameChange("Ana Lopez")
        vm.finish()
        advanceUntilIdle()
        assertEquals(listOf("Ana Lopez"), auth.onboardingCalls)
        assertTrue(vm.state.value.done)
    }

    @Test fun `onboarding rejects blank name`() = runTest {
        val auth = FakeAuthRepository()
        val vm = OnboardingViewModel(auth)
        advanceUntilIdle()
        vm.onDisplayNameChange("   ")
        vm.finish()
        advanceUntilIdle()
        assertEquals(R.string.auth_error_name_required, vm.state.value.displayNameError)
        assertTrue(auth.onboardingCalls.isEmpty())
    }
}
