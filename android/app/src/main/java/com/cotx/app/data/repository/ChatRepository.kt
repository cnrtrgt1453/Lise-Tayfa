package com.cotx.app.data.repository

import com.cotx.app.util.safeObjects
import com.cotx.app.data.model.ChatConversation
import com.cotx.app.data.model.ChatMessage
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.UUID

class ChatRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /**
     * Listen for Global Chat messages (Top 50 most recent)
     */
    fun listenGlobalMessages(onUpdate: (List<ChatMessage>) -> Unit): ListenerRegistration {
        return firestore.collection("global_chat")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val messages = snapshot.safeObjects<ChatMessage>().reversed()
                onUpdate(messages)
            }
    }

    /**
     * Send a message to Global Chat and trim any messages beyond top 50
     */
    suspend fun sendGlobalMessage(
        senderId: String,
        senderName: String,
        senderPhotoUrl: String,
        text: String
    ): Result<Unit> = runCatching {
        if (text.isBlank()) return@runCatching

        val id = UUID.randomUUID().toString()
        val message = ChatMessage(
            id = id,
            senderId = senderId,
            senderName = senderName,
            senderPhotoUrl = senderPhotoUrl,
            text = text.trim(),
            isGlobal = true,
            createdAt = Date()
        )

        firestore.collection("global_chat").document(id).set(message).await()

        // Clean up messages beyond 50
        cleanupGlobalChatMessages()
    }

    /**
     * Clean up messages in global_chat keeping only the 50 most recent
     */
    suspend fun cleanupGlobalChatMessages(): Result<Unit> = runCatching {
        val snapshot = firestore.collection("global_chat")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get().await()

        val documents = snapshot.documents
        if (documents.size > 50) {
            val toDelete = documents.subList(50, documents.size)
            val batch = firestore.batch()
            toDelete.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit().await()
        }
    }

    /**
     * Compute deterministic 1-on-1 private room ID for 2 users
     */
    fun getRoomId(userId1: String, userId2: String): String {
        return listOf(userId1, userId2).sorted().joinToString("_")
    }

    /**
     * Purges private messages older than 5 days physically from Firestore
     */
    suspend fun cleanupExpiredPrivateMessages(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (roomId.isEmpty()) return@runCatching
            val fiveDaysInMillis = 5L * 24 * 60 * 60 * 1000
            val cutoffDate = Date(System.currentTimeMillis() - fiveDaysInMillis)

            val expiredSnapshot = firestore.collection("chat_rooms").document(roomId)
                .collection("messages")
                .whereLessThan("createdAt", cutoffDate)
                .get().await()

            if (expiredSnapshot.isEmpty) return@runCatching

            val batch = firestore.batch()
            for (doc in expiredSnapshot.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
        }
    }

    /**
     * Listen for private 1-on-1 messages in a room (keeping only last 5 days of messages)
     */
    fun listenPrivateMessages(roomId: String, onUpdate: (List<ChatMessage>) -> Unit): ListenerRegistration {
        val fiveDaysInMillis = 5L * 24 * 60 * 60 * 1000

        // Trigger background cleanup of messages older than 5 days
        CoroutineScope(Dispatchers.IO).launch {
            cleanupExpiredPrivateMessages(roomId)
        }

        return firestore.collection("chat_rooms").document(roomId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val cutoff = Date(System.currentTimeMillis() - fiveDaysInMillis)
                val messages = snapshot.safeObjects<ChatMessage>().filter { msg ->
                    msg.createdAt == null || msg.createdAt >= cutoff
                }
                onUpdate(messages)
            }
    }

    /**
     * Send a private 1-on-1 message between 2 users
     */
    suspend fun sendPrivateMessage(
        senderId: String,
        senderName: String,
        senderPhotoUrl: String,
        receiverId: String,
        receiverName: String,
        receiverPhotoUrl: String,
        text: String
    ): Result<Unit> = runCatching {
        if (text.isBlank() || receiverId.isEmpty()) return@runCatching

        val roomId = getRoomId(senderId, receiverId)
        val messageId = UUID.randomUUID().toString()
        val now = Date()

        val message = ChatMessage(
            id = messageId,
            senderId = senderId,
            senderName = senderName,
            senderPhotoUrl = senderPhotoUrl,
            text = text.trim(),
            isGlobal = false,
            chatRoomId = roomId,
            createdAt = now
        )

        val senderDoc = firestore.collection("users").document(senderId).get().await()
        val receiverDoc = firestore.collection("users").document(receiverId).get().await()
        val senderRole = senderDoc.getString("role").orEmpty()
        val receiverRole = receiverDoc.getString("role").orEmpty()

        // Öğrenci bir öğretmene yazıyorsa öğretmenin cevap verebilmesi için iletişim izni açılır
        // (öğretmen, öğretmen olmayan birine yalnızca bu izin varsa yazabilir; bkz. firestore.rules)
        if (senderRole != com.cotx.app.data.model.User.ROLE_TEACHER &&
            receiverRole == com.cotx.app.data.model.User.ROLE_TEACHER
        ) {
            runCatching { LessonRepository(firestore).ensureContact(senderId, receiverId) }
                .onFailure { e -> android.util.Log.w("ChatRepository", "Lesson contact could not be ensured: ${e.message}") }
        }

        // Mesaj isteği durumu (öğretmen olmayan iki kişi arasında; bkz. firestore.rules dmAllowed)
        val requestRef = requestRef(roomId)
        val status = dmStatus(
            me = senderId,
            openByRelation = isOpenByRelation(senderId, senderRole, receiverRole, receiverDoc.get("following")),
            request = requestRef.get().await().let { if (it.exists()) MessageRequestInfo.from(it.data) else null }
        )
        when (status) {
            DmStatus.PENDING_SENT -> throw DmLockedException("Mesaj isteğin henüz kabul edilmedi.")
            DmStatus.DECLINED_SENT -> throw DmLockedException("Bu kişi mesaj isteğini kabul etmedi.")
            else -> Unit
        }

        // Mesaj, iki taraftaki sohbet kaydı ve (gerekirse) istek tek batch'te yazılır:
        // kurallar ilk mesajı, aynı batch'te açılan istekle doğrular.
        val batch = firestore.batch()
        when (status) {
            DmStatus.NEED_REQUEST -> batch.set(
                requestRef,
                mapOf(
                    "from" to senderId,
                    "to" to receiverId,
                    "status" to REQUEST_PENDING,
                    // Kurallar, istekle birlikte yalnızca bu tek mesajın yazılmasına izin verir
                    "firstMessageId" to messageId,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
            )
            // Alıcı yanıt yazarsa isteği kabul etmiş olur
            DmStatus.PENDING_RECEIVED, DmStatus.DECLINED_RECEIVED -> batch.update(requestRef, acceptUpdate())
            else -> Unit
        }

        batch.set(
            firestore.collection("chat_rooms").document(roomId).collection("messages").document(messageId),
            message
        )

        // Update sender's conversation list (sender has read their own sent message)
        val senderConv = ChatConversation(
            chatRoomId = roomId,
            otherUserId = receiverId,
            otherUserName = receiverName,
            otherUserPhotoUrl = receiverPhotoUrl,
            lastMessage = text.trim(),
            isRead = true,
            lastMessageTime = now
        )
        batch.set(
            firestore.collection("users").document(senderId).collection("conversations").document(roomId),
            senderConv
        )

        // Update receiver's conversation list (receiver hasn't read it yet -> isRead = false)
        val receiverConv = ChatConversation(
            chatRoomId = roomId,
            otherUserId = senderId,
            otherUserName = senderName,
            otherUserPhotoUrl = senderPhotoUrl,
            lastMessage = text.trim(),
            isRead = false,
            lastMessageTime = now
        )
        batch.set(
            firestore.collection("users").document(receiverId).collection("conversations").document(roomId),
            receiverConv
        )
        batch.commit().await()
        PushRelay.messageCreated(roomId, messageId)

        // Trigger cleanup of older messages
        CoroutineScope(Dispatchers.IO).launch {
            cleanupExpiredPrivateMessages(roomId)
        }
    }

    /**
     * İki tarafın mesaj kutusunda (henüz mesajı olmayan) bir sohbet açar: teklif/başvuru kabul
     * edildiğinde kullanılır. Var olan sohbetin son mesajına dokunmaz (merge), yalnızca öne taşır.
     * Karşı tarafın kaydı kurallarla doğrulanır (öğretmen-öğrenci iletişim izni, engelleme).
     */
    suspend fun openConversation(
        me: com.cotx.app.data.model.User,
        otherId: String,
        otherName: String,
        otherPhotoUrl: String
    ): Result<Unit> = runCatching {
        val roomId = getRoomId(me.uid, otherId)
        val now = FieldValue.serverTimestamp()
        val batch = firestore.batch()
        batch.set(
            firestore.collection("users").document(me.uid).collection("conversations").document(roomId),
            mapOf(
                "chatRoomId" to roomId,
                "otherUserId" to otherId,
                "otherUserName" to otherName,
                "otherUserPhotoUrl" to otherPhotoUrl,
                "lastMessageTime" to now
            ),
            SetOptions.merge()
        )
        batch.set(
            firestore.collection("users").document(otherId).collection("conversations").document(roomId),
            mapOf(
                "chatRoomId" to roomId,
                "otherUserId" to me.uid,
                "otherUserName" to me.displayName,
                "otherUserPhotoUrl" to me.photoUrl,
                "isRead" to false,
                "lastMessageTime" to now
            ),
            SetOptions.merge()
        )
        batch.commit().await()
        Unit
    }.onFailure { e -> android.util.Log.w("ChatRepository", "openConversation: ${e.message}") }

    /**
     * Mark a specific 1-on-1 conversation as read
     */
    suspend fun markConversationAsRead(userId: String, chatRoomId: String): Result<Unit> = runCatching {
        if (userId.isEmpty() || chatRoomId.isEmpty()) return@runCatching
        firestore.collection("users").document(userId)
            .collection("conversations").document(chatRoomId)
            .update("isRead", true).await()
    }

    /**
     * Mark all conversations for a user as read
     */
    suspend fun markAllConversationsAsRead(userId: String): Result<Unit> = runCatching {
        if (userId.isEmpty()) return@runCatching
        val snapshot = firestore.collection("users").document(userId)
            .collection("conversations")
            .whereEqualTo("isRead", false)
            .get().await()

        if (snapshot.isEmpty) return@runCatching

        val batch = firestore.batch()
        for (doc in snapshot.documents) {
            batch.update(doc.reference, "isRead", true)
        }
        batch.commit().await()
    }

    /**
     * Clear all global chat messages in Firestore
     */
    suspend fun clearGlobalChat(): Result<Unit> = runCatching {
        val snapshot = firestore.collection("global_chat").get().await()
        if (snapshot.isEmpty) return@runCatching
        val batch = firestore.batch()
        for (doc in snapshot.documents) {
            batch.delete(doc.reference)
        }
        batch.commit().await()
    }

    /**
     * Delete a single private message from a room
     */
    suspend fun deletePrivateMessage(roomId: String, messageId: String): Result<Unit> = runCatching {
        if (roomId.isEmpty() || messageId.isEmpty()) return@runCatching
        firestore.collection("chat_rooms").document(roomId)
            .collection("messages").document(messageId)
            .delete().await()
    }

    /**
     * Delete a conversation entry for a user
     */
    suspend fun deleteConversation(userId: String, chatRoomId: String): Result<Unit> = runCatching {
        if (userId.isEmpty() || chatRoomId.isEmpty()) return@runCatching
        firestore.collection("users").document(userId)
            .collection("conversations").document(chatRoomId)
            .delete().await()
    }

    // ---------------- Mesaj istekleri ----------------

    private fun requestRef(roomId: String) = firestore.collection(REQUESTS).document(roomId)

    private fun acceptUpdate() = mapOf(
        "status" to REQUEST_ACCEPTED,
        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
    )

    /** Öğretmen içeren odalar ya da alıcının göndereni takip etmesi: istek gerekmez */
    private fun isOpenByRelation(me: String, myRole: String, otherRole: String, otherFollowing: Any?): Boolean =
        myRole == com.cotx.app.data.model.User.ROLE_TEACHER ||
            otherRole == com.cotx.app.data.model.User.ROLE_TEACHER ||
            (otherFollowing as? List<*>)?.contains(me) == true

    /** Sohbet ekranı için: istek gerekmeyen ilişki var mı (rol / takip) */
    suspend fun isOpenByRelation(me: String, other: String): Boolean {
        val myRole = firestore.collection("users").document(me).get().await().getString("role").orEmpty()
        val otherDoc = firestore.collection("users").document(other).get().await()
        return isOpenByRelation(me, myRole, otherDoc.getString("role").orEmpty(), otherDoc.get("following"))
    }

    /** Odanın mesaj isteğini canlı dinler (yoksa null) */
    fun listenRequest(roomId: String, onUpdate: (MessageRequestInfo?) -> Unit): ListenerRegistration =
        requestRef(roomId).addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            onUpdate(snapshot?.takeIf { it.exists() }?.let { MessageRequestInfo.from(it.data) })
        }

    /** Kullanıcıya gelen, bekleyen isteklerin oda kimlikleri */
    fun listenIncomingRequests(userId: String, onUpdate: (Set<String>) -> Unit): ListenerRegistration =
        firestore.collection(REQUESTS)
            .whereEqualTo("to", userId)
            .whereEqualTo("status", REQUEST_PENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                onUpdate(snapshot.documents.map { it.id }.toSet())
            }

    /** Alıcı isteği kabul eder ya da reddeder */
    suspend fun respondToRequest(roomId: String, accept: Boolean): Result<Unit> = runCatching {
        if (accept) {
            requestRef(roomId).update(acceptUpdate()).await()
        } else {
            requestRef(roomId).update(
                mapOf(
                    "status" to REQUEST_DECLINED,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /**
     * Listen for all private conversations of a user (keeping only conversations from last 5 days)
     */
    fun listenUserConversations(userId: String, onUpdate: (List<ChatConversation>) -> Unit): ListenerRegistration {
        val fiveDaysInMillis = 5L * 24 * 60 * 60 * 1000

        return firestore.collection("users").document(userId)
            .collection("conversations")
            .orderBy("lastMessageTime", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val cutoff = Date(System.currentTimeMillis() - fiveDaysInMillis)
                val conversations = snapshot.safeObjects<ChatConversation>().filter { conv ->
                    conv.lastMessageTime == null || conv.lastMessageTime >= cutoff
                }
                onUpdate(conversations)
            }
    }
}

private const val REQUESTS = "message_requests"
private const val REQUEST_PENDING = "pending"
private const val REQUEST_ACCEPTED = "accepted"
private const val REQUEST_DECLINED = "declined"

/** message_requests/{roomId} belgesi */
data class MessageRequestInfo(val from: String, val to: String, val status: String) {
    companion object {
        fun from(data: Map<String, Any?>?): MessageRequestInfo? {
            if (data == null) return null
            return MessageRequestInfo(
                from = data["from"] as? String ?: "",
                to = data["to"] as? String ?: "",
                status = data["status"] as? String ?: ""
            )
        }
    }
}

/** İki kişi arasındaki özel mesaj durumu (kendi açımdan) */
enum class DmStatus {
    /** Serbestçe yazılabilir */
    OPEN,
    /** İlk mesaj bir istek olarak gidecek */
    NEED_REQUEST,
    /** İsteğim bekliyor: yeni mesaj yazamam */
    PENDING_SENT,
    /** İsteğim reddedildi */
    DECLINED_SENT,
    /** Bana istek geldi: kabul/ret bekleniyor */
    PENDING_RECEIVED,
    /** Bana gelen isteği reddettim */
    DECLINED_RECEIVED
}

fun dmStatus(me: String, openByRelation: Boolean, request: MessageRequestInfo?): DmStatus = when {
    request?.status == REQUEST_ACCEPTED -> DmStatus.OPEN
    request != null && request.to == me ->
        if (request.status == REQUEST_DECLINED) DmStatus.DECLINED_RECEIVED else DmStatus.PENDING_RECEIVED
    openByRelation -> DmStatus.OPEN
    request == null -> DmStatus.NEED_REQUEST
    request.status == REQUEST_DECLINED -> DmStatus.DECLINED_SENT
    else -> DmStatus.PENDING_SENT
}

class DmLockedException(message: String) : Exception(message)
