package com.glucora.nativeapp.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.glucora.nativeapp.BuildConfig
import com.glucora.nativeapp.data.SyncWorker
import com.glucora.nativeapp.messaging.syncFcmToken
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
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
        scheduleImmediateSync()
        syncFcmToken() // best effort: a push-token failure must not fail sign-in
        Unit
    }

    suspend fun register(email: String, password: String): Result<Unit> = runCatching {
        val user = Tasks.await(
            FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
        ).user ?: error("No se pudo crear la cuenta")
        saveSession(user.uid, user.email)
        scheduleImmediateSync()
        syncFcmToken() // best effort: a push-token failure must not fail sign-up
        Unit
    }

    /**
     * Builds the sign-in Intent with the Google Identity sign-in options.
     *
     * Note: in play-services-auth 21.x `SignInClient` (Identity.getSignInClient)
     * only exposes `getSignInIntent(GetSignInIntentRequest): Task<PendingIntent>`,
     * so the Activity-result compatible `Intent` comes from GoogleSignInClient;
     * the result is parsed with the modern Identity API in
     * [handleGoogleSignInResult].
     */
    @Suppress("DEPRECATION")
    fun googleSignInIntent(activity: Activity): Intent {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(googleWebClientId())
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(activity, options).signInIntent
    }

    /** Exchanges the Google ID token from the sign-in result for a Firebase session. */
    @Suppress("DEPRECATION")
    suspend fun handleGoogleSignInResult(intent: Intent): Result<Unit> = runCatching {
        // Validate the configuration even if the Intent came from another launcher.
        googleWebClientId()

        // Modern Google Identity API extraction, with the classic GoogleSignIn
        // fallback for Intents produced by GoogleSignInClient.signInIntent.
        val idToken = runCatching {
            Identity.getSignInClient(context)
                .getSignInCredentialFromIntent(intent)
                .googleIdToken
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: Tasks.await(GoogleSignIn.getSignedInAccountFromIntent(intent)).idToken
            ?: error("Google Sign-In no devolvió un idToken")

        val user = Tasks.await(
            FirebaseAuth.getInstance().signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            )
        ).user ?: error("No se pudo iniciar sesión con Google")

        saveSession(user.uid, user.email)
        scheduleImmediateSync()
        syncFcmToken() // best effort: register this device for push after sign-in
        Unit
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

    /**
     * Enqueue a one-shot sync right after authentication so cloud data from the
     * web shows up immediately, in addition to the periodic/work calls. REPLACE
     * makes repeated quick sign-ins collapse into a single pending sync.
     */
    private fun scheduleImmediateSync() {
        try {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "glucora-immediate-sync",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        } catch (e: Exception) {
            // WorkManager may be unavailable in restricted environments; local mode still works.
        }
    }

    private suspend fun saveSession(uid: String, email: String?) {
        context.authPrefs.edit { prefs ->
            prefs[SIGNED_IN] = true
            prefs[DEMO_MODE] = false
            prefs[USER_ID] = uid
            if (email != null) prefs[USER_EMAIL] = email else prefs.remove(USER_EMAIL)
        }
    }

    /** Fails fast with a clear, localized message when the OAuth web client id is missing. */
    private fun googleWebClientId(): String {
        val id = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        require(id.isNotBlank()) {
            "Google Sign-In sin configurar: falta GOOGLE_WEB_CLIENT_ID (web client ID). " +
                "Define la variable de entorno GOOGLE_WEB_CLIENT_ID antes de compilar."
        }
        return id
    }
}
