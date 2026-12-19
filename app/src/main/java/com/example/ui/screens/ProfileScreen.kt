package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLevel
import com.example.data.model.HealthMetrics
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeightLog
import com.example.ui.components.BmiGaugeArc
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingStateBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.bmiStatusColors
import com.example.ui.components.formatShortDateTime
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    defaultDisplayName: String,
    userEmail: String?,
    profileState: UiState<UserProfile?>,
    weightLogsState: UiState<List<WeightLog>>,
    onSaveProfile: (
        displayName: String,
        heightCm: Double,
        weightKg: Double,
        targetWeightKg: Double?,
        birthYear: Long?,
        activityLevel: ActivityLevel,
        recordWeightSnapshot: Boolean,
    ) -> Unit,
    onDeleteWeightLog: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    val existing = (profileState as? UiState.Success)?.data
    var displayName by remember { mutableStateOf(defaultDisplayName) }
    var heightText by remember { mutableStateOf("170") }
    var weightText by remember { mutableStateOf("70") }
    var targetWeightText by remember { mutableStateOf("") }
    var birthYearText by remember { mutableStateOf("") }
    var activityLevel by remember { mutableStateOf(ActivityLevel.MODERATE) }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(existing?.id, existing?.updatedAt) {
        if (existing != null) {
            displayName = existing.displayName.ifBlank { defaultDisplayName }
            heightText = formatCleanDecimal(existing.heightCm)
            weightText = formatCleanDecimal(existing.weightKg)
            targetWeightText = existing.targetWeightKg?.let(::formatCleanDecimal) ?: ""
            birthYearText = existing.birthYear?.toString() ?: ""
            activityLevel = ActivityLevel.fromRaw(existing.activityLevel)
        }
    }

    val liveHeight = heightText.toDoubleOrNull() ?: 0.0
    val liveWeight = weightText.toDoubleOrNull() ?: 0.0
    val liveBmi = HealthMetrics.calculateBmi(liveWeight, liveHeight)
    val bmiCat = HealthMetrics.bmiCategory(liveBmi)
    val (bmiBg, bmiFg, _) = bmiStatusColors(bmiCat)
    val healthyRange = if (liveHeight >= 50.0) HealthMetrics.healthyWeightRangeKg(liveHeight) else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Account header
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName.ifBlank { "Member" }, style = MaterialTheme.typography.titleMedium)
                        userEmail?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // BMI Arc Gauge Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("BMI Health & Fitness", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    BmiGaugeArc(bmi = liveBmi)
                    if (liveBmi > 0.0) {
                        StatusBadge(bmiCat.label, bmiBg, bmiFg)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = bmiCat.guidance,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        healthyRange?.let { (minW, maxW) ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Text(
                                    text = "Healthy weight range for ${formatCleanDecimal(liveHeight)} cm: ${formatCleanDecimal(minW)}–${formatCleanDecimal(maxW)} kg",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Edit personal biometric info
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Personal Biometrics", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { heightText = it },
                            label = { Text("Height (cm) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("profile_height_input"),
                        )
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = { Text("Weight (kg) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("profile_weight_input"),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = targetWeightText,
                            onValueChange = { targetWeightText = it },
                            label = { Text("Target Weight (kg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = birthYearText,
                            onValueChange = { birthYearText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Birth Year") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text("Activity Level", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ActivityLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = activityLevel == lvl,
                                onClick = { activityLevel = lvl },
                                label = { Text(lvl.label) },
                            )
                        }
                    }

                    formError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    Button(
                        onClick = {
                            val h = heightText.toDoubleOrNull()
                            val w = weightText.toDoubleOrNull()
                            val target = targetWeightText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
                            val year = birthYearText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
                            when {
                                h == null || h !in 50.0..260.0 -> formError = "Height must be between 50 and 260 cm."
                                w == null || w !in 20.0..350.0 -> formError = "Weight must be between 20 and 350 kg."
                                target != null && target !in 20.0..350.0 -> formError = "Target weight must be 20–350 kg."
                                year != null && year !in 1900L..2026L -> formError = "Birth year must be 1900–2026."
                                else -> {
                                    formError = null
                                    onSaveProfile(
                                        displayName.trim().ifEmpty { defaultDisplayName.ifBlank { "Member" } },
                                        h,
                                        w,
                                        target,
                                        year,
                                        activityLevel,
                                        true,
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button"),
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save & Log Weight Snapshot")
                    }
                }
            }
        }

        // Weight & BMI History
        item {
            SectionHeader("Weight & BMI History", "Saved each time you update your biometrics")
        }

        when (weightLogsState) {
            is UiState.Loading -> item { LoadingStateBox("Loading weight history...") }
            is UiState.Error -> item { ErrorStateBanner(weightLogsState.message) }
            is UiState.Success -> {
                if (weightLogsState.data.isEmpty()) {
                    item {
                        Text(
                            "Save your height and weight above to start tracking your BMI history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(weightLogsState.data, key = { it.id }) { log ->
                        val cat = HealthMetrics.bmiCategory(log.bmi)
                        val (bg, fg, _) = bmiStatusColors(cat)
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
                                Icon(Icons.Rounded.MonitorWeight, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${formatCleanDecimal(log.weightKg)} kg • BMI ${String.format(Locale.getDefault(), "%.1f", log.bmi)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "${formatCleanDecimal(log.heightCm)} cm • ${formatShortDateTime(log.recordedAtMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusBadge(cat.label, bg, fg)
                                IconButton(onClick = { onDeleteWeightLog(log.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete weight log", modifier = Modifier.size(18.dp))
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

private fun formatCleanDecimal(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString()
    else String.format(Locale.getDefault(), "%.1f", value)
}
