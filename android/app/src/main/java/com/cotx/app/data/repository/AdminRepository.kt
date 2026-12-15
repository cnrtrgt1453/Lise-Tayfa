package com.cotx.app.data.repository

import com.cotx.app.util.safeObjects
import com.cotx.app.data.model.User
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.cotx.app.util.TeacherDocumentRetention
import kotlinx.coroutines.tasks.await

/**
 * Yönetici işlemleri (öğretmen onayı).
 * Yöneticiler Firebase Console'dan elle oluşturulan admins/{uid} belgeleriyle tanımlanır.
 * Asıl yetki kontrolü firestore.rules'taki isAdmin() ile sunucuda yapılır;
 * buradaki isAdmin() yalnızca menüde yönetici girişini göstermek içindir.
 */
class AdminRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val notificationRepository: NotificationRepository = NotificationRepository()
) {

    suspend fun isAdmin(uid: String): Boolean {
        if (uid.isEmpty()) return false
        return runCatching {
            firestore.collection("admins").document(uid).get().await().exists()
        }.getOrDefault(false)
    }

    /** verified = false: onay bekleyenler, true: onaylı öğretmenler */
    suspend fun getTeachers(verified: Boolean): Result<List<User>> = runCatching {
        val teachers = firestore.collection("users")
            .whereEqualTo("role", User.ROLE_TEACHER)
            .whereEqualTo("teacherVerified", verified)
            .limit(100)
            .get().await()
            .safeObjects<User>()
            .sortedByDescending { it.createdAt }
        if (verified) {
            // Onayın üzerinden 30 gün geçmiş öğretmenlerin belgelerini sil (öğretmen uygulamayı açmasa bile)
            teachers.filter { TeacherDocumentRetention.isExpired(it) }.forEach { teacher ->
                runCatching { teacherDocumentRef(teacher.uid).delete().await() }
            }
        }
        teachers
    }

    private fun teacherDocumentRef(teacherUid: String) =
        firestore.collection("users").document(teacherUid)
            .collection("private").document(AuthRepository.TEACHER_DOCUMENT_DOC)

    /** Öğretmenin yüklediği belge (data:image/jpeg;base64,...) ya da yüklenmediyse null */
    suspend fun getTeacherDocument(teacherUid: String): Result<String?> = runCatching {
        val doc = firestore.collection("users").document(teacherUid)
            .collection("private").document(AuthRepository.TEACHER_DOCUMENT_DOC)
            .get().await()
        doc.getString("imageData")?.takeIf { it.isNotEmpty() }
    }

    suspend fun approveTeacher(teacher: User, admin: User): Result<Unit> = runCatching {
        firestore.collection("users").document(teacher.uid)
            .update(
                mapOf(
                    "teacherVerified" to true,
                    "teacherVerifiedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        notifyTeacher(
            teacher = teacher,
            admin = admin,
            type = TYPE_APPROVED,
            message = "Öğretmen hesabın onaylandı 🎉 Artık özel ders taleplerini görebilirsin."
        )
    }

    /**
     * Reddetme: belgeyi siler (öğretmen Panel'de "Belge eksik" görür ve yeniden yükleyebilir)
     * ve hesap onaylıysa onayı kaldırır.
     */
    suspend fun rejectTeacher(teacher: User, admin: User, reason: String): Result<Unit> = runCatching {
        firestore.collection("users").document(teacher.uid)
            .collection("private").document(AuthRepository.TEACHER_DOCUMENT_DOC)
            .delete().await()
        if (teacher.teacherVerified) {
            firestore.collection("users").document(teacher.uid)
                .update(unverifyUpdates()).await()
        }
        val trimmedReason = reason.trim().take(MAX_REASON_LENGTH)
        notifyTeacher(
            teacher = teacher,
            admin = admin,
            type = TYPE_REJECTED,
            message = if (trimmedReason.isEmpty()) {
                "Öğretmen başvurun onaylanmadı. Lütfen Panel'den yeni bir belge yükle."
            } else {
                "Öğretmen başvurun onaylanmadı: $trimmedReason. Lütfen Panel'den yeni bir belge yükle."
            }
        )
    }

    /** Onaylı bir öğretmenin onayını belgeye dokunmadan kaldırır (bildirim göndermez) */
    suspend fun revokeTeacher(teacher: User): Result<Unit> = runCatching {
        firestore.collection("users").document(teacher.uid)
            .update(unverifyUpdates()).await()
    }

    private fun unverifyUpdates() = mapOf(
        "teacherVerified" to false,
        "teacherVerifiedAt" to FieldValue.delete()
    )

    private suspend fun notifyTeacher(teacher: User, admin: User, type: String, message: String) {
        // Bildirim gönderilemese de onay/red işlemi geçerlidir
        notificationRepository.sendNotification(
            userId = teacher.uid,
            senderId = admin.uid,
            senderName = "cotx Ekibi",
            senderPhotoUrl = "",
            questionId = "",
            type = type,
            message = message
        )
    }

    companion object {
        const val TYPE_APPROVED = "TEACHER_APPROVED"
        const val TYPE_REJECTED = "TEACHER_REJECTED"
        const val MAX_REASON_LENGTH = 200
    }
}
