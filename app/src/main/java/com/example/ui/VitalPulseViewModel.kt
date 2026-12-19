package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ble.BleHeartRateDevice
import com.example.ble.BleHeartRateUiState
import com.example.ble.HeartRateBleManager
import com.example.data.VitalPulseRepository
import com.example.data.model.ActivityLevel
import com.example.data.model.AppointmentStatus
import com.example.data.model.BloodPressureReading
import com.example.data.model.BpArm
import com.example.data.model.ClinicAppointment
import com.example.data.model.ExerciseLog
import com.example.data.model.ExerciseType
import com.example.data.model.HeartRateContext
import com.example.data.model.HeartRateReading
import com.example.data.model.HeartRateSource
import com.example.data.model.Medication
import com.example.data.model.MedicationFrequency
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.RouteCodec
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeightLog
import com.example.location.GpsWorkoutState
import com.example.location.GpsWorkoutTracker
import com.example.notifications.ReminderScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VitalPulseViewModel(
    private val repository: VitalPulseRepository,
    private val bleManager: HeartRateBleManager,
    private val gpsTracker: GpsWorkoutTracker,
    private val appContext: Context,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String?,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error [$tag]", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to sync $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiStateFlow("profile")

    val exercisesState: StateFlow<UiState<List<ExerciseLog>>> =
        repository.observeExercises(currentUserId).toUiStateFlow("exercises")

    val heartRateState: StateFlow<UiState<List<HeartRateReading>>> =
        repository.observeHeartRateReadings(currentUserId).toUiStateFlow("heart rate")

    val appointmentsState: StateFlow<UiState<List<ClinicAppointment>>> =
        repository.observeAppointments(currentUserId).toUiStateFlow("appointments")

    val medicationsState: StateFlow<UiState<List<Medication>>> =
        repository.observeMedications(currentUserId).toUiStateFlow("medications")

    val medicationLogsState: StateFlow<UiState<List<MedicationLog>>> =
        repository.observeMedicationLogs(currentUserId).toUiStateFlow("medication logs")

    val bloodPressureState: StateFlow<UiState<List<BloodPressureReading>>> =
        repository.observeBloodPressure(currentUserId).toUiStateFlow("blood pressure")

    val weightLogsState: StateFlow<UiState<List<WeightLog>>> =
        repository.observeWeightLogs(currentUserId).toUiStateFlow("weight logs")

    val bleState: StateFlow<BleHeartRateUiState> = bleManager.state
    val gpsState: StateFlow<GpsWorkoutState> = gpsTracker.state

    init {
        ReminderScheduler.ensureChannels(appContext)
        bleManager.refreshAvailability()
        gpsTracker.refreshStatus()
        viewModelScope.launch {
            bleManager.state.collect { ble ->
                gpsTracker.recordHeartRateSample(ble.currentBpm)
            }
        }
    }

    // --- GPS WORKOUT TRACKING ---
    fun requiredLocationPermissions(): Array<String> = gpsTracker.requiredPermissions()
    fun hasLocationPermission(): Boolean = gpsTracker.hasLocationPermission()
    fun refreshGpsStatus() = gpsTracker.refreshStatus()
    fun selectGpsExerciseType(type: ExerciseType) = gpsTracker.selectExerciseType(type)
    fun startGpsWorkout() = gpsTracker.startWorkout()
    fun pauseGpsWorkout() = gpsTracker.pauseWorkout()
    fun resumeGpsWorkout() = gpsTracker.resumeWorkout()
    fun discardGpsWorkout() = gpsTracker.discardWorkout()

    fun finishAndSaveGpsWorkout() {
        val currentWeight = (profileState.value as? UiState.Success)?.data?.weightKg ?: 70.0
        val estimatedCal = gpsTracker.estimateCalories(currentWeight)
        val snapshot = gpsTracker.finishAndReset()
        val durationMin = (snapshot.elapsedSeconds / 60L).coerceAtLeast(1L)
        val distKm = ((snapshot.distanceKm * 100.0).toLong() / 100.0).takeIf { it > 0.0 }
        val encodedRoute = RouteCodec.encode(snapshot.routePoints)
        val routeNote = buildString {
            append("Tracked via live GPS & OpenStreetMap")
            if (snapshot.routePoints.isNotEmpty()) {
                append(" (${snapshot.routePoints.size} points)")
            }
        }
        viewModelScope.launch {
            val result = repository.saveExercise(
                existingId = null,
                type = snapshot.exerciseType,
                title = "GPS ${snapshot.exerciseType.label}",
                durationMinutes = durationMin,
                distanceKm = distKm,
                caloriesBurned = estimatedCal.takeIf { it > 0L },
                avgHeartRate = snapshot.avgHeartRate,
                maxHeartRate = snapshot.maxHeartRate,
                avgPaceSecPerKm = snapshot.avgPaceSecPerKm?.coerceIn(0L, 36000L),
                routePolyline = encodedRoute,
                notes = routeNote,
                performedAtMillis = snapshot.startedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            )
            emitResult(result, "GPS workout saved (${distKm ?: 0.0} km)")
        }
    }

    // --- BLE ACTIONS ---
    fun requiredBlePermissions(): Array<String> = bleManager.requiredPermissions()
    fun hasBlePermissions(): Boolean = bleManager.hasBlePermissions()
    fun refreshBleAvailability() = bleManager.refreshAvailability()
    fun startBleScan() = bleManager.startScan()
    fun stopBleScan() = bleManager.stopScan()
    fun connectBleDevice(device: BleHeartRateDevice) = bleManager.connect(device)
    fun disconnectBleDevice() = bleManager.disconnect()

    // --- PROFILE & BMI ---
    fun saveProfile(
        displayName: String,
        heightCm: Double,
        weightKg: Double,
        targetWeightKg: Double?,
        birthYear: Long?,
        activityLevel: ActivityLevel,
        recordWeightSnapshot: Boolean,
    ) {
        viewModelScope.launch {
            val result = repository.saveProfile(
                displayName = displayName.ifBlank { userDisplayName.ifBlank { "Member" } },
                email = userEmail,
                heightCm = heightCm,
                weightKg = weightKg,
                targetWeightKg = targetWeightKg,
                birthYear = birthYear,
                activityLevel = activityLevel.name,
                recordWeightSnapshot = recordWeightSnapshot,
            )
            emitResult(result, "Profile & BMI updated")
        }
    }

    fun deleteWeightLog(logId: String) {
        viewModelScope.launch {
            emitResult(repository.deleteWeightLog(logId), "Weight entry removed")
        }
    }

    // --- EXERCISES ---
    fun saveExercise(
        existingId: String? = null,
        type: ExerciseType,
        title: String,
        durationMinutes: Long,
        distanceKm: Double?,
        caloriesBurned: Long?,
        avgHeartRate: Long?,
        maxHeartRate: Long?,
        notes: String?,
        performedAtMillis: Long,
    ) {
        viewModelScope.launch {
            val result = repository.saveExercise(
                existingId = existingId,
                type = type,
                title = title,
                durationMinutes = durationMinutes,
                distanceKm = distanceKm,
                caloriesBurned = caloriesBurned,
                avgHeartRate = avgHeartRate,
                maxHeartRate = maxHeartRate,
                notes = notes,
                performedAtMillis = performedAtMillis,
            )
            emitResult(result, if (existingId == null) "Exercise logged" else "Exercise updated")
        }
    }

    fun deleteExercise(exerciseId: String) {
        viewModelScope.launch {
            emitResult(repository.deleteExercise(exerciseId), "Exercise deleted")
        }
    }

    // --- HEART RATE ---
    fun saveHeartRateReading(
        bpm: Long,
        source: HeartRateSource,
        context: HeartRateContext,
        deviceName: String?,
        notes: String?,
    ) {
        viewModelScope.launch {
            val result = repository.addHeartRateReading(
                bpm = bpm,
                source = source,
                context = context,
                deviceName = deviceName,
                notes = notes,
            )
            emitResult(result, "Heart rate reading saved ($bpm bpm)")
        }
    }

    fun deleteHeartRateReading(readingId: String) {
        viewModelScope.launch {
            emitResult(repository.deleteHeartRateReading(readingId), "Heart rate reading removed")
        }
    }

    // --- CLINIC APPOINTMENTS ---
    fun saveAppointment(
        existingId: String? = null,
        title: String,
        clinicName: String,
        doctorName: String?,
        location: String?,
        notes: String?,
        appointmentAtMillis: Long,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Long,
        status: AppointmentStatus = AppointmentStatus.UPCOMING,
    ) {
        viewModelScope.launch {
            val result = repository.saveAppointment(
                existingId = existingId,
                title = title,
                clinicName = clinicName,
                doctorName = doctorName,
                location = location,
                notes = notes,
                appointmentAtMillis = appointmentAtMillis,
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutesBefore,
                status = status,
            )
            result.fold(
                onSuccess = { docId ->
                    val appt = ClinicAppointment(
                        id = docId,
                        userId = currentUserId,
                        title = title.trim(),
                        clinicName = clinicName.trim(),
                        doctorName = doctorName?.trim(),
                        location = location?.trim(),
                        notes = notes?.trim(),
                        appointmentAtMillis = appointmentAtMillis,
                        reminderEnabled = reminderEnabled,
                        reminderMinutesBefore = reminderMinutesBefore,
                        status = status.name,
                    )
                    ReminderScheduler.scheduleAppointmentReminder(appContext, appt)
                    val msg = if (reminderEnabled && status == AppointmentStatus.UPCOMING) {
                        "Appointment saved & reminder set"
                    } else {
                        "Appointment saved"
                    }
                    _events.tryEmit(msg)
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to save appointment") },
            )
        }
    }

    fun toggleAppointmentReminder(appointment: ClinicAppointment, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.updateAppointmentReminder(appointment.id, enabled)
            result.fold(
                onSuccess = {
                    ReminderScheduler.scheduleAppointmentReminder(
                        appContext,
                        appointment.copy(reminderEnabled = enabled),
                    )
                    _events.tryEmit(
                        if (enabled) "Reminder enabled for ${appointment.title}"
                        else "Reminder turned off"
                    )
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to update reminder") },
            )
        }
    }

    fun markAppointmentStatus(appointment: ClinicAppointment, status: AppointmentStatus) {
        viewModelScope.launch {
            val result = repository.updateAppointmentStatus(appointment.id, status)
            result.fold(
                onSuccess = {
                    ReminderScheduler.scheduleAppointmentReminder(
                        appContext,
                        appointment.copy(status = status.name),
                    )
                    _events.tryEmit("Marked as ${status.label}")
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to update status") },
            )
        }
    }

    fun deleteAppointment(appointmentId: String) {
        viewModelScope.launch {
            val result = repository.deleteAppointment(appointmentId)
            result.fold(
                onSuccess = {
                    ReminderScheduler.cancelReminder(appContext, "appt_$appointmentId")
                    _events.tryEmit("Appointment deleted")
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to delete appointment") },
            )
        }
    }

    fun sendTestAppointmentNotification() {
        if (!ReminderScheduler.hasNotificationPermission(appContext)) {
            _events.tryEmit("Please grant notification permission first.")
            return
        }
        ReminderScheduler.sendInstantNotification(
            context = appContext,
            notificationId = 9001,
            channelId = ReminderScheduler.CHANNEL_APPOINTMENTS,
            title = "VitalPulse Reminder Check",
            message = "Notifications are active! You'll be alerted before upcoming clinic appointments and medications.",
        )
        _events.tryEmit("Test reminder notification sent")
    }

    // --- MEDICATIONS ---
    fun saveMedication(
        existingId: String? = null,
        name: String,
        dosage: String,
        frequency: MedicationFrequency,
        scheduledTimeMinutes: Long,
        notes: String?,
        active: Boolean = true,
        reminderEnabled: Boolean = true,
    ) {
        viewModelScope.launch {
            val result = repository.saveMedication(
                existingId = existingId,
                name = name,
                dosage = dosage,
                frequency = frequency,
                scheduledTimeMinutes = scheduledTimeMinutes,
                notes = notes,
                active = active,
                reminderEnabled = reminderEnabled,
            )
            result.fold(
                onSuccess = { docId ->
                    val label = com.example.data.model.HealthMetrics
                        .formatMinutesFromMidnight(scheduledTimeMinutes.toInt())
                    val med = Medication(
                        id = docId,
                        userId = currentUserId,
                        name = name.trim(),
                        dosage = dosage.trim(),
                        frequency = frequency.name,
                        scheduledTimeMinutes = scheduledTimeMinutes,
                        scheduledTimeLabel = label,
                        notes = notes?.trim(),
                        active = active,
                        reminderEnabled = reminderEnabled,
                    )
                    ReminderScheduler.scheduleMedicationReminder(appContext, med)
                    _events.tryEmit(
                        if (reminderEnabled) "Medication saved with daily reminder"
                        else "Medication saved"
                    )
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to save medication") },
            )
        }
    }

    fun toggleMedicationReminder(medication: Medication, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.updateMedicationReminder(medication.id, enabled)
            result.fold(
                onSuccess = {
                    ReminderScheduler.scheduleMedicationReminder(
                        appContext,
                        medication.copy(reminderEnabled = enabled),
                    )
                    _events.tryEmit(
                        if (enabled) "Daily reminder on for ${medication.name}"
                        else "Daily reminder off for ${medication.name}"
                    )
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to update reminder") },
            )
        }
    }

    fun deleteMedication(medicationId: String) {
        viewModelScope.launch {
            val result = repository.deleteMedication(medicationId)
            result.fold(
                onSuccess = {
                    ReminderScheduler.cancelReminder(appContext, "med_$medicationId")
                    _events.tryEmit("Medication removed")
                },
                onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Failed to delete medication") },
            )
        }
    }

    fun logMedicationDose(
        medication: Medication,
        status: MedicationLogStatus,
        takenAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null,
    ) {
        viewModelScope.launch {
            val result = repository.logMedicationDose(medication, status, takenAtMillis, notes)
            val label = if (status == MedicationLogStatus.TAKEN) "Logged ${medication.name} as taken" else "Marked ${medication.name} skipped"
            emitResult(result, label)
        }
    }

    fun deleteMedicationLog(logId: String) {
        viewModelScope.launch {
            emitResult(repository.deleteMedicationLog(logId), "Medication log removed")
        }
    }

    // --- BLOOD PRESSURE ---
    fun addBloodPressureReading(
        systolic: Long,
        diastolic: Long,
        pulse: Long?,
        arm: BpArm?,
        notes: String?,
        recordedAtMillis: Long = System.currentTimeMillis(),
    ) {
        viewModelScope.launch {
            val result = repository.addBloodPressureReading(
                systolic = systolic,
                diastolic = diastolic,
                pulse = pulse,
                arm = arm,
                notes = notes,
                recordedAtMillis = recordedAtMillis,
            )
            emitResult(result, "Blood pressure saved ($systolic/$diastolic)")
        }
    }

    fun deleteBloodPressureReading(readingId: String) {
        viewModelScope.launch {
            emitResult(repository.deleteBloodPressureReading(readingId), "Blood pressure reading deleted")
        }
    }

    fun notifyMessage(message: String) {
        _events.tryEmit(message)
    }

    private fun emitResult(result: Result<Unit>, successMessage: String) {
        result.fold(
            onSuccess = { _events.tryEmit(successMessage) },
            onFailure = { e -> _events.tryEmit(e.localizedMessage ?: "Could not save changes") },
        )
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.release()
        gpsTracker.release()
    }

    private companion object {
        const val TAG = "VitalPulseVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
