package com.glucora.nativeapp.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.data.MealPlanEntity
import com.glucora.nativeapp.ui.components.PrimaryButton
import com.glucora.nativeapp.ui.components.SectionCard
import com.glucora.nativeapp.ui.theme.rememberStrings
import kotlinx.coroutines.launch

private val PLAN_DAYS = listOf(
    "day_mon", "day_tue", "day_wed", "day_thu", "day_fri", "day_sat", "day_sun",
)
private val PLAN_SLOTS = listOf("breakfast", "lunch", "dinner", "snack")

/**
 * Simple on-device weekly plan: 7 days × 4 meal slots, each an editable text
 * field persisted to the `meal_plan` Room table on "Save plan".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealPlannerScreen() {
    val t = rememberStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by AppContainer.repository.mealPlan.collectAsState(initial = emptyList())

    var values by remember {
        mutableStateOf(List(PLAN_DAYS.size) { List(PLAN_SLOTS.size) { "" } })
    }

    LaunchedEffect(entries) {
        if (entries.isNotEmpty()) {
            values = List(PLAN_DAYS.size) { day ->
                List(PLAN_SLOTS.size) { slot ->
                    entries.firstOrNull {
                        it.dayIndex == day && it.slot == PLAN_SLOTS[slot]
                    }?.text.orEmpty()
                }
            }
        }
    }

    fun update(day: Int, slot: Int, text: String) {
        values = values.mapIndexed { d, row ->
            if (d == day) row.mapIndexed { s, old -> if (s == slot) text else old } else row
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(t("meal_plan_hint"), style = MaterialTheme.typography.bodyMedium)

        PLAN_DAYS.forEachIndexed { day, dayKey ->
            SectionCard(t(dayKey)) {
                PLAN_SLOTS.forEachIndexed { slot, slotKey ->
                    OutlinedTextField(
                        value = values[day][slot],
                        onValueChange = { text -> update(day, slot, text) },
                        label = { Text(t(slotKey)) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2,
                    )
                    if (slot != PLAN_SLOTS.lastIndex) Spacer(Modifier.height(8.dp))
                }
            }
        }

        PrimaryButton(t("save_plan")) {
            scope.launch {
                values.forEachIndexed { day, row ->
                    row.forEachIndexed { slot, text ->
                        AppContainer.repository.saveMealPlan(
                            MealPlanEntity(
                                dayIndex = day,
                                slot = PLAN_SLOTS[slot],
                                text = text.trim(),
                            )
                        )
                    }
                }
                Toast.makeText(context, t("meal_plan_saved"), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
