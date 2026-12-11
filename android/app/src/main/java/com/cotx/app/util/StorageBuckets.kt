package com.cotx.app.util

/**
 * Firebase Storage'a yüklerken denenecek bucket'lar.
 *
 * Storage şu an kullanılmıyor (Blaze planı gerekiyor; bucket ve güvenlik kuralı yok). Liste boş
 * olduğu için yüklemeler Storage'a hiç istek göndermeden doğrudan base64 görsel olarak Firestore'a
 * yazılır. Storage açılırsa önce depodaki storage.rules yayınlanmalı, sonra buraya bucket eklenmeli
 * (canlı: "gs://cotx-c167c.firebasestorage.app"; test derlemesi yalnızca kendi varsayılan bucket'ını
 * kullanmalı).
 */
object StorageBuckets {
    fun candidates(): List<String?> = emptyList()
}
