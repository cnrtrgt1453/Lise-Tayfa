package com.cotx.app.util

import android.content.Context
import com.cotx.app.BuildConfig

/**
 * Giriş/kayıt hatalarının kullanıcıya nasıl gösterileceğini belirler.
 *
 * - Debug derleme: ham hata mesajı + ayrıntılı `DebugErrorDialog` (stack trace, imza bilgisi).
 * - Release derleme: yalnızca sade, teknik ayrıntı içermeyen bir mesaj. Ham hata ve
 *   imza parmak izleri kullanıcıya gösterilmez.
 */
object AuthErrorReporting {

    const val GENERIC_GOOGLE_LOGIN_ERROR = "Google ile giriş yapılamadı. Lütfen daha sonra tekrar deneyin."
    const val GENERIC_GOOGLE_REGISTER_ERROR = "Google ile kaydolunamadı. Lütfen daha sonra tekrar deneyin."

    /** Ayrıntılı hata penceresi için bilgi; release derlemede her zaman `null`. */
    fun debugInfoOrNull(error: Throwable, context: Context?): DebugErrorInfo? =
        if (BuildConfig.DEBUG) DebugErrorInfo.from(error, context) else null

    /** Kullanıcıya gösterilecek mesaj; release derlemede ham hata metni yerine [fallback]. */
    fun userMessage(error: Throwable, fallback: String): String =
        if (BuildConfig.DEBUG) error.message ?: error.localizedMessage ?: fallback else fallback
}
