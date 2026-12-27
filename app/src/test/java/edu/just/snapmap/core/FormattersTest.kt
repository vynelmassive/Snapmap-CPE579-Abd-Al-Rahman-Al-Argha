package edu.just.snapmap.core

import edu.just.snapmap.core.util.formatDate
import edu.just.snapmap.core.util.formatDistance
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    private val metric = Locale.Builder().setLanguage("en").setRegion("AU").build()
    private val german = Locale.Builder().setLanguage("de").setRegion("DE").build()
    private val us = Locale.US

    @Test fun metricDistances() {
        assertEquals("850 m", formatDistance(850.0, metric))
        assertEquals("1.2 km", formatDistance(1234.0, metric))
        assertEquals("25 km", formatDistance(25_400.0, metric))
    }

    @Test fun decimalSeparatorFollowsLocale() = assertEquals("1,2 km", formatDistance(1234.0, german))

    @Test fun imperialDistances() {
        assertEquals("164 ft", formatDistance(50.0, us))
        assertEquals("0.7 mi", formatDistance(1127.0, us))
        assertEquals("16 mi", formatDistance(25_000.0, us))
    }

    @Test fun datesUseLocalizedMediumStyle_inTheGivenZone() {
        val instant = Instant.parse("2026-12-12T23:30:00Z")
        assertEquals("Dec 12, 2026", formatDate(instant, us, ZoneOffset.UTC))
        assertEquals("Dec 13, 2026", formatDate(instant, us, ZoneOffset.ofHours(2)))
    }
}
