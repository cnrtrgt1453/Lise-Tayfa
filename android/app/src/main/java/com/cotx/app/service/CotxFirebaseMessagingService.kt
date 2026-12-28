package com.cotx.app.service

import com.cotx.app.util.NotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class CotxFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser != null && currentUser.uid.isNotEmpty()) {
            com.cotx.app.data.repository.UserPrivateDataStore.saveFcmToken(
                FirebaseFirestore.getInstance(), currentUser.uid, token
            )
        }
    }

    /** Bildirim sunucusundan (push-worker/) gelen veri mesajı; uygulama kapalıyken de çalışır */
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        // Firebase Console'dan elle gönderilen duyurular (uygulama kapalıyken sistem kendisi gösterir)
        remoteMessage.notification?.body?.takeIf { it.isNotEmpty() }?.let { text ->
            NotificationHelper.showNotification(applicationContext, remoteMessage.notification?.title ?: "cotx", text)
            return
        }

        val data = remoteMessage.data

        // Çıkış yapıldıysa ya da telefonda başka hesap açıksa önceki kullanıcının bildirimi gösterilmez
        val recipientId = data["recipientId"]
        if (recipientId.isNullOrEmpty() || recipientId != FirebaseAuth.getInstance().currentUser?.uid) return

        val type = data["type"]
        val body = data["body"]
        if (body.isNullOrEmpty()) return
        // Uygulama ekrandayken yeni mesaj Mesajlar rozetinde zaten görünür
        if (type == NotificationHelper.TYPE_DIRECT_MESSAGE && isAppInForeground()) return

        NotificationHelper.showNotification(
            context = applicationContext,
            title = NotificationHelper.titleFor(type),
            message = body,
            questionId = data["questionId"],
            notificationType = type,
            notificationId = data["id"].orEmpty().hashCode(),
            senderId = data["senderId"],
            senderName = data["senderName"]
        )
    }

    private fun isAppInForeground(): Boolean {
        val state = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(state)
        return state.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}
