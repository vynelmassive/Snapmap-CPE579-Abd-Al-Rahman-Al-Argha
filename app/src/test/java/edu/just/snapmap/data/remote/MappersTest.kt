package edu.just.snapmap.data.remote

import edu.just.snapmap.data.remote.dto.PhotoDto
import edu.just.snapmap.data.remote.dto.PoiRowDto
import edu.just.snapmap.data.remote.dto.PostDto
import edu.just.snapmap.data.remote.dto.parseTimestamp
import edu.just.snapmap.data.remote.dto.publicStorageUrl
import edu.just.snapmap.data.remote.dto.toDomain
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MappersTest {
    private val base = "https://abc.supabase.co"

    @Test
    fun publicStorageUrl_joinsWithoutDoubleSlashes() {
        assertEquals(
            "https://abc.supabase.co/storage/v1/object/public/photos/u1/p.jpg",
            publicStorageUrl("$base/", "photos", "/u1/p.jpg"),
        )
    }

    @Test
    fun parseTimestamp_readsPostgresFormat() {
        assertEquals(Instant.parse("2026-12-12T10:15:30.123456Z"), parseTimestamp("2026-12-12T10:15:30.123456+00:00"))
        assertEquals(Instant.parse("2026-12-12T07:15:30Z"), parseTimestamp("2026-12-12T10:15:30+03:00"))
    }

    @Test
    fun parseTimestamp_returnsNullForGarbage() {
        assertNull(parseTimestamp("not a date"))
        assertNull(parseTimestamp(null))
        assertNull(parseTimestamp(""))
    }

    @Test
    fun poiRow_mapsCoordinatesAsLatLngAndBuildsCoverUrl() {
        val poi = PoiRowDto(
            id = "p1", title = "Golden Gate view", description = "  ", categoryId = 6,
            categoryName = "Viewpoint", lat = 37.8, lng = -122.47, photoCount = 3,
            coverPath = "u1/a.jpg", createdAt = "2026-12-01T00:00:00+00:00", distanceM = 120.5,
        ).toDomain(base)

        assertEquals(37.8, poi.location.lat, 0.0)
        assertEquals(-122.47, poi.location.lng, 0.0)
        assertNull("blank description becomes null", poi.description)
        assertEquals("$base/storage/v1/object/public/photos/u1/a.jpg", poi.coverUrl)
        assertEquals(3, poi.photoCount)
        assertEquals(120.5, poi.distanceMeters!!, 0.0)
    }

    @Test
    fun poiRow_withoutPhotosHasNoCover() {
        val poi = PoiRowDto(id = "p", title = "Spot", categoryId = 1, categoryName = "Nature", lat = 0.0, lng = 0.0)
            .toDomain(base)
        assertNull(poi.coverUrl)
        assertEquals(0, poi.photoCount)
    }

    @Test
    fun post_sortsPhotosByPosition() {
        val post = PostDto(
            id = "post", poiId = "p", userId = "u",
            photos = listOf(
                PhotoDto(id = "b", storagePath = "u/b.jpg", position = 1),
                PhotoDto(id = "a", storagePath = "u/a.jpg", position = 0),
            ),
        ).toDomain(base)
        assertEquals(listOf("a", "b"), post.photos.map { it.id })
    }
}
