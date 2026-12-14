package com.glucora.nativeapp.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Field names mirror the web app's localStorage JSON so exports/imports are
 * interchangeable. `updatedAt` is nullable because web-originated exports may
 * not contain it.
 */

@Entity(tableName = "glucose_entries")
data class GlucoseEntryEntity(
    @PrimaryKey val id: String,
    val date: String,
    val value: Double,
    val meal: String? = null,
    val insulin: Double? = null,
    val notes: String? = null,
    val createdAt: String,
    val updatedAt: String? = null,
)

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val dosage: String,
    val frequencyHours: Double,
    val startTime: String,
    val scheduleMode: String? = "interval",
    val times: List<String>? = null,
    val notes: String? = null,
    val enabled: Boolean = true,
    val createdAt: String,
    val updatedAt: String? = null,
)

@Entity(tableName = "food_log")
data class FoodLogEntryEntity(
    @PrimaryKey val id: String,
    val date: String,
    val mealType: String,
    val foods: String,
    val carbs: Double? = null,
    val calories: Double? = null,
    val notes: String? = null,
    val glucoseBefore: Double? = null,
    val glucoseAfter: Double? = null,
    val createdAt: String,
    val updatedAt: String? = null,
    /** Absolute path to a locally cached meal photo (nullable for web imports). */
    val photoPath: String? = null,
)

/**
 * Editable 7-day meal plan. One row per (dayIndex, slot) pair, kept on-device.
 * dayIndex follows Monday = 0 … Sunday = 6.
 */
@Entity(tableName = "meal_plan", primaryKeys = ["dayIndex", "slot"])
data class MealPlanEntity(
    val dayIndex: Int,
    val slot: String,
    val text: String = "",
    val updatedAt: String? = null,
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val description: String? = null,
    val time: String,
    val days: List<Int>? = null,
    val enabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val createdAt: String,
    val updatedAt: String? = null,
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String = "profile",
    val name: String = "",
    val age: Int = 0,
    val weight: Double = 0.0,
    val height: Double = 0.0,
    val gender: String = "male",
    val activityLevel: String = "moderate",
    val diabetesType: String = "type2",
    val diabetesYears: Int? = null,
    val targetWeight: Double? = null,
    val medications: String? = null,
    val updatedAt: String? = null,
    /** IANA timezone written by the web app into items[0] of the profile sync. */
    val timezone: String? = null,
)

@Entity(tableName = "glucose_targets")
data class GlucoseTargetsEntity(
    @PrimaryKey val id: String = "targets",
    val fastingMin: Int = 80,
    val fastingMax: Int = 130,
    val afterMealMax: Int = 180,
    val updatedAt: String? = null,
)

@Entity(tableName = "dose_adherence")
data class DoseAdherenceEntity(
    @PrimaryKey val doseKey: String,
    val status: String,
    val at: String,
    val updatedAt: String? = null,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val collection: String,
    val lastSyncedAt: String,
)

/** Shape of each value under the web `diabetes-app-med-adherence` map. */
data class AdherenceValue(val status: String, val at: String)

/**
 * In-app notification history kept on-device (web `diabetes-app-notifications`).
 * Local-first: recording an event never requires network access.
 */
@Entity(tableName = "notification_event")
data class NotificationEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val timestamp: String,
    val read: Boolean = false,
)

/**
 * Local activity log entry, mirroring the web `diabetes-app-activity-log` shape
 * (id, type, label, detail?, timestamp).
 */
@Entity(tableName = "activity_event")
data class ActivityEventEntity(
    @PrimaryKey val id: String,
    val type: String,
    val label: String,
    val detail: String? = null,
    val timestamp: String,
)

/** On-device runtime state for a reminder (e.g. "done today", snooze). */
@Entity(tableName = "reminder_status")
data class ReminderStatusEntity(
    @PrimaryKey val reminderId: String,
    val lastFiredAt: String? = null,
    val snoozedUntil: String? = null,
    val doneOn: String? = null,
    val updatedAt: String? = null,
)
