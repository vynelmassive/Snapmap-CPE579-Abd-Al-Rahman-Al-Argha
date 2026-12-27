package edu.just.snapmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.rememberCameraPositionState
import edu.just.snapmap.R
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Poi
import edu.just.snapmap.domain.model.normalizeBounds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private data class PoiClusterItem(val poi: Poi, val selected: Boolean) : ClusterItem {
    override val position: LatLng get() = LatLng(poi.location.lat, poi.location.lng)
    override val title: String get() = poi.title
    override val snippet: String? get() = null
    override val zIndex: Float get() = if (selected) 1f else 0f
}

@OptIn(MapsComposeExperimentalApi::class)
@Composable
internal fun GoogleSnapmapMap(
    markers: List<Poi>,
    selectedPoiId: String?,
    initialCamera: CameraSnapshot,
    showUserLocation: Boolean,
    cameraCommands: Flow<CameraCommand>,
    onCameraIdle: (MapBounds, CameraSnapshot) -> Unit,
    onPoiClick: (String) -> Unit,
    onMapClick: () -> Unit,
    onMapLongClick: (GeoPoint) -> Unit,
    modifier: Modifier,
    topInsetPx: Int,
    bottomInsetPx: Int,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(initialCamera.lat, initialCamera.lng), initialCamera.zoom.toFloat())
    }
    val latestOnIdle by rememberUpdatedState(onCameraIdle)
    var mapLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(cameraState) {
        snapshotFlow { cameraState.isMoving }.filter { !it }.collect {
            val bounds = cameraState.projection?.visibleRegion?.latLngBounds ?: return@collect
            val target = cameraState.position.target
            latestOnIdle(
                normalizeBounds(bounds.southwest.latitude, bounds.southwest.longitude, bounds.northeast.latitude, bounds.northeast.longitude),
                CameraSnapshot(target.latitude, target.longitude, cameraState.position.zoom.toDouble()),
            )
        }
    }

    LaunchedEffect(cameraState, mapLoaded) {
        if (!mapLoaded) return@LaunchedEffect
        val fitPadding = with(density) { 48.dp.roundToPx() }
        cameraCommands.collect { command ->
            val update = when (command) {
                is CameraCommand.MoveTo -> CameraUpdateFactory.newLatLngZoom(
                    LatLng(command.point.lat, command.point.lng),
                    command.zoom?.toFloat() ?: cameraState.position.zoom,
                )
                is CameraCommand.FitPoints -> when (command.points.size) {
                    0 -> null
                    1 -> CameraUpdateFactory.newLatLngZoom(LatLng(command.points[0].lat, command.points[0].lng), 14f)
                    else -> CameraUpdateFactory.newLatLngBounds(
                        LatLngBounds.builder().apply { command.points.forEach { include(LatLng(it.lat, it.lng)) } }.build(),
                        fitPadding,
                    )
                }
            }
            if (update != null) runCatching { cameraState.animate(update, 650) }
        }
    }

    val darkStyle = remember { MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark) }
    val items = remember(markers, selectedPoiId) { markers.map { PoiClusterItem(it, it.id == selectedPoiId) } }

    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraState,
        contentPadding = with(density) { PaddingValues(top = topInsetPx.toDp(), bottom = bottomInsetPx.toDp()) },
        properties = MapProperties(
            isMyLocationEnabled = showUserLocation,
            mapStyleOptions = if (dark) darkStyle else null,
        ),
        uiSettings = MapUiSettings(
            myLocationButtonEnabled = false,
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            compassEnabled = true,
        ),
        onMapLoaded = { mapLoaded = true },
        onMapClick = { onMapClick() },
        onMapLongClick = { onMapLongClick(GeoPoint(it.latitude, it.longitude)) },
    ) {
        Clustering(
            items = items,
            onClusterClick = { cluster ->
                scope.launch {
                    runCatching {
                        cameraState.animate(CameraUpdateFactory.newLatLngZoom(cluster.position, cameraState.position.zoom + 2f), 450)
                    }
                }
                true
            },
            onClusterItemClick = { item ->
                onPoiClick(item.poi.id)
                true
            },
            clusterContent = { cluster -> ClusterBubble(cluster.size) },
            clusterItemContent = { item -> PoiMarker(item.poi.title, item.selected, showLabel = cameraState.position.zoom >= 12f) },
        )
    }
}

@Composable
private fun ClusterBubble(count: Int) {
    val size = when {
        count >= 50 -> 52.dp
        count >= 10 -> 44.dp
        else -> 36.dp
    }
    Box(
        modifier = Modifier
            .size(size)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f), CircleShape)
            .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.toString(),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun PoiMarker(title: String, selected: Boolean, showLabel: Boolean) {
    val dot = if (selected) 22.dp else 15.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(dot)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .border(2.5.dp, MaterialTheme.colorScheme.onPrimary, CircleShape),
        )
        if (showLabel) {
            Text(
                title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = MaterialTheme.typography.labelMedium.fontSize,
                    shadow = Shadow(color = MaterialTheme.colorScheme.surface, blurRadius = 6f),
                ),
                modifier = Modifier.widthIn(max = 120.dp).padding(top = 2.dp),
            )
        }
    }
}
