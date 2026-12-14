package com.cotx.app.ui.screens.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.util.LessonStats
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Haftalık takvim (v2 Aşama 5): pazartesiden pazara günlere göre dersler.
 * Öğretmen ve öğrenci için ortak; ret/iptal edilen dersler gösterilmez.
 * Her gün açılıp kapanan bir karttır: kapalıyken ders sayısı ve saatler özetlenir.
 * Başta bugün (başka haftada ilk dersli gün) açıktır; üst çubuktan hepsi açılıp kapatılabilir.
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
    // Açık günlerin dizinleri (0 = pazartesi). null: kullanıcı henüz dokunmadı, varsayılan kullanılır.
    // Hafta değişince sıfırlanır; ekran döndürmede korunur.
    var expandedSaved by rememberSaveable(weekOffset) { mutableStateOf<String?>(null) }
    val defaultExpanded = remember(weekLessons, start, now) {
        val todayIndex = (0 until 7).firstOrNull { i ->
            !now.before(LessonStats.addDays(start, i)) && now.before(LessonStats.addDays(start, i + 1))
        }
        val firstWithLesson = (0 until 7).firstOrNull { i ->
            weekLessons.any { LessonStats.inRange(it, LessonStats.addDays(start, i), LessonStats.addDays(start, i + 1)) }
        }
        setOfNotNull(todayIndex ?: firstWithLesson)
    }
    val expanded: Set<Int> = expandedSaved?.split(',')?.mapNotNull { it.toIntOrNull() }?.toSet() ?: defaultExpanded
    fun setExpanded(set: Set<Int>) { expandedSaved = set.sorted().joinToString(",") }
    val allExpanded = expanded.size == 7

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
                },
                actions = {
                    IconButton(onClick = { setExpanded(if (allExpanded) emptySet() else (0 until 7).toSet()) }) {
                        Icon(
                            if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                            contentDescription = if (allExpanded) "Tümünü kapat" else "Tümünü aç"
                        )
                    }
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(7) { dayIndex ->
                            val dayStart = LessonStats.addDays(start, dayIndex)
                            val dayEnd = LessonStats.addDays(start, dayIndex + 1)
                            val isToday = !now.before(dayStart) && now.before(dayEnd)
                            DaySection(
                                dayStart = dayStart,
                                isToday = isToday,
                                expanded = dayIndex in expanded,
                                onToggle = { setExpanded(if (dayIndex in expanded) expanded - dayIndex else expanded + dayIndex) },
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

/** Açılıp kapanan gün kartı: başlıkta gün, ders sayısı ve (kapalıyken) saatler */
@Composable
private fun DaySection(
    dayStart: Date,
    isToday: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    lessons: List<Lesson>,
    viewer: User,
    now: Date,
    onClick: () -> Unit
) {
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, label = "dayArrow")
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = if (isToday) androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryPurple) else appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column(Modifier.weight(1f)) {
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
                val summary = when {
                    lessons.isEmpty() -> "Ders yok"
                    expanded -> "${lessons.size} ders"
                    else -> "${lessons.size} ders · " + lessons.mapNotNull { it.startAt }
                        .joinToString(", ") { SimpleDateFormat("HH:mm", TR).format(it) }
                }
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            if (lessons.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(PrimaryPurple.copy(alpha = 0.12f))
                ) {
                    Text("${lessons.size}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryPurple)
                }
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Kapat" else "Aç",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(arrow)
            )
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            ) {
                if (lessons.isEmpty()) {
                    Text(
                        "Bu gün için ders yok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                } else {
                    lessons.forEach { CalendarLessonRow(it, viewer, now, onClick) }
                }
            }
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
