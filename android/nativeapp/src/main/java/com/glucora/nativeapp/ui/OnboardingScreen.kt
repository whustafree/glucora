package com.glucora.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.auth.AuthState
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import kotlinx.coroutines.launch

private data class OnboardingCard(
    val emoji: String,
    val titleEs: String,
    val titleEn: String,
    val bodyEs: String,
    val bodyEn: String,
)

private val ONBOARDING_CARDS = listOf(
    OnboardingCard(
        "🩸",
        "Registra tu glucosa",
        "Log your glucose",
        "Anota tus mediciones y sigue tu tendencia cada día.",
        "Record your readings and follow your daily trend.",
    ),
    OnboardingCard(
        "💊",
        "Controla tus dosis",
        "Stay on top of doses",
        "Planifica horarios y marca cada dosis cuando la tomes.",
        "Plan schedules and check off each dose as you take it.",
    ),
    OnboardingCard(
        "📊",
        "Todo en un solo lugar",
        "All in one place",
        "Comidas, recordatorios e informes, disponibles incluso sin conexión.",
        "Meals, reminders and reports, available even offline.",
    ),
)

/**
 * Three-card illustrated onboarding shown only on first launch. For a signed-out
 * user the final step is the cloud-connection choice; picking either option flips
 * the existing `onboardingSeen` DataStore flag, which persists the choice without
 * needing a new settings field.
 *
 * @param onFinished receives `true` when the user asked to open the Settings auth
 *   section, `false` otherwise.
 */
@Composable
fun OnboardingScreen(
    authState: AuthState,
    onFinished: (Boolean) -> Unit,
) {
    val lang by AppContainer.settings.language.collectAsState(initial = "es")
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(0) }
    var showCloudChoice by remember { mutableStateOf(false) }

    fun s(es: String, en: String): String = if (lang == "es") es else en

    fun complete(openSettings: Boolean) {
        scope.launch {
            AppContainer.settings.setOnboardingSeen(true)
            onFinished(openSettings)
        }
    }

    fun finish() {
        // Cloud connection is the final onboarding step for users without an account.
        if (!authState.signedIn && !authState.isDemo) {
            showCloudChoice = true
        } else {
            complete(false)
        }
    }

    if (showCloudChoice) {
        CloudChoiceScreen(
            onSignIn = { complete(true) },
            onContinueLocal = {
                scope.launch {
                    AppContainer.auth.enterDemo()
                    AppContainer.settings.setOnboardingSeen(true)
                    onFinished(false)
                }
            },
        )
        return
    }

    val card = ONBOARDING_CARDS[page]
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { finish() }) {
                Text(s("Descartar", "Dismiss"))
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(32.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(card.emoji, style = MaterialTheme.typography.displayLarge)
            }
            Spacer(Modifier.height(24.dp))
            Text(
                if (lang == "es") card.titleEs else card.titleEn,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (lang == "es") card.bodyEs else card.bodyEn,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Text("${page + 1}/${ONBOARDING_CARDS.size}", style = MaterialTheme.typography.labelMedium)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page > 0) {
                OutlinedButton(onClick = { page = page - 1 }) {
                    Text(s("Atrás", "Back"))
                }
            } else {
                Spacer(Modifier.width(80.dp))
            }
            if (page < ONBOARDING_CARDS.lastIndex) {
                Button(onClick = { page = page + 1 }) {
                    Text(s("Siguiente", "Next"))
                }
            } else {
                Button(onClick = { finish() }) {
                    Text(s("Empezar", "Get started"))
                }
            }
        }
    }
}

/** Clear cloud-connection card shown as the final first-run step. */
@Composable
private fun CloudChoiceScreen(
    onSignIn: () -> Unit,
    onContinueLocal: () -> Unit,
) {
    val t = rememberStrings()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionCard(t("cloud_connect_title")) {
            Text(t("cloud_connect_body"), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            PrimaryButton(t("sign_in")) { onSignIn() }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onContinueLocal, modifier = Modifier.fillMaxWidth()) {
                Text(t("cloud_continue_local"))
            }
        }
    }
}
