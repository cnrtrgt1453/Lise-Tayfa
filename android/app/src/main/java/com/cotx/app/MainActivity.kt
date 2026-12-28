package com.cotx.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.ui.navigation.CotxNavGraph
import com.cotx.app.ui.navigation.Screen
import com.cotx.app.ui.theme.CotxTheme
import com.cotx.app.util.NotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : ComponentActivity() {

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Permission result handled
        }

    // Dokunulan bildirimin açacağı ekran ve dokunma zamanı (aynı ekran ikinci kez de açılabilsin diye)
    private var openRoute by mutableStateOf<String?>(null)
    private var openRouteRequest by mutableStateOf(0L)

    private fun readOpenRoute(intent: android.content.Intent?) {
        openRoute = notificationRoute(intent ?: return) ?: return
        openRouteRequest = System.currentTimeMillis()
    }

    /** Rota intent'ten hazır alınmaz, bilinen türlerden kurulur (bu Activity'yi başka uygulamalar da açabilir) */
    private fun notificationRoute(intent: android.content.Intent): String? {
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_LESSONS, false)) return Screen.MyLessons.route
        val questionId = intent.getStringExtra(NotificationHelper.EXTRA_QUESTION_ID).orEmpty()
        if (questionId.isNotEmpty()) return Screen.QuestionDetail.createRoute(android.net.Uri.encode(questionId))
        val type = intent.getStringExtra(NotificationHelper.EXTRA_NOTIFICATION_TYPE) ?: return null
        val senderId = intent.getStringExtra(NotificationHelper.EXTRA_SENDER_ID).orEmpty()
        return when {
            type in LessonConstants.SCHEDULE_NOTIFICATIONS -> Screen.MyLessons.route
            type == NotificationHelper.TYPE_DIRECT_MESSAGE && senderId.isNotEmpty() -> {
                val name = intent.getStringExtra(NotificationHelper.EXTRA_SENDER_NAME).orEmpty().ifEmpty { "Kullanıcı" }
                Screen.DirectMessage.createRoute(android.net.Uri.encode(senderId), android.net.Uri.encode(name))
            }
            else -> Screen.Notifications.route
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readOpenRoute(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) readOpenRoute(intent)

        // Create system notification channel
        NotificationHelper.createNotificationChannel(this)
        com.cotx.app.reminder.LessonReminders.createChannel(this)
        // Kayıtlı ders hatırlatmalarını yeniden kur (ör. uygulama zorla durdurulduysa)
        com.cotx.app.reminder.LessonReminders.reschedule(this)

        // Request POST_NOTIFICATIONS permission on Android 13+ (API 33+)
        checkAndRequestNotificationPermission()

        // Sync FCM device token with Firestore
        syncFcmToken()

        setContent {
            CotxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    CotxNavGraph(
                        navController = navController,
                        openRoute = openRoute,
                        openRouteRequest = openRouteRequest
                    )
                }
            }
        }
    }

    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun syncFcmToken() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                if (!currentUid.isNullOrEmpty() && !token.isNullOrEmpty()) {
                    com.cotx.app.data.repository.UserPrivateDataStore.saveFcmToken(
                        FirebaseFirestore.getInstance(), currentUid, token
                    )
                }
            }
        }
    }
}
