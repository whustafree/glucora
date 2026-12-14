package com.glucora.nativeapp.messaging

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the current FCM registration token and stores it under
 * users/{uid}/fcmTokens/{token} for the signed-in Firebase user.
 * In demo mode (or without a token) this is a successful no-op.
 */
suspend fun syncFcmToken(): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching<Unit> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@runCatching
        val token = Tasks.await(FirebaseMessaging.getInstance().token)
        if (token.isBlank()) return@runCatching
        val payload = mapOf<String, Any>(
            "createdAt" to FieldValue.serverTimestamp(),
            "token" to token,
        )
        Tasks.await(
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("fcmTokens")
                .document(token)
                .set(payload)
        )
        Unit
    }
}
