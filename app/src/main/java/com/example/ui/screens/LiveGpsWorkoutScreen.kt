package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ExerciseType
import com.example.data.model.HealthMetrics
import com.example.location.GpsTrackingStatus
import com.example.location.GpsWorkoutState
import com.example.ui.components.OpenStreetRouteMap
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnEmeraldContainer
import java.util.Locale

@Composable
fun LiveGpsWorkoutTabContent(
    gpsState: GpsWorkoutState,
    userWeightKg: Double,
    liveWatchBpm: Int?,
    requiredLocationPermissions: Array<String>,
    hasLocationPermission: () -> Boolean,
    onRefreshGps: () -> Unit,
    onSelectExerciseType: (ExerciseType) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
    onFinishAndSave: () -> Unit,
) {
    var followMe by remember { mutableStateOf(true) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onRefreshGps()
        if (results.values.any { it }) {
            onRefreshGps()
        }
    }

    LaunchedEffect(Unit) {
        onRefreshGps()
    }

    val estCalories = HealthMetrics.estimateWorkoutCalories(
        gpsState.exerciseType,
        gpsState.elapsedSeconds,
        userWeightKg,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Activity Type Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                ExerciseType.WALKING,
                ExerciseType.RUNNING,
                ExerciseType.CYCLING,
                ExerciseType.OTHER,
            ).forEach { type ->
                FilterChip(
                    selected = gpsState.exerciseType == type,
                    onClick = { onSelectExerciseType(type) },
                    enabled = gpsState.status == GpsTrackingStatus.IDLE,
                    leadingIcon = {
                        Icon(exerciseIcon(type), null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text(type.label) },
                    modifier = Modifier.height(48.dp),
                )
            }
        }

        // OpenStreetMap live route container
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                OpenStreetRouteMap(
                    routePoints = gpsState.routePoints,
                    currentPoint = gpsState.currentPoint,
                    followCurrentLocation = followMe,
                    modifier = Modifier.fillMaxSize(),
                )

                // Top-left GPS signal status pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val (bg, fg, label) = when {
                        !gpsState.hasLocationPermission -> Triple(AmberContainer, OnAmberContainer, "Location needed")
                        !gpsState.isLocationEnabled -> Triple(CoralContainer, OnCoralContainer, "GPS off")
                        gpsState.currentPoint != null -> {
                            val acc = gpsState.accuracyMeters?.toInt()
                            Triple(
                                EmeraldContainer,
                                OnEmeraldContainer,
                                if (acc != null) "GPS ±${acc}m" else "GPS locked",
                            )
                        }
                        else -> Triple(AmberContainer, OnAmberContainer, "Searching GPS")
                    }
                    StatusBadge(label, bg, fg)

                    if (liveWatchBpm != null) {
                        StatusBadge("$liveWatchBpm bpm", CoralContainer, OnCoralContainer)
                    }
                }

                // Bottom-right recenter button
                FilledTonalIconButton(
                    onClick = {
                        followMe = true
                        onRefreshGps()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .testTag("gps_recenter_button"),
                ) {
                    Icon(
                        imageVector = if (gpsState.currentPoint != null) Icons.Rounded.MyLocation else Icons.Rounded.GpsFixed,
                        contentDescription = "Center map on my location",
                    )
                }

                // OSM attribution badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = "© OpenStreetMap",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Permission or status callout when needed
        if (!gpsState.hasLocationPermission || !gpsState.isLocationEnabled) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AmberContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.LocationOff, null, tint = OnAmberContainer)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = gpsState.statusMessage ?: "Enable location access to track your route on OpenStreetMap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnAmberContainer,
                        modifier = Modifier.weight(1f),
                    )
                    if (!gpsState.hasLocationPermission) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { locationPermissionLauncher.launch(requiredLocationPermissions) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gps_grant_permission_button"),
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }

        // Live telemetry HUD card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Elapsed Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = HealthMetrics.formatElapsedSeconds(gpsState.elapsedSeconds),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Distance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.getDefault(), "%.2f", gpsState.distanceKm),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "km",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TelemetryMiniTile("Pace", "${HealthMetrics.formatPace(gpsState.avgPaceSecPerKm)} /km", Modifier.weight(1f))
                    TelemetryMiniTile("Speed", String.format(Locale.getDefault(), "%.1f km/h", gpsState.currentSpeedKmh), Modifier.weight(1f))
                    TelemetryMiniTile("Calories", "$estCalories kcal", Modifier.weight(1f))
                    if (liveWatchBpm != null || gpsState.avgHeartRate != null) {
                        TelemetryMiniTile(
                            label = if (liveWatchBpm != null) "Live HR" else "Avg HR",
                            value = "${liveWatchBpm ?: gpsState.avgHeartRate} bpm",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                gpsState.statusMessage?.let { msg ->
                    if (gpsState.hasLocationPermission && gpsState.isLocationEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (gpsState.status) {
                                            GpsTrackingStatus.TRACKING -> EmeraldHealthy
                                            GpsTrackingStatus.PAUSED -> CoralHeart
                                            GpsTrackingStatus.IDLE -> MaterialTheme.colorScheme.primary
                                        }
                                    ),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$msg • ${gpsState.routePoints.size} route pts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Controls row
        when (gpsState.status) {
            GpsTrackingStatus.IDLE -> {
                Button(
                    onClick = {
                        if (hasLocationPermission()) {
                            onStart()
                        } else {
                            locationPermissionLauncher.launch(requiredLocationPermissions)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("gps_start_workout_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Live ${gpsState.exerciseType.label}", style = MaterialTheme.typography.labelLarge)
                }
            }

            GpsTrackingStatus.TRACKING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onPause,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("gps_pause_workout_button"),
                    ) {
                        Icon(Icons.Rounded.Pause, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pause")
                    }
                    Button(
                        onClick = onFinishAndSave,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldHealthy),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("gps_finish_workout_button"),
                    ) {
                        Icon(Icons.Rounded.Flag, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Finish & Save")
                    }
                }
            }

            GpsTrackingStatus.PAUSED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onDiscard,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("gps_discard_workout_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, "Discard workout")
                    }
                    Button(
                        onClick = onResume,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("gps_resume_workout_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume")
                    }
                    Button(
                        onClick = onFinishAndSave,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldHealthy),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("gps_finish_workout_button"),
                    ) {
                        Icon(Icons.Rounded.Flag, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            }
        }

        if (liveWatchBpm == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = CoralHeart, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tip: Pair your smartwatch in the Watch HR tab to record live BPM during GPS workouts.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun TelemetryMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
