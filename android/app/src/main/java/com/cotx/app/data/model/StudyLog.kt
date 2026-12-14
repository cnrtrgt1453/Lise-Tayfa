package com.cotx.app.data.model

import java.util.Date

/**
 * Öğrencinin elle girdiği soru çözüm kaydı: users/{uid}/study_logs/{id}.
 * Yalnızca sahibi okur ve yazar (firestore.rules); hesap silinince silinir (AuthRepository.purgeUserData).
 * [correct] ve [wrong] isteğe bağlıdır; ikisinin toplamı [solved] değerini aşamaz.
 */
data class StudyLog(
    val id: String = "",
    val subject: String = "",
    val solved: Int = 0,
    val correct: Int? = null,
    val wrong: Int? = null,
    val note: String = "",
    /** Çalışılan gün (gün başı, yerel saat) */
    val date: Date = Date(),
    val createdAt: Date? = null
) {
    val blank: Int? get() = if (correct == null && wrong == null) null else solved - (correct ?: 0) - (wrong ?: 0)

    companion object {
        const val MAX_SOLVED = 2000
        const val MAX_SUBJECT = 40
        const val MAX_NOTE = 300
    }
}
