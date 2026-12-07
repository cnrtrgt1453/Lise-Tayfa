package com.cotx.app.util

import com.cotx.app.BuildConfig

/**
 * Firebase Storage'a yüklerken denenecek bucket'lar.
 * Canlı uygulama (com.cotx.app) eskisi gibi canlı projenin bucket'larını dener.
 * Test ortamına bağlı debug derlemesi (com.cotx.app.debug) yalnızca kendi projesinin
 * varsayılan bucket'ını kullanır; canlı projeye hiç istek göndermez.
 */
object StorageBuckets {
    private const val LIVE_APPLICATION_ID = "com.cotx.app"

    fun candidates(): List<String?> =
        if (BuildConfig.APPLICATION_ID == LIVE_APPLICATION_ID) {
            listOf(
                "gs://cotx-c167c.appspot.com",
                "gs://cotx-c167c.firebasestorage.app",
                null // varsayılan
            )
        } else {
            listOf(null) // test projesinin varsayılan bucket'ı
        }
}
