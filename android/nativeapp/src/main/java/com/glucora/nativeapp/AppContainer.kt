package com.glucora.nativeapp

import android.content.Context
import com.glucora.nativeapp.auth.AuthRepository
import com.glucora.nativeapp.data.GlucoraDatabase
import com.glucora.nativeapp.data.GlucoraRepository
import com.glucora.nativeapp.data.SettingsRepository
import com.glucora.nativeapp.data.SyncEngine

/** Manual service locator — no Hilt/Dagger needed for this MVP. */
object AppContainer {
    @Volatile
    lateinit var appContext: Context

    val database: GlucoraDatabase by lazy { GlucoraDatabase.getInstance(appContext) }
    val auth: AuthRepository by lazy { AuthRepository(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val repository: GlucoraRepository by lazy { GlucoraRepository(database, appContext) }
    val syncEngine: SyncEngine by lazy { SyncEngine(database, auth, appContext) }

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
