package edu.just.snapmap.ui.map

import android.annotation.SuppressLint
import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.MapBounds
import edu.just.snapmap.domain.model.Poi
import edu.just.snapmap.domain.model.normalizeBounds
import kotlinx.coroutines.flow.Flow
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

private const val SOURCE_POIS = "snapmap-pois"
private const val LAYER_CLUSTERS = "snapmap-clusters"
private const val LAYER_CLUSTER_COUNT = "snapmap-cluster-count"
private const val LAYER_POINTS = "snapmap-points"
private const val LAYER_LABELS = "snapmap-labels"

private data class MapColors(val marker: Int, val onMarker: Int, val text: Int, val halo: Int)

@Composable
internal fun MapLibreSnapmapMap(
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
    val density = LocalDensity.current
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val colors = MapColors(
        marker = scheme.primary.toArgb(),
        onMarker = scheme.onPrimary.toArgb(),
        text = scheme.onSurface.toArgb(),
        halo = scheme.surface.toArgb(),
    )

    val mapView = remember { MapView(context) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var locationActivatedFor by remember { mutableStateOf<Style?>(null) }

    val latestOnIdle by rememberUpdatedState(onCameraIdle)
    val latestOnPoiClick by rememberUpdatedState(onPoiClick)
    val latestOnMapClick by rememberUpdatedState(onMapClick)
    val latestOnLongClick by rememberUpdatedState(onMapLongClick)
    val latestOnFailed by rememberUpdatedState(onMapLoadFailed)

    MapViewLifecycle(mapView)

    DisposableEffect(mapView) {
        val failListener = MapView.OnDidFailLoadingMapListener { latestOnFailed() }
        mapView.addOnDidFailLoadingMapListener(failListener)
        mapView.getMapAsync { m ->
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(initialCamera.lat, initialCamera.lng))
                .zoom(initialCamera.zoom)
                .build()
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = true

            m.addOnCameraIdleListener {
                val b = m.projection.visibleRegion.latLngBounds
                val target = m.cameraPosition.target ?: return@addOnCameraIdleListener
                latestOnIdle(
                    normalizeBounds(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast),
                    CameraSnapshot(target.latitude, target.longitude, m.cameraPosition.zoom),
                )
            }
            m.addOnMapClickListener { latLng ->
                val tapRadius = with(density) { 14f * this.density }
                val p = m.projection.toScreenLocation(latLng)
                val box = RectF(p.x - tapRadius, p.y - tapRadius, p.x + tapRadius, p.y + tapRadius)
                val feature = m.queryRenderedFeatures(box, LAYER_POINTS, LAYER_CLUSTERS).firstOrNull()
                when {
                    feature == null -> latestOnMapClick()
                    feature.hasProperty("point_count") -> zoomIntoCluster(m, feature)
                    else -> feature.getStringProperty("id")?.let { latestOnPoiClick(it) }
                }
                true
            }
            m.addOnMapLongClickListener { latLng ->
                latestOnLongClick(GeoPoint(latLng.latitude, latLng.longitude))
                true
            }
            map = m
        }
        onDispose { mapView.removeOnDidFailLoadingMapListener(failListener) }
    }

    LaunchedEffect(map, dark) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setStyle(Style.Builder().fromUri(if (dark) STYLE_DARK else STYLE_LIGHT)) { loaded ->
            addPoiLayers(loaded, colors)
            style = loaded
        }
    }

    LaunchedEffect(style, markers, selectedPoiId) {
        val s = style ?: return@LaunchedEffect
        val features = markers.map { poi ->
            Feature.fromGeometry(Point.fromLngLat(poi.location.lng, poi.location.lat)).apply {
                addStringProperty("id", poi.id)
                addStringProperty("title", poi.title)
                addBooleanProperty("selected", poi.id == selectedPoiId)
            }
        }
        s.getSourceAs<GeoJsonSource>(SOURCE_POIS)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    LaunchedEffect(map, style, showUserLocation) {
        val m = map ?: return@LaunchedEffect
        val s = style ?: return@LaunchedEffect
        enableUserLocation(m, s, showUserLocation, context, alreadyActivated = locationActivatedFor === s)
        if (showUserLocation) locationActivatedFor = s
    }

    LaunchedEffect(map, topInsetPx, bottomInsetPx) {
        val m = map ?: return@LaunchedEffect
        val margin = with(density) { 12f * this.density }.toInt()
        m.uiSettings.attributionGravity = Gravity.BOTTOM or Gravity.START
        m.uiSettings.setAttributionMargins(margin, 0, 0, bottomInsetPx + margin)
        m.uiSettings.compassGravity = Gravity.TOP or Gravity.END
        m.uiSettings.setCompassMargins(0, topInsetPx + margin, margin, 0)
        m.moveCamera(CameraUpdateFactory.paddingTo(0.0, topInsetPx.toDouble(), 0.0, bottomInsetPx.toDouble()))
    }

    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        cameraCommands.collect { command -> applyCameraCommand(m, command, with(density) { 48f * this.density }.toInt()) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun addPoiLayers(style: Style, c: MapColors) {
    style.addSource(
        GeoJsonSource(
            SOURCE_POIS,
            FeatureCollection.fromFeatures(emptyList()),
            GeoJsonOptions().withCluster(true).withClusterRadius(48).withClusterMaxZoom(14),
        ),
    )
    val isCluster = Expression.has("point_count")
    style.addLayer(
        CircleLayer(LAYER_CLUSTERS, SOURCE_POIS).withFilter(isCluster).withProperties(
            PropertyFactory.circleColor(c.marker),
            PropertyFactory.circleOpacity(0.92f),
            PropertyFactory.circleStrokeColor(c.onMarker),
            PropertyFactory.circleStrokeWidth(2f),
            PropertyFactory.circleRadius(
                Expression.step(
                    Expression.get("point_count"), Expression.literal(16f),
                    Expression.stop(10, 20f), Expression.stop(50, 26f),
                ),
            ),
        ),
    )
    style.addLayer(
        SymbolLayer(LAYER_CLUSTER_COUNT, SOURCE_POIS).withFilter(isCluster).withProperties(
            PropertyFactory.textField(Expression.toString(Expression.get("point_count"))),
            PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
            PropertyFactory.textSize(13f),
            PropertyFactory.textColor(c.onMarker),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        ),
    )
    val isPoint = Expression.not(isCluster)
    val selected = Expression.eq(Expression.get("selected"), Expression.literal(true))
    style.addLayer(
        CircleLayer(LAYER_POINTS, SOURCE_POIS).withFilter(isPoint).withProperties(
            PropertyFactory.circleColor(c.marker),
            PropertyFactory.circleStrokeColor(c.onMarker),
            PropertyFactory.circleStrokeWidth(2.5f),
            PropertyFactory.circleRadius(Expression.switchCase(selected, Expression.literal(11f), Expression.literal(7.5f))),
        ),
    )
    style.addLayer(
        SymbolLayer(LAYER_LABELS, SOURCE_POIS).withFilter(isPoint).withProperties(
            PropertyFactory.textField(Expression.get("title")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(12f),
            PropertyFactory.textColor(c.text),
            PropertyFactory.textHaloColor(c.halo),
            PropertyFactory.textHaloWidth(1.5f),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
            PropertyFactory.textOffset(arrayOf(0f, 1.2f)),
            PropertyFactory.textMaxWidth(8f),
            PropertyFactory.textOptional(true),
        ).also { it.minZoom = 12f },
    )
}

private fun zoomIntoCluster(map: MapLibreMap, cluster: Feature) {
    val point = cluster.geometry() as? Point ?: return
    val source = map.style?.getSourceAs<GeoJsonSource>(SOURCE_POIS) ?: return
    val zoom = runCatching { source.getClusterExpansionZoom(cluster).toDouble() }
        .getOrElse { map.cameraPosition.zoom + 2 }
    map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(point.latitude(), point.longitude()), zoom), 450)
}

private fun applyCameraCommand(map: MapLibreMap, command: CameraCommand, paddingPx: Int) {
    when (command) {
        is CameraCommand.MoveTo -> map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(command.point.lat, command.point.lng),
                command.zoom ?: map.cameraPosition.zoom,
            ),
            650,
        )
        is CameraCommand.FitPoints -> when (command.points.size) {
            0 -> Unit
            1 -> applyCameraCommand(map, CameraCommand.MoveTo(command.points.first(), 14.0), paddingPx)
            else -> {
                val bounds = LatLngBounds.Builder()
                    .includes(command.points.map { LatLng(it.lat, it.lng) })
                    .build()
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(bounds, paddingPx),
                    650,
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun enableUserLocation(
    map: MapLibreMap,
    style: Style,
    enabled: Boolean,
    context: android.content.Context,
    alreadyActivated: Boolean,
) {
    val component = map.locationComponent
    try {
        if (enabled) {
            if (!alreadyActivated) {
                component.activateLocationComponent(
                    LocationComponentActivationOptions.builder(context, style).useDefaultLocationEngine(true).build(),
                )
            }
            component.isLocationComponentEnabled = true
            component.renderMode = RenderMode.NORMAL
        } else if (component.isLocationComponentActivated) {
            component.isLocationComponentEnabled = false
        }
    } catch (_: SecurityException) {
    }
}

@Composable
private fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val state = lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
}
