package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.ExerciseType
import com.example.data.model.HealthMetrics
import com.example.data.model.TrackPoint
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GpsTrackingStatus {
    IDLE,
    TRACKING,
    PAUSED,
}

data class GpsWorkoutState(
    val status: GpsTrackingStatus = GpsTrackingStatus.IDLE,
    val exerciseType: ExerciseType = ExerciseType.WALKING,
    val hasLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val currentPoint: TrackPoint? = null,
    val routePoints: List<TrackPoint> = emptyList(),
    val elapsedSeconds: Long = 0L,
    val distanceMeters: Double = 0.0,
    val currentSpeedKmh: Double = 0.0,
    val accuracyMeters: Float? = null,
    val avgPaceSecPerKm: Long? = null,
    val startedAtMillis: Long = 0L,
    val hrSamples: List<Int> = emptyList(),
    val statusMessage: String? = null,
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val avgHeartRate: Long? get() = if (hrSamples.isNotEmpty()) hrSamples.average().toLong() else null
    val maxHeartRate: Long? get() = hrSamples.maxOrNull()?.toLong()
}

/**
 * Real-time foreground GPS workout tracker backed by FusedLocationProviderClient
 * with fallback to Android LocationManager when Google Play Services is unavailable.
 */
class GpsWorkoutTracker(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val fusedClient: FusedLocationProviderClient? = try {
        LocationServices.getFusedLocationProviderClient(appContext)
    } catch (e: Exception) {
        Log.w(TAG, "FusedLocationProviderClient unavailable: ${e.message}")
        null
    }

    private val _state = MutableStateFlow(GpsWorkoutState())
    val state: StateFlow<GpsWorkoutState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var lastAcceptedLocation: Location? = null
    private var usingFallbackManager = false

    fun requiredPermissions(): Array<String> = arrayOf(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return try {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshStatus() {
        val hasPerm = hasLocationPermission()
        val enabled = isLocationEnabled()
        _state.update {
            it.copy(
                hasLocationPermission = hasPerm,
                isLocationEnabled = enabled,
                statusMessage = when {
                    !hasPerm -> "Grant location permission to show your position on OpenStreetMap and record routes."
                    !enabled -> "Turn on device GPS / Location services to track outdoor workouts."
                    it.status == GpsTrackingStatus.IDLE && it.currentPoint == null -> "Acquiring GPS fix..."
                    else -> it.statusMessage
                }
            )
        }

        if (hasPerm && enabled && _state.value.currentPoint == null) {
            fetchLastKnownLocation()
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchLastKnownLocation() {
        try {
            fusedClient?.lastLocation?.addOnSuccessListener { loc ->
                if (loc != null && _state.value.currentPoint == null) {
                    _state.update {
                        it.copy(
                            currentPoint = TrackPoint(loc.latitude, loc.longitude),
                            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                            statusMessage = if (it.status == GpsTrackingStatus.IDLE) "GPS ready — tap Start to track." else it.statusMessage,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read lastLocation: ${e.message}")
        }
        // Fallback check via LocationManager
        if (_state.value.currentPoint == null) {
            try {
                val lm = locationManager ?: return
                val gpsLoc = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                } else null
                val netLoc = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                } else null
                val best = gpsLoc ?: netLoc
                if (best != null) {
                    _state.update {
                        it.copy(
                            currentPoint = TrackPoint(best.latitude, best.longitude),
                            accuracyMeters = if (best.hasAccuracy()) best.accuracy else null,
                            statusMessage = if (it.status == GpsTrackingStatus.IDLE) "GPS ready — tap Start to track." else it.statusMessage,
                        )
                    }
                }
            } catch (_: SecurityException) {
            }
        }
    }

    fun selectExerciseType(type: ExerciseType) {
        if (_state.value.status == GpsTrackingStatus.IDLE) {
            _state.update { it.copy(exerciseType = type) }
        }
    }

    fun recordHeartRateSample(bpm: Int?) {
        if (bpm == null || bpm !in 25..260) return
        if (_state.value.status == GpsTrackingStatus.TRACKING) {
            _state.update { it.copy(hrSamples = (it.hrSamples + bpm).takeLast(1800)) }
        }
    }

    fun startWorkout(type: ExerciseType = _state.value.exerciseType) {
        if (!hasLocationPermission()) {
            _state.update {
                it.copy(
                    hasLocationPermission = false,
                    statusMessage = "Location permission is required to track your route.",
                )
            }
            return
        }
        if (!isLocationEnabled()) {
            _state.update {
                it.copy(
                    isLocationEnabled = false,
                    statusMessage = "Please enable GPS/Location services on your device.",
                )
            }
            return
        }

        lastAcceptedLocation = null
        val seedPoint = _state.value.currentPoint
        _state.update {
            it.copy(
                status = GpsTrackingStatus.TRACKING,
                exerciseType = type,
                hasLocationPermission = true,
                isLocationEnabled = true,
                routePoints = if (seedPoint != null) listOf(seedPoint) else emptyList(),
                elapsedSeconds = 0L,
                distanceMeters = 0.0,
                currentSpeedKmh = 0.0,
                avgPaceSecPerKm = null,
                startedAtMillis = System.currentTimeMillis(),
                hrSamples = emptyList(),
                statusMessage = "Tracking live GPS route...",
            )
        }
        startLocationUpdates()
        startTimer()
    }

    fun pauseWorkout() {
        if (_state.value.status != GpsTrackingStatus.TRACKING) return
        stopTimer()
        stopLocationUpdates()
        _state.update {
            it.copy(
                status = GpsTrackingStatus.PAUSED,
                currentSpeedKmh = 0.0,
                statusMessage = "Workout paused",
            )
        }
    }

    fun resumeWorkout() {
        if (_state.value.status != GpsTrackingStatus.PAUSED) return
        lastAcceptedLocation = null
        _state.update {
            it.copy(
                status = GpsTrackingStatus.TRACKING,
                statusMessage = "Tracking resumed",
            )
        }
        startLocationUpdates()
        startTimer()
    }

    fun discardWorkout() {
        stopTimer()
        stopLocationUpdates()
        lastAcceptedLocation = null
        _state.update { curr ->
            GpsWorkoutState(
                exerciseType = curr.exerciseType,
                hasLocationPermission = hasLocationPermission(),
                isLocationEnabled = isLocationEnabled(),
                currentPoint = curr.currentPoint,
                accuracyMeters = curr.accuracyMeters,
                statusMessage = if (curr.currentPoint != null) "GPS ready — tap Start to track." else "Waiting for GPS signal...",
            )
        }
    }

    /**
     * Captures a snapshot of the workout for saving and resets the tracker to IDLE.
     */
    fun finishAndReset(): GpsWorkoutState {
        val snapshot = _state.value
        discardWorkout()
        return snapshot
    }

    fun estimateCalories(weightKg: Double): Long {
        val curr = _state.value
        return HealthMetrics.estimateWorkoutCalories(curr.exerciseType, curr.elapsedSeconds, weightKg)
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (true) {
                delay(1_000L)
                _state.update { curr ->
                    val nextElapsed = curr.elapsedSeconds + 1L
                    val km = curr.distanceMeters / 1000.0
                    val pace = if (km >= 0.05) (nextElapsed / km).toLong() else null
                    curr.copy(elapsedSeconds = nextElapsed, avgPaceSecPerKm = pace)
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        stopLocationUpdates()
        if (!hasLocationPermission()) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(FASTEST_INTERVAL_MS)
            .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS)
            .build()

        val client = fusedClient
        if (client != null) {
            try {
                usingFallbackManager = false
                client.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                return
            } catch (e: Exception) {
                Log.w(TAG, "Falling back to LocationManager: ${e.message}")
            }
        }

        // Fallback to LocationManager
        val lm = locationManager ?: return
        try {
            usingFallbackManager = true
            val provider = when {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> return
            }
            lm.requestLocationUpdates(provider, UPDATE_INTERVAL_MS, MIN_DISTANCE_METERS, legacyListener, Looper.getMainLooper())
        } catch (e: Exception) {
            Log.e(TAG, "LocationManager updates failed", e)
            _state.update {
                it.copy(statusMessage = "Unable to start GPS: ${e.localizedMessage ?: "provider error"}")
            }
        }
    }

    private fun stopLocationUpdates() {
        try {
            if (usingFallbackManager) {
                locationManager?.removeUpdates(legacyListener)
            } else {
                fusedClient?.removeLocationUpdates(fusedCallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error removing location updates: ${e.message}")
        }
    }

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach(::handleLocationUpdate)
        }
    }

    private val legacyListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocationUpdate(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {
            _state.update { it.copy(isLocationEnabled = true) }
        }
        override fun onProviderDisabled(provider: String) {
            _state.update { it.copy(isLocationEnabled = isLocationEnabled()) }
        }
    }

    private fun handleLocationUpdate(location: Location) {
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        // Ignore wildly inaccurate fixes when tracking distance
        if (accuracy != null && accuracy > MAX_ACCURACY_METERS) {
            _state.update {
                it.copy(
                    accuracyMeters = accuracy,
                    statusMessage = "Weak GPS signal (±${accuracy.toInt()}m)...",
                )
            }
            return
        }

        val newPoint = TrackPoint(location.latitude, location.longitude)
        val speedKmh = if (location.hasSpeed()) (location.speed * 3.6).coerceIn(0.0, 120.0) else 0.0

        _state.update { curr ->
            if (curr.status != GpsTrackingStatus.TRACKING) {
                return@update curr.copy(currentPoint = newPoint, accuracyMeters = accuracy)
            }

            val prev = lastAcceptedLocation
            var addedDist = 0.0
            var nextPoints = curr.routePoints

            if (prev == null) {
                lastAcceptedLocation = location
                if (nextPoints.isEmpty()) nextPoints = listOf(newPoint)
            } else {
                val delta = prev.distanceTo(location).toDouble()
                if (delta >= MIN_DISTANCE_METERS) {
                    addedDist = delta
                    lastAcceptedLocation = location
                    nextPoints = nextPoints + newPoint
                }
            }

            val totalDist = curr.distanceMeters + addedDist
            val km = totalDist / 1000.0
            val pace = if (km >= 0.05) (curr.elapsedSeconds / km).toLong() else curr.avgPaceSecPerKm
            val computedSpeed = if (speedKmh > 0.2) speedKmh else {
                if (curr.elapsedSeconds > 0) (km / (curr.elapsedSeconds / 3600.0)).coerceIn(0.0, 120.0) else 0.0
            }

            curr.copy(
                currentPoint = newPoint,
                routePoints = nextPoints,
                distanceMeters = totalDist,
                currentSpeedKmh = computedSpeed,
                accuracyMeters = accuracy,
                avgPaceSecPerKm = pace,
                statusMessage = "GPS locked (±${accuracy?.toInt() ?: 0}m)",
            )
        }
    }

    fun release() {
        stopTimer()
        stopLocationUpdates()
    }

    companion object {
        private const val TAG = "GpsWorkoutTracker"
        private const val UPDATE_INTERVAL_MS = 2_000L
        private const val FASTEST_INTERVAL_MS = 1_000L
        private const val MIN_DISTANCE_METERS = 3.5f
        private const val MAX_ACCURACY_METERS = 65f
    }
}
