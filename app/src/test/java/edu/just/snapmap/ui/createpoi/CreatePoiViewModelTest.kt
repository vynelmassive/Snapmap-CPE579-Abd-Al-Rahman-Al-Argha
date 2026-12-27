package edu.just.snapmap.ui.createpoi

import edu.just.snapmap.R
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.testing.FakeCategoryRepository
import edu.just.snapmap.testing.FakePoiRepository
import edu.just.snapmap.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePoiViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val point = GeoPoint(37.42, -122.08)
    private val pois = FakePoiRepository()

    @Test fun `loads categories`() = runTest {
        val vm = CreatePoiViewModel(point, FakeCategoryRepository(), pois)
        advanceUntilIdle()
        assertEquals(2, vm.state.value.categories.size)
    }

    @Test fun `empty form shows errors and saves nothing`() = runTest {
        val vm = CreatePoiViewModel(point, FakeCategoryRepository(), pois)
        advanceUntilIdle()
        vm.save()
        assertEquals(R.string.create_poi_error_title_required, vm.state.value.titleError)
        assertEquals(R.string.create_poi_error_category, vm.state.value.categoryError)
        assertTrue(pois.createCalls.isEmpty())
    }

    @Test fun `title must be 3 characters after trimming`() = runTest {
        val vm = CreatePoiViewModel(point, FakeCategoryRepository(), pois)
        vm.onTitleChange("  ab  ")
        vm.onCategorySelected(1)
        vm.save()
        assertEquals(R.string.create_poi_error_title_short, vm.state.value.titleError)
        assertNull(vm.state.value.categoryError)
    }

    @Test fun `valid form creates place at the pinned point`() = runTest {
        val vm = CreatePoiViewModel(point, FakeCategoryRepository(), pois)
        vm.onTitleChange(" Hidden waterfall ")
        vm.onCategorySelected(1)
        vm.onDescriptionChange("Short walk from the parking lot")
        vm.save()
        advanceUntilIdle()
        assertEquals(
            FakePoiRepository.Create("Hidden waterfall", "Short walk from the parking lot", 1, point),
            pois.createCalls.single(),
        )
        assertEquals("new-poi", vm.state.value.createdPoiId)
    }

    @Test fun `server failure keeps the form`() = runTest {
        pois.createResult = AppResult.Failure(AppError.Network)
        val vm = CreatePoiViewModel(point, FakeCategoryRepository(), pois)
        vm.onTitleChange("Hidden waterfall")
        vm.onCategorySelected(1)
        vm.save()
        advanceUntilIdle()
        assertEquals(AppError.Network, vm.state.value.error)
        assertNull(vm.state.value.createdPoiId)
        assertEquals("Hidden waterfall", vm.state.value.title)
    }
}
