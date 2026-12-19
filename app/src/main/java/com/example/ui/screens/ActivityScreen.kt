package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ble.BleConnectionState
import com.example.ble.BleHeartRateDevice
import com.example.ble.BleHeartRateUiState
import com.example.data.model.ExerciseLog
import com.example.data.model.ExerciseType
import com.example.data.model.HealthMetrics
import com.example.data.model.HeartRateContext
import com.example.data.model.HeartRateReading
import com.example.data.model.HeartRateSource
import com.example.data.model.UiState
import com.example.location.GpsWorkoutState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.ExerciseRoutePreviewDialog
import com.example.ui.components.HeartRateWaveChart
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatShortDateTime
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import java.util.Locale

@Composable
fun ActivityScreen(
    initialSubTab: Int,
    onSubTabChanged: (Int) -> Unit,
    exercisesState: UiState<List<ExerciseLog>>,
    heartRateState: UiState<List<HeartRateReading>>,
    bleState: BleHeartRateUiState,
    gpsState: GpsWorkoutState,
    userWeightKg: Double,
    requiredLocationPermissions: Array<String>,
    hasLocationPermission: () -> Boolean,
    onRefreshGps: () -> Unit,
    onSelectGpsExerciseType: (ExerciseType) -> Unit,
    onStartGps: () -> Unit,
    onPauseGps: () -> Unit,
    onResumeGps: () -> Unit,
    onDiscardGps: () -> Unit,
    onFinishAndSaveGps: () -> Unit,
    requiredBlePermissions: Array<String>,
    hasBlePermissions: () -> Boolean,
    onRefreshBle: () -> Unit,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onConnectDevice: (BleHeartRateDevice) -> Unit,
    onDisconnectDevice: () -> Unit,
    onSaveExercise: (
        existingId: String?,
        type: ExerciseType,
        title: String,
        durationMinutes: Long,
        distanceKm: Double?,
        caloriesBurned: Long?,
        avgHeartRate: Long?,
        maxHeartRate: Long?,
        notes: String?,
        performedAtMillis: Long,
    ) -> Unit,
    onDeleteExercise: (String) -> Unit,
    onSaveHeartRate: (Long, HeartRateSource, HeartRateContext, String?, String?) -> Unit,
    onDeleteHeartRate: (String) -> Unit,
) {
    var selectedTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    var showExerciseDialog by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<ExerciseLog?>(null) }
    var previewRouteExercise by remember { mutableStateOf<ExerciseLog?>(null) }
    var showManualHrDialog by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf<ExerciseType?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onRefreshBle()
        if (results.values.all { it }) {
            onStartBleScan()
        }
    }

    LaunchedEffect(Unit) {
        onRefreshBle()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-tab switcher: Live GPS | Exercises | Watch HR
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    onSubTabChanged(0)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                modifier = Modifier.testTag("activity_tab_live_gps"),
            ) {
                Text("Live GPS", maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    onSubTabChanged(1)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                modifier = Modifier.testTag("activity_tab_exercises"),
            ) {
                Text("Log", maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 2,
                onClick = {
                    selectedTab = 2
                    onSubTabChanged(2)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                modifier = Modifier.testTag("activity_tab_heart_rate"),
            ) {
                Text("Watch HR", maxLines = 1)
            }
        }

        when (selectedTab) {
            0 -> LiveGpsWorkoutTabContent(
                gpsState = gpsState,
                userWeightKg = userWeightKg,
                liveWatchBpm = bleState.currentBpm,
                requiredLocationPermissions = requiredLocationPermissions,
                hasLocationPermission = hasLocationPermission,
                onRefreshGps = onRefreshGps,
                onSelectExerciseType = onSelectGpsExerciseType,
                onStart = onStartGps,
                onPause = onPauseGps,
                onResume = onResumeGps,
                onDiscard = onDiscardGps,
                onFinishAndSave = {
                    onFinishAndSaveGps()
                    selectedTab = 1
                    onSubTabChanged(1)
                },
            )
            1 -> ExercisesTabContent(
                exercisesState = exercisesState,
                selectedFilter = selectedFilter,
                onSelectFilter = { selectedFilter = it },
                onAddClick = {
                    editingExercise = null
                    showExerciseDialog = true
                },
                onEditClick = { ex ->
                    editingExercise = ex
                    showExerciseDialog = true
                },
                onViewRouteClick = { ex ->
                    previewRouteExercise = ex
                },
                onDeleteClick = onDeleteExercise,
            )
            else -> HeartRateWatchTabContent(
                bleState = bleState,
                heartRateState = heartRateState,
                onScanClick = {
                    if (hasBlePermissions()) {
                        onStartBleScan()
                    } else {
                        permissionLauncher.launch(requiredBlePermissions)
                    }
                },
                onStopScanClick = onStopBleScan,
                onConnectDevice = onConnectDevice,
                onDisconnectDevice = onDisconnectDevice,
                onSaveLiveBpm = { bpm, ctx ->
                    onSaveHeartRate(bpm.toLong(), HeartRateSource.BLE_WATCH, ctx, bleState.connectedDeviceName, null)
                },
                onOpenManualDialog = { showManualHrDialog = true },
                onDeleteReading = onDeleteHeartRate,
            )
        }
    }

    previewRouteExercise?.let { ex ->
        ExerciseRoutePreviewDialog(
            exercise = ex,
            onDismiss = { previewRouteExercise = null },
        )
    }

    if (showExerciseDialog) {
        ExerciseEditorDialog(
            existing = editingExercise,
            suggestedAvgHr = bleState.currentBpm,
            onDismiss = { showExerciseDialog = false },
            onSave = { type, title, dur, dist, cal, avgHr, maxHr, notes, whenMs ->
                onSaveExercise(editingExercise?.id, type, title, dur, dist, cal, avgHr, maxHr, notes, whenMs)
                showExerciseDialog = false
            },
        )
    }

    if (showManualHrDialog) {
        ManualHeartRateDialog(
            defaultBpm = bleState.currentBpm,
            onDismiss = { showManualHrDialog = false },
            onSave = { bpm, ctx, notes ->
                onSaveHeartRate(bpm, HeartRateSource.MANUAL, ctx, null, notes)
                showManualHrDialog = false
            },
        )
    }
}

@Composable
private fun ExercisesTabContent(
    exercisesState: UiState<List<ExerciseLog>>,
    selectedFilter: ExerciseType?,
    onSelectFilter: (ExerciseType?) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (ExerciseLog) -> Unit,
    onViewRouteClick: (ExerciseLog) -> Unit,
    onDeleteClick: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Workout Log", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_exercise_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Exercise")
                }
            }
        }

        // Filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { onSelectFilter(null) },
                    label = { Text("All") },
                    modifier = Modifier.height(48.dp),
                )
                listOf(
                    ExerciseType.WALKING,
                    ExerciseType.CYCLING,
                    ExerciseType.GYM,
                    ExerciseType.RUNNING,
                    ExerciseType.SWIMMING,
                    ExerciseType.YOGA,
                ).forEach { type ->
                    FilterChip(
                        selected = selectedFilter == type,
                        onClick = { onSelectFilter(if (selectedFilter == type) null else type) },
                        label = { Text(type.label) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
        }

        when (exercisesState) {
            is UiState.Loading -> item { LoadingStateBox("Loading workouts...") }
            is UiState.Error -> item { ErrorStateBanner(exercisesState.message) }
            is UiState.Success -> {
                val filtered = if (selectedFilter == null) exercisesState.data else {
                    exercisesState.data.filter { it.type == selectedFilter.name }
                }
                val totalMinutes = filtered.sumOf { it.durationMinutes }
                val totalKm = filtered.mapNotNull { it.distanceKm }.sum()
                val totalCal = filtered.mapNotNull { it.caloriesBurned }.sum()

                if (filtered.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniStatCard("Sessions", "${filtered.size}", Modifier.weight(1f))
                            MiniStatCard("Minutes", "$totalMinutes", Modifier.weight(1f))
                            MiniStatCard(
                                "Distance",
                                if (totalKm > 0.0) String.format(Locale.getDefault(), "%.1f km", totalKm) else "—",
                                Modifier.weight(1f),
                            )
                            MiniStatCard(
                                "Calories",
                                if (totalCal > 0L) "$totalCal" else "—",
                                Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                            title = if (selectedFilter == null) "No exercises logged yet" else "No ${selectedFilter.label} sessions",
                            subtitle = "Track walking, cycling, gym training, duration, distance, and heart rate.",
                            actionLabel = "Log Exercise",
                            onAction = onAddClick,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { ex ->
                        ExerciseCard(
                            exercise = ex,
                            onEdit = { onEditClick(ex) },
                            onViewRoute = { onViewRouteClick(ex) },
                            onDelete = { onDeleteClick(ex.id) },
                        )
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ExerciseCard(
    exercise: ExerciseLog,
    onEdit: () -> Unit,
    onViewRoute: () -> Unit,
    onDelete: () -> Unit,
) {
    val type = ExerciseType.fromRaw(exercise.type)
    val hasRoute = !exercise.routePolyline.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = if (hasRoute) onViewRoute else onEdit),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = exerciseIcon(type),
                        contentDescription = type.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(exercise.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${type.label} • ${formatShortDateTime(exercise.performedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasRoute) {
                    IconButton(onClick = onViewRoute) {
                        Icon(Icons.Rounded.Map, "View GPS route map", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, "Edit exercise", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        "Delete exercise",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusBadge("${exercise.durationMinutes} min", MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.onSurface)
                exercise.distanceKm?.let {
                    StatusBadge("${String.format(Locale.getDefault(), "%.2f", it)} km", IndigoContainer, OnIndigoContainer)
                }
                exercise.avgPaceSecPerKm?.takeIf { it > 0L }?.let {
                    StatusBadge("${HealthMetrics.formatPace(it)}/km", EmeraldContainer, OnEmeraldContainer)
                }
                exercise.avgHeartRate?.let {
                    StatusBadge("Avg $it bpm", CoralContainer, OnCoralContainer)
                }
                if (hasRoute) {
                    StatusBadge("GPS", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            exercise.notes?.takeIf { it.isNotBlank() }?.let { note ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HeartRateWatchTabContent(
    bleState: BleHeartRateUiState,
    heartRateState: UiState<List<HeartRateReading>>,
    onScanClick: () -> Unit,
    onStopScanClick: () -> Unit,
    onConnectDevice: (BleHeartRateDevice) -> Unit,
    onDisconnectDevice: () -> Unit,
    onSaveLiveBpm: (Int, HeartRateContext) -> Unit,
    onOpenManualDialog: () -> Unit,
    onDeleteReading: (String) -> Unit,
) {
    var selectedContext by remember { mutableStateOf(HeartRateContext.RESTING) }
    val statusBg by animateColorAsState(
        when (bleState.connectionState) {
            BleConnectionState.CONNECTED -> EmeraldContainer
            BleConnectionState.SCANNING, BleConnectionState.CONNECTING -> IndigoContainer
            BleConnectionState.BLUETOOTH_OFF, BleConnectionState.PERMISSION_REQUIRED -> AmberContainer
            BleConnectionState.ERROR, BleConnectionState.UNAVAILABLE -> CoralContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "ble_status_bg",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Watch hero card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_watch_banner_1797654137127),
                        contentDescription = "Bluetooth smartwatch heart rate sensor",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp),
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when (bleState.connectionState) {
                                        BleConnectionState.CONNECTED -> Icons.Rounded.BluetoothConnected
                                        BleConnectionState.SCANNING -> Icons.Rounded.BluetoothSearching
                                        BleConnectionState.BLUETOOTH_OFF, BleConnectionState.UNAVAILABLE -> Icons.Rounded.BluetoothDisabled
                                        else -> Icons.Rounded.Bluetooth
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = bleState.connectedDeviceName ?: "Smartwatch Link (BLE)",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            StatusBadge(
                                label = bleState.connectionState.name.replace('_', ' '),
                                containerColor = statusBg,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        bleState.statusMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (bleState.connectionState) {
                                BleConnectionState.SCANNING -> {
                                    OutlinedButton(
                                        onClick = onStopScanClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ble_stop_scan_button"),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Stop Scan")
                                    }
                                }
                                BleConnectionState.CONNECTED, BleConnectionState.CONNECTING -> {
                                    OutlinedButton(
                                        onClick = onDisconnectDevice,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ble_disconnect_button"),
                                    ) {
                                        Text("Disconnect")
                                    }
                                }
                                else -> {
                                    Button(
                                        onClick = onScanClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("ble_scan_button"),
                                    ) {
                                        Icon(Icons.Rounded.BluetoothSearching, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Scan Watch")
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenManualDialog,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("manual_hr_button"),
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Log Manual")
                            }
                        }
                    }
                }
            }
        }

        // Live BPM readout card when connected or samples exist
        if (bleState.currentBpm != null || bleState.connectionState == BleConnectionState.CONNECTED) {
            item {
                val bpm = bleState.currentBpm
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Favorite, null, tint = CoralHeart, modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = bpm?.let { "$it" } ?: "--",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("BPM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            bpm?.let {
                                StatusBadge(
                                    label = HealthMetrics.heartRateZoneLabel(it),
                                    containerColor = CoralContainer,
                                    contentColor = OnCoralContainer,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HeartRateWaveChart(samples = bleState.bpmHistory)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HeartRateContext.entries.forEach { ctx ->
                                FilterChip(
                                    selected = selectedContext == ctx,
                                    onClick = { selectedContext = ctx },
                                    label = { Text(ctx.label) },
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { bpm?.let { onSaveLiveBpm(it, selectedContext) } },
                            enabled = bpm != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_live_bpm_button"),
                        ) {
                            Text("Save Live Reading to Log")
                        }
                    }
                }
            }
        }

        // Discovered BLE watches
        if (bleState.discoveredDevices.isNotEmpty() && bleState.connectionState != BleConnectionState.CONNECTED) {
            item {
                SectionHeader("Nearby Smartwatches", "Uses standard BLE Heart Rate Service (0x180D)")
            }
            items(bleState.discoveredDevices, key = { it.address }) { dev ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConnectDevice(dev) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Watch, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.titleMedium)
                            Text("${dev.address} • ${dev.rssi} dBm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Connect", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // History
        item {
            SectionHeader("Heart Rate History")
        }

        when (heartRateState) {
            is UiState.Loading -> item { LoadingStateBox("Loading heart rate readings...") }
            is UiState.Error -> item { ErrorStateBanner(heartRateState.message) }
            is UiState.Success -> {
                if (heartRateState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Favorite,
                            title = "No heart rate logs yet",
                            subtitle = "Pair a BLE smartwatch above or tap Log Manual to record a reading.",
                            actionLabel = "Log Manual Reading",
                            onAction = onOpenManualDialog,
                        )
                    }
                } else {
                    items(heartRateState.data, key = { it.id }) { reading ->
                        val source = HeartRateSource.fromRaw(reading.source)
                        val ctx = HeartRateContext.fromRaw(reading.context)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(CoralContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${reading.bpm}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = OnCoralContainer,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text("${reading.bpm} bpm", style = MaterialTheme.typography.titleMedium)
                                        StatusBadge(
                                            label = HealthMetrics.heartRateZoneLabel(reading.bpm.toInt()),
                                            containerColor = EmeraldContainer,
                                            contentColor = OnEmeraldContainer,
                                        )
                                    }
                                    Text(
                                        text = "${ctx.label} • ${reading.deviceName ?: source.label} • ${formatShortDateTime(reading.recordedAtMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    reading.notes?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { onDeleteReading(reading.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        "Delete heart rate reading",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun MiniStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseEditorDialog(
    existing: ExerciseLog?,
    suggestedAvgHr: Int?,
    onDismiss: () -> Unit,
    onSave: (ExerciseType, String, Long, Double?, Long?, Long?, Long?, String?, Long) -> Unit,
) {
    var type by remember { mutableStateOf(existing?.let { ExerciseType.fromRaw(it.type) } ?: ExerciseType.WALKING) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var duration by remember { mutableStateOf(existing?.durationMinutes?.toString() ?: "30") }
    var distance by remember { mutableStateOf(existing?.distanceKm?.toString() ?: "") }
    var calories by remember { mutableStateOf(existing?.caloriesBurned?.toString() ?: "") }
    var avgHr by remember { mutableStateOf(existing?.avgHeartRate?.toString() ?: suggestedAvgHr?.toString() ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Log Exercise" else "Edit Exercise") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ExerciseType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (e.g., Morning Park Walk)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("exercise_title_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter(Char::isDigit) },
                        label = { Text("Minutes *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = distance,
                        onValueChange = { distance = it },
                        label = { Text("Distance (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = calories,
                        onValueChange = { calories = it.filter(Char::isDigit) },
                        label = { Text("Calories") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = avgHr,
                        onValueChange = { avgHr = it.filter(Char::isDigit) },
                        label = { Text("Avg HR (bpm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val durVal = duration.toLongOrNull()
                    val distVal = distance.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                    val calVal = calories.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
                    val hrVal = avgHr.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
                    val cleanTitle = title.trim().ifEmpty { "${type.label} Session" }
                    when {
                        durVal == null || durVal !in 1L..1440L -> error = "Enter valid duration (1–1440 min)."
                        distVal != null && distVal !in 0.0..1000.0 -> error = "Distance must be 0–1000 km."
                        calVal != null && calVal !in 0L..20000L -> error = "Calories must be 0–20000."
                        hrVal != null && hrVal !in 30L..250L -> error = "Avg HR must be 30–250 bpm."
                        else -> onSave(
                            type,
                            cleanTitle,
                            durVal,
                            distVal,
                            calVal,
                            hrVal,
                            null,
                            notes.trim().ifEmpty { null },
                            existing?.performedAtMillis ?: System.currentTimeMillis(),
                        )
                    }
                },
                modifier = Modifier.testTag("save_exercise_confirm"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualHeartRateDialog(
    defaultBpm: Int?,
    onDismiss: () -> Unit,
    onSave: (Long, HeartRateContext, String?) -> Unit,
) {
    var bpmText by remember { mutableStateOf(defaultBpm?.toString() ?: "") }
    var context by remember { mutableStateOf(HeartRateContext.RESTING) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Heart Rate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = bpmText,
                    onValueChange = { bpmText = it.filter(Char::isDigit) },
                    label = { Text("Heart Rate (BPM) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_hr_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeartRateContext.entries.forEach { ctx ->
                        FilterChip(
                            selected = context == ctx,
                            onClick = { context = ctx },
                            label = { Text(ctx.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bpm = bpmText.toLongOrNull()
                    if (bpm == null || bpm !in 25L..260L) {
                        error = "Enter a BPM reading between 25 and 260."
                    } else {
                        onSave(bpm, context, notes.trim().ifEmpty { null })
                    }
                },
                modifier = Modifier.testTag("save_manual_hr_confirm"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
