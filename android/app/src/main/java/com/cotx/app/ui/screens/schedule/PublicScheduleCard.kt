package com.cotx.app.ui.screens.schedule

import com.cotx.app.ui.theme.readableText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.util.LessonStats
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/**
 * Öğretmen profilinde, takvimini herkese açan öğretmenin önümüzdeki 7 gündeki dolu saatleri (v2 Aşama 5).
 * Yalnızca saat aralıkları görünür; öğrenci ve ders bilgisi teacher_calendars belgesinde hiç tutulmaz.
 */
@Composable
fun PublicScheduleCard(teacherId: String) {
    val repository = remember { ScheduleRepository() }
    var slots by remember(teacherId) { mutableStateOf<List<ScheduleRepository.BusySlot>?>(null) }
    var failed by remember(teacherId) { mutableStateOf(false) }
    LaunchedEffect(teacherId) {
        repository.getPublicBusySlots(teacherId)
            .onSuccess { slots = it }
            .onFailure { failed = true }
    }

    val today = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AccentTeal.copy(alpha = 0.08f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = AccentTeal)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Ders Takvimi · önümüzdeki 7 gün",
                    style = MaterialTheme.typography.titleSmall.copy(color = readableText(AccentTeal), fontWeight = FontWeight.Bold)
                )
            }
            val list = slots
            when {
                failed -> Text("Takvim şu an görüntülenemiyor.", style = MaterialTheme.typography.bodySmall)
                list == null -> LinearProgressIndicator(color = AccentTeal, modifier = Modifier.fillMaxWidth())
                else -> {
                    Text(
                        "Dolu saatler gösterilir; uygun bir saat için öğretmene mesaj at.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    (0 until 7).forEach { i ->
                        val dayStart = LessonStats.addDays(today, i)
                        val dayEnd = LessonStats.addDays(today, i + 1)
                        val daySlots = list.filter { !it.startAt.before(dayStart) && it.startAt.before(dayEnd) }
                        DayLine(dayStart, i == 0, daySlots)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayLine(day: Date, isToday: Boolean, slots: List<ScheduleRepository.BusySlot>) {
    val hm = SimpleDateFormat("HH:mm", TR)
    Row(Modifier.fillMaxWidth()) {
        Text(
            if (isToday) "Bugün" else SimpleDateFormat("EEE d MMM", TR).format(day),
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(96.dp)
        )
        Text(
            if (slots.isEmpty()) "Boş"
            else "Dolu: " + slots.joinToString(", ") { hm.format(it.startAt) + "–" + hm.format(it.endAt) },
            style = MaterialTheme.typography.bodyMedium,
            color = if (slots.isEmpty()) AccentTeal else MaterialTheme.colorScheme.onSurface
        )
    }
}
