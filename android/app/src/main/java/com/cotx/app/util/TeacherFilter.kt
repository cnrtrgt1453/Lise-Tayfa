package com.cotx.app.util

import com.cotx.app.data.model.User
import java.util.Locale

/** Öğretmen Bul ekranının filtreleme ve sıralama kuralları */
object TeacherFilter {
    const val ALL = "Tümü"
    private val turkish = Locale("tr", "TR")

    /**
     * @param exam ALL ya da sınav anahtarı ("TYT/AYT", "LGS", "KPSS")
     * @param subject ALL ya da ders adı
     * @param query ad, üniversite veya bölümde aranan metin (büyük/küçük harf duyarsız)
     * @param viewer bakan kullanıcı: kendisi ve iki yönlü engellenenler listelenmez
     */
    fun apply(
        teachers: List<User>,
        exam: String,
        subject: String,
        query: String,
        viewer: User?
    ): List<User> {
        val q = query.trim().lowercase(turkish)
        return teachers
            .asSequence()
            .filter { it.isTeacher && it.teacherVerified }
            .filter { viewer == null || it.uid != viewer.uid }
            .filter { viewer == null || (it.uid !in viewer.blockedUsers && viewer.uid !in it.blockedUsers) }
            .filter { exam == ALL || exam in it.teacherExamTypes }
            .filter { subject == ALL || subject in it.teacherSubjects }
            .filter {
                q.isEmpty() || listOf(it.displayName, it.teacherUniversity, it.teacherDepartment)
                    .any { field -> field.lowercase(turkish).contains(q) }
            }
            // Önce takipçisi çok olanlar, sonra en yeni onaylananlar
            .sortedWith(
                compareByDescending<User> { it.followers.size }
                    .thenByDescending { it.teacherVerifiedAt }
            )
            .toList()
    }

    /** Seçili sınava göre branş seçenekleri ("Tümü" başta) */
    fun subjectOptions(exam: String): List<String> =
        listOf(ALL) + if (exam == ALL) ExamSubjectHelper.ALL_SUBJECTS else ExamSubjectHelper.getSubjectsForExam(exam)

    /** Öğrencinin kendi sınavı varsa filtre onunla başlar */
    fun defaultExam(viewerExam: String?): String =
        if (viewerExam in ExamSubjectHelper.ALL_EXAMS) viewerExam!! else ALL
}
