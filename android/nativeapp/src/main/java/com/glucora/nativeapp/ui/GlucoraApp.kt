package com.glucora.nativeapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.alarm.MedicationAlarmScheduler
import com.glucora.nativeapp.auth.AuthState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.theme.GlucoraTheme
import com.glucora.nativeapp.ui.theme.rememberStrings

/**
 * Existing tabs keep using Strings.kt keys; new tabs carry inline bilingual
 * labels so Strings.kt can stay owned by another agent.
 */
private data class NavItem(
    val route: String,
    val emoji: String,
    val labelKey: String? = null,
    val labelEs: String? = null,
    val labelEn: String? = null,
)

private val NAV_ITEMS = listOf(
    NavItem("dashboard", "🏠", labelKey = "nav_dashboard"),
    NavItem("glucose", "🩸", labelKey = "nav_glucose"),
    NavItem("medications", "💊", labelKey = "nav_medications"),
    NavItem("food", "🍽️", labelKey = "nav_food"),
    NavItem("meal_planner", "📅", labelKey = "nav_meal_planner"),
    NavItem("reminders", "⏰", labelEs = "Recordatorios", labelEn = "Reminders"),
    NavItem("notifications", "🔔", labelEs = "Avisos", labelEn = "Alerts"),
    NavItem("settings", "⚙️", labelKey = "nav_settings"),
)

private fun NavItem.label(t: (String) -> String, lang: String): String =
    labelKey?.let { t(it) } ?: if (lang == "es") labelEs.orEmpty() else labelEn.orEmpty()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlucoraApp(activity: FragmentActivity) {
    val context = LocalContext.current
    val t = rememberStrings()
    val lang by AppContainer.settings.language.collectAsState(initial = "es")
    val themeValue by AppContainer.settings.theme.collectAsState(initial = "system")
    val biometric by AppContainer.settings.biometricLock.collectAsState(initial = false)
    // Initial true avoids flashing onboarding before DataStore emits; a stored
    // false still switches to the first-launch flow on the first frame.
    val onboardingSeen by AppContainer.settings.onboardingSeen.collectAsState(initial = true)
    val authState by AppContainer.auth.state.collectAsState(initial = AuthState())
    var unlocked by remember { mutableStateOf(!biometric) }
    // Set by the onboarding cloud-choice card; consumed once the main UI (and its
    // NavHost graph) is on screen so navigating to Settings is always safe.
    var pendingAuthFocus by remember { mutableStateOf(false) }
    val navController = rememberNavController()
    val navEntry by navController.currentBackStackEntryAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* The UI works without notifications; alarms re-arm on next launch. */ }

    LaunchedEffect(Unit) {
        MedicationAlarmScheduler.reschedule(context.applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(biometric) {
        unlocked = !biometric
    }

    fun showBiometricPrompt() {
        val manager = BiometricManager.from(context)
        val canAuthenticate = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
            unlocked = true
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
            }

            override fun onAuthenticationFailed() {
                // Keep the lock screen visible.
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // Negative button keeps the app locked; other errors allow a retry.
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    unlocked = false
                }
            }
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            callback,
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(t("biometric_title"))
                .setSubtitle(t("biometric_subtitle"))
                .setNegativeButtonText(t("cancel"))
                .setConfirmationRequired(false)
                .build()
        )
    }

    LaunchedEffect(unlocked, biometric) {
        if (biometric && !unlocked) showBiometricPrompt()
    }

    // "Iniciar sesión" from onboarding: open Settings once onboarding is gone.
    LaunchedEffect(onboardingSeen, pendingAuthFocus) {
        if (onboardingSeen && pendingAuthFocus) {
            navController.navigate("settings")
        }
    }

    GlucoraTheme(themeValue) {
        if (biometric && !unlocked) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🔒", style = androidx.compose.material3.MaterialTheme.typography.displayMedium)
                Text(t("biometric_title"), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                PrimaryButton(t("unlock")) { showBiometricPrompt() }
            }
        } else if (!onboardingSeen) {
            OnboardingScreen(
                authState = authState,
                onFinished = { openSettings -> pendingAuthFocus = openSettings },
            )
        } else {
            Scaffold(
                topBar = {
                    TopAppBar(title = { Text(titleFor(navEntry?.destination?.route, t, lang)) })
                },
                bottomBar = { GlucoraBottomBar(navController, t, lang) },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = "dashboard",
                    modifier = Modifier.padding(padding),
                ) {
                    composable("dashboard") {
                        DashboardScreen(onOpen = { route -> navController.navigate(route) })
                    }
                    composable("glucose") { GlucoseScreen() }
                    composable("medications") { MedicationsScreen() }
                    composable("food") { FoodLogScreen() }
                    composable("meal_planner") { MealPlannerScreen() }
                    composable("reminders") { RemindersScreen() }
                    composable("notifications") { NotificationsScreen() }
                    composable("settings") {
                        SettingsScreen(
                            activity = activity,
                            authState = authState,
                            focusAuth = pendingAuthFocus,
                            onAuthFocusHandled = { pendingAuthFocus = false },
                        )
                    }
                }
            }
        }
    }
}

private fun titleFor(route: String?, t: (String) -> String, lang: String): String =
    NAV_ITEMS.firstOrNull { it.route == route }?.label(t, lang) ?: t("app_name")

@Composable
private fun GlucoraBottomBar(
    navController: NavHostController,
    t: (String) -> String,
    lang: String,
) {
    val entry by navController.currentBackStackEntryAsState()
    val currentRoute = entry?.destination?.route
    NavigationBar {
        NAV_ITEMS.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.route,
                onClick = {
                    if (currentRoute != item.route) {
                        navController.navigate(item.route) {
                            popUpTo("dashboard") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Text(item.emoji) },
                label = { Text(item.label(t, lang)) },
                alwaysShowLabel = true,
            )
        }
    }
}
