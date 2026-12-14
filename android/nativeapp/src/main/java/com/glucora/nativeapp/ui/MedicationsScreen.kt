package com.glucora.nativeapp.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.alarm.MedicationAlarmScheduler
import com.glucora.nativeapp.data.MedicationEntity
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.formatDateTime
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.formatTime
import com.glucora.nativeapp.util.nowIso
import com.glucora.nativeapp.util.parseNumber
import com.glucora.nativeapp.util.unitLabel
import com.glucora.nativeapp.util.updateDoseNotification
import com.glucora.nativeapp.util.updateNativeWidget
import com.glucora.nativeapp.util.upcomingDoses
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationsScreen() {
    val t = rememberStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = AppContainer.repository
    val meds by repo.medications.collectAsState(initial = emptyList())
    val adherence by repo.adherence.collectAsState(initial = emptyList())
    val latestGlucose by repo.latestGlucose.collectAsState(initial = null)
    val unit by AppContainer.settings.unit.collectAsState(initial = "mgdl")

    var showForm by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var dosage by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf("08:00") }
    var frequency by remember { mutableStateOf("8") }
    var timesInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var scheduleMode by remember { mutableStateOf("interval") }

    fun resetForm() {
        editingId = null
        name = ""
        dosage = ""
        startTime = "08:00"
        frequency = "8"
        timesInput = ""
        notes = ""
        enabled = true
        scheduleMode = "interval"
    }

    fun startEdit(med: MedicationEntity) {
        editingId = med.id
        name = med.name
        dosage = med.dosage
        startTime = med.startTime
        frequency = med.frequencyHours.toString()
        timesInput = med.times?.joinToString(",").orEmpty()
        notes = med.notes.orEmpty()
        enabled = med.enabled
        scheduleMode = med.scheduleMode ?: "interval"
        showForm = true
    }

    // Re-evaluate the rolling dose window once a minute so a dose that becomes
    // due advances the widget/notification without any user interaction.
    var doseClock by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            doseClock = System.currentTimeMillis()
        }
    }
    val from = if (doseClock == 0L) System.currentTimeMillis() else doseClock
    val upcoming = meds.flatMap { upcomingDoses(it, 6, from = from) }.sortedBy { it.doseAt }
    val isPending = { key: String ->
        val status = adherence.firstOrNull { it.doseKey == key }?.status
        status == null || (status != "taken" && status != "skipped")
    }
    val nextDose = upcoming.firstOrNull { isPending(it.key) }
    val glucoseLabel = latestGlucose?.let { "${formatGlucose(it.value, unit)} ${unitLabel(unit)}" }
    val nextDoseLabel = nextDose?.let { "${formatTime(it.doseAt)} · ${it.medName} ${it.dosage}" }.orEmpty()

    // Best-effort companion UI: keep the widget's next-dose text fresh whenever
    // medications, adherence or the last glucose change, and keep the persistent
    // dose notification (with its "Tomada" action) in sync with the next dose.
    LaunchedEffect(meds, adherence, glucoseLabel, nextDose?.key, nextDose?.doseAt) {
        glucoseLabel?.takeIf { it.isNotBlank() }?.let { label ->
            val widgetDose = if (nextDoseLabel.isBlank()) "" else "${t("next_dose")}: $nextDoseLabel"
            runCatching { updateNativeWidget(label, widgetDose) }
        }
        nextDose?.let { dose ->
            runCatching {
                updateDoseNotification(
                    title = t("next_dose"),
                    body = "${dose.medName} ${dose.dosage} · ${formatTime(dose.doseAt)}",
                    dose = "${dose.medName} ${dose.dosage}",
                )
                repo.recordDoseNotification(dose.medName, dose.dosage)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(t("upcoming_doses")) {
            if (upcoming.isEmpty()) {
                EmptyState(t("no_doses"))
            } else {
                upcoming.forEach { dose ->
                    val status = adherence.firstOrNull { it.doseKey == dose.key }?.status ?: "pending"
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text("${dose.medName} · ${dose.dosage}", style = MaterialTheme.typography.titleMedium)
                        Text("${t("dose_time")}: ${formatTime(dose.doseAt)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            when (status) {
                                "taken" -> t("taken")
                                "skipped" -> t("skipped")
                                else -> t("pending")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (status == "taken") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { scope.launch { repo.markDose(dose.key, "taken") } }) {
                                Text(t("take"))
                            }
                            TextButton(onClick = { scope.launch { repo.markDose(dose.key, "skipped") } }) {
                                Text(t("skip"))
                            }
                        }
                    }
                }
            }
        }

        SectionCard(t("active_medications")) {
            if (meds.isEmpty()) {
                EmptyState(t("empty_meds"))
            } else {
                meds.forEach { med ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(med.name, style = MaterialTheme.typography.titleMedium)
                        Text(med.dosage, style = MaterialTheme.typography.bodyMedium)
                        val description = if (med.scheduleMode == "fixed") {
                            med.times?.joinToString(", ").orEmpty()
                        } else {
                            "${t("interval")}: ${med.frequencyHours}h · ${med.startTime}"
                        }
                        Text(description, style = MaterialTheme.typography.bodySmall)
                        Text("Desde ${formatDateTime(med.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { startEdit(med) }) { Text(t("edit")) }
                            TextButton(onClick = {
                                scope.launch {
                                    repo.deleteMedication(med)
                                    MedicationAlarmScheduler.reschedule(context.applicationContext)
                                    Toast.makeText(context, t("med_deleted"), Toast.LENGTH_SHORT).show()
                                }
                            }) { Text(t("delete")) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(t("add_medication")) {
                resetForm()
                showForm = true
            }
        }

        if (showForm) {
            SectionCard(if (editingId == null) t("add_medication") else t("edit_medication")) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(t("med_name")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text(t("dosage")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (scheduleMode == "interval") {
                        Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("interval")) }
                    } else {
                        OutlinedButton(onClick = { scheduleMode = "interval" }, modifier = Modifier.weight(1f)) {
                            Text(t("interval"))
                        }
                    }
                    if (scheduleMode == "fixed") {
                        Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("fixed_times")) }
                    } else {
                        OutlinedButton(onClick = { scheduleMode = "fixed" }, modifier = Modifier.weight(1f)) {
                            Text(t("fixed_times"))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (scheduleMode == "interval") {
                    OutlinedTextField(
                        value = frequency,
                        onValueChange = { frequency = it },
                        label = { Text(t("frequency_hours")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                } else {
                    OutlinedTextField(
                        value = timesInput,
                        onValueChange = { timesInput = it },
                        label = { Text(t("times_hint")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = startTime,
                    onValueChange = { startTime = it },
                    label = { Text(t("start_time")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t("notes")) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                    Text(t("enabled"), modifier = Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(t("save"), modifier = Modifier.weight(1f)) {
                        val hours = parseNumber(frequency) ?: 0.0
                        val times = timesInput.split(',')
                            .map { it.trim() }
                            .filter { Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(it) }
                        if (name.isBlank() || (scheduleMode == "fixed" && times.isEmpty()) ||
                            (scheduleMode == "interval" && hours <= 0)
                        ) {
                            Toast.makeText(context, t("med_name"), Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                val created = nowIso()
                                repo.saveMedication(
                                    MedicationEntity(
                                        id = editingId ?: UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        dosage = dosage.trim(),
                                        frequencyHours = if (scheduleMode == "fixed") 0.0 else hours,
                                        startTime = startTime.trim(),
                                        scheduleMode = scheduleMode,
                                        times = if (scheduleMode == "fixed") times else null,
                                        notes = notes.ifBlank { null },
                                        enabled = enabled,
                                        createdAt = created,
                                    )
                                )
                                MedicationAlarmScheduler.reschedule(context.applicationContext)
                                showForm = false
                                Toast.makeText(context, t("med_saved"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    OutlinedButton(onClick = { showForm = false }, modifier = Modifier.weight(1f)) {
                        Text(t("cancel"))
                    }
                }
            }
        }
    }
}
