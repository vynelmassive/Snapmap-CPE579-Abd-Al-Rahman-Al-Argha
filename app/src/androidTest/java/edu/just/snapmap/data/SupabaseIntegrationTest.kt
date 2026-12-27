package edu.just.snapmap.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.core.util.AppError
import edu.just.snapmap.core.util.AppResult
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SupabaseIntegrationTest {
    private val container =
        (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SnapmapApp).container

    private fun requireBackend() = assumeTrue("Supabase keys not configured", container.gateway.isConfigured)

    @Test
    fun categoriesLoad() = runBlocking {
        requireBackend()
        val result = container.categoryRepository.categories(forceRefresh = true)
        assertTrue("expected success, got $result", result is AppResult.Success)
        assertTrue("expected seeded categories", (result as AppResult.Success).data.isNotEmpty())
    }

    @Test
    fun geoFunctionsRespondForGuests() = runBlocking {
        requireBackend()
        val bounds = container.poiRepository.poisInBounds(MapBounds(south = -10.0, west = -10.0, north = 10.0, east = 10.0))
        assertTrue("get_pois_with_coords: $bounds", bounds is AppResult.Success)

        val wrapped = container.poiRepository.poisInBounds(MapBounds(south = -20.0, west = 170.0, north = 20.0, east = -170.0))
        assertTrue("antimeridian bounds: $wrapped", wrapped is AppResult.Success)

        val nearby = container.poiRepository.nearbyPois(GeoPoint(37.44, -122.14))
        assertTrue("nearby_pois: $nearby", nearby is AppResult.Success)

        val search = container.poiRepository.searchPois("park")
        assertTrue("search_pois_by_title: $search", search is AppResult.Success)
    }

    @Test
    fun poiByIdUnknownIsNotFound() = runBlocking {
        requireBackend()
        val result = container.poiRepository.poiById(java.util.UUID.randomUUID().toString())
        assertEquals(AppResult.Failure(AppError.NotFound), result)
    }

    @Test
    fun poiDetailsAndPostsLoadWithEmbeddedAuthorAndPhotos() = runBlocking {
        requireBackend()
        val all = container.poiRepository.poisInBounds(MapBounds(-90.0, -180.0, 90.0, 180.0))
        val withPhotos = (all as AppResult.Success).data.firstOrNull { it.photoCount > 0 }
        assumeTrue("no POI with photos in the database", withPhotos != null)

        val poi = container.poiRepository.poiById(withPhotos!!.id)
        assertTrue("poiById: $poi", poi is AppResult.Success)
        assertEquals(withPhotos.title, (poi as AppResult.Success).data.title)
        assertEquals(withPhotos.location, poi.data.location)

        val posts = container.postRepository.postsForPoi(withPhotos.id, forceRefresh = true)
        assertTrue("postsForPoi: $posts", posts is AppResult.Success)
        val list = (posts as AppResult.Success).data
        assertEquals(withPhotos.photoCount, list.sumOf { it.photos.size })
        assertTrue("author embedded", list.all { !it.authorName.isNullOrBlank() })
        assertTrue("public photo URLs", list.flatMap { it.photos }.all { it.url.contains("/storage/v1/object/public/photos/") })
        val times = list.mapNotNull { it.createdAt }
        assertEquals("newest post first", times.sortedDescending(), times)
    }
}
