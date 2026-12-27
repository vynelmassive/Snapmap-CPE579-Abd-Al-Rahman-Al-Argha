package edu.just.snapmap.ui.upload

import edu.just.snapmap.R
import edu.just.snapmap.core.image.CompressedImage
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.testing.FakeLocationProvider
import edu.just.snapmap.testing.FakePoiRepository
import edu.just.snapmap.testing.FakePostRepository
import edu.just.snapmap.testing.MainDispatcherRule
import edu.just.snapmap.testing.testPoi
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
class UploadPostViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val pois = FakePoiRepository()
    private val posts = FakePostRepository()
    private val image = CompressedImage(ByteArray(10), 100, 80)

    private fun vm(poiId: String? = "p1", location: FakeLocationProvider = FakeLocationProvider(), compress: suspend (String) -> CompressedImage? = { image }) =
        UploadPostViewModel(poiId, pois, posts, location, compress)

    @Test fun `opened from a place loads it and locks it`() = runTest {
        pois.cached = testPoi("p1", title = "Bridge")
        val vm = vm()
        advanceUntilIdle()
        assertEquals("Bridge", vm.state.value.place?.title)
        assertTrue(vm.state.value.placeLocked)
        vm.onChangePlace()
        assertEquals("Bridge", vm.state.value.place?.title)
    }

    @Test fun `opened from profile lists nearby places to choose from`() = runTest {
        pois.nearbyResult = AppResult.Success(listOf(testPoi("a"), testPoi("b")))
        val vm = vm(poiId = null, location = FakeLocationProvider(permission = true, location = GeoPoint(1.0, 2.0)))
        advanceUntilIdle()
        assertNull(vm.state.value.place)
        assertEquals(listOf("a", "b"), vm.state.value.placeResults.map { it.id })
        vm.onPlaceChosen(vm.state.value.placeResults[1])
        assertEquals("b", vm.state.value.place?.id)
    }

    @Test fun `typing searches places`() = runTest {
        pois.searchResult = AppResult.Success(listOf(testPoi("s", title = "Pier")))
        val vm = vm(poiId = null)
        advanceUntilIdle()
        vm.onPlaceQueryChange("pie")
        advanceUntilIdle()
        assertEquals("pie", pois.searchCalls.single().first)
        assertEquals(listOf("s"), vm.state.value.placeResults.map { it.id })
    }

    @Test fun `submit needs a place and a photo`() = runTest {
        val vm = vm(poiId = null)
        advanceUntilIdle()
        vm.submit()
        assertEquals(R.string.upload_error_place, vm.state.value.placeError)
        assertEquals(R.string.upload_error_no_photos, vm.state.value.photosError)
        assertTrue(posts.createCalls.isEmpty())
    }

    @Test fun `photos are capped at 10 with a notice`() = runTest {
        val vm = vm()
        vm.onPhotosPicked((1..8).map { "content://p/$it" })
        vm.onPhotosPicked((5..14).map { "content://p/$it" })
        assertEquals(10, vm.state.value.photos.size)
        assertEquals(R.string.upload_notice_limit, vm.state.value.notice)
        assertFalse(vm.state.value.canAddPhotos)
        vm.onRemovePhoto("content://p/1")
        assertEquals(9, vm.state.value.photos.size)
    }

    @Test fun `successful upload creates the post`() = runTest {
        pois.cached = testPoi("p1")
        val vm = vm()
        vm.onPhotosPicked(listOf("content://p/1", "content://p/2"))
        vm.onCaptionChange("Golden hour")
        vm.submit()
        advanceUntilIdle()
        assertEquals(FakePostRepository.Create("p1", "Golden hour", 2), posts.createCalls.single())
        assertEquals("new-post", vm.state.value.createdPostId)
        assertNull(vm.state.value.progress)
    }

    @Test fun `unreadable photo stops before uploading`() = runTest {
        pois.cached = testPoi("p1")
        val vm = vm(compress = { null })
        vm.onPhotosPicked(listOf("content://p/1"))
        vm.submit()
        advanceUntilIdle()
        assertEquals(AppError.UnsupportedFile, vm.state.value.error)
        assertTrue(posts.createCalls.isEmpty())
    }

    @Test fun `failed upload keeps photos and can be retried`() = runTest {
        pois.cached = testPoi("p1")
        posts.createResult = AppResult.Failure(AppError.Network)
        val vm = vm()
        vm.onPhotosPicked(listOf("content://p/1"))
        vm.submit()
        advanceUntilIdle()
        assertEquals(AppError.Network, vm.state.value.error)
        assertEquals(1, vm.state.value.photos.size)
        assertFalse(vm.state.value.isUploading)

        posts.createResult = AppResult.Success("retry-post")
        vm.onErrorShown()
        vm.submit()
        advanceUntilIdle()
        assertEquals(2, posts.createCalls.size)
        assertEquals("retry-post", vm.state.value.createdPostId)
    }
}
