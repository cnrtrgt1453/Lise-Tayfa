package com.cotx.app.data.repository

import com.cotx.app.util.safeObjects
import com.cotx.app.data.model.Notification
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class NotificationRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /**
     * Send a notification to recipient user
     */
    suspend fun sendNotification(
        userId: String,
        senderId: String,
        senderName: String,
        senderPhotoUrl: String,
        questionId: String,
        type: String,
        message: String,
        targetId: String = "",
        // Soruya bağlı bildirimde sorunun bitiş tarihi; verilmezse sorudan okunur
        questionExpiresAt: Date? = null
    ): Result<Unit> = runCatching {
        // Do not send notification to self
        if (userId.isEmpty() || userId == senderId) return@runCatching

        val expiresAt = when {
            questionId.isBlank() -> null
            questionExpiresAt != null -> questionExpiresAt
            else -> runCatching {
                firestore.collection("questions").document(questionId).get().await().getDate("expiresAt")
            }.getOrNull()
        }

        val id = notificationId(type, senderId, userId, questionId, targetId)
        val notification = Notification(
            id = id,
            userId = userId,
            senderId = senderId,
            senderName = senderName,
            senderPhotoUrl = senderPhotoUrl,
            questionId = questionId,
            targetId = targetId,
            type = type,
            message = message,
            isRead = false,
            createdAt = java.util.Date(),
            expiresAt = expiresAt
        )

        firestore.collection("notifications").document(id).set(notification).await()
        PushRelay.notificationCreated(id)
        Unit
    }.onFailure { e ->
        android.util.Log.e("NotificationRepository", "sendNotification failed to recipient $userId: ${e.message}", e)
    }

    /**
     * Aynı olay için tek bildirim: kurallar bu türlerde belge kimliğini sabitler, böylece aynı kişiye
     * aynı bildirim tekrar tekrar gönderilemez (zaten varsa yazma reddedilir ve sessizce atlanır).
     */
    private fun notificationId(type: String, senderId: String, userId: String, questionId: String, targetId: String): String =
        when (type) {
            "FOLLOW" -> "FOLLOW_${senderId}_$userId"
            "NEW_QUESTION" -> "NEW_QUESTION_${questionId}_$userId"
            "LIKE" -> "LIKE_${senderId}_${targetId.ifEmpty { questionId }}"
            "COMMENT" -> "COMMENT_$targetId"
            "LESSON_OFFER" -> "LESSON_OFFER_${targetId}_$senderId"
            "LESSON_OFFER_ACCEPTED" -> "LESSON_OFFER_ACCEPTED_$targetId"
            "LISTING_APPLICATION" -> "LISTING_APPLICATION_${targetId}_$senderId"
            "LISTING_APPLICATION_ACCEPTED" -> "LISTING_APPLICATION_ACCEPTED_${targetId}_$userId"
            else -> UUID.randomUUID().toString()
        }

    /**
     * Fetch notifications for a user sorted by date descending
     */
    suspend fun getUserNotifications(userId: String): Result<List<Notification>> = runCatching {
        if (userId.isEmpty()) return@runCatching emptyList()

        val snapshot = firestore.collection("notifications")
            .whereEqualTo("userId", userId)
            .limit(50)
            .get().await()

        snapshot.safeObjects<Notification>()
            .sortedByDescending { it.createdAt }
    }

    /**
     * Mark notification as read
     */
    suspend fun markAsRead(notificationId: String): Result<Unit> = runCatching {
        firestore.collection("notifications").document(notificationId)
            .update(
                mapOf(
                    "isRead" to true,
                    "read" to true
                )
            ).await()
        Unit
    }

    /**
     * Mark all unread notifications for user as read
     */
    suspend fun markAllAsRead(userId: String): Result<Unit> = runCatching {
        if (userId.isEmpty()) return@runCatching
        val snapshot = firestore.collection("notifications")
            .whereEqualTo("userId", userId)
            .get().await()

        val unreadDocs = snapshot.documents.filter { doc ->
            val isReadVal = doc.getBoolean("isRead") ?: doc.getBoolean("read") ?: false
            !isReadVal
        }

        if (unreadDocs.isEmpty()) return@runCatching

        val batch = firestore.batch()
        for (doc in unreadDocs) {
            batch.update(doc.reference, mapOf("isRead" to true, "read" to true))
        }
        batch.commit().await()
        Unit
    }

    /**
     * Real-time listener for user notifications
     */
    fun listenUserNotifications(
        userId: String,
        onUpdate: (List<Notification>) -> Unit
    ): com.google.firebase.firestore.ListenerRegistration? {
        if (userId.isEmpty()) return null
        return firestore.collection("notifications")
            .whereEqualTo("userId", userId)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("NotificationRepository", "listenUserNotifications error: ${error.message}", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val notifications = snapshot.safeObjects<Notification>()
                    .sortedByDescending { it.createdAt }
                onUpdate(notifications)
            }
    }

    /**
     * Soruya bağlı bildirimlerden, sorusu süresi dolmuş ya da silinmiş olanları siler.
     * Bildirimi yalnızca sahibi silebildiği için her kullanıcı kendi bildirimlerini temizler.
     * Sorunun durumu sunucudan okunur; çevrimdışıyken ya da hata olursa hiçbir şey silinmez.
     *
     * [aliveUntil]: daha önce yaşadığı görülen soruların bitiş zamanı (aynı soruyu her seferinde
     * yeniden okumamak için çağıran tarafça tutulur ve burada güncellenir).
     */
    suspend fun deleteStaleQuestionNotifications(
        notifications: List<Notification>,
        aliveUntil: MutableMap<String, Long>
    ): Result<Int> = runCatching {
        val now = System.currentTimeMillis()
        val byQuestion = notifications
            .filter { it.questionId.isNotBlank() && it.id.isNotBlank() }
            .groupBy { it.questionId }

        val staleIds = mutableListOf<String>()
        for ((questionId, notifs) in byQuestion) {
            val knownUntil = aliveUntil[questionId]
            if (knownUntil != null && knownUntil > now) continue

            val doc = firestore.collection("questions").document(questionId)
                .get(Source.SERVER).await()
            val expiresAt = doc.getDate("expiresAt")?.time
            val stale = !doc.exists() || (expiresAt != null && expiresAt <= now)
            if (stale) {
                staleIds += notifs.map { it.id }
                aliveUntil.remove(questionId)
            } else {
                aliveUntil[questionId] = expiresAt ?: Long.MAX_VALUE
            }
        }

        staleIds.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { id -> batch.delete(firestore.collection("notifications").document(id)) }
            batch.commit().await()
        }
        staleIds.size
    }.onFailure { e ->
        android.util.Log.w("NotificationRepository", "deleteStaleQuestionNotifications: ${e.message}")
    }

    /**
     * Update FCM device token for push notifications
     */
    suspend fun updateFcmToken(userId: String, token: String): Result<Unit> = runCatching {
        if (userId.isEmpty() || token.isEmpty()) return@runCatching
        UserPrivateDataStore.saveFcmToken(firestore, userId, token).await()
        Unit
    }
}

