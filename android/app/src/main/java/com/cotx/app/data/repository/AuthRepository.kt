package com.cotx.app.data.repository

import com.cotx.app.util.safeObjects
import com.cotx.app.data.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

import com.google.firebase.firestore.FieldValue

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val notificationRepository: NotificationRepository = NotificationRepository()
) {

    val currentUser get() = auth.currentUser

    suspend fun registerUser(
        email: String,
        pass: String,
        displayName: String,
        field: String,
        targetUniversity: String,
        targetMajor: String,
        gradeLevel: String
    ): Result<User> = runCatching {
        val authResult = auth.createUserWithEmailAndPassword(email, pass).await()
        val uid = authResult.user?.uid ?: throw Exception("User UID is null")

        val user = User(
            uid = uid,
            displayName = displayName,
            field = field,
            targetUniversity = targetUniversity,
            targetMajor = targetMajor,
            gradeLevel = gradeLevel,
            badges = listOf("Yeni Tayfa")
        )

        firestore.collection("users").document(uid).set(user).await()
        runCatching { UserPrivateDataStore.saveEmail(firestore, uid, email).await() }
        // E-posta doğrulanmadan paylaşım ve mesajlaşma yapılamaz (firestore.rules verifiedEmail)
        runCatching { authResult.user?.sendEmailVerification()?.await() }
        syncFcmToken(uid)
        user
    }

    /** E-posta/şifre ile girmiş ve e-postasını henüz doğrulamamış mı? (Google hesapları doğrulanmış sayılır) */
    fun needsEmailVerification(): Boolean {
        val user = auth.currentUser ?: return false
        val passwordProvider = user.providerData.any { it.providerId == "password" }
        val googleProvider = user.providerData.any { it.providerId == "google.com" }
        return passwordProvider && !googleProvider && !user.isEmailVerified
    }

    suspend fun sendVerificationEmail(): Result<Unit> = runCatching {
        auth.currentUser?.sendEmailVerification()?.await()
        Unit
    }

    /**
     * Kullanıcı bağlantıya tıkladıktan sonra çağrılır: hesabı yeniler ve kimlik jetonunu tazeler
     * (kurallar e-posta doğrulamasını jetondan okur). Doğrulandıysa true döner.
     */
    suspend fun refreshEmailVerification(): Result<Boolean> = runCatching {
        val user = auth.currentUser ?: return@runCatching false
        user.reload().await()
        val refreshed = auth.currentUser ?: return@runCatching false
        if (refreshed.isEmailVerified) refreshed.getIdToken(true).await()
        refreshed.isEmailVerified
    }

    suspend fun loginUser(email: String, pass: String): Result<User> = runCatching {
        val authResult = auth.signInWithEmailAndPassword(email, pass).await()
        val uid = authResult.user?.uid ?: throw Exception("User UID is null")
        val doc = firestore.collection("users").document(uid).get().await()
        val user = withOwnBlocks(uid, doc.toObject(User::class.java)) ?: throw Exception("User data not found")
        syncFcmToken(uid)
        user
    }

    suspend fun loginWithGoogle(idToken: String): Result<User> = runCatching {
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        val authResult = auth.signInWithCredential(credential).await()
        val firebaseUser = authResult.user ?: throw Exception("Google ile giriş başarısız.")
        val uid = firebaseUser.uid

        val userDoc = firestore.collection("users").document(uid).get().await()
        val user = if (userDoc.exists()) {
            withOwnBlocks(uid, userDoc.toObject(User::class.java)) ?: throw Exception("Kullanıcı profili alınamadı.")
        } else {
            val newUser = User(
                uid = uid,
                displayName = firebaseUser.displayName ?: firebaseUser.email?.substringBefore("@") ?: "Öğrenci",
                photoUrl = firebaseUser.photoUrl?.toString() ?: "",
                field = "Sayısal",
                targetUniversity = "Hedef Belirlenmedi",
                targetMajor = "Hedef Belirlenmedi",
                gradeLevel = "YKS Tayfa",
                badges = listOf("Google Tayfası", "Yeni Tayfa")
            )
            firestore.collection("users").document(uid).set(newUser).await()
            firebaseUser.email?.let { mail ->
                runCatching { UserPrivateDataStore.saveEmail(firestore, uid, mail).await() }
            }
            newUser
        }
        syncFcmToken(uid)
        user
    }

    private suspend fun syncFcmToken(uid: String) {
        runCatching {
            val token = com.google.firebase.messaging.FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrEmpty()) {
                UserPrivateDataStore.saveFcmToken(firestore, uid, token).await()
            }
        }
    }

    /** Telefonda kayıtlı (son görülen) profil: ağ beklenmeden okunur, eski olabilir */
    suspend fun getCachedUserProfile(): Result<User?> = runCatching {
        val uid = currentUser?.uid ?: return@runCatching null
        val cache = com.google.firebase.firestore.Source.CACHE
        val user = firestore.collection("users").document(uid).get(cache).await().toObject(User::class.java)
            ?: return@runCatching null
        val blocks = runCatching {
            (blocksRef(uid).get(cache).await().get("ids") as? List<*>)?.filterIsInstance<String>()
        }.getOrNull().orEmpty()
        user.copy(blockedUsers = (blocks + user.blockedUsers).distinct())
    }

    suspend fun getCurrentUserProfile(): Result<User?> = runCatching {
        val uid = currentUser?.uid ?: return@runCatching null
        val doc = firestore.collection("users").document(uid).get().await()
        withOwnBlocks(uid, doc.toObject(User::class.java))
    }

    suspend fun updateExamType(uid: String, examType: String): Result<Unit> = runCatching {
        firestore.collection("users").document(uid).update("examType", examType).await()
    }

    /** Öğrenci rolünü seçer. Rol bir kez seçilir, sonra değiştirilemez (firestore.rules). */
    suspend fun setStudentRole(uid: String): Result<Unit> = runCatching {
        firestore.collection("users").document(uid).update("role", User.ROLE_STUDENT).await()
    }

    /**
     * Öğretmen başvurusu veya öğretmen bilgilerinin güncellenmesi.
     * - Belge fotoğrafı (diploma vb.) yalnızca sahibinin okuyabildiği
     *   users/{uid}/private/teacherDocument belgesine Base64 olarak yazılır; yönetici Console'dan inceler.
     * - Rol henüz seçilmediyse "teacher" olarak ayarlanır.
     * - teacherVerified alanına dokunulmaz; onu yalnızca yönetici değiştirebilir.
     */
    suspend fun saveTeacherProfile(
        context: android.content.Context,
        uid: String,
        university: String,
        department: String,
        subjects: List<String>,
        examTypes: List<String>,
        publicSchedule: Boolean,
        documentUri: android.net.Uri?,
        setRole: Boolean,
        displayName: String,
        about: String,
        socialLinks: Map<String, String>,
        photoUri: android.net.Uri?
    ): Result<User> = runCatching {
        if (documentUri != null) {
            val dataUrl = encodeDocumentImage(context, documentUri)
                ?: throw Exception("Belge fotoğrafı okunamadı. Lütfen başka bir fotoğraf seç.")
            firestore.collection("users").document(uid)
                .collection("private").document(TEACHER_DOCUMENT_DOC)
                .set(
                    mapOf(
                        "imageData" to dataUrl,
                        "submittedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

        val updates = mutableMapOf<String, Any>(
            "teacherUniversity" to university.trim(),
            "teacherDepartment" to department.trim(),
            "teacherSubjects" to subjects,
            "teacherExamTypes" to examTypes,
            "publicSchedule" to publicSchedule,
            "displayName" to displayName.trim(),
            "teacherAbout" to about.trim(),
            "socialLinks" to socialLinks,
            // Keşfet akışı ve soru ekleme ekranı bir sınav türü bekliyor; öğretmenin ilk seçtiği sınav kullanılır
            "examType" to (examTypes.firstOrNull() ?: com.cotx.app.util.ExamSubjectHelper.EXAM_YKS),
            "field" to "Öğretmen"
        )
        if (setRole) {
            updates["role"] = User.ROLE_TEACHER
        }
        photoUri?.let { uploadProfilePhoto(context, uid, it) }?.let { updates["photoUrl"] = it }
        firestore.collection("users").document(uid).update(updates).await()

        val updatedDoc = firestore.collection("users").document(uid).get().await()
        withOwnBlocks(uid, updatedDoc.toObject(User::class.java)) ?: throw Exception("Profil güncellenemedi")
    }

    /** Yalnızca onay belgesini yükler (onay ekranından); profil alanlarına dokunmaz */
    suspend fun uploadTeacherDocument(
        context: android.content.Context,
        uid: String,
        documentUri: android.net.Uri
    ): Result<Unit> = runCatching {
        val dataUrl = encodeDocumentImage(context, documentUri)
            ?: throw Exception("Belge fotoğrafı okunamadı. Lütfen başka bir fotoğraf seç.")
        firestore.collection("users").document(uid)
            .collection("private").document(TEACHER_DOCUMENT_DOC)
            .set(
                mapOf(
                    "imageData" to dataUrl,
                    "submittedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    /** Onayın üzerinden 30 gün geçtiyse öğretmenin kendi onay belgesini siler (bkz. TeacherDocumentRetention) */
    suspend fun deleteTeacherDocumentIfExpired(user: User): Result<Unit> = runCatching {
        if (com.cotx.app.util.TeacherDocumentRetention.isExpired(user)) {
            firestore.collection("users").document(user.uid)
                .collection("private").document(TEACHER_DOCUMENT_DOC)
                .delete().await()
        }
    }

    /** Öğretmenin onay için belge yükleyip yüklemediği */
    suspend fun hasTeacherDocument(uid: String): Result<Boolean> = runCatching {
        firestore.collection("users").document(uid)
            .collection("private").document(TEACHER_DOCUMENT_DOC)
            .get().await()
            .exists()
    }

    /**
     * Belge fotoğrafını Firestore'un 1 MiB belge sınırına sığacak şekilde sıkıştırır.
     * Okunabilirlik için önce yüksek çözünürlük denenir, sığmazsa küçültülür.
     */
    private fun encodeDocumentImage(context: android.content.Context, uri: android.net.Uri): String? {
        val attempts = listOf(
            Triple(1600, 2200, 75),
            Triple(1280, 1800, 65),
            Triple(1000, 1400, 55)
        )
        for ((maxW, maxH, quality) in attempts) {
            val bytes = com.cotx.app.util.ImageCompressor.compressUriToWebp(context, uri, maxW, maxH, quality)
            if (bytes.isEmpty()) return null
            val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            if (base64.length <= MAX_DOCUMENT_BASE64_LENGTH) {
                return "data:image/jpeg;base64,$base64"
            }
        }
        throw Exception("Belge fotoğrafı çok büyük. Lütfen daha yakından ve net bir fotoğraf seç.")
    }

    companion object {
        const val TEACHER_DOCUMENT_DOC = "teacherDocument"
        // 1 MiB belge sınırının altında kalmak için (diğer alanlara pay bırakılır)
        private const val MAX_DOCUMENT_BASE64_LENGTH = 900_000
    }

    suspend fun updateUserProfile(
        context: android.content.Context,
        uid: String,
        displayName: String,
        bio: String,
        field: String,
        examType: String,
        targetUniversity: String,
        targetMajor: String,
        visibleBadges: List<String> = emptyList(),
        imageUri: android.net.Uri? = null
    ): Result<User> = runCatching {
        val photoUrl: String? = imageUri?.let { uploadProfilePhoto(context, uid, it) }

        val updates = mutableMapOf<String, Any>(
            "displayName" to displayName,
            "bio" to bio,
            "field" to field,
            "examType" to examType,
            "targetUniversity" to targetUniversity,
            "targetMajor" to targetMajor,
            "visibleBadges" to visibleBadges
        )
        if (photoUrl != null) {
            updates["photoUrl"] = photoUrl
        }

        firestore.collection("users").document(uid).update(updates).await()

        val updatedDoc = firestore.collection("users").document(uid).get().await()
        withOwnBlocks(uid, updatedDoc.toObject(User::class.java)) ?: throw Exception("Profil güncellenemedi")
    }

    /**
     * Profil fotoğrafını Storage'a yükler; Storage kullanılamazsa Base64 data URL döner.
     * Fotoğraf okunamazsa null döner.
     */
    private suspend fun uploadProfilePhoto(
        context: android.content.Context,
        uid: String,
        imageUri: android.net.Uri
    ): String? {
        var photoUrl: String? = null
        run {
            val imageBytes = com.cotx.app.util.ImageCompressor.compressUriToWebp(context, imageUri)
            if (imageBytes.isNotEmpty()) {
                val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                    .setContentType("image/jpeg")
                    .build()

                val bucketCandidates = com.cotx.app.util.StorageBuckets.candidates()

                var uploadedUrl: String? = null
                for (bucketUrl in bucketCandidates) {
                    try {
                        val storageInstance = if (bucketUrl != null) {
                            com.google.firebase.storage.FirebaseStorage.getInstance(bucketUrl)
                        } else {
                            com.google.firebase.storage.FirebaseStorage.getInstance()
                        }
                        val storageRef = storageInstance.reference.child("profile_photos/$uid.jpg")
                        val snapshot = storageRef.putBytes(imageBytes, metadata).await()

                        val rawUrl = try {
                            storageRef.downloadUrl.await().toString()
                        } catch (e: Exception) {
                            val bucket = snapshot.storage.bucket
                            val encodedPath = java.net.URLEncoder.encode("profile_photos/$uid.jpg", "UTF-8")
                            "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath?alt=media"
                        }

                        if (rawUrl.isNotEmpty()) {
                            uploadedUrl = if (rawUrl.contains("?")) {
                                "$rawUrl&t=${System.currentTimeMillis()}"
                            } else {
                                "$rawUrl?t=${System.currentTimeMillis()}"
                            }
                            break
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("cotx", "İşlem başarısız: ${e.javaClass.simpleName}", e)
                    }
                }

                if (!uploadedUrl.isNullOrEmpty()) {
                    photoUrl = uploadedUrl
                } else {
                    val base64Str = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP)
                    photoUrl = "data:image/jpeg;base64,$base64Str"
                }
            }
        }
        return photoUrl
    }

    suspend fun deleteUserAccount(uid: String): Result<Unit> = runCatching {
        val userRef = firestore.collection("users").document(uid)
        val role = userRef.get().await().getString("role").orEmpty()
        // Profil belgesini silmek alt koleksiyonları silmez: kişisel veriler önce tek tek silinir
        purgeUserData(uid)
        val batch = firestore.batch()
        // Öğretmen profili, rolü role_locks/{uid} belgesine kilitlenerek silinir (firestore.rules):
        // profili silip öğrenci olarak yeniden açarak öğretmen kısıtlamalarından kaçılamaz.
        if (role == User.ROLE_TEACHER) {
            val lockRef = firestore.collection("role_locks").document(uid)
            if (!lockRef.get().await().exists()) {
                batch.set(lockRef, mapOf("role" to role))
            }
        }
        batch.delete(userRef)
        batch.commit().await()
        val firebaseUser = auth.currentUser
        firebaseUser?.delete()?.await()
        auth.signOut()
    }

    /**
     * Hesap silinirken kullanıcıya ait verileri siler. Her adım bağımsızdır: biri başarısız olursa
     * diğerleri yine denenir. Karşı tarafın kaydı olan veriler (öğretmenin "yapıldı" dersleri,
     * başkasının sorusuna yazılan yorumlar) burada silinmez; yorumlar soruyla birlikte 3 günde,
     * özel mesajlar 5 günde zaten silinir.
     */
    private suspend fun purgeUserData(uid: String) {
        val userRef = firestore.collection("users").document(uid)
        suspend fun deleteAll(query: Query) {
            val docs = query.get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        fun step(name: String, block: suspend () -> Unit) = name to block

        val steps = listOf(
            // E-posta, bildirim token'ı, öğretmen onay belgesi, engel listesi
            step("private") { deleteAll(userRef.collection("private")) },
            step("external_students") { deleteAll(userRef.collection("external_students")) },
            // Öğrencinin soru çözüm takibi kayıtları
            step("study_logs") { deleteAll(userRef.collection(StudyLogRepository.COLLECTION)) },
            // Gönderdiğim özel mesajlar, sonra kendi sohbet listem
            step("messages") {
                val rooms = userRef.collection("conversations").get().await().documents.map { it.id }
                rooms.forEach { roomId ->
                    runCatching {
                        deleteAll(
                            firestore.collection("chat_rooms").document(roomId).collection("messages")
                                .whereEqualTo("senderId", uid)
                        )
                    }
                }
                deleteAll(userRef.collection("conversations"))
            },
            step("notifications") { deleteAll(firestore.collection("notifications").whereEqualTo("userId", uid)) },
            // Sorularım ve altındaki yorumlar
            step("questions") {
                val questions = firestore.collection("questions").whereEqualTo("authorId", uid).get().await().documents
                questions.forEach { q ->
                    runCatching { deleteAll(q.reference.collection("solutions")) }
                    q.reference.delete().await()
                }
            },
            step("lesson_requests") { deleteAll(firestore.collection("lesson_requests").whereEqualTo("studentId", uid)) },
            step("lesson_listings") { deleteAll(firestore.collection("lesson_listings").whereEqualTo("teacherId", uid)) },
            step("teacher_calendars") { firestore.collection("teacher_calendars").document(uid).delete().await() },
            // Öğretmenin silinebilir dersleri (yapılmamış ve uygulama dışı öğrenci dersleri)
            step("lessons") {
                val lessons = firestore.collection("lessons").whereEqualTo("teacherId", uid).get().await().documents
                val deletable = lessons.filter {
                    it.getBoolean("external") == true ||
                        it.getString("status") in listOf("invited", "declined", "cancelled")
                }
                deletable.chunked(400).forEach { chunk ->
                    val batch = firestore.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
        )
        for ((name, block) in steps) {
            runCatching { block() }.onFailure { e ->
                android.util.Log.w("AuthRepository", "purgeUserData($name): ${e.message}")
            }
        }
    }

    fun logout() {
        auth.signOut()
    }

    suspend fun getUserProfile(userId: String): Result<User?> = runCatching {
        val doc = firestore.collection("users").document(userId).get().await()
        withOwnBlocks(userId, doc.toObject(User::class.java))
    }

    // ---------------- Gizli engel listesi ----------------
    // Engellenenler herkese açık profilde değil, yalnızca sahibinin okuyabildiği
    // users/{uid}/private/blocks belgesinde ("ids") tutulur (firestore.rules blockedBy).

    private fun blocksRef(uid: String) =
        firestore.collection("users").document(uid).collection("private").document("blocks")

    /**
     * Kendi profilimse gizli engel listesini [User.blockedUsers] içine ekler ve eski sürümlerden
     * kalan herkese açık "blockedUsers" alanını gizli belgeye taşıyıp profilden siler.
     * Başkasının profilinde dokunmaz.
     */
    private suspend fun withOwnBlocks(uid: String, user: User?): User? {
        if (user == null || uid.isEmpty() || uid != auth.currentUser?.uid) return user
        val ref = blocksRef(uid)
        val privateIds = runCatching {
            (ref.get().await().get("ids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        }.getOrDefault(emptyList())
        if (user.blockedUsers.isNotEmpty()) {
            runCatching {
                ref.set(
                    mapOf("ids" to FieldValue.arrayUnion(*user.blockedUsers.toTypedArray())),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
                firestore.collection("users").document(uid).update("blockedUsers", FieldValue.delete()).await()
            }
        }
        return user.copy(blockedUsers = (privateIds + user.blockedUsers).distinct())
    }

    suspend fun getUsersByIds(userIds: List<String>): Result<List<User>> = runCatching {
        if (userIds.isEmpty()) return@runCatching emptyList()
        val chunked = userIds.chunked(10)
        val result = mutableListOf<User>()
        for (chunk in chunked) {
            val snapshot = firestore.collection("users")
                .whereIn("uid", chunk)
                .get().await()
            result.addAll(snapshot.safeObjects<User>())
        }
        result
    }

    suspend fun followUser(
        currentUserId: String,
        targetUserId: String,
        currentUserName: String = "",
        currentUserPhotoUrl: String = ""
    ): Result<Unit> = runCatching {
        firestore.collection("users").document(currentUserId)
            .update("following", FieldValue.arrayUnion(targetUserId)).await()
        firestore.collection("users").document(targetUserId)
            .update("followers", FieldValue.arrayUnion(currentUserId)).await()

        if (currentUserId.isNotEmpty() && targetUserId.isNotEmpty() && currentUserId != targetUserId) {
            runCatching {
                val senderName = if (currentUserName.isNotEmpty()) {
                    currentUserName
                } else {
                    val senderDoc = firestore.collection("users").document(currentUserId).get().await()
                    senderDoc.getString("displayName") ?: "Bir öğrenci"
                }

                notificationRepository.sendNotification(
                    userId = targetUserId,
                    senderId = currentUserId,
                    senderName = senderName,
                    senderPhotoUrl = currentUserPhotoUrl,
                    questionId = "",
                    type = "FOLLOW",
                    message = "$senderName seni takip etti 👤"
                )
            }
        }
    }

    suspend fun unfollowUser(currentUserId: String, targetUserId: String): Result<Unit> = runCatching {
        firestore.collection("users").document(currentUserId)
            .update("following", FieldValue.arrayRemove(targetUserId)).await()
        firestore.collection("users").document(targetUserId)
            .update("followers", FieldValue.arrayRemove(currentUserId)).await()
    }

    suspend fun updateVisibleBadges(uid: String, visibleBadges: List<String>): Result<Unit> = runCatching {
        firestore.collection("users").document(uid)
            .update("visibleBadges", visibleBadges).await()
    }

    suspend fun blockUser(currentUserId: String, targetUserId: String): Result<Unit> = runCatching {
        // Engel listesi gizli belgeye yazılır; karşılıklı takip ilişkileri kaldırılır
        blocksRef(currentUserId)
            .set(
                mapOf("ids" to FieldValue.arrayUnion(targetUserId)),
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
        firestore.collection("users").document(currentUserId)
            .update(
                "following", FieldValue.arrayRemove(targetUserId),
                "followers", FieldValue.arrayRemove(targetUserId)
            ).await()
        firestore.collection("users").document(targetUserId)
            .update(
                "following", FieldValue.arrayRemove(currentUserId),
                "followers", FieldValue.arrayRemove(currentUserId)
            ).await()
    }

    suspend fun unblockUser(currentUserId: String, targetUserId: String): Result<Unit> = runCatching {
        blocksRef(currentUserId)
            .set(
                mapOf("ids" to FieldValue.arrayRemove(targetUserId)),
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
        // Eski sürümden kalan herkese açık listede de varsa çıkar
        runCatching {
            firestore.collection("users").document(currentUserId)
                .update("blockedUsers", FieldValue.arrayRemove(targetUserId)).await()
        }
    }

    suspend fun reportUser(
        targetUserId: String,
        reporterId: String,
        reason: String,
        note: String = ""
    ): Result<Unit> = runCatching {
        val reportId = java.util.UUID.randomUUID().toString()
        val reportData = mapOf(
            "id" to reportId,
            "targetId" to targetUserId,
            "reporterId" to reporterId,
            "type" to "USER",
            "reason" to reason,
            "note" to note,
            "createdAt" to java.util.Date()
        )
        firestore.collection("reports").document(reportId).set(reportData).await()
    }
}

