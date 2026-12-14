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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.data.ReminderEntity
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.util.nowIso
import kotlinx.coroutines.launch
import java.util.UUID

private val ALL_DAYS = listOf(0, 1, 2, 3, 4, 5, 6)
private val REMINDER_TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

/**
 * Local-first CRUD for simple reminders. Rows live in the existing `reminders`
 * Room table (the same shape as the web `diabetes-app-reminders` key) and are
 * saved exclusively through the repository.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = AppContainer.repository
    val lang by AppContainer.settings.language.collectAsState(initial = "es")
    val reminders by repo.reminders.collectAsState(initial = emptyList())
    val statuses by repo.reminderStatuses.collectAsState(initial = emptyList())

    fun s(es: String, en: String): String = if (lang == "es") es else en

    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("08:00") }
    var note by remember { mutableStateOf("") }
    var daily by remember { mutableStateOf(true) }
    var selectedDays by remember { mutableStateOf<Set<Int>>(setOf(1, 2, 3, 4, 5)) }
    var showError by remember { mutableStateOf(false) }

    val dayLabels = if (lang == "es") {
        listOf("D", "L", "M", "J", "V", "S", "S")
    } else {
        listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
    }

    fun addReminder() {
        if (title.isBlank() || !REMINDER_TIME.matches(time.trim())) {
            showError = true
            return
        }
        showError = false
        scope.launch {
            repo.saveReminder(
                ReminderEntity(
                    id = UUID.randomUUID().toString(),
                    type = "custom",
                    title = title.trim(),
                    description = note.trim().ifBlank { null },
                    time = time.trim(),
                    // A "daily" reminder is stored as all seven weekdays (0=Sun…6=Sat),
                    // matching the web app's `days` array.
                    days = if (daily) ALL_DAYS else ALL_DAYS.filter { it in selectedDays },
                    enabled = true,
                    soundEnabled = true,
                    createdAt = nowIso(),
                )
            )
            title = ""
            note = ""
            daily = true
            Toast.makeText(
                context,
                s("Recordatorio guardado", "Reminder saved"),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(s("Agregar recordatorio", "Add reminder")) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(s("Título", "Title")) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = time,
                onValueChange = { time = it },
                label = { Text(s("Hora (HH:mm)", "Time (HH:mm)")) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = showError && !REMINDER_TIME.matches(time.trim()),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(s("Nota (opcional)", "Note (optional)")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = daily, onCheckedChange = { daily = it })
                Text(s("Todos los días", "Every day"))
            }
            if (!daily) {
                Text(s("Días de la semana", "Days of the week"), style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ALL_DAYS.forEach { day ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Checkbox(
                                checked = day in selectedDays,
                                onCheckedChange = { checked ->
                                    selectedDays = if (checked) selectedDays + day else selectedDays - day
                                },
                            )
                            Text(dayLabels[day], style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if (showError && title.isBlank()) {
                Text(s("Escribe un título y una hora válida.", "Enter a title and a valid time."),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { addReminder() }, modifier = Modifier.fillMaxWidth()) {
                Text(s("Agregar recordatorio", "Add reminder"))
            }
        }

        SectionCard(s("Mis recordatorios", "My reminders")) {
            if (reminders.isEmpty()) {
                EmptyState(s("Aún no tienes recordatorios.", "No reminders yet."))
            } else {
                reminders.forEach { reminder ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(12.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "⏰ ${reminder.time}",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = reminder.enabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { repo.saveReminder(reminder.copy(enabled = enabled)) }
                                    },
                                )
                            }
                            Text(reminder.title, style = MaterialTheme.typography.bodyLarge)
                            val daysText = if (reminder.days.isNullOrEmpty() || reminder.days.size == ALL_DAYS.size) {
                                s("Diario", "Daily")
                            } else {
                                reminder.days.sorted().joinToString(", ") { day ->
                                    dayLabels.getOrNull(day) ?: day.toString()
                                }
                            }
                            Text("${s("Días", "Days")}: $daysText", style = MaterialTheme.typography.bodySmall)
                            reminder.description?.takeIf { it.isNotBlank() }?.let { noteText ->
                                Text(noteText, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val done = statuses.firstOrNull { it.reminderId == reminder.id }
                                    ?.let { repo.isReminderDoneToday(it) } ?: false
                                TextButton(onClick = {
                                    scope.launch { repo.setReminderDone(reminder.id, !done) }
                                }) {
                                    Text(if (done) s("✓ Hecha hoy", "✓ Done today") else s("Marcar hecha", "Mark done"))
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = {
                                    scope.launch { repo.deleteReminder(reminder) }
                                }) {
                                    Text(s("Eliminar", "Delete"))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
