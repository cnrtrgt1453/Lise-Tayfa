package com.cotx.app.ui.screens.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.ui.screens.lesson.CenteredInfo
import com.cotx.app.ui.screens.lesson.LessonTag
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.LessonStats
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Haftalık takvim (v2 Aşama 5): pazartesiden pazara günlere göre dersler.
 * Öğretmen ve öğrenci için ortak; ret/iptal edilen dersler gösterilmez.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyCalendarScreen(
    viewer: User,
    onOpenLessons: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val (lessons, isLoading, error) = rememberLessons(viewer)
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    val now = remember(lessons) { Date() }
    val start = remember(weekOffset) { LessonStats.weekStart(Date(), weekOffset) }
    val end = remember(start) { LessonStats.addDays(start, 7) }
    val weekLessons = remember(lessons, start) {
        lessons.filter { LessonStats.isOnCalendar(it) && LessonStats.inRange(it, start, end) }.sortedBy { it.startAt }
    }
    val title = remember(start) {
        val last = LessonStats.addDays(start, 6)
        SimpleDateFormat("d MMM", TR).format(start) + " – " + SimpleDateFormat("d MMM yyyy", TR).format(last)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Haftalık Takvim", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PeriodNavigator(
                title = title,
                isCurrent = weekOffset == 0,
                currentLabel = "Bu haftaya dön",
                onPrev = { weekOffset-- },
                onNext = { weekOffset++ },
                onReset = { weekOffset = 0 }
            )
            val active = weekLessons.filter { it.status != LessonConstants.LESSON_INVITED }
            if (!isLoading && error == null) Text(
                if (weekLessons.isEmpty()) "Bu hafta ders yok."
                else "${active.size} ders · ${LessonStats.hoursText(active.sumOf { it.durationMinutes })}" +
                    (weekLessons.size - active.size).let { if (it > 0) " · $it onay bekliyor" else "" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Box(Modifier.fillMaxSize()) {
                when {
                    isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                    error != null -> CenteredInfo(error)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(7) { dayIndex ->
                            val dayStart = LessonStats.addDays(start, dayIndex)
                            val dayEnd = LessonStats.addDays(start, dayIndex + 1)
                            val isToday = !now.before(dayStart) && now.before(dayEnd)
                            DaySection(
                                dayStart = dayStart,
                                isToday = isToday,
                                lessons = weekLessons.filter { LessonStats.inRange(it, dayStart, dayEnd) },
                                viewer = viewer,
                                now = now,
                                onClick = onOpenLessons
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySection(dayStart: Date, isToday: Boolean, lessons: List<Lesson>, viewer: User, now: Date, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                SimpleDateFormat("EEEE, d MMMM", TR).format(dayStart),
                fontWeight = FontWeight.Bold,
                color = if (isToday) PrimaryPurple else MaterialTheme.colorScheme.onSurface
            )
            if (isToday) {
                Spacer(Modifier.width(8.dp))
                LessonTag("Bugün")
            }
        }
        if (lessons.isEmpty()) {
            Text("Ders yok", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            lessons.forEach { CalendarLessonRow(it, viewer, now, onClick) }
        }
    }
}

@Composable
private fun CalendarLessonRow(lesson: Lesson, viewer: User, now: Date, onClick: () -> Unit) {
    val isTeacher = viewer.uid == lesson.teacherId
    val other = if (isTeacher) lesson.studentName else lesson.teacherName
    val start = lesson.startAt ?: return
    val ended = lesson.endAt?.after(now) == false
    val color = when {
        lesson.status == LessonConstants.LESSON_INVITED -> SecondaryOrange
        lesson.status == LessonConstants.LESSON_DONE -> AccentTeal
        ended -> Color.Gray
        else -> PrimaryPurple
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.width(56.dp)) {
            Text(SimpleDateFormat("HH:mm", TR).format(start), fontWeight = FontWeight.Bold)
            Text(
                SimpleDateFormat("HH:mm", TR).format(lesson.endAt!!),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(Modifier.weight(1f)) {
            Text(lesson.subject, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(other, LessonConstants.modeLabel(lesson.lessonMode)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when (lesson.status) {
            LessonConstants.LESSON_INVITED -> LessonTag("Onay bekliyor", SecondaryOrange)
            LessonConstants.LESSON_DONE -> LessonTag("Yapıldı", AccentTeal)
        }
    }
}
