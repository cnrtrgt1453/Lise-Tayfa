package com.cotx.app.util

import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.LessonRequest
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

    /**
     * İlanlar: yalnızca hâlâ onaylı öğretmenlerin aktif ilanları; sınav, branş ve
     * başlık/öğretmen adı aramasıyla süzülür, en yeni önce.
     */
    fun applyListings(
        listings: List<LessonListing>,
        verifiedTeachers: List<User>,
        exam: String,
        subject: String,
        query: String,
        viewer: User?
    ): List<LessonListing> {
        val q = query.trim().lowercase(turkish)
        val teachersById = verifiedTeachers.filter { it.isTeacher && it.teacherVerified }.associateBy { it.uid }
        return listings
            .asSequence()
            .filter { it.active }
            .filter { listing ->
                val teacher = teachersById[listing.teacherId] ?: return@filter false
                viewer == null || (teacher.uid !in viewer.blockedUsers && viewer.uid !in teacher.blockedUsers)
            }
            .filter { exam == ALL || exam in it.examTypes }
            .filter { subject == ALL || subject in it.subjects }
            .filter {
                q.isEmpty() || listOf(it.title, it.teacherName).any { field -> field.lowercase(turkish).contains(q) }
            }
            .sortedByDescending { it.createdAt }
            .toList()
    }

    /** Öğretmenin talep listesi: sınav ve branşa göre, en yeni önce */
    fun applyRequests(requests: List<LessonRequest>, exam: String, subject: String, viewer: User?): List<LessonRequest> =
        requests
            .filter { it.status == LessonConstants.REQUEST_OPEN }
            .filter { viewer == null || (it.studentId !in viewer.blockedUsers) }
            .filter { exam == ALL || it.examType == exam }
            .filter { subject == ALL || it.subject == subject }
            .sortedByDescending { it.createdAt }

    /** Seçili sınava göre branş seçenekleri ("Tümü" başta) */
    fun subjectOptions(exam: String): List<String> =
        listOf(ALL) + if (exam == ALL) ExamSubjectHelper.ALL_SUBJECTS else ExamSubjectHelper.getSubjectsForExam(exam)

    /** Öğrencinin kendi sınavı varsa filtre onunla başlar */
    fun defaultExam(viewerExam: String?): String =
        if (viewerExam in ExamSubjectHelper.ALL_EXAMS) viewerExam!! else ALL
}
