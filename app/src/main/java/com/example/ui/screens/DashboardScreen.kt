package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppointmentStatus
import com.example.data.model.BloodPressureReading
import com.example.data.model.ClinicAppointment
import com.example.data.model.ExerciseLog
import com.example.data.model.ExerciseType
import com.example.data.model.HealthMetrics
import com.example.data.model.HeartRateReading
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.bmiStatusColors
import com.example.ui.components.bpStatusColors
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatShortDateTime
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoTertiary
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import java.util.Calendar
import java.util.Locale

@Composable
fun DashboardScreen(
    displayName: String,
    profileState: UiState<UserProfile?>,
    exercisesState: UiState<List<ExerciseLog>>,
    heartRateState: UiState<List<HeartRateReading>>,
    appointmentsState: UiState<List<ClinicAppointment>>,
    medicationsState: UiState<List<Medication>>,
    medicationLogsState: UiState<List<MedicationLog>>,
    bloodPressureState: UiState<List<BloodPressureReading>>,
    liveWatchBpm: Int?,
    onOpenLiveGpsTab: () -> Unit,
    onOpenActivityTab: () -> Unit,
    onOpenHeartRateTab: () -> Unit,
    onOpenClinicTab: () -> Unit,
    onOpenMedsTab: () -> Unit,
    onOpenBpTab: () -> Unit,
    onOpenProfileTab: () -> Unit,
    onTakeMedicationNow: (Medication) -> Unit,
) {
    val profile = (profileState as? UiState.Success)?.data
    val exercises = (exercisesState as? UiState.Success)?.data.orEmpty()
    val hrReadings = (heartRateState as? UiState.Success)?.data.orEmpty()
    val appointments = (appointmentsState as? UiState.Success)?.data.orEmpty()
    val medications = (medicationsState as? UiState.Success)?.data.orEmpty()
    val medLogs = (medicationLogsState as? UiState.Success)?.data.orEmpty()
    val bpReadings = (bloodPressureState as? UiState.Success)?.data.orEmpty()

    val nextAppointment = appointments
        .filter { it.status == AppointmentStatus.UPCOMING.name && it.appointmentAtMillis >= System.currentTimeMillis() - 3_600_000L }
        .minByOrNull { it.appointmentAtMillis }

    val latestBp = bpReadings.firstOrNull()
    val latestHr = liveWatchBpm?.toLong() ?: hrReadings.firstOrNull()?.bpm
    val bmi = if (profile != null) HealthMetrics.calculateBmi(profile.weightKg, profile.heightCm) else 0.0
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val takenMedIdsToday = medLogs
        .filter { it.takenAtMillis >= startOfToday && it.status == MedicationLogStatus.TAKEN.name }
        .map { it.medicationId }
        .toSet()

    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val firstName = (profile?.displayName?.ifBlank { displayName } ?: displayName)
        .substringBefore(" ")
        .ifBlank { "there" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero greeting + quick summary card
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0A5C4D),
                                    Color(0xFF127A66),
                                    Color(0xFF1B8F78),
                                )
                            )
                        )
                        .padding(20.dp),
                ) {
                    Column {
                        Text(
                            text = "$greeting, $firstName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Today's lifestyle, vitals & care overview",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HeroMetricTile(
                                label = if (liveWatchBpm != null) "Live HR" else "Heart Rate",
                                value = latestHr?.let { "$it" } ?: "—",
                                unit = "bpm",
                                onClick = onOpenHeartRateTab,
                                modifier = Modifier.weight(1f),
                            )
                            HeroMetricTile(
                                label = "Blood Press.",
                                value = latestBp?.let { "${it.systolic}/${it.diastolic}" } ?: "—",
                                unit = "mmHg",
                                onClick = onOpenBpTab,
                                modifier = Modifier.weight(1f),
                            )
                            HeroMetricTile(
                                label = "BMI",
                                value = if (bmi > 0.0) String.format(Locale.getDefault(), "%.1f", bmi) else "—",
                                unit = if (profile != null) "${profile.weightKg.toInt()} kg" else "Set up",
                                onClick = onOpenProfileTab,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Quick action chips row
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    QuickActionTile("Live GPS", Icons.Rounded.Map, onOpenLiveGpsTab, "quick_live_gps")
                }
                item {
                    QuickActionTile("Log Workout", Icons.AutoMirrored.Rounded.DirectionsRun, onOpenActivityTab, "quick_log_workout")
                }
                item {
                    QuickActionTile("Watch HR", Icons.Rounded.Bluetooth, onOpenHeartRateTab, "quick_watch_hr")
                }
                item {
                    QuickActionTile("Blood Pressure", Icons.Rounded.Speed, onOpenBpTab, "quick_log_bp")
                }
                item {
                    QuickActionTile("Clinic Visit", Icons.Rounded.EventAvailable, onOpenClinicTab, "quick_clinic")
                }
                item {
                    QuickActionTile("Medications", Icons.Rounded.Medication, onOpenMedsTab, "quick_meds")
                }
            }
        }

        // Next Clinic Appointment card
        item {
            SectionHeader(
                title = "Next Clinic Appointment",
                trailing = {
                    FilledTonalButton(
                        onClick = onOpenClinicTab,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Manage")
                    }
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (nextAppointment == null) {
                EmptyStateCard(
                    icon = Icons.Rounded.EventAvailable,
                    title = "No upcoming clinic visits",
                    subtitle = "Schedule your next appointment and set a notification reminder.",
                    actionLabel = "Add Appointment",
                    onAction = onOpenClinicTab,
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenClinicTab),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(IndigoContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                tint = IndigoTertiary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = nextAppointment.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                StatusBadge(
                                    label = formatCountdown(nextAppointment.appointmentAtMillis),
                                    containerColor = IndigoContainer,
                                    contentColor = OnIndigoContainer,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = nextAppointment.clinicName +
                                    (nextAppointment.doctorName?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (nextAppointment.reminderEnabled) EmeraldHealthy else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = formatShortDateTime(nextAppointment.appointmentAtMillis) +
                                        if (nextAppointment.reminderEnabled) " • Reminder on" else " • Reminder off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Today's Medications checklist
        item {
            SectionHeader(
                title = "Today's Medications",
                subtitle = if (medications.isEmpty()) "No schedule yet" else "${takenMedIdsToday.size}/${medications.count { it.active }} taken today",
                trailing = {
                    FilledTonalButton(
                        onClick = onOpenMedsTab,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Schedule")
                    }
                },
            )
        }

        val activeMeds = medications.filter { it.active }
        if (activeMeds.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Medication,
                    title = "No medications scheduled",
                    subtitle = "Add prescriptions or supplements with exact times to log each dose.",
                    actionLabel = "Add Medication",
                    onAction = onOpenMedsTab,
                )
            }
        } else {
            items(activeMeds.take(4), key = { it.id }) { med ->
                val taken = med.id in takenMedIdsToday
                val lastTakenToday = medLogs.firstOrNull {
                    it.medicationId == med.id && it.takenAtMillis >= startOfToday && it.status == MedicationLogStatus.TAKEN.name
                }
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (taken) EmeraldContainer else CoralContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (taken) Icons.Rounded.CheckCircle else Icons.Rounded.Medication,
                                contentDescription = null,
                                tint = if (taken) EmeraldHealthy else CoralHeart,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(med.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${med.dosage} • Scheduled ${med.scheduledTimeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (lastTakenToday != null) {
                                Text(
                                    text = "Taken at ${formatTimeOnly(lastTakenToday.takenAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldHealthy,
                                )
                            }
                        }
                        if (taken) {
                            StatusBadge(
                                label = "Taken",
                                containerColor = EmeraldContainer,
                                contentColor = OnEmeraldContainer,
                            )
                        } else {
                            Button(
                                onClick = { onTakeMedicationNow(med) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("home_take_med_${med.id}"),
                            ) {
                                Text("Take Now")
                            }
                        }
                    }
                }
            }
        }

        // BMI & BP summary row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenBpTab),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.Favorite, null, tint = CoralHeart, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Blood Pressure", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = latestBp?.let { "${it.systolic}/${it.diastolic}" } ?: "No data",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (latestBp != null) {
                            val cat = HealthMetrics.bpCategory(latestBp.systolic.toInt(), latestBp.diastolic.toInt())
                            val (bg, fg, _) = bpStatusColors(cat)
                            StatusBadge(cat.shortLabel, bg, fg)
                        } else {
                            Text("Tap to log", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenProfileTab),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.MonitorWeight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Body Mass Index", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (bmi > 0.0) String.format(Locale.getDefault(), "%.1f", bmi) else "Set up",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (profile != null && bmi > 0.0) {
                            val cat = HealthMetrics.bmiCategory(bmi)
                            val (bg, fg, _) = bmiStatusColors(cat)
                            StatusBadge(cat.label, bg, fg)
                        } else {
                            Text("Add height/weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // Recent Exercises
        item {
            SectionHeader(
                title = "Recent Exercises",
                subtitle = "${exercises.size} logged sessions",
                trailing = {
                    FilledTonalButton(
                        onClick = onOpenActivityTab,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Log")
                    }
                },
            )
        }

        if (exercises.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                    title = "Start your fitness log",
                    subtitle = "Record walking, cycling, gym sessions, and heart rate zones.",
                    actionLabel = "Log First Exercise",
                    onAction = onOpenActivityTab,
                )
            }
        } else {
            items(exercises.take(3), key = { it.id }) { ex ->
                val exType = ExerciseType.fromRaw(ex.type)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenActivityTab),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = exerciseIcon(exType),
                                contentDescription = exType.label,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ex.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${exType.label} • ${ex.durationMinutes} min" +
                                    (ex.distanceKm?.let { " • ${String.format(Locale.getDefault(), "%.1f", it)} km" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ex.avgHeartRate?.let { hr ->
                            StatusBadge("$hr bpm", CoralContainer, OnCoralContainer)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    unit: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier
            .height(82.dp)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

fun exerciseIcon(type: ExerciseType): ImageVector = when (type) {
    ExerciseType.WALKING -> Icons.AutoMirrored.Rounded.DirectionsWalk
    ExerciseType.CYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike
    ExerciseType.GYM -> Icons.Rounded.FitnessCenter
    ExerciseType.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExerciseType.SWIMMING -> Icons.Rounded.Pool
    ExerciseType.YOGA -> Icons.Rounded.SelfImprovement
    ExerciseType.OTHER -> Icons.Rounded.Favorite
}
