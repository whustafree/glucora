package com.glucora.nativeapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsPrefs: DataStore<Preferences> by preferencesDataStore(name = "glucora_settings")

private val THEME = stringPreferencesKey("theme")
private val LANGUAGE = stringPreferencesKey("language")
private val UNIT = stringPreferencesKey("unit")
private val BIOMETRIC = booleanPreferencesKey("biometric_lock")
private val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")

class SettingsRepository(private val context: Context) {

    val theme: Flow<String> = context.settingsPrefs.data.map { it[THEME] ?: "system" }
    val language: Flow<String> = context.settingsPrefs.data.map { it[LANGUAGE] ?: "es" }
    val unit: Flow<String> = context.settingsPrefs.data.map { it[UNIT] ?: "mgdl" }
    val biometricLock: Flow<Boolean> = context.settingsPrefs.data.map { it[BIOMETRIC] ?: false }
    val onboardingSeen: Flow<Boolean> = context.settingsPrefs.data.map { it[ONBOARDING_SEEN] ?: false }

    suspend fun setTheme(value: String) = context.settingsPrefs.edit { it[THEME] = value }
    suspend fun setLanguage(value: String) = context.settingsPrefs.edit { it[LANGUAGE] = value }
    suspend fun setUnit(value: String) = context.settingsPrefs.edit { it[UNIT] = value }
    suspend fun setBiometricLock(value: Boolean) = context.settingsPrefs.edit { it[BIOMETRIC] = value }
    suspend fun setOnboardingSeen(value: Boolean) = context.settingsPrefs.edit { it[ONBOARDING_SEEN] = value }
}
