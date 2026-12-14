package com.glucora.nativeapp.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob

private val Context.authPrefs: DataStore<Preferences> by preferencesDataStore(name = "glucora_auth")

private val SIGNED_IN = booleanPreferencesKey("signed_in")
private val DEMO_MODE = booleanPreferencesKey("demo_mode")
private val USER_ID = stringPreferencesKey("user_id")
private val USER_EMAIL = stringPreferencesKey("user_email")

data class AuthState(
    val signedIn: Boolean = false,
    val isDemo: Boolean = false,
    val uid: String? = null,
    val email: String? = null,
)

class AuthRepository(private val context: Context) {

    val state: Flow<AuthState> = context.authPrefs.data.map { prefs ->
        AuthState(
            signedIn = prefs[SIGNED_IN] ?: false,
            isDemo = prefs[DEMO_MODE] ?: false,
            uid = prefs[USER_ID],
            email = prefs[USER_EMAIL],
        )
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        val user = Tasks.await(
            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
        ).user ?: error("No se pudo iniciar sesión")
        saveSession(user.uid, user.email)
    }

    suspend fun register(email: String, password: String): Result<Unit> = runCatching {
        val user = Tasks.await(
            FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
        ).user ?: error("No se pudo crear la cuenta")
        saveSession(user.uid, user.email)
    }

    /** Local-only mode: the app works without Firebase credentials. */
    suspend fun enterDemo() {
        context.authPrefs.edit { prefs ->
            prefs[SIGNED_IN] = true
            prefs[DEMO_MODE] = true
            prefs.remove(USER_ID)
            prefs.remove(USER_EMAIL)
        }
    }

    fun signOut() {
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {
            // Offline / demo sign-out still clears local state.
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            context.authPrefs.edit { prefs ->
                prefs.clear()
                prefs[SIGNED_IN] = false
                prefs[DEMO_MODE] = false
            }
        }
    }

    suspend fun currentUserId(): String? {
        val current = state.first()
        return if (current.signedIn && !current.isDemo) current.uid else null
    }

    private suspend fun saveSession(uid: String, email: String?) {
        context.authPrefs.edit { prefs ->
            prefs[SIGNED_IN] = true
            prefs[DEMO_MODE] = false
            prefs[USER_ID] = uid
            if (email != null) prefs[USER_EMAIL] = email else prefs.remove(USER_EMAIL)
        }
    }
}
