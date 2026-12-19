package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppointmentStatus
import com.example.data.model.BloodPressureReading
import com.example.data.model.BpArm
import com.example.data.model.ClinicAppointment
import com.example.data.model.HealthMetrics
import com.example.data.model.Medication
import com.example.data.model.MedicationFrequency
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.UiState
import com.example.notifications.ReminderScheduler
import com.example.ui.components.BloodPressureTrendChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.bpStatusColors
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatShortDate
import com.example.ui.components.formatShortDateTime
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoTertiary
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import java.util.Calendar
import java.util.TimeZone

@Composable
fun CareScreen(
    initialSubTab: Int,
    onSubTabChanged: (Int) -> Unit,
    appointmentsState: UiState<List<ClinicAppointment>>,
    medicationsState: UiState<List<Medication>>,
    medicationLogsState: UiState<List<MedicationLog>>,
    bloodPressureState: UiState<List<BloodPressureReading>>,
    onSaveAppointment: (
        existingId: String?,
        title: String,
        clinicName: String,
        doctorName: String?,
        location: String?,
        notes: String?,
        appointmentAtMillis: Long,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Long,
        status: AppointmentStatus,
    ) -> Unit,
    onToggleAppointmentReminder: (ClinicAppointment, Boolean) -> Unit,
    onMarkAppointmentStatus: (ClinicAppointment, AppointmentStatus) -> Unit,
    onDeleteAppointment: (String) -> Unit,
    onTestNotification: () -> Unit,
    onSaveMedication: (
        existingId: String?,
        name: String,
        dosage: String,
        frequency: MedicationFrequency,
        scheduledTimeMinutes: Long,
        notes: String?,
        active: Boolean,
        reminderEnabled: Boolean,
    ) -> Unit,
    onToggleMedicationReminder: (Medication, Boolean) -> Unit,
    onDeleteMedication: (String) -> Unit,
    onLogMedicationDose: (Medication, MedicationLogStatus, Long, String?) -> Unit,
    onDeleteMedicationLog: (String) -> Unit,
    onAddBloodPressure: (Long, Long, Long?, BpArm?, String?) -> Unit,
    onDeleteBloodPressure: (String) -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    var showApptDialog by remember { mutableStateOf(false) }
    var editingAppt by remember { mutableStateOf<ClinicAppointment?>(null) }
    var showMedDialog by remember { mutableStateOf(false) }
    var editingMed by remember { mutableStateOf<Medication?>(null) }
    var showBpDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onTestNotification()
    }

    fun requestNotificationsIfNeeded(onReady: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onReady()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0; onSubTabChanged(0) },
                shape = SegmentedButtonDefaults.itemShape(0, 3),
                modifier = Modifier.testTag("care_tab_clinic"),
            ) {
                Text("Clinic", maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1; onSubTabChanged(1) },
                shape = SegmentedButtonDefaults.itemShape(1, 3),
                modifier = Modifier.testTag("care_tab_meds"),
            ) {
                Text("Meds", maxLines = 1)
            }
            SegmentedButton(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2; onSubTabChanged(2) },
                shape = SegmentedButtonDefaults.itemShape(2, 3),
                modifier = Modifier.testTag("care_tab_bp"),
            ) {
                Text("BP", maxLines = 1)
            }
        }

        when (selectedTab) {
            0 -> ClinicAppointmentsTab(
                state = appointmentsState,
                onAddClick = { editingAppt = null; showApptDialog = true },
                onEditClick = { appt -> editingAppt = appt; showApptDialog = true },
                onToggleReminder = { appt, enabled ->
                    if (enabled) requestNotificationsIfNeeded { onToggleAppointmentReminder(appt, true) }
                    else onToggleAppointmentReminder(appt, false)
                },
                onMarkStatus = onMarkAppointmentStatus,
                onDelete = onDeleteAppointment,
                onTestNotification = { requestNotificationsIfNeeded(onTestNotification) },
            )
            1 -> MedicationsTab(
                medicationsState = medicationsState,
                logsState = medicationLogsState,
                onAddClick = { editingMed = null; showMedDialog = true },
                onEditClick = { med -> editingMed = med; showMedDialog = true },
                onToggleReminder = { med, enabled ->
                    if (enabled) requestNotificationsIfNeeded { onToggleMedicationReminder(med, true) }
                    else onToggleMedicationReminder(med, false)
                },
                onTakeNow = { med -> onLogMedicationDose(med, MedicationLogStatus.TAKEN, System.currentTimeMillis(), null) },
                onSkipNow = { med -> onLogMedicationDose(med, MedicationLogStatus.SKIPPED, System.currentTimeMillis(), null) },
                onDeleteMedication = onDeleteMedication,
                onDeleteLog = onDeleteMedicationLog,
            )
            else -> BloodPressureTab(
                state = bloodPressureState,
                onAddClick = { showBpDialog = true },
                onDelete = onDeleteBloodPressure,
            )
        }
    }

    if (showApptDialog) {
        AppointmentEditorDialog(
            existing = editingAppt,
            onDismiss = { showApptDialog = false },
            onSave = { title, clinic, doc, loc, notes, atMs, remOn, remMins, status ->
                if (remOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !ReminderScheduler.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                onSaveAppointment(editingAppt?.id, title, clinic, doc, loc, notes, atMs, remOn, remMins, status)
                showApptDialog = false
            },
        )
    }

    if (showMedDialog) {
        MedicationEditorDialog(
            existing = editingMed,
            onDismiss = { showMedDialog = false },
            onSave = { name, dosage, freq, mins, notes, active, remOn ->
                if (remOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !ReminderScheduler.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                onSaveMedication(editingMed?.id, name, dosage, freq, mins, notes, active, remOn)
                showMedDialog = false
            },
        )
    }

    if (showBpDialog) {
        BloodPressureDialog(
            onDismiss = { showBpDialog = false },
            onSave = { sys, dia, pulse, arm, notes ->
                onAddBloodPressure(sys, dia, pulse, arm, notes)
                showBpDialog = false
            },
        )
    }
}

@Composable
private fun ClinicAppointmentsTab(
    state: UiState<List<ClinicAppointment>>,
    onAddClick: () -> Unit,
    onEditClick: (ClinicAppointment) -> Unit,
    onToggleReminder: (ClinicAppointment, Boolean) -> Unit,
    onMarkStatus: (ClinicAppointment, AppointmentStatus) -> Unit,
    onDelete: (String) -> Unit,
    onTestNotification: () -> Unit,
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
                Text("Clinic Visits", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onTestNotification,
                        modifier = Modifier.testTag("test_notification_button"),
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = "Send test reminder notification",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Button(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_appointment_button"),
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Visit")
                    }
                }
            }
        }

        when (state) {
            is UiState.Loading -> item { LoadingStateBox("Loading appointments...") }
            is UiState.Error -> item { ErrorStateBanner(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.EventAvailable,
                            title = "No clinic appointments yet",
                            subtitle = "Add upcoming check-ups and enable notification reminders so you never miss a visit.",
                            actionLabel = "Add Clinic Appointment",
                            onAction = onAddClick,
                        )
                    }
                } else {
                    items(state.data, key = { it.id }) { appt ->
                        val status = AppointmentStatus.fromRaw(appt.status)
                        val isUpcoming = status == AppointmentStatus.UPCOMING
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditClick(appt) },
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isUpcoming) IndigoContainer else EmeraldContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isUpcoming) Icons.Rounded.EventAvailable else Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isUpcoming) IndigoTertiary else EmeraldHealthy,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(appt.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = appt.clinicName + (appt.doctorName?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formatShortDateTime(appt.appointmentAtMillis),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        appt.location?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    StatusBadge(
                                        label = if (isUpcoming) formatCountdown(appt.appointmentAtMillis) else status.label,
                                        containerColor = if (isUpcoming) IndigoContainer else EmeraldContainer,
                                        contentColor = if (isUpcoming) OnIndigoContainer else OnEmeraldContainer,
                                    )
                                }

                                appt.notes?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = appt.reminderEnabled,
                                            onCheckedChange = { onToggleReminder(appt, it) },
                                            enabled = isUpcoming,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Alert ${reminderOffsetLabel(appt.reminderMinutesBefore)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row {
                                        if (isUpcoming) {
                                            IconButton(onClick = { onMarkStatus(appt, AppointmentStatus.COMPLETED) }) {
                                                Icon(Icons.Rounded.CheckCircle, "Mark completed", tint = EmeraldHealthy)
                                            }
                                        }
                                        IconButton(onClick = { onEditClick(appt) }) {
                                            Icon(Icons.Rounded.Edit, "Edit appointment", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onDelete(appt.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete appointment", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                        }
                                    }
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
private fun MedicationsTab(
    medicationsState: UiState<List<Medication>>,
    logsState: UiState<List<MedicationLog>>,
    onAddClick: () -> Unit,
    onEditClick: (Medication) -> Unit,
    onToggleReminder: (Medication, Boolean) -> Unit,
    onTakeNow: (Medication) -> Unit,
    onSkipNow: (Medication) -> Unit,
    onDeleteMedication: (String) -> Unit,
    onDeleteLog: (String) -> Unit,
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
                Text("Medications", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_medication_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Med")
                }
            }
        }

        when (medicationsState) {
            is UiState.Loading -> item { LoadingStateBox("Loading medications...") }
            is UiState.Error -> item { ErrorStateBanner(medicationsState.message) }
            is UiState.Success -> {
                if (medicationsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Medication,
                            title = "No medications added",
                            subtitle = "Track prescriptions, dosages, daily schedule times, and log exactly when taken.",
                            actionLabel = "Add First Medication",
                            onAction = onAddClick,
                        )
                    }
                } else {
                    items(medicationsState.data, key = { it.id }) { med ->
                        val freq = MedicationFrequency.fromRaw(med.frequency)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Medication, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(med.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${med.dosage} • ${freq.label} • ${med.scheduledTimeLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onEditClick(med) }) {
                                        Icon(Icons.Rounded.Edit, "Edit medication", modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onDeleteMedication(med.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete medication", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                    }
                                }
                                med.notes?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = med.reminderEnabled,
                                            onCheckedChange = { onToggleReminder(med, it) },
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Daily alert", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onSkipNow(med) },
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("Skip")
                                        }
                                        Button(
                                            onClick = { onTakeNow(med) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("take_med_${med.id}"),
                                        ) {
                                            Text("Take Now")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader("Dose History", "Exact times you recorded taking medication")
        }

        when (logsState) {
            is UiState.Loading -> item { LoadingStateBox("Loading dose history...") }
            is UiState.Error -> item { ErrorStateBanner(logsState.message) }
            is UiState.Success -> {
                if (logsState.data.isEmpty()) {
                    item {
                        Text(
                            "No doses logged yet. Tap Take Now on any medication above to record the exact time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    items(logsState.data.take(20), key = { it.id }) { log ->
                        val taken = log.status == MedicationLogStatus.TAKEN.name
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (taken) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = if (taken) EmeraldHealthy else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${log.medicationName} (${log.dosage})", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${if (taken) "Taken" else "Skipped"} at ${formatShortDateTime(log.takenAtMillis)} • Scheduled ${log.scheduledTimeLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusBadge(
                                    label = if (taken) "Taken" else "Skipped",
                                    containerColor = if (taken) EmeraldContainer else AmberContainer,
                                    contentColor = if (taken) OnEmeraldContainer else OnAmberContainer,
                                )
                                IconButton(onClick = { onDeleteLog(log.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete log", modifier = Modifier.size(18.dp))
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
private fun BloodPressureTab(
    state: UiState<List<BloodPressureReading>>,
    onAddClick: () -> Unit,
    onDelete: (String) -> Unit,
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
                Text("Blood Pressure", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_bp_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log BP")
                }
            }
        }

        when (state) {
            is UiState.Loading -> item { LoadingStateBox("Loading blood pressure...") }
            is UiState.Error -> item { ErrorStateBanner(state.message) }
            is UiState.Success -> {
                val readings = state.data
                if (readings.isNotEmpty()) {
                    val latest = readings.first()
                    val cat = HealthMetrics.bpCategory(latest.systolic.toInt(), latest.diastolic.toInt())
                    val (bg, fg, accent) = bpStatusColors(cat)
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text("Latest Reading", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = "${latest.systolic}/${latest.diastolic}",
                                                style = MaterialTheme.typography.displayMedium,
                                                color = accent,
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "mmHg",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(bottom = 5.dp),
                                            )
                                        }
                                    }
                                    StatusBadge(cat.shortLabel, bg, fg)
                                }
                                latest.pulse?.let {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Favorite, null, tint = CoralHeart, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pulse $it bpm", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                BloodPressureTrendChart(readings = readings)
                            }
                        }
                    }
                }

                if (readings.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Speed,
                            title = "No blood pressure logs yet",
                            subtitle = "Record systolic, diastolic, and pulse readings to track cardiovascular trends.",
                            actionLabel = "Log First Reading",
                            onAction = onAddClick,
                        )
                    }
                } else {
                    items(readings, key = { it.id }) { r ->
                        val cat = HealthMetrics.bpCategory(r.systolic.toInt(), r.diastolic.toInt())
                        val (bg, fg, _) = bpStatusColors(cat)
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "${r.systolic}/${r.diastolic} mmHg",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        )
                                        StatusBadge(cat.shortLabel, bg, fg)
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val armLabel = r.arm?.let { BpArm.fromRaw(it).label }
                                    Text(
                                        text = listOfNotNull(
                                            formatShortDateTime(r.recordedAtMillis),
                                            r.pulse?.let { "$it bpm" },
                                            armLabel,
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    r.notes?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { onDelete(r.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete BP reading", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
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

private fun reminderOffsetLabel(minutes: Long): String = when (minutes) {
    0L -> "at time"
    30L -> "30m before"
    60L -> "1h before"
    1440L -> "1 day before"
    else -> "${minutes}m before"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppointmentEditorDialog(
    existing: ClinicAppointment?,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String?, String?, Long, Boolean, Long, AppointmentStatus) -> Unit,
) {
    val defaultCal = remember(existing) {
        Calendar.getInstance().apply {
            if (existing != null) timeInMillis = existing.appointmentAtMillis
            else {
                add(Calendar.DAY_OF_YEAR, 3)
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var clinic by remember { mutableStateOf(existing?.clinicName ?: "") }
    var doctor by remember { mutableStateOf(existing?.doctorName ?: "") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedDateMillis by remember { mutableStateOf(defaultCal.timeInMillis) }
    var selectedHour by remember { mutableStateOf(defaultCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableStateOf(defaultCal.get(Calendar.MINUTE)) }
    var reminderEnabled by remember { mutableStateOf(existing?.reminderEnabled ?: true) }
    var reminderOffset by remember { mutableStateOf(existing?.reminderMinutesBefore ?: 60L) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val combinedMillis = remember(selectedDateMillis, selectedHour, selectedMinute) {
        Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Clinic Appointment" else "Edit Appointment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Visit Reason / Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("appt_title_input"),
                )
                OutlinedTextField(
                    value = clinic,
                    onValueChange = { clinic = it },
                    label = { Text("Clinic / Hospital *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("appt_clinic_input"),
                )
                OutlinedTextField(
                    value = doctor,
                    onValueChange = { doctor = it },
                    label = { Text("Doctor Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Room / Address (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(formatShortDate(combinedMillis), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(formatTimeOnly(combinedMillis), maxLines = 1)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Notification Reminder", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                if (reminderEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30L to "30m", 60L to "1h", 1440L to "1 day", 0L to "At time").forEach { (mins, label) ->
                            FilterChip(
                                selected = reminderOffset == mins,
                                onClick = { reminderOffset = mins },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Questions for doctor") },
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
                    when {
                        title.trim().isEmpty() -> error = "Please enter the visit title."
                        clinic.trim().isEmpty() -> error = "Please enter the clinic name."
                        else -> onSave(
                            title.trim(),
                            clinic.trim(),
                            doctor.trim().ifEmpty { null },
                            location.trim().ifEmpty { null },
                            notes.trim().ifEmpty { null },
                            combinedMillis,
                            reminderEnabled,
                            reminderOffset,
                            existing?.let { AppointmentStatus.fromRaw(it.status) } ?: AppointmentStatus.UPCOMING,
                        )
                    }
                },
                modifier = Modifier.testTag("save_appointment_confirm"),
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let { utcMillis ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = utcMillis
                            }
                            selectedDateMillis = Calendar.getInstance().apply {
                                set(utcCal.get(Calendar.YEAR), utcCal.get(Calendar.MONTH), utcCal.get(Calendar.DAY_OF_MONTH))
                            }.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(initialHour = selectedHour, initialMinute = selectedMinute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Appointment Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    selectedHour = timeState.hour
                    selectedMinute = timeState.minute
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MedicationEditorDialog(
    existing: Medication?,
    onDismiss: () -> Unit,
    onSave: (String, String, MedicationFrequency, Long, String?, Boolean, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var dosage by remember { mutableStateOf(existing?.dosage ?: "") }
    var freq by remember { mutableStateOf(existing?.let { MedicationFrequency.fromRaw(it.frequency) } ?: MedicationFrequency.DAILY) }
    var scheduledMinutes by remember { mutableStateOf(existing?.scheduledTimeMinutes ?: 480L) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var reminderEnabled by remember { mutableStateOf(existing?.reminderEnabled ?: true) }
    var showTimePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Medication" else "Edit Medication") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Medication Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("med_name_input"),
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage (e.g., 500 mg, 1 tablet) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("med_dosage_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MedicationFrequency.entries.forEach { f ->
                        FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.label) })
                    }
                }
                FilledTonalButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scheduled Time: ${HealthMetrics.formatMinutesFromMidnight(scheduledMinutes.toInt())}")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Daily Notification Reminder", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Instructions (e.g., after meal)") },
                    maxLines = 2,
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
                    when {
                        name.trim().isEmpty() -> error = "Enter medication name."
                        dosage.trim().isEmpty() -> error = "Enter dosage."
                        else -> onSave(
                            name.trim(),
                            dosage.trim(),
                            freq,
                            scheduledMinutes,
                            notes.trim().ifEmpty { null },
                            true,
                            reminderEnabled,
                        )
                    }
                },
                modifier = Modifier.testTag("save_medication_confirm"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (showTimePicker) {
        val tState = rememberTimePickerState(
            initialHour = (scheduledMinutes / 60).toInt(),
            initialMinute = (scheduledMinutes % 60).toInt(),
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Daily Schedule Time") },
            text = { TimePicker(state = tState) },
            confirmButton = {
                TextButton(onClick = {
                    scheduledMinutes = (tState.hour * 60 + tState.minute).toLong()
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BloodPressureDialog(
    onDismiss: () -> Unit,
    onSave: (Long, Long, Long?, BpArm?, String?) -> Unit,
) {
    var sysText by remember { mutableStateOf("") }
    var diaText by remember { mutableStateOf("") }
    var pulseText by remember { mutableStateOf("") }
    var arm by remember { mutableStateOf(BpArm.LEFT) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Blood Pressure") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sysText,
                        onValueChange = { sysText = it.filter(Char::isDigit) },
                        label = { Text("Systolic *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("bp_systolic_input"),
                    )
                    OutlinedTextField(
                        value = diaText,
                        onValueChange = { diaText = it.filter(Char::isDigit) },
                        label = { Text("Diastolic *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("bp_diastolic_input"),
                    )
                }
                OutlinedTextField(
                    value = pulseText,
                    onValueChange = { pulseText = it.filter(Char::isDigit) },
                    label = { Text("Pulse (bpm, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BpArm.entries.forEach { a ->
                        FilterChip(selected = arm == a, onClick = { arm = a }, label = { Text(a.label) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (e.g., seated morning reading)") },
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
                    val sys = sysText.toLongOrNull()
                    val dia = diaText.toLongOrNull()
                    val pulse = pulseText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
                    when {
                        sys == null || sys !in 50L..260L -> error = "Systolic must be 50–260 mmHg."
                        dia == null || dia !in 30L..180L -> error = "Diastolic must be 30–180 mmHg."
                        sys <= dia -> error = "Systolic must be higher than diastolic."
                        pulse != null && pulse !in 25L..260L -> error = "Pulse must be 25–260 bpm."
                        else -> onSave(sys, dia, pulse, arm, notes.trim().ifEmpty { null })
                    }
                },
                modifier = Modifier.testTag("save_bp_confirm"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
