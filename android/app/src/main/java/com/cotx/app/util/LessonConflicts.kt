package com.cotx.app.util

import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Yeni ya da kabul edilecek ders zamanının kullanıcının diğer dersleriyle ilişkisi.
 * Saf fonksiyonlar; yalnızca istemcide denetlenir (kurallarda karşılığı yok).
 *
 * Hesaba katılan dersler: bekleyen (davet) ya da kabul edilmiş, henüz bitmemiş dersler.
 * İptal edilen, reddedilen ve "yapıldı" işaretlenen dersler ile [excludeId] (düzenlenen ders) atlanır.
 */
object LessonConflicts {

    /** Denetlenecek zaman aralığı */
    data class Slot(val startAt: Date, val durationMinutes: Int) {
        val endAt: Date get() = Date(startAt.time + durationMinutes * 60_000L)
    }

    data class Result(
        /** Aynı güne denk gelen ama saati çakışmayan dersler (uyarı; kullanıcı devam edebilir) */
        val sameDay: List<Lesson>,
        /** Saat aralığı üst üste binen dersler (engel) */
        val conflicts: List<Lesson>
    ) {
        val hasConflict get() = conflicts.isNotEmpty()
        val hasSameDay get() = sameDay.isNotEmpty()
        val isClear get() = !hasConflict && !hasSameDay
    }

    /** Takvimde hâlâ yer tutan dersler: bekleyen ya da kabul edilmiş ve bitmemiş */
    fun isActive(l: Lesson, now: Date = Date()): Boolean =
        (l.status == LessonConstants.LESSON_INVITED || l.status == LessonConstants.LESSON_ACCEPTED) &&
            (l.endAt?.after(now) ?: false)

    fun overlaps(a: Slot, l: Lesson): Boolean {
        val s = l.startAt ?: return false
        val e = l.endAt ?: return false
        return a.startAt.before(e) && s.before(a.endAt)
    }

    fun sameDay(a: Date, b: Date): Boolean {
        val ca = Calendar.getInstance().apply { time = a }
        val cb = Calendar.getInstance().apply { time = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * [slots] (ör. haftalık tekrarın her haftası) için [lessons] içinde çakışan ve aynı güne düşen dersleri bulur.
     * Bir ders hem çakışıyor hem aynı gündeyse yalnızca çakışanlarda yer alır.
     */
    fun check(lessons: List<Lesson>, slots: List<Slot>, excludeId: String? = null, now: Date = Date()): Result {
        val active = lessons.filter { isActive(it, now) && (excludeId.isNullOrEmpty() || it.id != excludeId) }
        val conflicts = active.filter { l -> slots.any { overlaps(it, l) } }
        val sameDay = active.filter { l ->
            l !in conflicts && slots.any { s -> l.startAt?.let { sameDay(it, s.startAt) } ?: false }
        }
        return Result(sameDay.sortedBy { it.startAt }, conflicts.sortedBy { it.startAt })
    }

    // ---------------- Metinler ----------------

    private val tr = Locale("tr", "TR")

    private fun time(d: Date) = SimpleDateFormat("HH:mm", tr).format(d)
    private fun day(d: Date) = SimpleDateFormat("d MMMM EEEE", tr).format(d)

    /** "18:00" → "18:00'de", "09:30" → "09:30'da" (son okunan sayıya göre bulunma eki) */
    fun timeWithLocative(d: Date): String {
        val c = Calendar.getInstance().apply { time = d }
        val h = c.get(Calendar.HOUR_OF_DAY)
        val m = c.get(Calendar.MINUTE)
        return "${time(d)}'${locative(if (m != 0) m else h)}"
    }

    private fun locative(n: Int): String {
        if (n == 0) return "da" // sıfır
        return when (n % 10) {
            1, 2, 7, 8 -> "de"   // bir, iki, yedi, sekiz
            3, 4, 5 -> "te"      // üç, dört, beş
            6, 9 -> "da"         // altı, dokuz
            else -> when (n / 10 % 10) { // on, yirmi, otuz, kırk, elli
                1, 3 -> "da"
                2, 5 -> "de"
                4 -> "ta"
                else -> "da"
            }
        }
    }

    /** Dersin karşı tarafının adı: öğretmene öğrenci, öğrenciye öğretmen */
    private fun otherName(l: Lesson, viewerIsTeacher: Boolean) =
        (if (viewerIsTeacher) l.studentName else l.teacherName).trim()

    private fun lessonPhrase(l: Lesson, viewerIsTeacher: Boolean): String {
        val who = otherName(l, viewerIsTeacher)
        val pending = if (l.status == LessonConstants.LESSON_INVITED) " (onay bekliyor)" else ""
        return (if (who.isNotEmpty()) "$who ile " else "") + "${l.subject} dersin var$pending"
    }

    /**
     * Uyarı satırları, ör. "Aynı gün saat 18:00'de Matematik dersin var."
     * [multiDay] (haftalık tekrar) ise "Aynı gün" yerine dersin tarihi yazılır.
     */
    fun sameDayLines(lessons: List<Lesson>, viewerIsTeacher: Boolean, multiDay: Boolean): List<String> =
        lessons.mapNotNull { l ->
            val s = l.startAt ?: return@mapNotNull null
            val prefix = if (multiDay) "${day(s)} saat" else "Aynı gün saat"
            "$prefix ${timeWithLocative(s)} ${lessonPhrase(l, viewerIsTeacher)}."
        }

    /** Engel satırları, ör. "16 Aralık Çarşamba 18:00–19:00 · Ayşe ile Matematik" */
    fun conflictLines(lessons: List<Lesson>, viewerIsTeacher: Boolean): List<String> =
        lessons.mapNotNull { l ->
            val s = l.startAt ?: return@mapNotNull null
            val who = otherName(l, viewerIsTeacher)
            val pending = if (l.status == LessonConstants.LESSON_INVITED) " (onay bekliyor)" else ""
            "${day(s)} ${time(s)}–${time(l.endAt!!)} · " + (if (who.isNotEmpty()) "$who ile " else "") + l.subject + pending
        }
}
