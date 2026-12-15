package com.glucora.nativeapp.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.alarm.MedicationAlarmScheduler
import com.glucora.nativeapp.auth.AuthState
import com.glucora.nativeapp.data.GlucoseTargetsEntity
import com.glucora.nativeapp.data.UserProfileEntity
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import com.glucora.nativeapp.util.PdfExporter
import com.glucora.nativeapp.util.nowIso
import com.glucora.nativeapp.util.parseNumber
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activity: ComponentActivity,
    authState: AuthState,
    focusAuth: Boolean = false,
    onAuthFocusHandled: () -> Unit = {},
) {
    val t = rememberStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = AppContainer.settings
    val repo = AppContainer.repository
    val scrollState = rememberScrollState()
    var authCardY by remember { mutableStateOf(0) }

    // Arriving from the onboarding cloud-choice card: bring the auth section into view.
    LaunchedEffect(focusAuth, authCardY) {
        if (focusAuth && authCardY > 0) {
            scrollState.animateScrollTo(authCardY)
            onAuthFocusHandled()
        }
    }

    val googleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        scope.launch {
            val res = AppContainer.auth.handleGoogleSignInResult(result.data ?: Intent())
            Toast.makeText(
                context,
                if (res.isSuccess) t("auth_signed_in") else t("auth_error"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val targets by repo.targets.collectAsState(initial = null)
    val profile by repo.profile.collectAsState(initial = null)
    val themeValue by settings.theme.collectAsState(initial = "system")
    val lang by settings.language.collectAsState(initial = "es")
    val unit by settings.unit.collectAsState(initial = "mgdl")
    val biometric by settings.biometricLock.collectAsState(initial = false)
    val sync by repo.syncState.collectAsState(initial = emptyList())

    var fastingMin by remember { mutableStateOf("80") }
    var fastingMax by remember { mutableStateOf("130") }
    var afterMealMax by remember { mutableStateOf("180") }
    LaunchedEffect(targets) {
        targets?.let {
            fastingMin = it.fastingMin.toString()
            fastingMax = it.fastingMax.toString()
            afterMealMax = it.afterMealMax.toString()
        }
    }

    var profileName by remember { mutableStateOf("") }
    var profileAge by remember { mutableStateOf("") }
    var profileWeight by remember { mutableStateOf("") }
    var profileHeight by remember { mutableStateOf("") }
    LaunchedEffect(profile) {
        profile?.let {
            profileName = it.name
            profileAge = if (it.age == 0) "" else it.age.toString()
            profileWeight = if (it.weight == 0.0) "" else it.weight.toString()
            profileHeight = if (it.height == 0.0) "" else it.height.toString()
        }
    }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsGranted = granted }

    // Exact dose alarms need a special access on Android 12+ (API 31). This is not
    // a runtime permission, so the Settings screen must send the user to the system
    // special-app-access page and re-check the result when they come back.
    var exactAlarmsGranted by remember { mutableStateOf(hasExactAlarmAccess(context)) }
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        exactAlarmsGranted = hasExactAlarmAccess(context)
        // Re-arm the dose window so newly granted exact access takes effect at once.
        scope.launch { MedicationAlarmScheduler.reschedule(context.applicationContext) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = repo.exportJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                Toast.makeText(context, t("export_done"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (content != null) {
                    val result = repo.importJson(content)
                    val message = if (result.isSuccess) t("import_done") else t("import_error")
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val pdfBytes = PdfExporter.buildReportPdf(
                        PdfExporter.ReportData(
                            glucose = repo.allGlucose(),
                            food = repo.allFood(),
                            targets = repo.targetsOnce(),
                            unit = unit,
                            profileName = profile?.name,
                        )
                    )
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("No se pudo abrir el archivo PDF")
                    stream.use { it.write(pdfBytes) }
                }
                Toast.makeText(
                    context,
                    if (result.isSuccess) t("export_done") else t("export_pdf_error"),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scrollState).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(t("glucose_targets")) {
            NumberField(t("fasting_min"), fastingMin) { fastingMin = it }
            Spacer(Modifier.height(8.dp))
            NumberField(t("fasting_max"), fastingMax) { fastingMax = it }
            Spacer(Modifier.height(8.dp))
            NumberField(t("after_meal_max"), afterMealMax) { afterMealMax = it }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("save_targets")) {
                val min = parseNumber(fastingMin) ?: 80.0
                val max = parseNumber(fastingMax) ?: 130.0
                val after = parseNumber(afterMealMax) ?: 180.0
                scope.launch {
                    repo.saveTargets(
                        GlucoseTargetsEntity(
                            fastingMin = min.toInt(),
                            fastingMax = max.toInt(),
                            afterMealMax = after.toInt(),
                            updatedAt = nowIso(),
                        )
                    )
                    Toast.makeText(context, t("targets_saved"), Toast.LENGTH_SHORT).show()
                }
            }
        }

        SectionCard(t("theme")) {
            val themes = listOf(
                "system" to "theme_system",
                "light" to "theme_light",
                "dark" to "theme_dark",
                "contrast" to "theme_contrast",
            )
            themes.forEach { (value, labelKey) ->
                if (value == themeValue) {
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("● " + t(labelKey)) }
                } else {
                    OutlinedButton(
                        onClick = { scope.launch { settings.setTheme(value) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(t(labelKey)) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        SectionCard(t("language")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lang == "es") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● Español") }
                } else {
                    OutlinedButton(onClick = { scope.launch { settings.setLanguage("es") } }, modifier = Modifier.weight(1f)) {
                        Text("Español")
                    }
                }
                if (lang == "en") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● English") }
                } else {
                    OutlinedButton(onClick = { scope.launch { settings.setLanguage("en") } }, modifier = Modifier.weight(1f)) {
                        Text("English")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(t("unit"), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (unit == "mgdl") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("mgdl")) }
                } else {
                    OutlinedButton(onClick = { scope.launch { settings.setUnit("mgdl") } }, modifier = Modifier.weight(1f)) {
                        Text(t("mgdl"))
                    }
                }
                if (unit == "mmol") {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("● " + t("mmol")) }
                } else {
                    OutlinedButton(onClick = { scope.launch { settings.setUnit("mmol") } }, modifier = Modifier.weight(1f)) {
                        Text(t("mmol"))
                    }
                }
            }
        }

        SectionCard(t("profile")) {
            OutlinedTextField(value = profileName, onValueChange = { profileName = it }, label = { Text(t("name")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            NumberField(t("age"), profileAge) { profileAge = it }
            Spacer(Modifier.height(8.dp))
            NumberField(t("weight"), profileWeight) { profileWeight = it }
            Spacer(Modifier.height(8.dp))
            NumberField(t("height"), profileHeight) { profileHeight = it }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("save_profile")) {
                scope.launch {
                    repo.saveProfile(
                        (profile ?: UserProfileEntity()).copy(
                            name = profileName.trim(),
                            age = parseNumber(profileAge)?.toInt() ?: 0,
                            weight = parseNumber(profileWeight) ?: 0.0,
                            height = parseNumber(profileHeight) ?: 0.0,
                        )
                    )
                    Toast.makeText(context, t("save_profile"), Toast.LENGTH_SHORT).show()
                }
            }
        }

        SectionCard(
            title = if (authState.signedIn) {
                if (authState.isDemo) t("auth_demo") else t("auth_signed_in")
            } else {
                t("sign_in")
            },
            modifier = Modifier.onGloballyPositioned { coords ->
                authCardY = coords.positionInParent().y.toInt().coerceAtLeast(0)
            },
        ) {
            if (!authState.signedIn) {
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(t("email")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text(t("password")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(t("sign_in")) {
                    scope.launch {
                        val result = AppContainer.auth.signIn(email, password)
                        if (result.isSuccess) repo.addActivity("login", t("sign_in"), email)
                        Toast.makeText(context, if (result.isSuccess) t("auth_signed_in") else t("auth_error"), Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    scope.launch {
                        val result = AppContainer.auth.register(email, password)
                        if (result.isSuccess) repo.addActivity("register", t("register"), email)
                        Toast.makeText(context, if (result.isSuccess) t("auth_signed_in") else t("auth_error"), Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(t("register")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    runCatching { googleLauncher.launch(AppContainer.auth.googleSignInIntent(activity)) }
                        .onFailure {
                            Toast.makeText(context, t("auth_error"), Toast.LENGTH_SHORT).show()
                        }
                }, modifier = Modifier.fillMaxWidth()) { Text("Google") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    scope.launch { AppContainer.auth.enterDemo() }
                }, modifier = Modifier.fillMaxWidth()) { Text(t("demo_mode")) }
            } else {
                authState.email?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = {
                    scope.launch { repo.addActivity("logout", t("sign_out")) }
                    AppContainer.auth.signOut()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(t("sign_out"))
                }
            }
        }

        SectionCard(t("notifications")) {
            if (notificationsGranted) {
                Text(t("notifications_enabled"), style = MaterialTheme.typography.bodyMedium)
            } else {
                PrimaryButton(t("request_notifications")) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (exactAlarmsGranted) {
                    if (lang == "en") "Exact alarms enabled" else "Alarmas exactas activadas"
                } else if (lang == "en") {
                    "Exact alarms off: doses may arrive slightly late"
                } else {
                    "Alarmas exactas desactivadas: las dosis pueden llegar con un leve retraso"
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (!exactAlarmsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    if (lang == "en") "Allow exact alarms" else "Permitir alarmas exactas"
                ) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { exactAlarmLauncher.launch(intent) }.onFailure {
                        Toast.makeText(
                            context,
                            if (lang == "en") {
                                "Could not open exact alarm settings"
                            } else {
                                "No se pudieron abrir los ajustes de alarmas exactas"
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = biometric, onCheckedChange = { scope.launch { settings.setBiometricLock(it) } })
                Text(t("biometric"), modifier = Modifier.padding(start = 8.dp))
            }
        }

        SectionCard(t("sync_now")) {
            Text(
                if (sync.isEmpty()) t("sync_pending") else "${t("sync_ok")} · ${sync.size}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("sync_now")) {
                scope.launch {
                    val ok = AppContainer.syncEngine.syncNow()
                    val message = if (ok) t("sync_done") else t("sync_error")
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }

        SectionCard(t("export_json")) {
            OutlinedButton(onClick = { exportLauncher.launch("glucora-export.json") }, modifier = Modifier.fillMaxWidth()) {
                Text(t("export_json"))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { importLauncher.launch("application/json") }, modifier = Modifier.fillMaxWidth()) {
                Text(t("import_json"))
            }
        }

        SectionCard(t("export_pdf")) {
            Text(t("pdf_report_title"), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { pdfLauncher.launch("glucora-informe.pdf") }, modifier = Modifier.fillMaxWidth()) {
                Text(t("export_pdf"))
            }
        }

        Text("Glucora · ${activity.getString(com.glucora.nativeapp.R.string.app_name)}",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(vertical = 8.dp))
    }
}

/** Exact alarms require the SCHEDULE_EXACT_ALARM special access on Android 12+. */
private fun hasExactAlarmAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    } else {
        true
    }

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}
