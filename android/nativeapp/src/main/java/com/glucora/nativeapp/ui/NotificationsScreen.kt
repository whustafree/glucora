package com.glucora.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.ui.components.EmptyState
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.util.formatDateTime
import kotlinx.coroutines.launch

/**
 * In-app notification history plus a local activity log. Both are stored in
 * Room through the repository and work fully offline.
 */
@Composable
fun NotificationsScreen() {
    val scope = rememberCoroutineScope()
    val repo = AppContainer.repository
    val lang by AppContainer.settings.language.collectAsState(initial = "es")
    val events by repo.notificationEvents.collectAsState(initial = emptyList())
    val activities by repo.activityEvents.collectAsState(initial = emptyList())

    fun s(es: String, en: String): String = if (lang == "es") es else en

    fun iconFor(type: String): String = when (type) {
        "login" -> "🔐"
        "logout" -> "🚪"
        "register" -> "✍️"
        "password_change" -> "🔑"
        "profile_update" -> "👤"
        "settings_change" -> "⚙️"
        "account_delete" -> "🗑️"
        else -> "•"
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(s("Notificaciones", "Notifications")) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = { scope.launch { repo.markAllNotificationsRead() } },
                    enabled = events.any { !it.read },
                ) {
                    Text(s("Marcar todo como leído", "Mark all read"))
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { scope.launch { repo.clearNotifications() } },
                    enabled = events.isNotEmpty(),
                ) {
                    Text(s("Limpiar", "Clear"))
                }
            }
            if (events.isEmpty()) {
                EmptyState(s("No hay notificaciones todavía.", "No notifications yet."))
            } else {
                events.forEach { event ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp).fillMaxWidth()) {
                            Text(
                                if (event.read) event.title else "● ${event.title}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(event.body, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                formatDateTime(event.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        SectionCard(s("Registro de actividad", "Activity log")) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = { scope.launch { repo.clearActivity() } },
                    enabled = activities.isNotEmpty(),
                ) {
                    Text(s("Limpiar registro", "Clear log"))
                }
            }
            if (activities.isEmpty()) {
                EmptyState(s("Aún no hay actividad registrada.", "No activity recorded yet."))
            } else {
                activities.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(iconFor(item.type))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.bodyMedium)
                            item.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                                Text(detail, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            formatDateTime(item.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
