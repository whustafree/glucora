package com.glucora.nativeapp.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.data.FoodLogEntryEntity
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.formatDateTime
import com.glucora.nativeapp.util.formatGlucose
import com.glucora.nativeapp.util.nowIso
import com.glucora.nativeapp.util.parseNumber
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private val FOOD_MEALS = listOf(
    "desayuno" to "breakfast",
    "almuerzo" to "lunch",
    "cena" to "dinner",
    "snack" to "snack",
    "colacion" to "snack",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodLogScreen() {
    val t = rememberStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by AppContainer.repository.foodLog.collectAsState(initial = emptyList())
    val unit by AppContainer.settings.unit.collectAsState(initial = "mgdl")

    var foods by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var calories by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var glucose by remember { mutableStateOf("") }
    var mealType by remember { mutableStateOf("desayuno") }
    var expanded by remember { mutableStateOf(false) }

    // Camera photo for the entry currently being composed. The file lives in
    // cacheDir/meal_photos and is exposed to the camera via a FileProvider URI.
    var photoPath by remember { mutableStateOf<String?>(null) }
    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { taken ->
        if (taken) {
            pendingPhotoFile?.absolutePath?.let { photoPath = it }
        } else {
            Toast.makeText(context, t("photo_error"), Toast.LENGTH_SHORT).show()
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "meal_photos").apply { if (!exists()) mkdirs() }
        val file = File(dir, "meal_${UUID.randomUUID()}.jpg")
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingPhotoFile = file
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, t("photo_error"), Toast.LENGTH_SHORT).show()
        }
    }

    val pendingBitmap = remember(photoPath) {
        photoPath?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(t("add_food")) {
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = t(FOOD_MEALS.first { it.first == mealType }.second),
                    onValueChange = {},
                    label = { Text(t("food_type")) },
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().clickable { expanded = true },
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.fillMaxWidth()) {
                    FOOD_MEALS.forEach { (value, labelKey) ->
                        DropdownMenuItem(
                            text = { Text(t(labelKey)) },
                            onClick = { mealType = value; expanded = false },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = foods,
                onValueChange = { foods = it },
                label = { Text(t("foods")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = carbs,
                onValueChange = { carbs = it },
                label = { Text(t("carbs")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = calories,
                onValueChange = { calories = it },
                label = { Text(t("calories")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = glucose,
                onValueChange = { glucose = it },
                label = { Text("${t("glucose_value")} (${if (unit == "mmol") "mmol/L" else "mg/dL"})") },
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
                maxLines = 2,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { launchCamera() }, modifier = Modifier.fillMaxWidth()) {
                Text(t("add_photo"))
            }
            if (pendingBitmap != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        bitmap = pendingBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(88.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    OutlinedButton(onClick = { photoPath = null }) { Text(t("delete_photo")) }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("save")) {
                if (foods.isBlank()) {
                    Toast.makeText(context, t("foods"), Toast.LENGTH_SHORT).show()
                } else {
                    val created = nowIso()
                    scope.launch {
                        AppContainer.repository.saveFood(
                            FoodLogEntryEntity(
                                id = UUID.randomUUID().toString(),
                                date = created,
                                mealType = mealType,
                                foods = foods.trim(),
                                carbs = parseNumber(carbs),
                                calories = parseNumber(calories),
                                notes = notes.ifBlank { null },
                                glucoseBefore = parseNumber(glucose),
                                createdAt = created,
                                photoPath = photoPath,
                            )
                        )
                        foods = ""
                        carbs = ""
                        calories = ""
                        notes = ""
                        glucose = ""
                        photoPath = null
                        pendingPhotoFile = null
                        Toast.makeText(context, t("food_saved"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        SectionCard(t("history")) {
            if (entries.isEmpty()) {
                EmptyState(t("empty_food"))
            } else {
                entries.forEach { entry ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            "${t(FOOD_MEALS.firstOrNull { it.first == entry.mealType }?.second ?: "food_type")}: ${entry.foods}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(formatDateTime(entry.date), style = MaterialTheme.typography.bodySmall)
                        val details = buildList {
                            entry.carbs?.let { add("${it.toInt()} g ${t("carbs")}") }
                            entry.calories?.let { add("${it.toInt()} ${t("calories")}") }
                            entry.glucoseBefore?.let { add(formatGlucose(it, unit)) }
                        }
                        if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        entry.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        entry.photoPath?.let { path ->
                            val bitmap = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
                            if (bitmap != null) {
                                Spacer(Modifier.height(8.dp))
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)),
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        AppContainer.repository.saveFood(entry.copy(photoPath = null))
                                        try {
                                            File(path).delete()
                                        } catch (_: Exception) {
                                            // The cached file may already be gone.
                                        }
                                        Toast.makeText(context, t("delete_photo"), Toast.LENGTH_SHORT).show()
                                    }
                                }) { Text(t("delete_photo")) }
                            }
                        }
                        TextButton(onClick = {
                            scope.launch {
                                AppContainer.repository.deleteFood(entry)
                                Toast.makeText(context, t("food_deleted"), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(t("delete")) }
                    }
                }
            }
        }
    }
}
