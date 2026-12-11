package com.cotx.app.util

import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import java.util.Calendar
import java.util.Date

/**
 * Ders listesinden takvim ve kazanç hesapları (v2 Aşama 5). Hepsi cihazda, saf fonksiyonlar.
 * Kazanç = "yapıldı" işaretlenmiş derslerin ücret toplamı (ayı dersin başlangıç tarihi belirler).
 */
object LessonStats {

    /** Takvimde yer kaplayan dersler: bekleyen, kabul edilmiş ve yapılmış (ret/iptal hariç) */
    fun isOnCalendar(l: Lesson) = l.status in setOf(
        LessonConstants.LESSON_INVITED, LessonConstants.LESSON_ACCEPTED, LessonConstants.LESSON_DONE
    )

    /** Verilen tarihin haftasının pazartesi 00:00'ı; [offset] hafta kaydırılmış */
    fun weekStart(base: Date = Date(), offset: Int = 0): Date = Calendar.getInstance().apply {
        time = base
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        val diff = (get(Calendar.DAY_OF_WEEK) + 5) % 7 // pazartesi = 0
        add(Calendar.DAY_OF_MONTH, -diff)
        add(Calendar.WEEK_OF_YEAR, offset)
    }.time

    fun addDays(date: Date, days: Int): Date = Calendar.getInstance().apply {
        time = date; add(Calendar.DAY_OF_MONTH, days)
    }.time

    /** [offset] ay kaydırılmış ayın başı (dahil) ve sonraki ayın başı (hariç) */
    fun monthRange(base: Date = Date(), offset: Int = 0): Pair<Date, Date> {
        val start = Calendar.getInstance().apply {
            time = base
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, offset)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return start.time to end.time
    }

    fun inRange(l: Lesson, from: Date, to: Date): Boolean {
        val s = l.startAt ?: return false
        return !s.before(from) && s.before(to)
    }

    data class MonthSummary(
        val earned: Int,            // yapıldı işaretli derslerin toplamı
        val doneCount: Int,
        val doneMinutes: Int,
        val unmarkedCount: Int,     // bitmiş ama işaretlenmemiş (kabul edilmiş) dersler
        val unmarkedFee: Int,
        val plannedCount: Int,      // henüz başlamamış, kabul edilmiş dersler
        val plannedFee: Int,
        val byStudent: List<StudentEarning>
    )

    data class StudentEarning(val studentId: String, val studentName: String, val count: Int, val fee: Int)

    fun monthSummary(lessons: List<Lesson>, from: Date, to: Date, now: Date = Date()): MonthSummary {
        val month = lessons.filter { inRange(it, from, to) }
        val done = month.filter { it.status == LessonConstants.LESSON_DONE }
        val accepted = month.filter { it.status == LessonConstants.LESSON_ACCEPTED }
        val unmarked = accepted.filter { it.endAt?.after(now) == false }
        val planned = accepted - unmarked.toSet()
        val byStudent = done.groupBy { it.studentKey }.map { (id, list) ->
            StudentEarning(id, list.first().studentName, list.size, list.sumOf { it.fee })
        }.sortedByDescending { it.fee }
        return MonthSummary(
            earned = done.sumOf { it.fee },
            doneCount = done.size,
            doneMinutes = done.sumOf { it.durationMinutes },
            unmarkedCount = unmarked.size,
            unmarkedFee = unmarked.sumOf { it.fee },
            plannedCount = planned.size,
            plannedFee = planned.sumOf { it.fee },
            byStudent = byStudent
        )
    }

    /** Son [months] ayın kazancı, eskiden yeniye: (ayın başı, tutar) */
    fun monthlyHistory(lessons: List<Lesson>, months: Int = 6, now: Date = Date()): List<Pair<Date, Int>> =
        (-(months - 1)..0).map { offset ->
            val (from, to) = monthRange(now, offset)
            from to lessons.filter { it.status == LessonConstants.LESSON_DONE && inRange(it, from, to) }.sumOf { it.fee }
        }

    fun hoursText(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m dk"
            m == 0 -> "$h saat"
            else -> "$h saat $m dk"
        }
    }

    fun formatMoney(amount: Int): String =
        String.format(java.util.Locale("tr", "TR"), "%,d ₺", amount)
}
