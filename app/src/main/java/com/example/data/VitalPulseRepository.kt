package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.AppointmentStatus
import com.example.data.model.BloodPressureReading
import com.example.data.model.BpArm
import com.example.data.model.ClinicAppointment
import com.example.data.model.ExerciseLog
import com.example.data.model.ExerciseType
import com.example.data.model.HealthMetrics
import com.example.data.model.HeartRateContext
import com.example.data.model.HeartRateReading
import com.example.data.model.HeartRateSource
import com.example.data.model.Medication
import com.example.data.model.MedicationFrequency
import com.example.data.model.MedicationLog
import com.example.data.model.MedicationLogStatus
import com.example.data.model.UserProfile
import com.example.data.model.WeightLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VitalPulseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before saving health records.")
        if (expectedUserId != null && expectedUserId != uid) {
            throw IllegalStateException("Signed-in account changed; refusing cross-account access.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        op: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: error
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    // --- USER PROFILE ---
    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val docRef = userDoc(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, docRef.path)
        )
    }

    suspend fun saveProfile(
        displayName: String,
        email: String?,
        heightCm: Double,
        weightKg: Double,
        targetWeightKg: Double?,
        birthYear: Long?,
        activityLevel: String,
        recordWeightSnapshot: Boolean,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(displayName.trim().length in 1..100) { "Name must be between 1 and 100 characters." }
            require(heightCm in 50.0..260.0) { "Height must be between 50 and 260 cm." }
            require(weightKg in 20.0..350.0) { "Weight must be between 20 and 350 kg." }
            if (targetWeightKg != null) {
                require(targetWeightKg in 20.0..350.0) { "Target weight must be between 20 and 350 kg." }
            }
            if (birthYear != null) {
                require(birthYear in 1900L..2026L) { "Birth year must be between 1900 and 2026." }
            }

            val docRef = userDoc(uid)
            path = docRef.path
            val existing = docRef.get().await()
            val payload = mutableMapOf<String, Any?>(
                "displayName" to displayName.trim(),
                "email" to email?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200 },
                "heightCm" to heightCm,
                "weightKg" to weightKg,
                "targetWeightKg" to targetWeightKg,
                "birthYear" to birthYear,
                "activityLevel" to activityLevel,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            if (existing.exists()) {
                val filtered = payload.filterValues { it != null }.mapValues { it.value as Any }
                docRef.update(filtered).await()
            } else {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                val filtered = payload.filterValues { it != null }.mapValues { it.value as Any }
                docRef.set(filtered).await()
            }

            if (recordWeightSnapshot) {
                val bmi = HealthMetrics.calculateBmi(weightKg, heightCm).coerceIn(5.0, 100.0)
                val logRef = docRef.collection("weight_logs").document()
                val weightPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "weightKg" to weightKg,
                    "heightCm" to heightCm,
                    "bmi" to bmi,
                    "recordedAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                logRef.set(weightPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- WEIGHT LOGS ---
    fun observeWeightLogs(userId: String): Flow<List<WeightLog>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/weight_logs"
        emitAll(
            userDoc(uid).collection("weight_logs")
                .orderBy("recordedAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WeightLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun deleteWeightLog(logId: String): Result<Unit> = deleteSubDoc("weight_logs", logId)

    // --- EXERCISES ---
    fun observeExercises(userId: String): Flow<List<ExerciseLog>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/exercises"
        emitAll(
            userDoc(uid).collection("exercises")
                .orderBy("performedAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExerciseLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun saveExercise(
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
        avgPaceSecPerKm: Long? = null,
        routePolyline: String? = null,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exercises"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Workout title is required (max 120 chars)." }
            require(durationMinutes in 1L..1440L) { "Duration must be between 1 and 1440 minutes." }
            if (distanceKm != null) require(distanceKm in 0.0..1000.0) { "Distance must be 0–1000 km." }
            if (caloriesBurned != null) require(caloriesBurned in 0L..20000L) { "Calories must be 0–20000." }
            if (avgHeartRate != null) require(avgHeartRate in 30L..250L) { "Avg HR must be 30–250 bpm." }
            if (maxHeartRate != null) require(maxHeartRate in 30L..260L) { "Max HR must be 30–260 bpm." }
            if (avgPaceSecPerKm != null) require(avgPaceSecPerKm in 0L..36000L) { "Invalid pace value." }
            if (routePolyline != null) require(routePolyline.length <= 15000) { "Route data is too large." }

            val col = userDoc(uid).collection("exercises")
            val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "type" to type.name,
                "title" to title.trim(),
                "durationMinutes" to durationMinutes,
                "distanceKm" to distanceKm,
                "caloriesBurned" to caloriesBurned,
                "avgHeartRate" to avgHeartRate,
                "maxHeartRate" to maxHeartRate,
                "avgPaceSecPerKm" to avgPaceSecPerKm,
                "routePolyline" to routePolyline?.takeIf { it.isNotBlank() && it.length <= 15000 },
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 1000 },
                "performedAtMillis" to performedAtMillis.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            if (existingId.isNullOrBlank()) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            } else {
                docRef.update(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExercise(exerciseId: String): Result<Unit> = deleteSubDoc("exercises", exerciseId)

    // --- HEART RATE READINGS ---
    fun observeHeartRateReadings(userId: String): Flow<List<HeartRateReading>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/heart_rate_readings"
        emitAll(
            userDoc(uid).collection("heart_rate_readings")
                .orderBy("recordedAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HeartRateReading::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun addHeartRateReading(
        bpm: Long,
        source: HeartRateSource,
        context: HeartRateContext,
        deviceName: String?,
        notes: String?,
        recordedAtMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/heart_rate_readings"
        return try {
            val uid = requireUserId()
            require(bpm in 25L..260L) { "Heart rate must be between 25 and 260 bpm." }
            val docRef = userDoc(uid).collection("heart_rate_readings").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "bpm" to bpm,
                "source" to source.name,
                "context" to context.name,
                "deviceName" to deviceName?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 },
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 },
                "recordedAtMillis" to recordedAtMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value as Any }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHeartRateReading(readingId: String): Result<Unit> =
        deleteSubDoc("heart_rate_readings", readingId)

    // --- CLINIC APPOINTMENTS ---
    fun observeAppointments(userId: String): Flow<List<ClinicAppointment>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/appointments"
        emitAll(
            userDoc(uid).collection("appointments")
                .orderBy("appointmentAtMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClinicAppointment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun saveAppointment(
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
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appointments"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Appointment title is required." }
            require(clinicName.trim().length in 1..150) { "Clinic name is required." }
            require(appointmentAtMillis > 0L) { "Please pick a valid date and time." }
            require(reminderMinutesBefore in 0L..10080L) { "Invalid reminder offset." }

            val col = userDoc(uid).collection("appointments")
            val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "title" to title.trim(),
                "clinicName" to clinicName.trim(),
                "doctorName" to doctorName?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 },
                "location" to location?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200 },
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 1000 },
                "appointmentAtMillis" to appointmentAtMillis,
                "reminderEnabled" to reminderEnabled,
                "reminderMinutesBefore" to reminderMinutesBefore,
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (existingId.isNullOrBlank()) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            } else {
                docRef.update(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAppointmentReminder(appointmentId: String, enabled: Boolean): Result<Unit> =
        partialUpdate("appointments", appointmentId, mapOf("reminderEnabled" to enabled))

    suspend fun updateAppointmentStatus(appointmentId: String, status: AppointmentStatus): Result<Unit> =
        partialUpdate("appointments", appointmentId, mapOf("status" to status.name))

    suspend fun deleteAppointment(appointmentId: String): Result<Unit> =
        deleteSubDoc("appointments", appointmentId)

    // --- MEDICATIONS ---
    fun observeMedications(userId: String): Flow<List<Medication>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/medications"
        emitAll(
            userDoc(uid).collection("medications")
                .orderBy("scheduledTimeMinutes", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Medication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun saveMedication(
        existingId: String? = null,
        name: String,
        dosage: String,
        frequency: MedicationFrequency,
        scheduledTimeMinutes: Long,
        notes: String?,
        active: Boolean = true,
        reminderEnabled: Boolean = true,
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medications"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 1..120) { "Medication name is required." }
            require(dosage.trim().length in 1..80) { "Dosage is required (e.g., 500 mg)." }
            val clampedMin = scheduledTimeMinutes.coerceIn(0L, 1439L)
            val label = HealthMetrics.formatMinutesFromMidnight(clampedMin.toInt())

            val col = userDoc(uid).collection("medications")
            val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "name" to name.trim(),
                "dosage" to dosage.trim(),
                "frequency" to frequency.name,
                "scheduledTimeMinutes" to clampedMin,
                "scheduledTimeLabel" to label,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 },
                "active" to active,
                "reminderEnabled" to reminderEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (existingId.isNullOrBlank()) {
                payload["userId"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            } else {
                docRef.update(payload.filterValues { it != null }.mapValues { it.value as Any }).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMedicationReminder(medicationId: String, enabled: Boolean): Result<Unit> =
        partialUpdate("medications", medicationId, mapOf("reminderEnabled" to enabled))

    suspend fun deleteMedication(medicationId: String): Result<Unit> =
        deleteSubDoc("medications", medicationId)

    // --- MEDICATION LOGS ---
    fun observeMedicationLogs(userId: String): Flow<List<MedicationLog>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/medication_logs"
        emitAll(
            userDoc(uid).collection("medication_logs")
                .orderBy("takenAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MedicationLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun logMedicationDose(
        medication: Medication,
        status: MedicationLogStatus,
        takenAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/medication_logs"
        return try {
            val uid = requireUserId()
            require(medication.id.isNotBlank()) { "Medication ID is required." }
            val docRef = userDoc(uid).collection("medication_logs").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "medicationId" to medication.id,
                "medicationName" to medication.name.take(120),
                "dosage" to medication.dosage.take(80),
                "status" to status.name,
                "scheduledTimeLabel" to medication.scheduledTimeLabel.take(12),
                "takenAtMillis" to takenAtMillis.coerceAtLeast(1L),
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value as Any }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMedicationLog(logId: String): Result<Unit> =
        deleteSubDoc("medication_logs", logId)

    // --- BLOOD PRESSURE ---
    fun observeBloodPressure(userId: String): Flow<List<BloodPressureReading>> = flow {
        val uid = requireUserId(userId)
        val colPath = "users/$uid/blood_pressure"
        emitAll(
            userDoc(uid).collection("blood_pressure")
                .orderBy("recordedAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodPressureReading::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, colPath)
        )
    }

    suspend fun addBloodPressureReading(
        systolic: Long,
        diastolic: Long,
        pulse: Long?,
        arm: BpArm?,
        notes: String?,
        recordedAtMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blood_pressure"
        return try {
            val uid = requireUserId()
            require(systolic in 50L..260L) { "Systolic pressure must be 50–260 mmHg." }
            require(diastolic in 30L..180L) { "Diastolic pressure must be 30–180 mmHg." }
            require(systolic > diastolic) { "Systolic reading must be greater than diastolic." }
            if (pulse != null) require(pulse in 25L..260L) { "Pulse must be 25–260 bpm." }

            val docRef = userDoc(uid).collection("blood_pressure").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "systolic" to systolic,
                "diastolic" to diastolic,
                "pulse" to pulse,
                "arm" to arm?.name,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 },
                "recordedAtMillis" to recordedAtMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value as Any }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBloodPressureReading(readingId: String): Result<Unit> =
        deleteSubDoc("blood_pressure", readingId)

    // --- HELPERS ---
    private suspend fun partialUpdate(
        collection: String,
        docId: String,
        fields: Map<String, Any>,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID cannot be blank." }
            val docRef = userDoc(uid).collection(collection).document(docId)
            path = docRef.path
            val merged = fields.toMutableMap()
            merged["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(merged).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteSubDoc(collection: String, docId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID cannot be blank." }
            val docRef = userDoc(uid).collection(collection).document(docId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
