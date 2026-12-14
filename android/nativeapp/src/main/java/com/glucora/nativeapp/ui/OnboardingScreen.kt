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

/** Three-card illustrated onboarding shown only on first launch. */
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val lang by AppContainer.settings.language.collectAsState(initial = "es")
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(0) }

    fun s(es: String, en: String): String = if (lang == "es") es else en

    fun finish() {
        scope.launch {
            AppContainer.settings.setOnboardingSeen(true)
            onFinished()
        }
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
