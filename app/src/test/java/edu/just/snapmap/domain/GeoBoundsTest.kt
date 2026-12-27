package edu.just.snapmap.domain

import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.distanceTo
import edu.just.snapmap.domain.model.normalizeBounds
import edu.just.snapmap.domain.model.wrapLongitude
import org.junit.Assert.assertEquals
import org.junit.Test

class GeoBoundsTest {
    @Test fun normalBoundsAreUnchanged() =
        assertEquals(MapBounds(37.0, -123.0, 38.0, -122.0), normalizeBounds(37.0, -123.0, 38.0, -122.0))

    @Test fun latitudeIsClamped() =
        assertEquals(MapBounds(-90.0, 0.0, 90.0, 10.0), normalizeBounds(-95.0, 0.0, 99.0, 10.0))

    @Test fun worldWideViewBecomesFullRange() =
        assertEquals(MapBounds(-60.0, -180.0, 60.0, 180.0), normalizeBounds(-60.0, -250.0, 60.0, 200.0))

    @Test fun longitudesAreWrapped() {
        assertEquals(-170.0, wrapLongitude(190.0), 1e-9)
        assertEquals(170.0, wrapLongitude(-190.0), 1e-9)
        assertEquals(180.0, wrapLongitude(180.0), 1e-9)
    }

    @Test fun antimeridianViewKeepsWestGreaterThanEast() {
        val b = normalizeBounds(-10.0, 170.0, 10.0, 190.0)
        assertEquals(170.0, b.west, 1e-9)
        assertEquals(-170.0, b.east, 1e-9)
    }

    @Test fun distancesMatchPostGis() {
        assertEquals(283.452, GeoPoint(37.4275, -122.1697).distanceTo(GeoPoint(37.4276, -122.1665)), 0.01)
        assertEquals(7328.810, GeoPoint(37.422, -122.084).distanceTo(GeoPoint(37.4276, -122.1665)), 0.01)
        assertEquals(559_042.337, GeoPoint(37.7749, -122.4194).distanceTo(GeoPoint(34.0522, -118.2437)), 0.01)
        assertEquals(54_972.271, GeoPoint(-37.95103342, 144.42486789).distanceTo(GeoPoint(-37.65282114, 143.92649553)), 0.01)
    }

    @Test fun distanceEdgeCases() {
        assertEquals(0.0, GeoPoint(1.0, 2.0).distanceTo(GeoPoint(1.0, 2.0)), 1e-9)
        assertEquals(111_319.491, GeoPoint(0.0, 0.0).distanceTo(GeoPoint(0.0, 1.0)), 0.01)
        assertEquals(20_000_000.0, GeoPoint(0.0, 0.0).distanceTo(GeoPoint(0.5, 179.7)), 100_000.0)
    }
}
