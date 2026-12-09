package com.cotx.app.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import org.json.JSONArray
import org.json.JSONObject

/**
 * Dersten 15 dakika önce yerel hatırlatma (v2 Aşama 6). Sunucu yok (Cloud Functions/Blaze kullanılmıyor):
 * uygulama kabul edilmiş dersleri her gördüğünde AlarmManager alarmlarını yeniden kurar.
 * Alarmlar telefon yeniden başlayınca silinir; [LessonReminderBootReceiver] kayıtlı listeden tekrar kurar.
 *
 * Tam zamanlı (exact) alarm izni istenmez: Android 12+ cihazlarda alarm, telefon uykudaysa
 * birkaç dakika gecikebilir. Bu yüzden hatırlatma 15 dakika önceye kurulur.
 */
object LessonReminders {
    const val CHANNEL_ID = "lesson_reminders"
    const val LEAD_MINUTES = 15
    private const val LEAD_MS = LEAD_MINUTES * 60_000L
    private const val HORIZON_MS = 30L * 24 * 60 * 60 * 1000 // 30 gün ileriye kadar
    private const val MAX_ITEMS = 60
    private const val PREFS = "lesson_reminders"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ITEMS = "items"
    private const val KEY_UID = "uid"

    const val EXTRA_LESSON_ID = "lesson_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_TEXT = "text"

    data class Item(val id: String, val startAt: Long, val subject: String, val otherName: String)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context) = prefs(ctx).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) reschedule(ctx) else cancelScheduledAlarms(ctx)
    }

    /**
     * Kullanıcının güncel ders listesine göre alarmları kurar; artık geçerli olmayanları (iptal, ret,
     * zamanı değişen) kaldırır. [viewerUid] dersin hangi tarafında olduğunu belirler.
     */
    fun sync(ctx: Context, viewerUid: String, lessons: List<Lesson>) {
        val now = System.currentTimeMillis()
        val items = lessons
            .filter { it.status == LessonConstants.LESSON_ACCEPTED }
            .mapNotNull { l ->
                val start = l.startAt?.time ?: return@mapNotNull null
                if (start - LEAD_MS <= now || start > now + HORIZON_MS) return@mapNotNull null
                val other = if (l.teacherId == viewerUid) l.studentName else l.teacherName
                Item(l.id, start, l.subject, other)
            }
            .sortedBy { it.startAt }
            .take(MAX_ITEMS)

        val old = loadItems(ctx)
        val newIds = items.map { it.id }.toSet()
        old.filter { it.id !in newIds }.forEach { cancel(ctx, it.id) }
        saveItems(ctx, viewerUid, items)
        if (isEnabled(ctx)) items.forEach { schedule(ctx, it) }
    }

    /** Kayıtlı listeden alarmları yeniden kurar (yeniden başlatma, uygulama güncellemesi, açma) */
    fun reschedule(ctx: Context) {
        if (!isEnabled(ctx)) return
        val now = System.currentTimeMillis()
        loadItems(ctx).filter { it.startAt - LEAD_MS > now }.forEach { schedule(ctx, it) }
    }

    /** Çıkışta: alarmları ve kayıtlı listeyi temizler */
    fun clear(ctx: Context) {
        cancelScheduledAlarms(ctx)
        prefs(ctx).edit().remove(KEY_ITEMS).remove(KEY_UID).apply()
    }

    /** Alıcı, ders hâlâ listede mi diye bakar (iptal edilmiş dersin alarmı kaçmışsa bildirim gösterilmez) */
    fun isStillScheduled(ctx: Context, lessonId: String) =
        isEnabled(ctx) && loadItems(ctx).any { it.id == lessonId }

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Ders hatırlatıcısı", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Özel dersten $LEAD_MINUTES dakika önce hatırlatma"
                enableVibration(true)
            }
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.createNotificationChannel(channel)
        }
    }

    private fun cancelScheduledAlarms(ctx: Context) {
        loadItems(ctx).forEach { cancel(ctx, it.id) }
    }

    private fun schedule(ctx: Context, item: Item) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = item.startAt - LEAD_MS
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale("tr", "TR")).format(java.util.Date(item.startAt))
        val pi = pendingIntent(ctx, item.id, Intent(ctx, LessonReminderReceiver::class.java).apply {
            putExtra(EXTRA_LESSON_ID, item.id)
            putExtra(EXTRA_TITLE, "Dersin $LEAD_MINUTES dakika sonra başlıyor ⏰")
            putExtra(EXTRA_TEXT, listOf(item.subject, item.otherName, time).filter { it.isNotBlank() }.joinToString(" · "))
        })
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    private fun cancel(ctx: Context, lessonId: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(pendingIntent(ctx, lessonId, Intent(ctx, LessonReminderReceiver::class.java)))
    }

    private fun pendingIntent(ctx: Context, lessonId: String, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            ctx.applicationContext,
            ("lesson_reminder_$lessonId").hashCode(),
            intent.setAction("com.cotx.app.LESSON_REMINDER"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun loadItems(ctx: Context): List<Item> = runCatching {
        val arr = JSONArray(prefs(ctx).getString(KEY_ITEMS, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Item(o.getString("id"), o.getLong("startAt"), o.optString("subject"), o.optString("otherName"))
        }
    }.getOrDefault(emptyList())

    private fun saveItems(ctx: Context, uid: String, items: List<Item>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("startAt", it.startAt).put("subject", it.subject).put("otherName", it.otherName))
        }
        prefs(ctx).edit().putString(KEY_ITEMS, arr.toString()).putString(KEY_UID, uid).apply()
    }
}
