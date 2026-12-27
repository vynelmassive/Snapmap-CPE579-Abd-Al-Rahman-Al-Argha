package edu.just.snapmap.ui.map

import edu.just.snapmap.domain.model.GeoPoint

data class CameraSnapshot(val lat: Double, val lng: Double, val zoom: Double) {
    companion object {
        val World = CameraSnapshot(lat = 25.0, lng = 10.0, zoom = 1.2)
    }
}

sealed interface CameraCommand {
    data class MoveTo(val point: GeoPoint, val zoom: Double? = null) : CameraCommand
    data class FitPoints(val points: List<GeoPoint>) : CameraCommand
}
