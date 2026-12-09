package com.cotx.app.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cotx.app.MainActivity
import com.cotx.app.R
import com.cotx.app.util.NotificationHelper

/** Alarm çalınca ders hatırlatma bildirimini gösterir; dokununca Derslerim açılır */
class LessonReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val lessonId = intent.getStringExtra(LessonReminders.EXTRA_LESSON_ID) ?: return
        if (!LessonReminders.isStillScheduled(context, lessonId)) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        LessonReminders.createChannel(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_LESSONS, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context, lessonId.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, LessonReminders.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(intent.getStringExtra(LessonReminders.EXTRA_TITLE))
            .setContentText(intent.getStringExtra(LessonReminders.EXTRA_TEXT))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        runCatching { manager.notify(("lesson_reminder_$lessonId").hashCode(), notification) }
    }
}

/** Telefon yeniden başlayınca ya da uygulama güncellenince alarmları yeniden kurar */
class LessonReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> LessonReminders.reschedule(context)
        }
    }
}
