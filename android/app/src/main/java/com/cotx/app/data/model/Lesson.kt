package com.cotx.app.data.model

import java.util.Date

/**
 * Özel ders modelleri (v2 Aşama 3).
 *
 * Akış 1 — Talep: öğrenci lesson_requests'e talep açar → onaylı öğretmenler
 * lesson_requests/{id}/offers/{teacherId} altında teklif verir → öğrenci bir teklifi kabul eder.
 * Akış 2 — İlan: onaylı öğretmen lesson_listings'e ilan açar → öğrenci
 * lesson_listings/{id}/applications/{studentId} altında başvurur → öğretmen kabul/ret eder.
 *
 * Öğretmen bir öğrenciye yalnızca lesson_contacts/{roomId} belgesi varsa mesaj atabilir.
 * Bu belgeyi yalnızca öğrenci tarafı oluşturur (teklif kabulü, ilana başvuru ya da öğretmene ilk mesaj).
 */
object LessonConstants {
    const val MODE_ONLINE = "online"
    const val MODE_FACE_TO_FACE = "face_to_face"
    const val MODE_BOTH = "both"
    val MODES = listOf(MODE_ONLINE, MODE_FACE_TO_FACE, MODE_BOTH)

    fun modeLabel(mode: String) = when (mode) {
        MODE_ONLINE -> "Online"
        MODE_FACE_TO_FACE -> "Yüz yüze"
        MODE_BOTH -> "Online veya yüz yüze"
        else -> mode
    }

    val DAYS = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    val TIME_SLOTS = listOf("Sabah (09-12)", "Öğle (12-17)", "Akşam (17-22)")

    const val REQUEST_OPEN = "open"
    const val REQUEST_MATCHED = "matched"
    const val REQUEST_CLOSED = "closed"

    const val STATUS_PENDING = "pending"
    const val STATUS_ACCEPTED = "accepted"
    const val STATUS_REJECTED = "rejected"

    const val MAX_FEE = 100000

    // Bildirim türleri
    const val NOTIF_OFFER = "LESSON_OFFER"
    const val NOTIF_OFFER_ACCEPTED = "LESSON_OFFER_ACCEPTED"
    const val NOTIF_APPLICATION = "LISTING_APPLICATION"
    const val NOTIF_APPLICATION_ACCEPTED = "LISTING_APPLICATION_ACCEPTED"
    const val NOTIF_LESSON_INVITE = "LESSON_INVITE"
    const val NOTIF_LESSON_ACCEPTED = "LESSON_ACCEPTED"
    const val NOTIF_LESSON_DECLINED = "LESSON_DECLINED"
    const val NOTIF_LESSON_CANCELLED = "LESSON_CANCELLED"
    /** Ders bildirimleri "Derslerim" ekranını açar */
    val SCHEDULE_NOTIFICATIONS = setOf(NOTIF_LESSON_INVITE, NOTIF_LESSON_ACCEPTED, NOTIF_LESSON_DECLINED, NOTIF_LESSON_CANCELLED)
    val LESSON_NOTIFICATIONS = setOf(NOTIF_OFFER, NOTIF_OFFER_ACCEPTED, NOTIF_APPLICATION, NOTIF_APPLICATION_ACCEPTED) + SCHEDULE_NOTIFICATIONS

    // Ders (oturum) durumları — v2 Aşama 4
    const val LESSON_INVITED = "invited"
    const val LESSON_ACCEPTED = "accepted"
    const val LESSON_DECLINED = "declined"
    const val LESSON_CANCELLED = "cancelled"
    const val LESSON_DONE = "done"

    val DURATIONS = listOf(45, 60, 90, 120)
    /** Haftalık tekrar seçenekleri (kaç hafta) */
    val REPEAT_WEEKS = listOf(1, 4, 8, 12)
    const val MAX_REPEAT = 12
    /** Ders en fazla bu kadar gün ileriye ya da geriye planlanabilir (kurallarla aynı) */
    const val MAX_DAYS_AHEAD = 365
    const val MAX_DAYS_BACK = 30

    fun feeRange(min: Int, max: Int) = if (min == max) "$min ₺/saat" else "$min–$max ₺/saat"

    /** Saatlik ücretten bir dersin toplam ücreti (en yakın liraya yuvarlanır; kurallar da aynı hesabı kabul eder) */
    fun lessonFee(hourlyFee: Int, durationMinutes: Int): Int = (hourlyFee * durationMinutes + 30) / 60

    /** Ders kaydının "online" ya da "yüz yüze" olması gerekir; "ikisi de" olan talep/ilanda online sayılır */
    fun sessionMode(mode: String) = if (mode == MODE_FACE_TO_FACE) MODE_FACE_TO_FACE else MODE_ONLINE

    /** Ret açıklamasının sınırları (kurallarla aynı) */
    const val DECLINE_REASON_MIN = 3
    const val DECLINE_REASON_MAX = 300
}

data class LessonRequest(
    val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val studentPhotoUrl: String = "",
    val examType: String = "",
    val subject: String = "",
    val topic: String = "",
    val description: String = "",
    val budgetMin: Int = 0,
    val budgetMax: Int = 0,
    val lessonMode: String = LessonConstants.MODE_ONLINE,
    val city: String = "",
    val district: String = "",
    val availableDays: List<String> = emptyList(),
    val availableTimes: List<String> = emptyList(),
    val status: String = LessonConstants.REQUEST_OPEN,
    val acceptedTeacherId: String = "",
    val createdAt: Date? = null
)

/** Belge kimliği = öğretmenin UID'si (bir öğretmen bir talebe tek teklif verir) */
data class LessonOffer(
    val teacherId: String = "",
    val teacherName: String = "",
    val teacherPhotoUrl: String = "",
    val hourlyFee: Int = 0,
    val message: String = "",
    val status: String = LessonConstants.STATUS_PENDING,
    val createdAt: Date? = null,
    /** İsteğe bağlı: öğretmenin önerdiği tek seferlik ders zamanı. Öğrenci kabul edince ders kesinleşir. */
    val proposedStartAt: Date? = null,
    val proposedDurationMinutes: Int = 0
)

data class LessonListing(
    val id: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val teacherPhotoUrl: String = "",
    val title: String = "",
    val description: String = "",
    val examTypes: List<String> = emptyList(),
    val subjects: List<String> = emptyList(),
    val hourlyFee: Int = 0,
    val lessonMode: String = LessonConstants.MODE_ONLINE,
    val city: String = "",
    val active: Boolean = true,
    val createdAt: Date? = null
)

/** Belge kimliği = öğrencinin UID'si (bir öğrenci bir ilana tek başvuru yapar) */
data class ListingApplication(
    val studentId: String = "",
    val studentName: String = "",
    val studentPhotoUrl: String = "",
    val message: String = "",
    val status: String = LessonConstants.STATUS_PENDING,
    val createdAt: Date? = null
)

/**
 * Tek bir ders oturumu (v2 Aşama 4). Öğretmen davet eder (status = invited),
 * öğrenci kabul ya da reddeder. Haftalık tekrar seçilirse her hafta için ayrı belge
 * oluşur; aynı seriden olanlar seriesId'yi paylaşır.
 * fee: bu dersin toplam ücreti (₺). Aylık kazanç, "done" derslerin ücret toplamıdır.
 */
data class Lesson(
    val id: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val teacherPhotoUrl: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val studentPhotoUrl: String = "",
    val subject: String = "",
    val startAt: Date? = null,
    val durationMinutes: Int = 60,
    val fee: Int = 0,
    val lessonMode: String = LessonConstants.MODE_ONLINE,
    val note: String = "",
    val status: String = LessonConstants.LESSON_INVITED,
    val seriesId: String = "",
    val cancelledBy: String = "",
    val createdAt: Date? = null,
    /** Uygulama dışı öğrenciyle ders: öğretmen kendi takibi için ekler; onay/bildirim yok, studentId boş */
    val external: Boolean = false,
    val externalStudentId: String = "",
    /** Kabul edilen bir teklifin önerdiği tarihten oluşan derste talebin kimliği (belge kimliğiyle aynı) */
    val requestId: String = "",
    /** Öğrencinin daveti reddederken yazdığı açıklama */
    val declineReason: String = ""
) {
    @get:com.google.firebase.firestore.Exclude
    val endAt: Date? get() = startAt?.let { Date(it.time + durationMinutes * 60_000L) }

    /** Öğrenciyi gruplamak için anahtar: uygulamadaki öğrencide UID, uygulama dışında "ext:<kimlik>" */
    @get:com.google.firebase.firestore.Exclude
    val studentKey: String get() = if (external) ExternalStudent.key(externalStudentId) else studentId
}

/**
 * Öğretmenin uygulama dışındaki öğrencisi (users/{öğretmen}/external_students/{id}).
 * Yalnızca öğretmen görür; dersleri ve kazancı takip etmek içindir.
 */
data class ExternalStudent(
    val id: String = "",
    val name: String = "",
    val note: String = "",
    val createdAt: Date? = null
) {
    companion object {
        const val KEY_PREFIX = "ext:"
        const val MAX_NAME = 60
        const val MAX_NOTE = 200
        fun key(id: String) = KEY_PREFIX + id
        fun isKey(key: String?) = key?.startsWith(KEY_PREFIX) == true
        fun idFromKey(key: String) = key.removePrefix(KEY_PREFIX)
    }
}
