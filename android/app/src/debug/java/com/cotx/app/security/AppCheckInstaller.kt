package com.cotx.app.security

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug derlemesi: Play Integrity yerine debug token kullanır.
 * İlk çalıştırmada Logcat'te "DebugAppCheckProvider" etiketiyle bir token basılır;
 * bu token Firebase Console > App Check > Apps > (uygulama) > Manage debug tokens
 * bölümüne eklenmelidir. Bu kod release APK/AAB'ye girmez.
 */
object AppCheckInstaller {
    fun install() {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    }
}
