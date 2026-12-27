package edu.just.snapmap.ui.map

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import edu.just.snapmap.BuildConfig
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Poi
import kotlinx.coroutines.flow.Flow

@Composable
fun SnapmapMap(
    markers: List<Poi>,
    selectedPoiId: String?,
    initialCamera: CameraSnapshot,
    showUserLocation: Boolean,
    cameraCommands: Flow<CameraCommand>,
    onCameraIdle: (MapBounds, CameraSnapshot) -> Unit,
    onPoiClick: (String) -> Unit,
    onMapClick: () -> Unit,
    onMapLongClick: (GeoPoint) -> Unit,
    onMapLoadFailed: () -> Unit,
    modifier: Modifier = Modifier,
    topInsetPx: Int = 0,
    bottomInsetPx: Int = 0,
) {
    val context = LocalContext.current
    val useGoogle = remember { MapEngine.useGoogleMaps(context) }
    if (useGoogle) {
        GoogleSnapmapMap(
            markers, selectedPoiId, initialCamera, showUserLocation, cameraCommands, onCameraIdle,
            onPoiClick, onMapClick, onMapLongClick, modifier, topInsetPx, bottomInsetPx,
        )
    } else {
        MapLibreSnapmapMap(
            markers, selectedPoiId, initialCamera, showUserLocation, cameraCommands, onCameraIdle,
            onPoiClick, onMapClick, onMapLongClick, onMapLoadFailed, modifier, topInsetPx, bottomInsetPx,
        )
    }
}

object MapEngine {
    fun useGoogleMaps(context: Context): Boolean =
        BuildConfig.HAS_MAPS_API_KEY &&
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
}
