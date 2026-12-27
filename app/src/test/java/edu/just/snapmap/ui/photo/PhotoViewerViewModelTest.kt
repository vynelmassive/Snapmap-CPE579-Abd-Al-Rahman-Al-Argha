package edu.just.snapmap.ui.photo

import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.testing.FakePostRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.testPost
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoViewerViewModelTest {
    @get:Rule val mainRule = MainDispatcherRule()

    @Test
    fun usesCachedPosts_andFlattensPhotos() = runTest(mainRule.dispatcher) {
        val posts = FakePostRepository(AppResult.Success(listOf(testPost("p1", "a", "b", caption = "Hi"), testPost("p2", "c"))))
        val vm = PhotoViewerViewModel("poi", posts)
        advanceUntilIdle()
        assertEquals(listOf("a", "b", "c"), vm.state.value.gallery.map { it.photo.id })
        assertEquals("Hi", vm.state.value.gallery.first().post.caption)
        assertEquals(listOf("poi" to false), posts.calls)
    }

    @Test
    fun errorThenRetry() = runTest(mainRule.dispatcher) {
        val posts = FakePostRepository(AppResult.Failure(AppError.Network))
        val vm = PhotoViewerViewModel("poi", posts)
        advanceUntilIdle()
        assertEquals(AppError.Network, vm.state.value.error)

        posts.result = AppResult.Success(listOf(testPost("p", "a")))
        vm.load()
        advanceUntilIdle()
        assertEquals(null, vm.state.value.error)
        assertEquals(1, vm.state.value.gallery.size)
    }
}
