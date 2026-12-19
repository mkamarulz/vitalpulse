package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.ble.HeartRateBleManager
import com.example.data.VitalPulseRepository
import com.example.data.model.MedicationLogStatus
import com.example.data.model.UiState
import com.example.location.GpsWorkoutTracker
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.performSignOut
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.CareScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProfileScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class VitalTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    ACTIVITY("activity", R.string.nav_activity, Icons.Rounded.DirectionsRun, Icons.Outlined.DirectionsRun, "nav_tab_activity"),
    CARE("care", R.string.nav_care, Icons.Rounded.MedicalServices, Icons.Outlined.MedicalServices, "nav_tab_care"),
    PROFILE("profile", R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_tab_profile"),
}

@Composable
fun VitalPulseApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedVitalPulseShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Member",
                userEmail = user.email,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedVitalPulseShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: VitalPulseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VitalPulseViewModel(
                    repository = VitalPulseRepository(db),
                    bleManager = HeartRateBleManager(app),
                    gpsTracker = GpsWorkoutTracker(app),
                    appContext = app,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val exercisesState by viewModel.exercisesState.collectAsStateWithLifecycle()
    val heartRateState by viewModel.heartRateState.collectAsStateWithLifecycle()
    val appointmentsState by viewModel.appointmentsState.collectAsStateWithLifecycle()
    val medicationsState by viewModel.medicationsState.collectAsStateWithLifecycle()
    val medicationLogsState by viewModel.medicationLogsState.collectAsStateWithLifecycle()
    val bloodPressureState by viewModel.bloodPressureState.collectAsStateWithLifecycle()
    val weightLogsState by viewModel.weightLogsState.collectAsStateWithLifecycle()
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val gpsState by viewModel.gpsState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var selectedTab by remember { mutableStateOf(VitalTab.HOME) }
    var activitySubTab by remember { mutableIntStateOf(0) }
    var careSubTab by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.MonitorHeart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "  ${stringResource(R.string.app_name)}",
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        VitalTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        VitalTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (selectedTab) {
                            VitalTab.HOME -> DashboardScreen(
                                displayName = userDisplayName,
                                profileState = profileState,
                                exercisesState = exercisesState,
                                heartRateState = heartRateState,
                                appointmentsState = appointmentsState,
                                medicationsState = medicationsState,
                                medicationLogsState = medicationLogsState,
                                bloodPressureState = bloodPressureState,
                                liveWatchBpm = bleState.currentBpm,
                                onOpenLiveGpsTab = { activitySubTab = 0; selectedTab = VitalTab.ACTIVITY },
                                onOpenActivityTab = { activitySubTab = 1; selectedTab = VitalTab.ACTIVITY },
                                onOpenHeartRateTab = { activitySubTab = 2; selectedTab = VitalTab.ACTIVITY },
                                onOpenClinicTab = { careSubTab = 0; selectedTab = VitalTab.CARE },
                                onOpenMedsTab = { careSubTab = 1; selectedTab = VitalTab.CARE },
                                onOpenBpTab = { careSubTab = 2; selectedTab = VitalTab.CARE },
                                onOpenProfileTab = { selectedTab = VitalTab.PROFILE },
                                onTakeMedicationNow = { med ->
                                    viewModel.logMedicationDose(med, MedicationLogStatus.TAKEN)
                                },
                            )

                            VitalTab.ACTIVITY -> ActivityScreen(
                                initialSubTab = activitySubTab,
                                onSubTabChanged = { activitySubTab = it },
                                exercisesState = exercisesState,
                                heartRateState = heartRateState,
                                bleState = bleState,
                                gpsState = gpsState,
                                userWeightKg = (profileState as? UiState.Success)?.data?.weightKg ?: 70.0,
                                requiredLocationPermissions = viewModel.requiredLocationPermissions(),
                                hasLocationPermission = viewModel::hasLocationPermission,
                                onRefreshGps = viewModel::refreshGpsStatus,
                                onSelectGpsExerciseType = viewModel::selectGpsExerciseType,
                                onStartGps = viewModel::startGpsWorkout,
                                onPauseGps = viewModel::pauseGpsWorkout,
                                onResumeGps = viewModel::resumeGpsWorkout,
                                onDiscardGps = viewModel::discardGpsWorkout,
                                onFinishAndSaveGps = viewModel::finishAndSaveGpsWorkout,
                                requiredBlePermissions = viewModel.requiredBlePermissions(),
                                hasBlePermissions = viewModel::hasBlePermissions,
                                onRefreshBle = viewModel::refreshBleAvailability,
                                onStartBleScan = viewModel::startBleScan,
                                onStopBleScan = viewModel::stopBleScan,
                                onConnectDevice = viewModel::connectBleDevice,
                                onDisconnectDevice = viewModel::disconnectBleDevice,
                                onSaveExercise = viewModel::saveExercise,
                                onDeleteExercise = viewModel::deleteExercise,
                                onSaveHeartRate = viewModel::saveHeartRateReading,
                                onDeleteHeartRate = viewModel::deleteHeartRateReading,
                            )

                            VitalTab.CARE -> CareScreen(
                                initialSubTab = careSubTab,
                                onSubTabChanged = { careSubTab = it },
                                appointmentsState = appointmentsState,
                                medicationsState = medicationsState,
                                medicationLogsState = medicationLogsState,
                                bloodPressureState = bloodPressureState,
                                onSaveAppointment = viewModel::saveAppointment,
                                onToggleAppointmentReminder = viewModel::toggleAppointmentReminder,
                                onMarkAppointmentStatus = viewModel::markAppointmentStatus,
                                onDeleteAppointment = viewModel::deleteAppointment,
                                onTestNotification = viewModel::sendTestAppointmentNotification,
                                onSaveMedication = viewModel::saveMedication,
                                onToggleMedicationReminder = viewModel::toggleMedicationReminder,
                                onDeleteMedication = viewModel::deleteMedication,
                                onLogMedicationDose = viewModel::logMedicationDose,
                                onDeleteMedicationLog = viewModel::deleteMedicationLog,
                                onAddBloodPressure = viewModel::addBloodPressureReading,
                                onDeleteBloodPressure = viewModel::deleteBloodPressureReading,
                            )

                            VitalTab.PROFILE -> ProfileScreen(
                                defaultDisplayName = userDisplayName,
                                userEmail = userEmail,
                                profileState = profileState,
                                weightLogsState = weightLogsState,
                                onSaveProfile = viewModel::saveProfile,
                                onDeleteWeightLog = viewModel::deleteWeightLog,
                                onSignOut = {
                                    performSignOut(context = context, scope = scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
