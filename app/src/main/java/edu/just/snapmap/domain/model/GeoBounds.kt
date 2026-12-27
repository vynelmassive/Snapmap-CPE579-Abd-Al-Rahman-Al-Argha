package edu.just.snapmap.domain.model

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

fun normalizeBounds(south: Double, west: Double, north: Double, east: Double): MapBounds {
    val s = south.coerceIn(-90.0, 90.0)
    val n = north.coerceIn(-90.0, 90.0)
    if (east - west >= 360.0) return MapBounds(s, -180.0, n, 180.0)
    return MapBounds(south = minOf(s, n), west = wrapLongitude(west), north = maxOf(s, n), east = wrapLongitude(east))
}

fun wrapLongitude(lng: Double): Double {
    if (lng in -180.0..180.0) return lng
    val wrapped = ((lng + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
    return if (wrapped == -180.0 && lng > 0) 180.0 else wrapped
}

fun isValidLatitude(lat: Double) = !lat.isNaN() && lat in -90.0..90.0
fun isValidLongitude(lng: Double) = !lng.isNaN() && lng in -180.0..180.0

fun GeoPoint.distanceTo(other: GeoPoint): Double {
    val a = 6_378_137.0
    val f = 1 / 298.257223563
    val b = (1 - f) * a
    val l = Math.toRadians(other.lng - lng)
    val u1 = atan((1 - f) * tan(Math.toRadians(lat)))
    val u2 = atan((1 - f) * tan(Math.toRadians(other.lat)))
    val sinU1 = sin(u1)
    val cosU1 = cos(u1)
    val sinU2 = sin(u2)
    val cosU2 = cos(u2)

    var lambda = l
    repeat(200) {
        val sinLambda = sin(lambda)
        val cosLambda = cos(lambda)
        val sinSigma = sqrt((cosU2 * sinLambda).pow(2) + (cosU1 * sinU2 - sinU1 * cosU2 * cosLambda).pow(2))
        if (sinSigma == 0.0) return 0.0
        val cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
        val sigma = atan2(sinSigma, cosSigma)
        val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
        val cos2Alpha = 1 - sinAlpha * sinAlpha
        val cos2SigmaM = if (cos2Alpha != 0.0) cosSigma - 2 * sinU1 * sinU2 / cos2Alpha else 0.0
        val c = f / 16 * cos2Alpha * (4 + f * (4 - 3 * cos2Alpha))
        val previous = lambda
        lambda = l + (1 - c) * f * sinAlpha *
            (sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM)))
        if (abs(lambda - previous) < 1e-12) {
            val uSq = cos2Alpha * (a * a - b * b) / (b * b)
            val bigA = 1 + uSq / 16384 * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)))
            val bigB = uSq / 1024 * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)))
            val deltaSigma = bigB * sinSigma * (
                cos2SigmaM + bigB / 4 * (
                    cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM) -
                        bigB / 6 * cos2SigmaM * (-3 + 4 * sinSigma * sinSigma) * (-3 + 4 * cos2SigmaM * cos2SigmaM)
                    )
                )
            return b * bigA * (sigma - deltaSigma)
        }
    }
    return sphericalDistance(other)
}

private fun GeoPoint.sphericalDistance(other: GeoPoint): Double {
    val dLat = Math.toRadians(other.lat - lat)
    val dLng = Math.toRadians(other.lng - lng)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLng / 2).pow(2)
    return 2 * 6_371_008.8 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun Poi.withDistanceFrom(origin: GeoPoint?): Poi =
    if (distanceMeters != null || origin == null) this else copy(distanceMeters = origin.distanceTo(location))

fun List<Poi>.withDistanceFrom(origin: GeoPoint?): List<Poi> =
    if (origin == null) this else map { it.withDistanceFrom(origin) }
