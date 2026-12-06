package com.cotx.app

import android.app.Application
import com.cotx.app.security.AppCheckInstaller
import com.google.firebase.FirebaseApp

/**
 * Uygulama açılışında, herhangi bir Firebase isteğinden (Activity, FCM servisi vb.) önce
 * App Check'i kurar.
 */
class CotxApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        AppCheckInstaller.install()
    }
}
