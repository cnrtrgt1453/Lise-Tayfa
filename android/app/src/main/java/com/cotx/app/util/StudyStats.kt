package com.cotx.app.util

import com.cotx.app.data.model.StudyLog
import java.util.Calendar
import java.util.Date

/** Soru çözüm takibi hesapları: dönem aralıkları, toplamlar ve ders dağılımı */
object StudyStats {
    enum class Period(val label: String) { DAY("Gün"), WEEK("Hafta"), MONTH("Ay") }

    data class Totals(
        val solved: Int = 0,
        val correct: Int = 0,
        val wrong: Int = 0,
        /** Doğru/yanlış girilen kayıtlardaki soru sayısı (başarı oranı bunlardan hesaplanır) */
        val gradedSolved: Int = 0,
        val entries: Int = 0,
        val activeDays: Int = 0
    ) {
        val blank: Int get() = (gradedSolved - correct - wrong).coerceAtLeast(0)
        /** Doğru / (doğru + yanlış + boş), yalnızca doğru/yanlış girilen kayıtlarda; veri yoksa null */
        val accuracy: Int? get() = if (gradedSolved == 0) null else (correct * 100 / gradedSolved)
    }

    data class SubjectShare(val subject: String, val totals: Totals)

    private fun calendar(date: Date): Calendar = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        time = date
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    /** [now] içeren dönemden [offset] kadar ötedeki dönemin [başlangıç, bitiş) aralığı */
    fun range(period: Period, now: Date, offset: Int): Pair<Date, Date> {
        val c = calendar(now)
        val field = when (period) {
            Period.DAY -> Calendar.DAY_OF_MONTH
            Period.WEEK -> { c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); if (c.time.after(now)) c.add(Calendar.WEEK_OF_YEAR, -1); Calendar.WEEK_OF_YEAR }
            Period.MONTH -> { c.set(Calendar.DAY_OF_MONTH, 1); Calendar.MONTH }
        }
        c.add(field, offset)
        val start = c.time
        c.add(field, 1)
        return start to c.time
    }

    fun inRange(log: StudyLog, start: Date, end: Date): Boolean = !log.date.before(start) && log.date.before(end)

    fun totals(logs: List<StudyLog>): Totals {
        var solved = 0; var correct = 0; var wrong = 0; var graded = 0
        logs.forEach { l ->
            solved += l.solved
            if (l.correct != null || l.wrong != null) {
                correct += l.correct ?: 0
                wrong += l.wrong ?: 0
                graded += l.solved
            }
        }
        val days = logs.map { calendar(it.date).timeInMillis }.distinct().size
        return Totals(solved, correct, wrong, graded, logs.size, days)
    }

    /** Ders bazında toplamlar, çok çözülenden aza */
    fun bySubject(logs: List<StudyLog>): List<SubjectShare> =
        logs.groupBy { it.subject }
            .map { (subject, list) -> SubjectShare(subject, totals(list)) }
            .sortedWith(compareByDescending<SubjectShare> { it.totals.solved }.thenBy { it.subject })

    /** Son [count] günün (bugün dahil) günlük soru toplamları, eskiden yeniye */
    fun dailyHistory(logs: List<StudyLog>, count: Int, now: Date): List<Pair<Date, Int>> {
        val byDay = logs.groupBy { calendar(it.date).timeInMillis }.mapValues { (_, l) -> l.sumOf { it.solved } }
        val c = calendar(now)
        c.add(Calendar.DAY_OF_MONTH, -(count - 1))
        return (0 until count).map {
            val day = c.time
            c.add(Calendar.DAY_OF_MONTH, 1)
            day to (byDay[day.time] ?: 0)
        }
    }
}
