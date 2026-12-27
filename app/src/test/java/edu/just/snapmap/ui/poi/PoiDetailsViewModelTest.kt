package edu.just.snapmap.ui.poi

import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.testing.FakeLocationProvider
import edu.just.snapmap.testing.FakePoiRepository
import edu.just.snapmap.testing.FakePostRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.testPoi
import edu.just.snapmap.testing.testPost
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PoiDetailsViewModelTest {
    @get:Rule val mainRule = MainDispatcherRule()

    private val pois = FakePoiRepository()
    private val posts = FakePostRepository()
    private val location = FakeLocationProvider()

    private fun viewModel() = PoiDetailsViewModel("poi", pois, posts, location)

    @Test
    fun loadsPoiAndGallery_newestPostFirst_photosInOrder() = runTest(mainRule.dispatcher) {
        pois.byIdResult = AppResult.Success(testPoi("poi", title = "Coit Tower"))
        posts.result = AppResult.Success(listOf(testPost("new", "a", "b"), testPost("old", "c")))
        val vm = viewModel()
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals("Coit Tower", s.poi?.title)
        assertEquals(listOf("a", "b", "c"), s.gallery.map { it.photo.id })
        assertEquals(listOf("new", "new", "old"), s.gallery.map { it.post.id })
        assertFalse(s.isLoading)
        assertEquals(listOf("poi" to true), posts.calls)
    }

    @Test
    fun showsPoiKnownFromMapImmediately_thenFreshData() = runTest(mainRule.dispatcher) {
        pois.cached = testPoi("poi", title = "Old title")
        pois.byIdResult = AppResult.Success(testPoi("poi", title = "New title"))
        val vm = viewModel()
        assertEquals("Old title", vm.state.value.poi?.title)
        assertEquals(true, vm.state.value.isLoading)
        advanceUntilIdle()
        assertEquals("New title", vm.state.value.poi?.title)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun missingPoi_showsFullScreenError() = runTest(mainRule.dispatcher) {
        pois.byIdResult = AppResult.Failure(AppError.NotFound)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(AppError.NotFound, vm.state.value.error)
        assertNull(vm.state.value.poi)
    }

    @Test
    fun photosFailing_keepsPoi_andShowsInlineError() = runTest(mainRule.dispatcher) {
        pois.byIdResult = AppResult.Success(testPoi("poi"))
        posts.result = AppResult.Failure(AppError.Network)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("poi", vm.state.value.poi?.id)
        assertEquals(AppError.Network, vm.state.value.photosError)
        assertNull(vm.state.value.error)
    }

    @Test
    fun failedRefresh_keepsContent_andShowsMessage() = runTest(mainRule.dispatcher) {
        pois.byIdResult = AppResult.Success(testPoi("poi"))
        posts.result = AppResult.Success(listOf(testPost("p", "a")))
        val vm = viewModel()
        advanceUntilIdle()

        pois.byIdResult = AppResult.Failure(AppError.Network)
        vm.refresh()
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals("poi", s.poi?.id)
        assertEquals(listOf("a"), s.gallery.map { it.photo.id })
        assertEquals(AppError.Network, s.message)
        assertFalse(s.isRefreshing)
        vm.onMessageShown()
        assertNull(vm.state.value.message)
    }

    @Test
    fun distanceIsAdded_whenLocationIsAllowed() = runTest(mainRule.dispatcher) {
        location.permission = true
        location.location = GeoPoint(37.4275, -122.1697)
        pois.byIdResult = AppResult.Success(testPoi("poi", lat = 37.4276, lng = -122.1665))
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(283.452, vm.state.value.poi!!.distanceMeters!!, 0.01)
    }
}
