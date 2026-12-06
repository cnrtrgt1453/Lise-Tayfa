package com.cotx.app.data.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Kullanıcının hassas verileri (e-posta, FCM token) herkese açık `users/{uid}` profil
 * belgesinde değil, sadece sahibinin okuyabildiği `users/{uid}/private/info` belgesinde tutulur.
 * Bkz. firestore.rules.
 */
object UserPrivateDataStore {

    private const val PRIVATE_COLLECTION = "private"
    private const val INFO_DOC = "info"

    private fun infoRef(firestore: FirebaseFirestore, uid: String) =
        firestore.collection("users").document(uid)
            .collection(PRIVATE_COLLECTION).document(INFO_DOC)

    fun saveEmail(firestore: FirebaseFirestore, uid: String, email: String): Task<Void> =
        infoRef(firestore, uid).set(mapOf("email" to email), SetOptions.merge())

    /**
     * FCM token'ı özel belgeye yazar ve eski sürümlerden kalan herkese açık
     * `email` / `fcmToken` alanlarını profil belgesinden siler (kendiliğinden taşıma).
     */
    fun saveFcmToken(firestore: FirebaseFirestore, uid: String, token: String): Task<Void> =
        infoRef(firestore, uid).set(mapOf("fcmToken" to token), SetOptions.merge())
            .onSuccessTask { removeLegacyPublicFields(firestore, uid) }

    private fun removeLegacyPublicFields(firestore: FirebaseFirestore, uid: String): Task<Void> {
        val userRef = firestore.collection("users").document(uid)
        return userRef.get().continueWithTask { task ->
            val doc = task.result
            if (doc != null && doc.exists() && (doc.contains("email") || doc.contains("fcmToken"))) {
                userRef.update(
                    mapOf(
                        "email" to FieldValue.delete(),
                        "fcmToken" to FieldValue.delete()
                    )
                )
            } else {
                com.google.android.gms.tasks.Tasks.forResult<Void>(null)
            }
        }
    }
}
