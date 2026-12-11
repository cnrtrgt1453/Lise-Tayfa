package com.cotx.app.util

import android.util.Base64

object ImageModelResolver {
    // Yalnızca bu adreslerden görsel yüklenir (firestore.rules imageOk ile aynı liste). Başka bir
    // adresten görsel yüklemek, görüntüleyenin IP adresini o sunucuya sızdırır.
    private val ALLOWED_HOSTS = Regex("^https://(lh[0-9]\\.googleusercontent\\.com|firebasestorage\\.googleapis\\.com)/.*")

    /**
     * Resolves image model for Coil AsyncImage.
     * Handles Base64 Data URIs (data:image/...) by decoding to ByteArray so Coil can render it natively.
     * İzin verilmeyen dış adresler için null döner (görsel gösterilmez).
     */
    fun resolve(url: String?): Any? {
        if (url.isNullOrEmpty()) return null
        if (url.startsWith("data:image/")) {
            return try {
                val base64Data = url.substringAfter("base64,")
                Base64.decode(base64Data, Base64.DEFAULT)
            } catch (e: Exception) {
                null
            }
        }
        return if (ALLOWED_HOSTS.matches(url)) url else null
    }
}
