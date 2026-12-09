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
    val LESSON_NOTIFICATIONS = setOf(NOTIF_OFFER, NOTIF_OFFER_ACCEPTED, NOTIF_APPLICATION, NOTIF_APPLICATION_ACCEPTED)

    fun feeRange(min: Int, max: Int) = if (min == max) "$min ₺/saat" else "$min–$max ₺/saat"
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
    val createdAt: Date? = null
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
