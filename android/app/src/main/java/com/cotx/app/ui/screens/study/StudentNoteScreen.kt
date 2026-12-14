package com.cotx.app.ui.screens.study

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.StudyLog
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.StudyLogRepository
import com.cotx.app.ui.components.CotxBottomBar
import com.cotx.app.ui.components.CotxBottomTab
import com.cotx.app.ui.screens.teacher.QuickAction
import com.cotx.app.ui.screens.teacher.QuickActionTile
import com.cotx.app.ui.screens.teacher.SummaryTile
import com.cotx.app.ui.screens.teacher.relativeDay
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.readableText
import com.cotx.app.util.LessonStats
import com.cotx.app.util.StudyStats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TR = Locale("tr", "TR")

/**
 * Öğrencinin "Not" ekranı (öğretmen Paneli'nin öğrenci karşılığı): sıradaki özel ders, bekleyen davetler,
 * bu haftanın ders ve soru çözüm özeti ile Derslerim, haftalık takvim, soru çözüm takibi ve
 * öğretmen bulma ekranlarına geçişler tek yerde.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentNoteScreen(
    user: User,
    unreadNotificationCount: Int,
    unreadMessageCount: Int,
    onTabSelected: (CotxBottomTab) -> Unit,
    onOpenMyLessons: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenStudyLog: () -> Unit,
    onFindTeacher: () -> Unit,
    onCreateRequest: () -> Unit
) {
    val (lessons, lessonsLoading, lessonsError) = com.cotx.app.ui.screens.schedule.rememberLessons(user)
    val (logs, logsLoading, logsError) = rememberStudyLogs(user)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            SimpleDateFormat("EEEE, d MMMM", TR).format(Date()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Merhaba, ${user.displayName.substringBefore(' ').ifEmpty { "öğrenci" }}",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        },
        bottomBar = {
            CotxBottomBar(
                currentTab = CotxBottomTab.NOTE,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onTabSelected = onTabSelected
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val now = remember(lessons) { Date() }
            val weekStart = remember { LessonStats.weekStart() }
            val weekEnd = remember(weekStart) { LessonStats.addDays(weekStart, 7) }
            val pending = lessons.filter {
                it.status == LessonConstants.LESSON_INVITED && (it.endAt?.after(now) ?: false)
            }
            val next = lessons
                .filter { it.status == LessonConstants.LESSON_ACCEPTED && (it.endAt?.after(now) ?: false) }
                .minByOrNull { it.startAt ?: Date(Long.MAX_VALUE) }
            val weekLessons = lessons.count {
                it.status in listOf(LessonConstants.LESSON_ACCEPTED, LessonConstants.LESSON_DONE) &&
                    LessonStats.inRange(it, weekStart, weekEnd)
            }

            val today = remember { StudyStats.range(StudyStats.Period.DAY, Date(), 0) }
            val week = remember { StudyStats.range(StudyStats.Period.WEEK, Date(), 0) }
            val todayTotals = remember(logs) { StudyStats.totals(logs.filter { StudyStats.inRange(it, today.first, today.second) }) }
            val weekTotals = remember(logs) { StudyStats.totals(logs.filter { StudyStats.inRange(it, week.first, week.second) }) }

            if (lessonsLoading) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryPurple)
                }
            } else {
                StudentNextLessonCard(next, now, lessonsError != null, onOpenMyLessons, onFindTeacher)
            }

            if (!lessonsLoading && pending.isNotEmpty()) {
                PendingInvitesCard(pending.size, onOpenMyLessons)
            }

            fun lessonValue(text: String) = if (lessonsLoading) "…" else if (lessonsError != null) "–" else text
            fun logValue(text: String) = if (logsLoading) "…" else if (logsError != null) "–" else text
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryTile("Bu hafta", lessonValue("$weekLessons ders"), Modifier.weight(1f), onOpenCalendar)
                SummaryTile("Bugün", logValue("${todayTotals.solved} soru"), Modifier.weight(1f), onOpenStudyLog)
                SummaryTile("Bu hafta", logValue("${weekTotals.solved} soru"), Modifier.weight(1f), onOpenStudyLog)
            }

            StudyCard(weekTotals, logsLoading, logsError != null, onOpenStudyLog)

            Text("Hızlı geçiş", style = MaterialTheme.typography.titleMedium)
            val actions = listOf(
                QuickAction(Icons.Outlined.EventAvailable, "Derslerim", onOpenMyLessons),
                QuickAction(Icons.Outlined.CalendarMonth, "Haftalık takvim", onOpenCalendar),
                QuickAction(Icons.Outlined.EditNote, "Soru çözüm takibi", onOpenStudyLog),
                QuickAction(Icons.Outlined.PersonSearch, "Öğretmen bul", onFindTeacher),
                QuickAction(Icons.Outlined.PostAdd, "Ders talebi aç", onCreateRequest)
            )
            actions.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { QuickActionTile(it, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            com.cotx.app.ui.screens.lesson.ReminderToggleRow()
        }
    }
}

/** Soru çözüm kayıtlarını yükler; ekrana geri dönülünce (ör. kayıt ekledikten sonra) tazeler */
@Composable
private fun rememberStudyLogs(user: User): Triple<List<StudyLog>, Boolean, String?> {
    val repository = remember { StudyLogRepository() }
    var logs by remember { mutableStateOf<List<StudyLog>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var first = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (first) first = false else reloadKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(user.uid, reloadKey) {
        error = null
        repository.getLogs(user.uid)
            .onSuccess { logs = it }
            .onFailure { error = "Kayıtlar yüklenemedi." }
        isLoading = false
    }
    return Triple(logs, isLoading, error)
}

/** Sıradaki özel dersi öne çıkaran mor kart; ders yoksa öğretmen bulmaya yönlendirir */
@Composable
private fun StudentNextLessonCard(next: Lesson?, now: Date, failed: Boolean, onOpenMyLessons: () -> Unit, onFindTeacher: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PrimaryPurple, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val start = next?.startAt
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SIRADAKİ DERSİN",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.weight(1f)
                )
                if (start != null) {
                    Text(
                        relativeDay(start, now),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (next != null && start != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                    ) {
                        Text(SimpleDateFormat("EEE", TR).format(start).uppercase(TR), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PrimaryPurple)
                        Text(SimpleDateFormat("d", TR).format(start), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = PrimaryPurple)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${next.subject} · ${next.teacherName.ifEmpty { "Öğretmen" }}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val end = next.endAt
                        val time = SimpleDateFormat("HH:mm", TR).format(start) + (end?.let { "–" + SimpleDateFormat("HH:mm", TR).format(it) } ?: "")
                        Text(
                            "$time · ${LessonConstants.modeLabel(next.lessonMode)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
                Button(
                    onClick = onOpenMyLessons,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PrimaryPurple),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Tüm derslerim", fontWeight = FontWeight.Bold) }
            } else {
                Text(
                    if (failed) "Derslerin yüklenemedi. Bağlantını kontrol et."
                    else "Planlanmış özel dersin yok. Öğretmen bul ya da ders talebi aç; öğretmenin ders planladığında burada görünür.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onFindTeacher,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Öğretmen bul", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onOpenMyLessons,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Derslerim") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PendingInvitesCard(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SecondaryOrange.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface)
            ) {
                Icon(Icons.Outlined.MailOutline, contentDescription = null, tint = readableText(SecondaryOrange), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("$count ders daveti yanıt bekliyor", fontWeight = FontWeight.Bold, color = readableText(SecondaryOrange))
                Text(
                    "Kabul et ya da katılamıyorsan nedenini yazarak reddet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = readableText(SecondaryOrange))
        }
    }
}

/** Bu haftanın soru çözüm özeti */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyCard(week: StudyStats.Totals, loading: Boolean, failed: Boolean, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EditNote, contentDescription = null, tint = PrimaryPurple)
                Spacer(Modifier.width(8.dp))
                Text("Soru çözümü · bu hafta", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                loading -> Text("Yükleniyor…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                failed -> Text("Kayıtların yüklenemedi. Bağlantını kontrol et.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                week.entries == 0 -> Text(
                    "Bu hafta henüz kayıt yok. Çözdüğün soruları kaydet, ilerlemeni gün gün takip et.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    StudyStat("Çözülen", "${week.solved}", PrimaryPurple)
                    StudyStat("Doğru", "${week.correct}", AccentTeal)
                    StudyStat("Yanlış", "${week.wrong}", SecondaryOrange)
                    StudyStat("Başarı", week.accuracy?.let { "%$it" } ?: "–", PrimaryPurple)
                    StudyStat("Gün", "${week.activeDays}", PrimaryPurple)
                }
            }
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Soru çözüm takibini aç", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun StudyStat(label: String, value: String, color: Color) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = readableText(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
