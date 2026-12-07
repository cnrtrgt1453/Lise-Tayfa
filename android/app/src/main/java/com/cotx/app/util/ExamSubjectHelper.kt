package com.cotx.app.util

object ExamSubjectHelper {
    /** Firestore'da saklanan sınav anahtarları. YKS geriye dönük uyumluluk için "TYT/AYT" olarak kalır. */
    const val EXAM_YKS = "TYT/AYT"
    const val EXAM_LGS = "LGS"
    const val EXAM_KPSS = "KPSS"

    /** Seçim ekranlarında gösterilen sıra */
    val ALL_EXAMS = listOf(EXAM_YKS, EXAM_LGS, EXAM_KPSS)

    val TYT_AYT_SUBJECTS = listOf("Fizik", "Kimya", "Biyoloji", "Matematik", "Geometri", "Türkçe", "Coğrafya", "Tarih")
    val LGS_SUBJECTS = listOf("Türkçe", "Matematik", "Fen Bilgisi", "Sosyal Bilgiler")
    val KPSS_SUBJECTS = listOf("Türkçe", "Matematik", "Tarih", "Coğrafya", "Vatandaşlık", "Güncel Bilgiler", "Eğitim Bilimleri")

    /** Öğretmen branş seçimi için tüm sınavlardaki derslerin birleşimi (tekrarsız) */
    val ALL_SUBJECTS: List<String> = (TYT_AYT_SUBJECTS + LGS_SUBJECTS + KPSS_SUBJECTS).distinct()

    fun getSubjectsForExam(examType: String?): List<String> {
        return when (examType) {
            EXAM_LGS -> LGS_SUBJECTS
            EXAM_KPSS -> KPSS_SUBJECTS
            else -> TYT_AYT_SUBJECTS // Default to TYT/AYT
        }
    }

    fun getFeedSubjectsForExam(examType: String?): List<String> {
        return listOf("Tümü") + getSubjectsForExam(examType)
    }

    /** Kullanıcıya gösterilen ad: "TYT/AYT" -> "YKS" */
    fun displayName(examType: String?): String {
        return when (examType) {
            EXAM_YKS -> "YKS"
            EXAM_LGS -> "LGS"
            EXAM_KPSS -> "KPSS"
            null, "" -> ""
            else -> examType
        }
    }
}
