package com.glucora.nativeapp.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.glucora.nativeapp.data.GlucoseEntryEntity
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.classifyGlucose
import com.glucora.nativeapp.util.convertToMgdl
import com.glucora.nativeapp.util.formatDateTime
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.nowIso
import com.glucora.nativeapp.util.parseNumber
import com.glucora.nativeapp.util.statusKey
import com.glucora.nativeapp.util.unitLabel
import kotlinx.coroutines.launch
import java.util.UUID

private val MEALS = listOf(
    "ayunas" to "fasting",
    "desayuno" to "breakfast",
    "almuerzo" to "lunch",
    "cena" to "dinner",
    "merienda" to "snack",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlucoseScreen() {
    val t = rememberStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = AppContainer.repository
    val entries by repo.glucoseEntries.collectAsState(initial = emptyList())
    val targets by repo.targets.collectAsState(initial = null)
    val unit by AppContainer.settings.unit.collectAsState(initial = "mgdl")

    var valueInput by remember { mutableStateOf("") }
    var insulinInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var meal by remember { mutableStateOf("ayunas") }
    var mealExpanded by remember { mutableStateOf(false) }
    val goal = targets ?: GlucoseTargetsEntity()

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(t("add_glucose")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (unit == "mgdl") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("mgdl")) }
                } else {
                    OutlinedButton(
                        onClick = { scope.launch { AppContainer.settings.setUnit("mgdl") } },
                        modifier = Modifier.weight(1f),
                    ) { Text(t("mgdl")) }
                }
                if (unit == "mmol") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("mmol")) }
                } else {
                    OutlinedButton(
                        onClick = { scope.launch { AppContainer.settings.setUnit("mmol") } },
                        modifier = Modifier.weight(1f),
                    ) { Text(t("mmol")) }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = valueInput,
                onValueChange = { valueInput = it },
                label = { Text("${t("glucose_value")} (${unitLabel(unit)})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = t(MEALS.first { it.first == meal }.second),
                    onValueChange = {},
                    label = { Text(t("meal")) },
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().clickable { mealExpanded = true },
                )
                DropdownMenu(
                    expanded = mealExpanded,
                    onDismissRequest = { mealExpanded = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MEALS.forEach { (value, labelKey) ->
                        DropdownMenuItem(
                            text = { Text(t(labelKey)) },
                            onClick = { meal = value; mealExpanded = false },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = insulinInput,
                onValueChange = { insulinInput = it },
                label = { Text(t("insulin")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(t("notes")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("save")) {
                val parsed = parseNumber(valueInput)
                if (parsed == null || parsed <= 0) {
                    Toast.makeText(context, t("glucose_value"), Toast.LENGTH_SHORT).show()
                } else {
                    val created = nowIso()
                    scope.launch {
                        repo.saveGlucose(
                            GlucoseEntryEntity(
                                id = UUID.randomUUID().toString(),
                                date = created,
                                value = convertToMgdl(parsed, unit),
                                meal = meal,
                                insulin = parseNumber(insulinInput),
                                notes = notes.ifBlank { null },
                                createdAt = created,
                            )
                        )
                        valueInput = ""
                        insulinInput = ""
                        notes = ""
                        Toast.makeText(context, t("glucose_saved"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        SectionCard(t("history")) {
            if (entries.isEmpty()) {
                EmptyState(t("no_data"))
            } else {
                entries.forEach { entry ->
                    val status = classifyGlucose(entry.value, goal, entry.meal != "ayunas")
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            "${formatGlucose(entry.value, unit)} ${unitLabel(unit)}  ·  ${t(statusKey(status))}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (status.name == "IN_RANGE") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(formatDateTime(entry.date), style = MaterialTheme.typography.bodySmall)
                        entry.meal?.let {
                            Text(t(MEALS.firstOrNull { m -> m.first == it }?.second ?: "meal"), style = MaterialTheme.typography.bodySmall)
                        }
                        entry.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        TextButton(onClick = {
                            scope.launch {
                                repo.deleteGlucose(entry)
                                Toast.makeText(context, t("glucose_deleted"), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(t("delete")) }
                    }
                }
            }
        }
    }
}
