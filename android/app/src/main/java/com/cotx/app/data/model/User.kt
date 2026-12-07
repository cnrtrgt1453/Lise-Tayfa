package com.cotx.app.data.model

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class User(
    val uid: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val examType: String = "", // "TYT/AYT", "LGS" veya "KPSS"
    // Rol: "" (henüz seçmedi), "student" veya "teacher". Bir kez seçilir, sonra değiştirilemez (firestore.rules).
    val role: String = "",
    // Öğretmen alanları (yalnızca role == "teacher" iken anlamlı)
    // teacherVerified yalnızca Firebase Console'dan (yönetici) true yapılabilir.
    val teacherVerified: Boolean = false,
    // Yöneticinin onay verdiği an; onay belgesi bundan 30 gün sonra silinir (bkz. TeacherDocumentRetention)
    val teacherVerifiedAt: Date? = null,
    val teacherUniversity: String = "",
    val teacherDepartment: String = "",
    val teacherSubjects: List<String> = emptyList(),
    val teacherExamTypes: List<String> = emptyList(),
    val publicSchedule: Boolean = false,
    val teacherAbout: String = "", // Önyazı: öğretmenin kendini tanıttığı uzun metin
    // Sosyal medya bağlantıları: "youtube", "instagram", "tiktok", "x" -> https URL (bkz. SocialLinks)
    val socialLinks: Map<String, String> = emptyMap(),
    val field: String = "Sayısal", // Sayısal, Eşit Ağırlık, Sözel, Dil
    val targetUniversity: String = "",
    val targetMajor: String = "",
    val gradeLevel: String = "12. Sınıf", // 9, 10, 11, 12, Mezun
    val badges: List<String> = emptyList(), // Örn: "Matematik Canavarı", "Topluluk Lideri"
    val following: List<String> = emptyList(), // Takip ettiği kullanıcıların UID'leri
    val followers: List<String> = emptyList(), // Takip eden kullanıcıların UID'leri
    val visibleBadges: List<String>? = null, // Profilde gösterilmesi seçilen rozetler (null ise varsayılan, [] ise hiç gösterilmez)
    val blockedUsers: List<String> = emptyList(), // Engellenen kullanıcıların UID'leri
    val subjectCounts: Map<String, Int> = emptyMap(), // Ders bazlı soru sayıları (Matematik -> 35, Fizik -> 10)
    val isPro: Boolean = false,
    val solvedCount: Int = 0,
    val askedCount: Int = 0,
    @ServerTimestamp
    val createdAt: Date? = null
) {
    // Firestore'a yazılmaması için @Exclude (aksi halde "teacher" adlı bir alan oluşurdu)
    @get:Exclude
    val isTeacher: Boolean get() = role == ROLE_TEACHER

    companion object {
        const val ROLE_STUDENT = "student"
        const val ROLE_TEACHER = "teacher"
    }
}
