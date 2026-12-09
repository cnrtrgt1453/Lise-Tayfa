package com.cotx.app.data.repository

import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.LessonOffer
import com.cotx.app.data.model.LessonRequest
import com.cotx.app.data.model.ListingApplication
import com.cotx.app.data.model.User
import com.cotx.app.util.ExamSubjectHelper
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Özel ders talepleri, teklifler, öğretmen ilanları ve başvurular (v2 Aşama 3).
 * Yetki kuralları firestore.rules'ta (8–10. bölümler). Sorgular tek eşitlik filtresi kullanır,
 * sıralama cihazda yapılır; böylece bileşik indeks gerekmez.
 */
class LessonRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val notificationRepository: NotificationRepository = NotificationRepository()
) {
    private val requests get() = firestore.collection(REQUESTS)
    private val listings get() = firestore.collection(LISTINGS)
    private fun offers(requestId: String) = requests.document(requestId).collection(OFFERS)
    private fun applications(listingId: String) = listings.document(listingId).collection(APPLICATIONS)
    private fun contactRef(roomId: String) = firestore.collection(CONTACTS).document(roomId)

    // ---------------- Talepler ----------------

    data class RequestDraft(
        val examType: String,
        val subject: String,
        val topic: String,
        val description: String,
        val budgetMin: Int,
        val budgetMax: Int,
        val lessonMode: String,
        val city: String,
        val district: String,
        val availableDays: List<String>,
        val availableTimes: List<String>
    )

    /** Formdaki hatayı döndürür; geçerliyse null */
    fun validateRequest(d: RequestDraft): String? = when {
        d.examType !in ExamSubjectHelper.ALL_EXAMS -> "Sınav seç."
        d.subject.isBlank() -> "Ders seç."
        d.topic.trim().isEmpty() -> "Konu yaz."
        d.description.trim().length < 10 -> "Açıklama en az 10 karakter olmalı."
        d.budgetMin < 0 || d.budgetMax < d.budgetMin -> "Bütçe aralığı geçersiz: en az, en çoktan büyük olamaz."
        d.budgetMax > LessonConstants.MAX_FEE -> "Bütçe en fazla ${LessonConstants.MAX_FEE} ₺ olabilir."
        d.lessonMode != LessonConstants.MODE_ONLINE && d.city.isBlank() -> "Yüz yüze ders için şehir yaz."
        d.availableDays.isEmpty() -> "En az bir uygun gün seç."
        d.availableTimes.isEmpty() -> "En az bir uygun saat aralığı seç."
        else -> null
    }

    suspend fun createRequest(student: User, d: RequestDraft): Result<String> = runCatching {
        validateRequest(d)?.let { throw IllegalArgumentException(it) }
        val ref = requests.document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "studentId" to student.uid,
                "studentName" to student.displayName.take(100),
                "studentPhotoUrl" to student.photoUrl,
                "examType" to d.examType,
                "subject" to d.subject,
                "topic" to d.topic.trim(),
                "description" to d.description.trim(),
                "budgetMin" to d.budgetMin,
                "budgetMax" to d.budgetMax,
                "lessonMode" to d.lessonMode,
                "city" to if (d.lessonMode == LessonConstants.MODE_ONLINE) "" else d.city.trim(),
                "district" to if (d.lessonMode == LessonConstants.MODE_ONLINE) "" else d.district.trim(),
                "availableDays" to LessonConstants.DAYS.filter { it in d.availableDays },
                "availableTimes" to LessonConstants.TIME_SLOTS.filter { it in d.availableTimes },
                "status" to LessonConstants.REQUEST_OPEN,
                "acceptedTeacherId" to "",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        ref.id
    }

    suspend fun getMyRequests(studentId: String): Result<List<LessonRequest>> = runCatching {
        requests.whereEqualTo("studentId", studentId).get().await()
            .toObjects(LessonRequest::class.java)
            .sortedByDescending { it.createdAt }
    }

    /** Onaylı öğretmenler için açık talepler */
    suspend fun getOpenRequests(): Result<List<LessonRequest>> = runCatching {
        requests.whereEqualTo("status", LessonConstants.REQUEST_OPEN).limit(300).get().await()
            .toObjects(LessonRequest::class.java)
            .sortedByDescending { it.createdAt }
    }

    suspend fun getRequest(requestId: String): Result<LessonRequest?> = runCatching {
        requests.document(requestId).get().await().toObject(LessonRequest::class.java)
    }

    suspend fun setRequestStatus(requestId: String, status: String): Result<Unit> = runCatching {
        requests.document(requestId).update("status", status).await()
    }

    suspend fun deleteRequest(requestId: String): Result<Unit> = runCatching {
        requests.document(requestId).delete().await()
    }

    // ---------------- Teklifler ----------------

    suspend fun getOffers(requestId: String): Result<List<LessonOffer>> = runCatching {
        offers(requestId).get().await()
            .toObjects(LessonOffer::class.java)
            .sortedWith(compareBy<LessonOffer> { it.status != LessonConstants.STATUS_ACCEPTED }.thenBy { it.createdAt })
    }

    suspend fun getMyOffer(requestId: String, teacherId: String): Result<LessonOffer?> = runCatching {
        offers(requestId).document(teacherId).get().await().toObject(LessonOffer::class.java)
    }

    /** Yeni teklif verir ya da bekleyen teklifi günceller; yeni teklifte öğrenciye bildirim gider */
    suspend fun submitOffer(request: LessonRequest, teacher: User, hourlyFee: Int, message: String): Result<Unit> = runCatching {
        require(hourlyFee in 0..LessonConstants.MAX_FEE) { "Ücret 0 ile ${LessonConstants.MAX_FEE} ₺ arasında olmalı." }
        require(message.trim().isNotEmpty()) { "Öğrenciye kısa bir mesaj yaz." }
        val ref = offers(request.id).document(teacher.uid)
        val existing = ref.get().await()
        val fields = mapOf(
            "hourlyFee" to hourlyFee,
            "message" to message.trim().take(500),
            "teacherName" to teacher.displayName.take(100),
            "teacherPhotoUrl" to teacher.photoUrl
        )
        if (existing.exists()) {
            ref.update(fields).await()
        } else {
            ref.set(
                fields + mapOf(
                    "teacherId" to teacher.uid,
                    "status" to LessonConstants.STATUS_PENDING,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            notify(
                to = request.studentId, from = teacher, type = LessonConstants.NOTIF_OFFER, targetId = request.id,
                message = "${teacher.displayName} \"${request.topic.take(40)}\" talebine $hourlyFee ₺/saat teklif verdi 📚"
            )
        }
    }

    suspend fun withdrawOffer(requestId: String, teacherId: String): Result<Unit> = runCatching {
        offers(requestId).document(teacherId).delete().await()
    }

    /**
     * Öğrenci teklifi kabul eder: talep "matched" olur, teklif "accepted" olur ve öğretmenin
     * öğrenciye yazabilmesi için iletişim izni açılır (hepsi tek batch'te; kurallar bunu birlikte doğrular).
     */
    suspend fun acceptOffer(request: LessonRequest, offer: LessonOffer, student: User): Result<Unit> = runCatching {
        val roomId = ChatRepository().getRoomId(student.uid, offer.teacherId)
        val contactExists = contactRef(roomId).get().await().exists()
        val batch = firestore.batch()
            .update(
                requests.document(request.id),
                mapOf("status" to LessonConstants.REQUEST_MATCHED, "acceptedTeacherId" to offer.teacherId)
            )
            .update(offers(request.id).document(offer.teacherId), "status", LessonConstants.STATUS_ACCEPTED)
        if (!contactExists) batch.set(contactRef(roomId), contactData(student.uid, offer.teacherId))
        batch.commit().await()
        notify(
            to = offer.teacherId, from = student, type = LessonConstants.NOTIF_OFFER_ACCEPTED, targetId = request.id,
            message = "${student.displayName} \"${request.topic.take(40)}\" talebi için teklifini kabul etti 🎉 Artık mesajlaşabilirsiniz."
        )
    }

    suspend fun rejectOffer(requestId: String, teacherId: String): Result<Unit> = runCatching {
        offers(requestId).document(teacherId).update("status", LessonConstants.STATUS_REJECTED).await()
    }

    // ---------------- İlanlar ----------------

    data class ListingDraft(
        val title: String,
        val description: String,
        val examTypes: List<String>,
        val subjects: List<String>,
        val hourlyFee: Int,
        val lessonMode: String,
        val city: String,
        val active: Boolean
    )

    fun validateListing(d: ListingDraft): String? = when {
        d.title.trim().length < 5 -> "Başlık en az 5 karakter olmalı."
        d.description.trim().length < 20 -> "Açıklama en az 20 karakter olmalı."
        d.examTypes.isEmpty() -> "En az bir sınav seç."
        d.subjects.isEmpty() -> "En az bir ders seç."
        d.subjects.size > 10 -> "En fazla 10 ders seçebilirsin."
        d.hourlyFee !in 0..LessonConstants.MAX_FEE -> "Ücret 0 ile ${LessonConstants.MAX_FEE} ₺ arasında olmalı."
        d.lessonMode != LessonConstants.MODE_ONLINE && d.city.isBlank() -> "Yüz yüze ders için şehir yaz."
        else -> null
    }

    /** listingId boşsa yeni ilan açar; döndürdüğü değer ilan kimliğidir */
    suspend fun saveListing(listingId: String?, teacher: User, d: ListingDraft): Result<String> = runCatching {
        validateListing(d)?.let { throw IllegalArgumentException(it) }
        val fields = mapOf(
            "teacherName" to teacher.displayName.take(100),
            "teacherPhotoUrl" to teacher.photoUrl,
            "title" to d.title.trim(),
            "description" to d.description.trim(),
            "examTypes" to ExamSubjectHelper.ALL_EXAMS.filter { it in d.examTypes },
            "subjects" to d.subjects,
            "hourlyFee" to d.hourlyFee,
            "lessonMode" to d.lessonMode,
            "city" to if (d.lessonMode == LessonConstants.MODE_ONLINE) "" else d.city.trim(),
            "active" to d.active
        )
        if (listingId.isNullOrEmpty()) {
            val ref = listings.document()
            ref.set(
                fields + mapOf(
                    "id" to ref.id,
                    "teacherId" to teacher.uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            ref.id
        } else {
            listings.document(listingId).update(fields).await()
            listingId
        }
    }

    suspend fun setListingActive(listingId: String, active: Boolean): Result<Unit> = runCatching {
        listings.document(listingId).update("active", active).await()
    }

    suspend fun deleteListing(listingId: String): Result<Unit> = runCatching {
        listings.document(listingId).delete().await()
    }

    suspend fun getActiveListings(): Result<List<LessonListing>> = runCatching {
        listings.whereEqualTo("active", true).limit(300).get().await()
            .toObjects(LessonListing::class.java)
            .sortedByDescending { it.createdAt }
    }

    suspend fun getMyListings(teacherId: String): Result<List<LessonListing>> = runCatching {
        listings.whereEqualTo("teacherId", teacherId).get().await()
            .toObjects(LessonListing::class.java)
            .sortedByDescending { it.createdAt }
    }

    suspend fun getListing(listingId: String): Result<LessonListing?> = runCatching {
        listings.document(listingId).get().await().toObject(LessonListing::class.java)
    }

    // ---------------- Başvurular ----------------

    suspend fun getApplications(listingId: String): Result<List<ListingApplication>> = runCatching {
        applications(listingId).get().await()
            .toObjects(ListingApplication::class.java)
            .sortedByDescending { it.createdAt }
    }

    suspend fun getMyApplication(listingId: String, studentId: String): Result<ListingApplication?> = runCatching {
        applications(listingId).document(studentId).get().await().toObject(ListingApplication::class.java)
    }

    /** Öğrenci ilana başvurur; öğretmenin ona yazabilmesi için iletişim izni de açılır */
    suspend fun applyToListing(listing: LessonListing, student: User, message: String): Result<Unit> = runCatching {
        require(message.trim().isNotEmpty()) { "Öğretmene kısa bir mesaj yaz." }
        applications(listing.id).document(student.uid).set(
            mapOf(
                "studentId" to student.uid,
                "studentName" to student.displayName.take(100),
                "studentPhotoUrl" to student.photoUrl,
                "message" to message.trim().take(500),
                "status" to LessonConstants.STATUS_PENDING,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        ensureContact(student.uid, listing.teacherId)
        notify(
            to = listing.teacherId, from = student, type = LessonConstants.NOTIF_APPLICATION, targetId = listing.id,
            message = "${student.displayName} \"${listing.title.take(40)}\" ilanına başvurdu 📩"
        )
    }

    suspend fun withdrawApplication(listingId: String, studentId: String): Result<Unit> = runCatching {
        applications(listingId).document(studentId).delete().await()
    }

    suspend fun setApplicationStatus(
        listing: LessonListing,
        application: ListingApplication,
        status: String,
        teacher: User
    ): Result<Unit> = runCatching {
        applications(listing.id).document(application.studentId).update("status", status).await()
        if (status == LessonConstants.STATUS_ACCEPTED) {
            notify(
                to = application.studentId, from = teacher, type = LessonConstants.NOTIF_APPLICATION_ACCEPTED, targetId = listing.id,
                message = "${teacher.displayName} \"${listing.title.take(40)}\" ilanına başvurunu kabul etti 🎉 Mesajlaşmaya başlayabilirsiniz."
            )
        }
    }

    // ---------------- İletişim izni ----------------

    suspend fun hasContact(studentId: String, teacherId: String): Boolean = runCatching {
        contactRef(ChatRepository().getRoomId(studentId, teacherId)).get().await().exists()
    }.getOrDefault(false)

    /** Öğrenci tarafı çağırır; izin yoksa oluşturur (varsa dokunmaz: kurallar güncellemeye izin vermez) */
    suspend fun ensureContact(studentId: String, teacherId: String) {
        val ref = contactRef(ChatRepository().getRoomId(studentId, teacherId))
        if (!ref.get().await().exists()) {
            ref.set(contactData(studentId, teacherId)).await()
        }
    }

    private fun contactData(studentId: String, teacherId: String) = mapOf(
        "studentId" to studentId,
        "teacherId" to teacherId,
        "createdAt" to FieldValue.serverTimestamp()
    )

    private suspend fun notify(to: String, from: User, type: String, targetId: String, message: String) {
        // Bildirim gönderilemese de asıl işlem geçerlidir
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

    companion object {
        const val REQUESTS = "lesson_requests"
        const val OFFERS = "offers"
        const val LISTINGS = "lesson_listings"
        const val APPLICATIONS = "applications"
        const val CONTACTS = "lesson_contacts"
    }
}
