package com.animalcam.finder.ui

import android.graphics.Color as AColor
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.animalcam.finder.BuildConfig
import com.animalcam.finder.R
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Marker as OsmMarker

/** Метка на карте. */
data class MapPoint(
    val key: String,
    val lat: Double,
    val lng: Double,
    val title: String,
    val snippet: String = "",
    val color: Color,
)

/** Круг (радиус поиска питомца). */
data class MapCircle(val lat: Double, val lng: Double, val radiusM: Double, val color: Color)

/** Центр Астаны — стартовая точка карты. */
val DEFAULT_CENTER = 51.1605 to 71.4704

val hasGoogleKey get() = BuildConfig.MAPS_KEY.isNotBlank()

/**
 * Полноценная карта: Google Maps, если в сборке есть ключ, иначе OpenStreetMap (ключ не нужен).
 * onPointClick — нажатие на метку, onMapTap — нажатие на пустое место (для выбора точки).
 */
@Composable
fun AppMap(
    modifier: Modifier,
    points: List<MapPoint>,
    circles: List<MapCircle> = emptyList(),
    center: Pair<Double, Double> = DEFAULT_CENTER,
    zoom: Double = 11.0,
    onPointClick: (MapPoint) -> Unit = {},
    onMapTap: ((Double, Double) -> Unit)? = null,
) {
    if (hasGoogleKey) GoogleAppMap(modifier, points, circles, center, zoom, onPointClick, onMapTap)
    else OsmAppMap(modifier, points, circles, center, zoom, onPointClick, onMapTap)
}

private fun hue(c: Color): Float {
    val hsv = FloatArray(3); AColor.colorToHSV(c.toArgb(), hsv); return hsv[0]
}

@Composable
private fun GoogleAppMap(
    modifier: Modifier, points: List<MapPoint>, circles: List<MapCircle>,
    center: Pair<Double, Double>, zoom: Double,
    onPointClick: (MapPoint) -> Unit, onMapTap: ((Double, Double) -> Unit)?,
) {
    val pos = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(center.first, center.second), zoom.toFloat())
    }
    GoogleMap(
        modifier = modifier,
        cameraPositionState = pos,
        uiSettings = MapUiSettings(zoomControlsEnabled = true),
        onMapClick = { ll -> onMapTap?.invoke(ll.latitude, ll.longitude) },
    ) {
        circles.forEach { c ->
            Circle(
                center = LatLng(c.lat, c.lng), radius = c.radiusM,
                fillColor = c.color.copy(alpha = 0.15f), strokeColor = c.color, strokeWidth = 3f,
            )
        }
        points.forEach { p ->
            Marker(
                state = MarkerState(LatLng(p.lat, p.lng)),
                title = p.title, snippet = p.snippet,
                icon = BitmapDescriptorFactory.defaultMarker(hue(p.color)),
                onClick = { onPointClick(p); false },
            )
        }
    }
}

@Composable
private fun OsmAppMap(
    modifier: Modifier, points: List<MapPoint>, circles: List<MapCircle>,
    center: Pair<Double, Double>, zoom: Double,
    onPointClick: (MapPoint) -> Unit, onMapTap: ((Double, Double) -> Unit)?,
) {
    val ctx = LocalContext.current
    val map = remember {
        Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
        Configuration.getInstance().osmdroidBasePath = ctx.cacheDir
        Configuration.getInstance().osmdroidTileCache = java.io.File(ctx.cacheDir, "tiles")
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(zoom)
            controller.setCenter(GeoPoint(center.first, center.second))
        }
    }
    DisposableEffect(map) {
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    AndroidView(modifier = modifier, factory = { map }, update = { mv ->
        mv.overlays.clear()
        mv.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                onMapTap?.invoke(p.latitude, p.longitude); return onMapTap != null
            }
            override fun longPressHelper(p: GeoPoint) = false
        }))
        circles.forEach { c ->
            mv.overlays.add(Polygon(mv).apply {
                setPoints(Polygon.pointsAsCircle(GeoPoint(c.lat, c.lng), c.radiusM))
                fillPaint.color = c.color.copy(alpha = 0.15f).toArgb()
                outlinePaint.color = c.color.toArgb()
                outlinePaint.strokeWidth = 3f
                outlinePaint.style = Paint.Style.STROKE
            })
        }
        points.forEach { p ->
            mv.overlays.add(OsmMarker(mv).apply {
                position = GeoPoint(p.lat, p.lng)
                title = p.title
                snippet = p.snippet
                setAnchor(OsmMarker.ANCHOR_CENTER, OsmMarker.ANCHOR_BOTTOM)
                icon = ContextCompat.getDrawable(ctx, R.drawable.ic_pin)?.mutate()?.apply { setTint(p.color.toArgb()) }
                setOnMarkerClickListener { m, _ -> m.showInfoWindow(); onPointClick(p); true }
            })
        }
        mv.invalidate()
    })
}
