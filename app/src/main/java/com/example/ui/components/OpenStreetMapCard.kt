package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.ExerciseLog
import com.example.data.model.HealthMetrics
import com.example.data.model.RouteCodec
import com.example.data.model.TrackPoint
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnIndigoContainer
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.util.Locale

@Composable
fun OpenStreetRouteMap(
    routePoints: List<TrackPoint>,
    currentPoint: TrackPoint?,
    followCurrentLocation: Boolean,
    fitBoundsOnLoad: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Configure osmdroid using app cache directory (no storage permission needed)
    remember(context) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = context.packageName
        cfg.osmdroidBasePath = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        cfg.osmdroidTileCache = File(cfg.osmdroidBasePath, "tiles").apply { mkdirs() }
        true
    }

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.0)
            // Default neutral view until GPS fix arrives
            controller.setCenter(GeoPoint(3.1390, 101.6869))
            minZoomLevel = 4.0
            maxZoomLevel = 20.0
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        update = { map ->
            map.overlays.clear()

            if (routePoints.size >= 2) {
                val polyline = Polyline(map).apply {
                    setPoints(routePoints.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.apply {
                        color = AndroidColor.parseColor("#0D6E5C")
                        strokeWidth = 11f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        isAntiAlias = true
                    }
                }
                map.overlays.add(polyline)
            }

            routePoints.firstOrNull()?.let { start ->
                val startMarker = Marker(map).apply {
                    position = GeoPoint(start.latitude, start.longitude)
                    title = "Start"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                map.overlays.add(startMarker)
            }

            val focusPoint = currentPoint ?: routePoints.lastOrNull()
            focusPoint?.let { pt ->
                val liveMarker = Marker(map).apply {
                    position = GeoPoint(pt.latitude, pt.longitude)
                    title = if (currentPoint != null) "Current Location" else "Finish"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                map.overlays.add(liveMarker)
            }

            if (fitBoundsOnLoad && routePoints.size >= 2) {
                val lats = routePoints.map { it.latitude }
                val lngs = routePoints.map { it.longitude }
                val north = (lats.maxOrNull() ?: 0.0) + 0.001
                val south = (lats.minOrNull() ?: 0.0) - 0.001
                val east = (lngs.maxOrNull() ?: 0.0) + 0.001
                val west = (lngs.minOrNull() ?: 0.0) - 0.001
                map.post {
                    try {
                        map.zoomToBoundingBox(BoundingBox(north, east, south, west), true, 64)
                    } catch (_: Exception) {
                        routePoints.lastOrNull()?.let {
                            map.controller.setCenter(GeoPoint(it.latitude, it.longitude))
                        }
                    }
                }
            } else if (followCurrentLocation && focusPoint != null) {
                map.controller.animateTo(GeoPoint(focusPoint.latitude, focusPoint.longitude))
            }

            map.invalidate()
        },
        modifier = modifier,
    )
}

@Composable
fun ExerciseRoutePreviewDialog(
    exercise: ExerciseLog,
    onDismiss: () -> Unit,
) {
    val points = remember(exercise.routePolyline) { RouteCodec.decode(exercise.routePolyline) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(exercise.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = formatShortDateTime(exercise.performedAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(18.dp)),
                ) {
                    OpenStreetRouteMap(
                        routePoints = points,
                        currentPoint = null,
                        followCurrentLocation = false,
                        fitBoundsOnLoad = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(
                        "${exercise.durationMinutes} min",
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.onSurface,
                    )
                    exercise.distanceKm?.let {
                        StatusBadge(
                            "${String.format(Locale.getDefault(), "%.2f", it)} km",
                            IndigoContainer,
                            OnIndigoContainer,
                        )
                    }
                    exercise.avgPaceSecPerKm?.let {
                        StatusBadge(
                            "${HealthMetrics.formatPace(it)} /km",
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    exercise.avgHeartRate?.let {
                        StatusBadge("$it bpm", CoralContainer, OnCoralContainer)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "© OpenStreetMap contributors • ${points.size} GPS points logged",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
