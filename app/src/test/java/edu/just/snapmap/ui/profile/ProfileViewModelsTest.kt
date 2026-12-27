package edu.just.snapmap.ui.profile

import edu.just.snapmap.R
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.data.repository.AuthState
import edu.just.snapmap.testing.FakeAuthRepository
import edu.just.snapmap.testing.FakePostRepository
import edu.just.snapmap.testing.FakeProfileRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.testPost
import edu.just.snapmap.testing.testProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val signedIn = FakeAuthRepository(AuthState.SignedIn("u1", "ana@example.com"))

    @Test fun `profile loads own profile and posts`() = runTest {
        val posts = FakePostRepository().apply { byUserResult = AppResult.Success(listOf(testPost("p1", "a", "b"), testPost("p2", "c"))) }
        val vm = ProfileViewModel(signedIn, FakeProfileRepository(), posts)
        vm.load()
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals("Ana", s.profile?.displayName)
        assertEquals(2, s.posts.size)
        assertEquals(3, s.photoCount)
        assertEquals(listOf("u1"), posts.byUserCalls)
        assertFalse(s.isLoading)
    }

    @Test fun `profile failure without content shows full error`() = runTest {
        val vm = ProfileViewModel(signedIn, FakeProfileRepository(AppResult.Failure(AppError.Network)), FakePostRepository())
        vm.load()
        advanceUntilIdle()
        assertEquals(AppError.Network, vm.state.value.error)
    }

    @Test fun `refresh failure keeps content and shows message`() = runTest {
        val profiles = FakeProfileRepository()
        val vm = ProfileViewModel(signedIn, profiles, FakePostRepository())
        vm.load()
        advanceUntilIdle()
        profiles.profileResult = AppResult.Failure(AppError.Network)
        vm.load(userRefresh = true)
        advanceUntilIdle()
        assertEquals("Ana", vm.state.value.profile?.displayName)
        assertEquals(AppError.Network, vm.state.value.message)
        assertNull(vm.state.value.error)
    }

    @Test fun `posts failure shows inline error only`() = runTest {
        val posts = FakePostRepository().apply { byUserResult = AppResult.Failure(AppError.Network) }
        val vm = ProfileViewModel(signedIn, FakeProfileRepository(), posts)
        vm.load()
        advanceUntilIdle()
        assertEquals(AppError.Network, vm.state.value.postsError)
        assertNull(vm.state.value.error)
    }

    @Test fun `guest gets session error`() = runTest {
        val vm = ProfileViewModel(FakeAuthRepository(), FakeProfileRepository(), FakePostRepository())
        vm.load()
        advanceUntilIdle()
        assertEquals(AppError.SessionExpired, vm.state.value.error)
    }

    @Test fun `edit prefills fields and saves name and bio`() = runTest {
        val profiles = FakeProfileRepository(AppResult.Success(testProfile(name = "Ana", onboarded = true).copy(bio = "Hi")))
        val vm = EditProfileViewModel(signedIn, profiles) { null }
        advanceUntilIdle()
        assertEquals("Ana", vm.state.value.displayName)
        assertEquals("Hi", vm.state.value.bio)
        vm.onDisplayNameChange("Ana L")
        vm.onBioChange("Photographer")
        vm.save()
        advanceUntilIdle()
        assertEquals(FakeProfileRepository.Update("u1", "Ana L", "Photographer", null).toString(), profiles.updates.single().toString())
        assertTrue(vm.state.value.saved)
    }

    @Test fun `edit uploads compressed avatar`() = runTest {
        val profiles = FakeProfileRepository()
        val jpeg = byteArrayOf(1, 2, 3)
        val vm = EditProfileViewModel(signedIn, profiles) { jpeg }
        advanceUntilIdle()
        vm.onAvatarPicked("content://media/picked/1")
        vm.save()
        advanceUntilIdle()
        assertArrayEquals(jpeg, profiles.updates.single().avatar)
    }

    @Test fun `unreadable avatar shows error and saves nothing`() = runTest {
        val profiles = FakeProfileRepository()
        val vm = EditProfileViewModel(signedIn, profiles) { null }
        advanceUntilIdle()
        vm.onAvatarPicked("content://media/picked/1")
        vm.save()
        advanceUntilIdle()
        assertEquals(AppError.UnsupportedFile, vm.state.value.error)
        assertTrue(profiles.updates.isEmpty())
        assertFalse(vm.state.value.saved)
    }

    @Test fun `blank name is rejected and bio is capped`() = runTest {
        val profiles = FakeProfileRepository()
        val vm = EditProfileViewModel(signedIn, profiles) { null }
        advanceUntilIdle()
        vm.onBioChange("x".repeat(400))
        assertEquals(EditProfileViewModel.MAX_BIO, vm.state.value.bio.length)
        vm.onDisplayNameChange(" ")
        vm.save()
        advanceUntilIdle()
        assertEquals(R.string.auth_error_name_required, vm.state.value.displayNameError)
        assertTrue(profiles.updates.isEmpty())
    }

    @Test fun `save failure keeps user on screen`() = runTest {
        val profiles = FakeProfileRepository().apply { updateResult = AppResult.Failure(AppError.PermissionDenied) }
        val vm = EditProfileViewModel(signedIn, profiles) { null }
        advanceUntilIdle()
        vm.save()
        advanceUntilIdle()
        assertEquals(AppError.PermissionDenied, vm.state.value.error)
        assertFalse(vm.state.value.saved)
    }
}
