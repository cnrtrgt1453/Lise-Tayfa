package com.cotx.app.data.repository

import com.cotx.app.util.safeObjects
import com.cotx.app.data.model.User
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Öğrencilerin öğretmen bulması için öğretmen listesi.
 * Yalnızca yönetici onayı almış öğretmenler listelenir.
 * Sorgu iki eşitlik filtresi kullanır; bileşik indeks gerektirmez. Sınav/branş filtresi
 * cihazda yapılır (bkz. TeacherFilter), böylece test ve canlı projede ayrı indeks kurmaya gerek kalmaz.
 */
class TeacherRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    suspend fun getVerifiedTeachers(): Result<List<User>> = runCatching {
        firestore.collection("users")
            .whereEqualTo("role", User.ROLE_TEACHER)
            .whereEqualTo("teacherVerified", true)
            .limit(MAX_TEACHERS)
            .get().await()
            .safeObjects<User>()
    }

    companion object {
        const val MAX_TEACHERS = 200L
    }
}
