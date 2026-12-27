package edu.just.snapmap.ui.map

import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.testing.FakeCategoryRepository
import edu.just.snapmap.testing.FakeLocationProvider
import edu.just.snapmap.testing.FakePoiRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.networkFailure
import edu.just.snapmap.testing.testPoi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {
    @get:Rule val mainRule = MainDispatcherRule()

    private val pois = FakePoiRepository()
    private val categories = FakeCategoryRepository()
    private val location = FakeLocationProvider()
    private val bounds = MapBounds(37.0, -123.0, 38.0, -122.0)
    private val camera = CameraSnapshot(37.5, -122.5, 10.0)

    private fun viewModel() = MapViewModel(pois, categories, location)

    @Test
    fun loadsCategoriesOnStart() = runTest(mainRule.dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(listOf("Nature", "Urban"), vm.state.value.categories.map { it.name })
    }

    @Test
    fun cameraIdle_isDebounced_andOnlyLastBoundsAreLoaded() = runTest(mainRule.dispatcher) {
        pois.areaResult = AppResult.Success(listOf(testPoi("a")))
        val vm = viewModel()
        vm.onCameraIdle(MapBounds(0.0, 0.0, 1.0, 1.0), camera)
        advanceTimeBy(100)
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()

        assertEquals(listOf(bounds to null), pois.areaCalls)
        assertEquals(listOf("a"), vm.state.value.markers.map { it.id })
        assertEquals(listOf("a"), vm.state.value.listItems.map { it.id })
        assertEquals(camera, vm.lastCamera)
    }

    @Test
    fun grantingLocation_switchesListToNearby_andCentersCamera() = runTest(mainRule.dispatcher) {
        val here = GeoPoint(37.44, -122.14)
        location.permission = true
        location.location = here
        pois.areaResult = AppResult.Success(listOf(testPoi("area")))
        pois.nearbyResult = AppResult.Success(listOf(testPoi("near", distance = 120.0)))
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)

        vm.onLocationPermissionResult(true)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(here, s.userLocation)
        assertEquals(ListMode.Nearby, s.listMode)
        assertEquals(listOf("near"), s.listItems.map { it.id })
        assertEquals(listOf("area"), s.markers.map { it.id })
        assertEquals(here, pois.nearbyCalls.single().first)
    }

    @Test
    fun areaPoisGetDistance_onceLocationIsKnown() = runTest(mainRule.dispatcher) {
        location.permission = true
        location.location = GeoPoint(37.4275, -122.1697)
        pois.areaResult = AppResult.Success(listOf(testPoi("tower", lat = 37.4276, lng = -122.1665)))
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()
        assertNull(vm.state.value.areaPois.single().distanceMeters)

        vm.onLocationPermissionResult(true)
        advanceUntilIdle()
        assertEquals(283.452, vm.state.value.areaPois.single().distanceMeters!!, 0.01)
    }

    @Test
    fun locationUnavailable_showsMessage_andKeepsAreaMode() = runTest(mainRule.dispatcher) {
        location.permission = true
        location.location = null
        val vm = viewModel()
        vm.onLocationPermissionResult(true)
        advanceUntilIdle()
        assertEquals(MapMessage.LocationUnavailable, vm.state.value.message)
        assertEquals(ListMode.Area, vm.state.value.listMode)
    }

    @Test
    fun search_replacesListAndMarkers_andClearingRestoresArea() = runTest(mainRule.dispatcher) {
        pois.areaResult = AppResult.Success(listOf(testPoi("area")))
        pois.searchResult = AppResult.Success(listOf(testPoi("hit", title = "Golden Gate")))
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()

        vm.onQueryChange("gol")
        vm.onQueryChange("golden")
        advanceUntilIdle()
        assertEquals(listOf("golden" to null), pois.searchCalls)
        assertEquals(listOf("hit"), vm.state.value.listItems.map { it.id })
        assertEquals(listOf("hit"), vm.state.value.markers.map { it.id })

        vm.onClearSearch()
        advanceUntilIdle()
        assertNull(vm.state.value.searchResults)
        assertEquals(listOf("area"), vm.state.value.markers.map { it.id })
    }

    @Test
    fun categoryFilter_isPassedToAreaAndSearchQueries() = runTest(mainRule.dispatcher) {
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()
        vm.onCategorySelected(2)
        vm.onQueryChange("beach")
        advanceUntilIdle()
        assertEquals(2, pois.areaCalls.last().second)
        assertEquals("beach" to 2, pois.searchCalls.last())
    }

    @Test
    fun areaFailure_keepsOldMarkers_andShowsRetryableError() = runTest(mainRule.dispatcher) {
        pois.areaResult = AppResult.Success(listOf(testPoi("old")))
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()

        pois.areaResult = networkFailure
        vm.onCameraIdle(MapBounds(10.0, 10.0, 11.0, 11.0), camera)
        advanceUntilIdle()

        assertEquals(listOf("old"), vm.state.value.markers.map { it.id })
        assertEquals(MapMessage.Error(AppError.Network, retryable = true), vm.state.value.message)
    }

    @Test
    fun notConfigured_isNotRetryable() = runTest(mainRule.dispatcher) {
        pois.areaResult = AppResult.Failure(AppError.NotConfigured)
        val vm = viewModel()
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()
        assertEquals(MapMessage.Error(AppError.NotConfigured, retryable = false), vm.state.value.message)
    }

    @Test
    fun selectingFromList_selectsPoi_andMovesCamera() = runTest(mainRule.dispatcher) {
        val poi = testPoi("x", lat = 37.8, lng = -122.4)
        val vm = viewModel()
        val commands = mutableListOf<CameraCommand>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.cameraCommands.collect { commands += it } }
        vm.onPoiChosenFromList(poi)
        runCurrent()
        assertEquals(poi, vm.state.value.selectedPoi)
        assertTrue(commands.single() is CameraCommand.MoveTo)

        vm.onSelectionCleared()
        assertNull(vm.state.value.selectedPoi)
    }

    @Test
    fun createdPoi_isReloadedSelectedAndCentred() = runTest(mainRule.dispatcher) {
        val events = edu.just.snapmap.data.repository.ContentEvents()
        val created = testPoi("new", lat = 37.7, lng = -122.4)
        pois.byIdResult = AppResult.Success(created)
        val vm = MapViewModel(pois, categories, location, events.events)
        vm.onCameraIdle(bounds, camera)
        advanceUntilIdle()
        val commands = mutableListOf<CameraCommand>()
        val collector = launch { vm.cameraCommands.collect { commands += it } }
        val areaCallsBefore = pois.areaCalls.size

        events.emit(edu.just.snapmap.data.repository.ContentEvent.PoiCreated("new"))
        advanceUntilIdle()

        assertTrue("map reloads its markers", pois.areaCalls.size > areaCallsBefore)
        assertEquals("new", vm.state.value.selectedPoi?.id)
        assertEquals(CameraCommand.MoveTo(created.location, 15.0), commands.last())
        collector.cancel()
    }
}
