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

private data class NavItem(val route: String, val labelKey: String, val emoji: String)

private val NAV_ITEMS = listOf(
    NavItem("dashboard", "nav_dashboard", "🏠"),
    NavItem("glucose", "nav_glucose", "🩸"),
    NavItem("medications", "nav_medications", "💊"),
    NavItem("food", "nav_food", "🍽️"),
    NavItem("meal_planner", "nav_meal_planner", "📅"),
    NavItem("settings", "nav_settings", "⚙️"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlucoraApp(activity: FragmentActivity) {
    val context = LocalContext.current
    val t = rememberStrings()
    val themeValue by AppContainer.settings.theme.collectAsState(initial = "system")
    val biometric by AppContainer.settings.biometricLock.collectAsState(initial = false)
    val authState by AppContainer.auth.state.collectAsState(initial = AuthState())
    var unlocked by remember { mutableStateOf(!biometric) }
    val navController = rememberNavController()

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
            return@GlucoraTheme
        }

        Scaffold(
            topBar = {
                TopAppBar(title = { Text(t(titleKeyFor(navController))) })
            },
            bottomBar = { GlucoraBottomBar(navController, t) },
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
                composable("settings") { SettingsScreen(activity = activity, authState = authState) }
            }
        }
    }
}

private fun titleKeyFor(navController: NavHostController): String {
    val route = navController.currentBackStackEntry?.destination?.route
    return NAV_ITEMS.firstOrNull { it.route == route }?.labelKey ?: "app_name"
}

@Composable
private fun GlucoraBottomBar(navController: NavHostController, t: (String) -> String) {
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
                label = { Text(t(item.labelKey)) },
                alwaysShowLabel = true,
            )
        }
    }
}
