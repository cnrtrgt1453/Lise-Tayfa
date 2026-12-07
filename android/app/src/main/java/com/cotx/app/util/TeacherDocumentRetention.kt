package com.cotx.app.util

import com.cotx.app.data.model.User

/**
 * Öğretmen onay belgesi (diploma vb.) kişisel veridir; onaydan sonra gereğinden uzun saklanmaz.
 * Onayın üzerinden RETENTION_DAYS gün geçince belge silinir. Sunucu kodu (Cloud Functions)
 * olmadığı için silme işlemini öğretmenin kendi uygulaması (Panel açılınca) ve yöneticinin
 * "Onaylılar" listesi yapar; hangisi önce çalışırsa.
 */
object TeacherDocumentRetention {
    const val RETENTION_DAYS = 30L
    private const val RETENTION_MILLIS = RETENTION_DAYS * 24 * 60 * 60 * 1000

    fun isExpired(user: User, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val verifiedAt = user.teacherVerifiedAt ?: return false
        return user.isTeacher && user.teacherVerified && nowMillis - verifiedAt.time >= RETENTION_MILLIS
    }
}
