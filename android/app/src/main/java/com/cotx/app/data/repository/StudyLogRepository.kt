package com.cotx.app.data.repository

import com.cotx.app.data.model.StudyLog
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date

/**
 * Soru çözüm takibi: öğrencinin kendi kayıtları, users/{uid}/study_logs altında.
 * Alan doğrulaması firestore.rules içinde (study_logs kuralı) tekrarlanır.
 */
class StudyLogRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun logs(uid: String) = firestore.collection("users").document(uid).collection(COLLECTION)

    suspend fun getLogs(uid: String): Result<List<StudyLog>> = runCatching {
        logs(uid).orderBy("date", Query.Direction.DESCENDING).limit(MAX_LOAD.toLong())
            .get().await().documents.mapNotNull { it.toStudyLog() }
    }

    /** [log.id] boşsa yeni kayıt ekler, doluysa günceller. Kaydedilen hâli döner. */
    suspend fun save(uid: String, log: StudyLog): Result<StudyLog> = runCatching {
        val clean = validate(log)
        val data = mutableMapOf<String, Any>(
            "subject" to clean.subject,
            "solved" to clean.solved,
            "note" to clean.note,
            "date" to Timestamp(clean.date)
        )
        if (clean.id.isEmpty()) {
            clean.correct?.let { data["correct"] = it }
            clean.wrong?.let { data["wrong"] = it }
            val ref = logs(uid).document()
            data["createdAt"] = FieldValue.serverTimestamp()
            ref.set(data).await()
            clean.copy(id = ref.id, createdAt = Date())
        } else {
            // createdAt dokunulmadan kalır; boşaltılan doğru/yanlış alanları silinir
            data["correct"] = clean.correct ?: FieldValue.delete()
            data["wrong"] = clean.wrong ?: FieldValue.delete()
            data["updatedAt"] = FieldValue.serverTimestamp()
            logs(uid).document(clean.id).update(data).await()
            clean
        }
    }

    suspend fun delete(uid: String, id: String): Result<Unit> = runCatching {
        logs(uid).document(id).delete().await()
    }

    private fun validate(log: StudyLog): StudyLog {
        val subject = log.subject.trim()
        val note = log.note.trim()
        require(subject.isNotEmpty()) { "Bir ders seç." }
        require(subject.length <= StudyLog.MAX_SUBJECT) { "Ders adı çok uzun." }
        require(log.solved in 1..StudyLog.MAX_SOLVED) { "Soru sayısı 1 ile ${StudyLog.MAX_SOLVED} arasında olmalı." }
        require((log.correct ?: 0) >= 0 && (log.wrong ?: 0) >= 0) { "Doğru ve yanlış sayısı negatif olamaz." }
        require((log.correct ?: 0) + (log.wrong ?: 0) <= log.solved) { "Doğru ve yanlış toplamı çözülen soru sayısını aşamaz." }
        require(note.length <= StudyLog.MAX_NOTE) { "Not en fazla ${StudyLog.MAX_NOTE} karakter olabilir." }
        val day = startOfDay(log.date)
        require(day.time <= System.currentTimeMillis()) { "İleri bir tarihe kayıt eklenemez." }
        return log.copy(subject = subject, note = note, date = day)
    }

    private fun DocumentSnapshot.toStudyLog(): StudyLog? {
        val date = getTimestamp("date")?.toDate() ?: return null
        return StudyLog(
            id = id,
            subject = getString("subject").orEmpty(),
            solved = getLong("solved")?.toInt() ?: 0,
            correct = getLong("correct")?.toInt(),
            wrong = getLong("wrong")?.toInt(),
            note = getString("note").orEmpty(),
            date = date,
            createdAt = getTimestamp("createdAt")?.toDate()
        )
    }

    companion object {
        const val COLLECTION = "study_logs"
        /** Ekrana yüklenen en fazla kayıt (yaklaşık 1-2 yıllık düzenli kullanım) */
        const val MAX_LOAD = 1500

        fun startOfDay(date: Date): Date = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
    }
}
