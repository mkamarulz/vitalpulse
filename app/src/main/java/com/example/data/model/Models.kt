package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.pow
import kotlin.math.roundToInt

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ActivityLevel(val label: String, val multiplier: Double) {
    SEDENTARY("Sedentary", 1.2),
    LIGHT("Lightly Active", 1.375),
    MODERATE("Moderately Active", 1.55),
    ACTIVE("Very Active", 1.725),
    ATHLETE("Athlete", 1.9);

    companion object {
        fun fromRaw(raw: String): ActivityLevel =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class ExerciseType(val label: String) {
    WALKING("Walking"),
    CYCLING("Cycling"),
    GYM("Gym"),
    RUNNING("Running"),
    SWIMMING("Swimming"),
    YOGA("Yoga"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): ExerciseType =
            entries.firstOrNull { it.name == raw } ?: WALKING
    }
}

enum class HeartRateSource(val label: String) {
    BLE_WATCH("Smartwatch (BLE)"),
    MANUAL("Manual Entry");

    companion object {
        fun fromRaw(raw: String): HeartRateSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class HeartRateContext(val label: String) {
    RESTING("Resting"),
    WORKOUT("Workout"),
    POST_EXERCISE("Post-Exercise"),
    GENERAL("General");

    companion object {
        fun fromRaw(raw: String): HeartRateContext =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class AppointmentStatus(val label: String) {
    UPCOMING("Upcoming"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): AppointmentStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

enum class MedicationFrequency(val label: String) {
    DAILY("Once Daily"),
    TWICE_DAILY("Twice Daily"),
    WEEKLY("Weekly"),
    AS_NEEDED("As Needed");

    companion object {
        fun fromRaw(raw: String): MedicationFrequency =
            entries.firstOrNull { it.name == raw } ?: DAILY
    }
}

enum class MedicationLogStatus(val label: String) {
    TAKEN("Taken"),
    SKIPPED("Skipped");

    companion object {
        fun fromRaw(raw: String): MedicationLogStatus =
            entries.firstOrNull { it.name == raw } ?: TAKEN
    }
}

enum class BpArm(val label: String) {
    LEFT("Left Arm"),
    RIGHT("Right Arm");

    companion object {
        fun fromRaw(raw: String?): BpArm =
            entries.firstOrNull { it.name == raw } ?: LEFT
    }
}

enum class BmiCategory(val label: String, val guidance: String) {
    UNDERWEIGHT("Underweight", "Consider nourishing calorie-dense meals and strength work."),
    NORMAL("Healthy Weight", "Great balance! Keep up regular exercise and check-ups."),
    OVERWEIGHT("Overweight", "Steady walking, cycling, and balanced nutrition help trends."),
    OBESE("Obese", "Consider reviewing a gradual fitness plan at your next clinic visit.")
}

enum class BpCategory(val label: String, val shortLabel: String) {
    NORMAL("Normal", "Normal"),
    ELEVATED("Elevated", "Elevated"),
    STAGE_1("High Blood Pressure (Stage 1)", "Stage 1"),
    STAGE_2("High Blood Pressure (Stage 2)", "Stage 2"),
    CRISIS("Hypertensive Crisis", "Crisis")
}

object HealthMetrics {
    fun calculateBmi(weightKg: Double, heightCm: Double): Double {
        if (heightCm <= 0.0 || weightKg <= 0.0) return 0.0
        val heightM = heightCm / 100.0
        val raw = weightKg / heightM.pow(2.0)
        return (raw * 100.0).roundToInt() / 100.0
    }

    fun bmiCategory(bmi: Double): BmiCategory = when {
        bmi < 18.5 -> BmiCategory.UNDERWEIGHT
        bmi < 25.0 -> BmiCategory.NORMAL
        bmi < 30.0 -> BmiCategory.OVERWEIGHT
        else -> BmiCategory.OBESE
    }

    fun healthyWeightRangeKg(heightCm: Double): Pair<Double, Double> {
        val hM = (heightCm / 100.0).coerceAtLeast(0.5)
        val minW = ((18.5 * hM * hM) * 10.0).roundToInt() / 10.0
        val maxW = ((24.9 * hM * hM) * 10.0).roundToInt() / 10.0
        return minW to maxW
    }

    fun bpCategory(systolic: Int, diastolic: Int): BpCategory = when {
        systolic >= 180 || diastolic >= 120 -> BpCategory.CRISIS
        systolic >= 140 || diastolic >= 90 -> BpCategory.STAGE_2
        systolic >= 130 || diastolic >= 80 -> BpCategory.STAGE_1
        systolic >= 120 && diastolic < 80 -> BpCategory.ELEVATED
        else -> BpCategory.NORMAL
    }

    fun heartRateZoneLabel(bpm: Int, maxHr: Int = 190): String {
        val ratio = bpm.toDouble() / maxHr.coerceAtLeast(100)
        return when {
            bpm < 60 -> "Low / Rest"
            ratio < 0.60 -> "Recovery"
            ratio < 0.70 -> "Fat Burn"
            ratio < 0.80 -> "Aerobic"
            ratio < 0.90 -> "Threshold"
            else -> "Peak"
        }
    }

    fun formatMinutesFromMidnight(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 1439)
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(h, m)
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val heightCm: Double = 170.0,
    val weightKg: Double = 70.0,
    val targetWeightKg: Double? = null,
    val birthYear: Long? = null,
    val activityLevel: String = ActivityLevel.MODERATE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ExerciseLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = ExerciseType.WALKING.name,
    val title: String = "",
    val durationMinutes: Long = 30L,
    val distanceKm: Double? = null,
    val caloriesBurned: Long? = null,
    val avgHeartRate: Long? = null,
    val maxHeartRate: Long? = null,
    val notes: String? = null,
    val performedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class HeartRateReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bpm: Long = 0L,
    val source: String = HeartRateSource.MANUAL.name,
    val context: String = HeartRateContext.RESTING.name,
    val deviceName: String? = null,
    val notes: String? = null,
    val recordedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ClinicAppointment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val clinicName: String = "",
    val doctorName: String? = null,
    val location: String? = null,
    val notes: String? = null,
    val appointmentAtMillis: Long = 0L,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Long = 60L,
    val status: String = AppointmentStatus.UPCOMING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Medication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val dosage: String = "",
    val frequency: String = MedicationFrequency.DAILY.name,
    val scheduledTimeMinutes: Long = 480L,
    val scheduledTimeLabel: String = "08:00",
    val notes: String? = null,
    val active: Boolean = true,
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MedicationLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val medicationId: String = "",
    val medicationName: String = "",
    val dosage: String = "",
    val status: String = MedicationLogStatus.TAKEN.name,
    val scheduledTimeLabel: String = "08:00",
    val takenAtMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BloodPressureReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val systolic: Long = 120L,
    val diastolic: Long = 80L,
    val pulse: Long? = null,
    val arm: String? = BpArm.LEFT.name,
    val notes: String? = null,
    val recordedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WeightLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weightKg: Double = 70.0,
    val heightCm: Double = 170.0,
    val bmi: Double = 24.2,
    val recordedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
