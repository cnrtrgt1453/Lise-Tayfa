package com.cotx.app.data.repository

import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Ders programı (v2 Aşama 4): öğretmen, iletişim izni olan bir öğrenciye ders daveti gönderir;
 * öğrenci kabul ya da reddeder. Yetkiler firestore.rules 11. bölümde.
 * Cloud Functions yok: öğrenci davetleri uygulama içi dinleyiciyle (listenLessons) ve
 * istemcinin yazdığı bildirimle görür. Sorgular tek eşitlik filtresi kullanır (bileşik indeks gerekmez).
 */
class ScheduleRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val notificationRepository: NotificationRepository = NotificationRepository()
) {
    private val lessons get() = firestore.collection(LESSONS)

    data class LessonDraft(
        val studentId: String,
        val studentName: String,
        val studentPhotoUrl: String,
        val subject: String,
        val startAt: Date?,
        val durationMinutes: Int,
        val fee: Int?,
        val lessonMode: String,
        val note: String,
        val repeatWeeks: Int
    )

    fun validate(d: LessonDraft, now: Date = Date()): String? = when {
        d.studentId.isBlank() -> "Öğrenci seç."
        d.subject.isBlank() -> "Ders seç."
        d.startAt == null -> "Tarih ve saat seç."
        d.startAt.time < now.time - LessonConstants.MAX_DAYS_BACK * DAY_MS ->
            "Ders en fazla ${LessonConstants.MAX_DAYS_BACK} gün öncesine girilebilir."
        d.startAt.time + (d.repeatWeeks - 1) * WEEK_MS > now.time + LessonConstants.MAX_DAYS_AHEAD * DAY_MS ->
            "Ders en fazla 1 yıl sonrasına planlanabilir."
        d.durationMinutes !in 15..300 -> "Süre geçersiz."
        d.fee == null || d.fee < 0 -> "Ders ücretini yaz (ücretsizse 0)."
        d.fee > LessonConstants.MAX_FEE -> "Ücret en fazla ${LessonConstants.MAX_FEE} ₺ olabilir."
        d.lessonMode !in listOf(LessonConstants.MODE_ONLINE, LessonConstants.MODE_FACE_TO_FACE) -> "Ders şeklini seç."
        d.note.length > 500 -> "Not en fazla 500 karakter olabilir."
        d.repeatWeeks !in 1..LessonConstants.MAX_REPEAT -> "Tekrar sayısı geçersiz."
        else -> null
    }

    /** Davet(ler)i tek batch'te oluşturur; öğrenciye tek bildirim gider. Oluşan ders sayısını döndürür. */
    suspend fun inviteLessons(teacher: User, d: LessonDraft): Result<Int> = runCatching {
        validate(d)?.let { throw IllegalArgumentException(it) }
        val start = d.startAt!!
        val seriesId = if (d.repeatWeeks > 1) UUID.randomUUID().toString() else ""
        val batch = firestore.batch()
        var firstId = ""
        repeat(d.repeatWeeks) { week ->
            val ref = lessons.document()
            if (week == 0) firstId = ref.id
            batch.set(
                ref,
                mapOf(
                    "id" to ref.id,
                    "teacherId" to teacher.uid,
                    "teacherName" to teacher.displayName.take(100),
                    "teacherPhotoUrl" to teacher.photoUrl,
                    "studentId" to d.studentId,
                    "studentName" to d.studentName.take(100),
                    "studentPhotoUrl" to d.studentPhotoUrl,
                    "subject" to d.subject,
                    "startAt" to Timestamp(Date(start.time + week * WEEK_MS)),
                    "durationMinutes" to d.durationMinutes,
                    "fee" to d.fee!!,
                    "lessonMode" to d.lessonMode,
                    "note" to d.note.trim(),
                    "status" to LessonConstants.LESSON_INVITED,
                    "seriesId" to seriesId,
                    "cancelledBy" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        val whenText = formatDateTime(start)
        val msg = if (d.repeatWeeks > 1) {
            "${teacher.displayName} seni ${d.subject} dersine davet etti: $whenText'ten başlayarak ${d.repeatWeeks} hafta, her hafta 📅"
        } else {
            "${teacher.displayName} seni ${d.subject} dersine davet etti: $whenText 📅"
        }
        notify(d.studentId, teacher, LessonConstants.NOTIF_LESSON_INVITE, firstId, msg)
        d.repeatWeeks
    }

    /** Kullanıcının (öğretmen ya da öğrenci) tüm dersleri, tarihe göre sıralı */
    suspend fun getMyLessons(user: User): Result<List<Lesson>> = runCatching {
        val field = if (user.isTeacher) "teacherId" else "studentId"
        lessons.whereEqualTo(field, user.uid).get().await()
            .toObjects(Lesson::class.java)
            .sortedBy { it.startAt }
    }

    /**
     * Kullanıcının derslerini canlı dinler: öğrencide davet rozeti, iki tarafta da ders hatırlatıcısı için.
     * Hata olursa (ör. bağlantı) hiçbir şey göndermez; böylece kurulu hatırlatmalar yanlışlıkla silinmez.
     */
    fun listenLessons(user: User): Flow<List<Lesson>> = callbackFlow {
        val field = if (user.isTeacher) "teacherId" else "studentId"
        val registration = lessons.whereEqualTo(field, user.uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                trySend(snapshot.toObjects(Lesson::class.java))
            }
        awaitClose { registration.remove() }
    }

    suspend fun getLesson(lessonId: String): Result<Lesson?> = runCatching {
        lessons.document(lessonId).get().await().toObject(Lesson::class.java)
    }

    /** Öğrenci daveti kabul ya da reddeder */
    suspend fun respond(lesson: Lesson, accept: Boolean, student: User): Result<Unit> = runCatching {
        val status = if (accept) LessonConstants.LESSON_ACCEPTED else LessonConstants.LESSON_DECLINED
        lessons.document(lesson.id).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        val whenText = formatDateTime(lesson.startAt)
        if (accept) {
            notify(lesson.teacherId, student, LessonConstants.NOTIF_LESSON_ACCEPTED, lesson.id,
                "${student.displayName} $whenText tarihli ${lesson.subject} dersini kabul etti ✅")
        } else {
            notify(lesson.teacherId, student, LessonConstants.NOTIF_LESSON_DECLINED, lesson.id,
                "${student.displayName} $whenText tarihli ${lesson.subject} dersine katılamayacak.")
        }
    }

    /** Öğretmen davet ya da kabul edilmiş dersi; öğrenci kabul ettiği dersi iptal eder */
    suspend fun cancel(lesson: Lesson, by: User): Result<Unit> = runCatching {
        lessons.document(lesson.id).update(
            mapOf(
                "status" to LessonConstants.LESSON_CANCELLED,
                "cancelledBy" to by.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        val other = if (by.uid == lesson.teacherId) lesson.studentId else lesson.teacherId
        notify(other, by, LessonConstants.NOTIF_LESSON_CANCELLED, lesson.id,
            "${by.displayName} ${formatDateTime(lesson.startAt)} tarihli ${lesson.subject} dersini iptal etti.")
    }

    /** Öğretmen başlamış bir dersi "yapıldı" işaretler ya da işareti geri alır */
    suspend fun setDone(lesson: Lesson, done: Boolean): Result<Unit> = runCatching {
        lessons.document(lesson.id).update(
            mapOf(
                "status" to if (done) LessonConstants.LESSON_DONE else LessonConstants.LESSON_ACCEPTED,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /** Öğretmen tarih/saat/süreyi değiştirir; ders yeniden öğrencinin onayına düşer */
    suspend fun reschedule(lesson: Lesson, newStart: Date, durationMinutes: Int, teacher: User): Result<Unit> = runCatching {
        val now = Date()
        require(newStart.time >= now.time - LessonConstants.MAX_DAYS_BACK * DAY_MS &&
            newStart.time <= now.time + LessonConstants.MAX_DAYS_AHEAD * DAY_MS) { "Tarih geçersiz." }
        require(durationMinutes in 15..300) { "Süre geçersiz." }
        lessons.document(lesson.id).update(
            mapOf(
                "startAt" to Timestamp(newStart),
                "durationMinutes" to durationMinutes,
                "status" to LessonConstants.LESSON_INVITED,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        notify(lesson.studentId, teacher, LessonConstants.NOTIF_LESSON_INVITE, lesson.id,
            "${teacher.displayName} ${lesson.subject} dersinin zamanını değiştirdi: ${formatDateTime(newStart)}. Onayın bekleniyor 📅")
    }

    /** Öğretmen yalnızca yapılmamış (bekleyen, reddedilen, iptal edilen) dersi silebilir */
    suspend fun deleteLesson(lessonId: String): Result<Unit> = runCatching {
        lessons.document(lessonId).delete().await()
    }

    /**
     * Öğretmenin ders planlayabileceği kişiler: kendisine iletişim izni açmış öğrenciler
     * (teklif kabulü, ilana başvuru ya da ilk mesaj).
     */
    suspend fun getContactStudents(teacherId: String): Result<List<User>> = runCatching {
        val ids = firestore.collection(LessonRepository.CONTACTS)
            .whereEqualTo("teacherId", teacherId).get().await()
            .documents.mapNotNull { it.getString("studentId") }
            .distinct()
        if (ids.isEmpty()) emptyList()
        else AuthRepository().getUsersByIds(ids).getOrThrow()
            .filter { !it.isTeacher }
            .sortedBy { it.displayName.lowercase(Locale("tr", "TR")) }
    }

    // ---------------- Herkese açık takvim (v2 Aşama 5) ----------------

    data class BusySlot(val startAt: Date, val durationMinutes: Int) {
        val endAt: Date get() = Date(startAt.time + durationMinutes * 60_000L)
    }

    /**
     * Öğretmenin dolu saatlerini teacher_calendars/{uid} belgesine yazar (öğrenci adı ya da ders bilgisi yok).
     * Takvim gizliyse belgeyi siler. Öğretmenin ders listesi her yüklendiğinde çağrılır; değişiklik yoksa yazmaz.
     */
    suspend fun syncPublicCalendar(teacher: User, lessons: List<Lesson>) {
        if (!teacher.isTeacher || teacher.uid.isEmpty()) return
        runCatching {
            val ref = firestore.collection(CALENDARS).document(teacher.uid)
            if (!teacher.publicSchedule) {
                if (lastCalendarSignature[teacher.uid] != "") {
                    ref.delete().await()
                    lastCalendarSignature[teacher.uid] = ""
                }
                return
            }
            val now = System.currentTimeMillis()
            val slots = lessons
                .filter { it.status == LessonConstants.LESSON_INVITED || it.status == LessonConstants.LESSON_ACCEPTED }
                .filter { l -> l.startAt != null && l.endAt!!.time > now && l.startAt.time < now + CALENDAR_DAYS * DAY_MS }
                .sortedBy { it.startAt }
                .take(MAX_SLOTS)
                .map { mapOf("startAt" to Timestamp(it.startAt!!), "durationMinutes" to it.durationMinutes) }
            val signature = slots.joinToString { "${(it["startAt"] as Timestamp).seconds}/${it["durationMinutes"]}" } + "#"
            if (lastCalendarSignature[teacher.uid] == signature) return
            ref.set(mapOf("slots" to slots, "updatedAt" to FieldValue.serverTimestamp())).await()
            lastCalendarSignature[teacher.uid] = signature
        }
    }

    /** Takvimi herkese açık öğretmenin önümüzdeki günlerdeki dolu saatleri; kapalıysa ya da yoksa boş */
    suspend fun getPublicBusySlots(teacherId: String): Result<List<BusySlot>> = runCatching {
        val doc = firestore.collection(CALENDARS).document(teacherId).get().await()
        @Suppress("UNCHECKED_CAST")
        val raw = doc.get("slots") as? List<Map<String, Any?>> ?: emptyList()
        val now = System.currentTimeMillis()
        raw.mapNotNull { m ->
            val ts = m["startAt"] as? Timestamp ?: return@mapNotNull null
            val dur = (m["durationMinutes"] as? Number)?.toInt() ?: return@mapNotNull null
            BusySlot(ts.toDate(), dur)
        }.filter { it.endAt.time > now }.sortedBy { it.startAt }
    }

    private suspend fun notify(to: String, from: User, type: String, targetId: String, message: String) {
        // Bildirim gönderilemese de asıl işlem geçerlidir
        runCatching {
            notificationRepository.sendNotification(
                userId = to,
                senderId = from.uid,
                senderName = from.displayName,
                senderPhotoUrl = from.photoUrl,
                questionId = "",
                type = type,
                message = message.take(300),
                targetId = targetId
            )
        }
    }

    companion object {
        const val LESSONS = "lessons"
        const val CALENDARS = "teacher_calendars"
        const val CALENDAR_DAYS = 28
        const val MAX_SLOTS = 150
        /** Son yazılan takvim özeti (gereksiz yazmayı önler) */
        private val lastCalendarSignature = java.util.concurrent.ConcurrentHashMap<String, String>()
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val WEEK_MS = 7 * DAY_MS

        fun formatDateTime(date: Date?): String =
            date?.let { SimpleDateFormat("d MMMM EEEE HH:mm", Locale("tr", "TR")).format(it) }.orEmpty()
    }
}
