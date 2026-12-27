package edu.just.snapmap.core.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

private val MILES_COUNTRIES = setOf("US", "GB", "LR", "MM")

fun formatDistance(meters: Double, locale: Locale = Locale.getDefault()): String {
    if (locale.country.uppercase() in MILES_COUNTRIES) {
        val miles = meters / 1609.344
        return when {
            miles < 0.1 -> "${(meters * 3.28084).roundToInt()} ft"
            miles < 10 -> String.format(locale, "%.1f mi", miles)
            else -> "${miles.roundToInt()} mi"
        }
    }
    return when {
        meters < 1000 -> "${meters.roundToInt()} m"
        meters < 10_000 -> String.format(locale, "%.1f km", meters / 1000)
        else -> "${(meters / 1000).roundToInt()} km"
    }
}

fun formatDate(instant: Instant, locale: Locale = Locale.getDefault(), zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(zone).format(instant)
