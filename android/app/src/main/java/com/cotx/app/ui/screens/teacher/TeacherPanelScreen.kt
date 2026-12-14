package com.cotx.app.ui.screens.teacher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.ui.components.CotxBottomBar
import com.cotx.app.ui.components.CotxBottomTab
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.readableText
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonStats
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TR = Locale("tr", "TR")

/**
 * Öğretmenin ana ekranı. Onaylı öğretmende önce sıradaki ders ve bekleyen işler, sonra özet ve hızlı işlemler;
 * öğretmen bilgileri Profil'de. Onay bekleyen öğretmende onay durumu ve öğretmen bilgileri gösterilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherPanelScreen(
    user: User,
    hasDocument: Boolean?,
    unreadNotificationCount: Int,
    unreadMessageCount: Int,
    onRefreshStatus: () -> Unit,
    onEditTeacherInfo: () -> Unit,
    onNavigateToExplore: () -> Unit,
    onNavigateToDMList: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onOpenLessonRequests: () -> Unit = {},
    onOpenMyListings: () -> Unit = {},
    onOpenMyLessons: () -> Unit = {},
    onOpenStudents: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenEarnings: () -> Unit = {},
    onScheduleLesson: () -> Unit = {}
) {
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
                            "Merhaba, ${user.displayName.substringBefore(' ').ifEmpty { "Hocam" }}",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (user.teacherVerified) VerifiedChip()
                    IconButton(onClick = onRefreshStatus) {
                        Icon(Icons.Default.Refresh, contentDescription = "Yenile")
                    }
                }
            )
        },
        bottomBar = {
            CotxBottomBar(
                currentTab = CotxBottomTab.HOME,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onTabSelected = { tab ->
                    when (tab) {
                        CotxBottomTab.EXPLORE -> onNavigateToExplore()
                        CotxBottomTab.HOME -> {}
                        CotxBottomTab.MESSAGES -> onNavigateToDMList()
                        CotxBottomTab.NOTIFICATIONS -> onNavigateToNotifications()
                        CotxBottomTab.NOTE -> {} // Not sekmesi alt menüden kendisi açılır
                        CotxBottomTab.PROFILE -> onNavigateToProfile()
                    }
                }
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
            if (user.teacherVerified) {
                VerifiedPanel(
                    user = user,
                    onOpenMyLessons = onOpenMyLessons,
                    onOpenCalendar = onOpenCalendar,
                    onOpenEarnings = onOpenEarnings,
                    onScheduleLesson = onScheduleLesson,
                    onOpenLessonRequests = onOpenLessonRequests,
                    onOpenMyListings = onOpenMyListings,
                    onOpenStudents = onOpenStudents
                )
            } else {
                VerificationCard(user = user, hasDocument = hasDocument, onEditTeacherInfo = onEditTeacherInfo)
                TeacherInfoCard(user, onEditTeacherInfo)
            }
        }
    }
}

@Composable
private fun VerifiedChip() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(AccentTeal.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Icon(Icons.Default.Verified, contentDescription = null, tint = readableText(AccentTeal), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Onaylı", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = readableText(AccentTeal))
    }
}

@Composable
private fun ColumnScope.VerifiedPanel(
    user: User,
    onOpenMyLessons: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenEarnings: () -> Unit,
    onScheduleLesson: () -> Unit,
    onOpenLessonRequests: () -> Unit,
    onOpenMyListings: () -> Unit,
    onOpenStudents: () -> Unit
) {
    val (lessons, isLoading, loadError) = com.cotx.app.ui.screens.schedule.rememberLessons(user)
    val failed = loadError != null
    val now = remember(lessons) { Date() }
    val weekStart = remember { LessonStats.weekStart() }
    val weekEnd = remember(weekStart) { LessonStats.addDays(weekStart, 7) }
    val month = remember { LessonStats.monthRange() }
    val summary = remember(lessons) { LessonStats.monthSummary(lessons, month.first, month.second, now) }
    val weekCount = lessons.count {
        it.status in listOf(LessonConstants.LESSON_ACCEPTED, LessonConstants.LESSON_DONE) && LessonStats.inRange(it, weekStart, weekEnd)
    }
    val pending = lessons.count { it.status == LessonConstants.LESSON_INVITED }
    // Saati geçmiş, "yapıldı" işaretlenmemiş dersler (Derslerim > Geçmiş ile aynı sayım)
    val unmarked = lessons.filter { it.status == LessonConstants.LESSON_ACCEPTED && (it.endAt?.let { e -> !e.after(now) } ?: false) }
    val next = lessons
        .filter { it.status == LessonConstants.LESSON_ACCEPTED && (it.endAt?.after(now) ?: false) }
        .minByOrNull { it.startAt ?: Date(Long.MAX_VALUE) }

    if (isLoading) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PrimaryPurple)
        }
    } else {
        NextLessonCard(next, now, failed, onOpenMyLessons, onScheduleLesson)
    }

    if (!isLoading && unmarked.isNotEmpty()) {
        UnmarkedCard(unmarked.size, unmarked.sumOf { it.fee }, onOpenMyLessons)
    }

    fun v(text: String) = if (isLoading) "…" else if (failed) "–" else text
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SummaryTile("Bu hafta", v("$weekCount ders"), Modifier.weight(1f), onOpenCalendar)
        SummaryTile("Bu ay", v(LessonStats.formatMoney(summary.earned)), Modifier.weight(1f), onOpenEarnings)
        SummaryTile("Onay bekleyen", v("$pending"), Modifier.weight(1f), onOpenMyLessons)
    }

    Text("Hızlı işlemler", style = MaterialTheme.typography.titleMedium)
    val actions = listOf(
        QuickAction(Icons.Outlined.EditCalendar, "Ders planla", onScheduleLesson),
        QuickAction(Icons.Outlined.Inbox, "Özel ders talepleri", onOpenLessonRequests),
        QuickAction(Icons.Outlined.Campaign, "İlanlarım", onOpenMyListings),
        QuickAction(Icons.Outlined.Groups, "Öğrencilerim", onOpenStudents),
        QuickAction(Icons.Outlined.CalendarMonth, "Haftalık takvim", onOpenCalendar),
        QuickAction(Icons.Outlined.Payments, "Kazanç", onOpenEarnings)
    )
    actions.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEach { QuickActionTile(it, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }

    com.cotx.app.ui.screens.lesson.ReminderToggleRow()
}

/** Sıradaki dersi öne çıkaran mor kart; ders yoksa planlamaya yönlendirir */
@Composable
private fun NextLessonCard(next: Lesson?, now: Date, failed: Boolean, onOpenMyLessons: () -> Unit, onScheduleLesson: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PrimaryPurple, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val start = next?.startAt
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SIRADAKİ DERS",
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
                            "${next.subject} · ${next.studentName.ifEmpty { "Öğrenci" }}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val end = next.endAt
                        val time = SimpleDateFormat("HH:mm", TR).format(start) + (end?.let { "–" + SimpleDateFormat("HH:mm", TR).format(it) } ?: "")
                        Text(
                            listOf(time, LessonConstants.modeLabel(next.lessonMode), if (next.fee == 0) "Ücretsiz" else LessonStats.formatMoney(next.fee))
                                .filter { it.isNotBlank() }.joinToString(" · "),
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
                    if (failed) "Derslerin yüklenemedi. Bağlantını kontrol edip yenile."
                    else "Planlanmış dersin yok. Öğrencine ders planla ya da uygulama dışındaki öğrencinin dersini ekle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onScheduleLesson,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Ders planla", fontWeight = FontWeight.Bold) }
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

/** "Şu an", "Bugün", "Yarın", "3 gün sonra" */
internal fun relativeDay(start: Date, now: Date): String {
    fun midnight(d: Date) = Calendar.getInstance().apply {
        time = d; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val days = Math.round((midnight(start) - midnight(now)) / 86_400_000.0).toInt()
    return when {
        !start.after(now) -> "Şu an"
        days <= 0 -> "Bugün"
        days == 1 -> "Yarın"
        else -> "$days gün sonra"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnmarkedCard(count: Int, fee: Int, onClick: () -> Unit) {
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
                Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = readableText(SecondaryOrange), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("$count ders işaretlenmeyi bekliyor", fontWeight = FontWeight.Bold, color = readableText(SecondaryOrange))
                Text(
                    if (fee > 0) "Yapıldıysa işaretle, ${LessonStats.formatMoney(fee)} kazanca eklensin" else "Yapıldıysa işaretle, kazancına eklensin",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = readableText(SecondaryOrange))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SummaryTile(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = appCardBorder(),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal data class QuickAction(val icon: ImageVector, val title: String, val onClick: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickActionTile(action: QuickAction, modifier: Modifier) {
    Card(
        onClick = action.onClick,
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = appCardBorder(),
        modifier = modifier
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(action.icon, contentDescription = null, tint = PrimaryPurple)
            Text(action.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TeacherInfoCard(user: User, onEditTeacherInfo: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = appCardBorder()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Öğretmen Bilgilerim", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onEditTeacherInfo) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Düzenle")
                }
            }
            InfoLine("Üniversite", user.teacherUniversity)
            InfoLine("Bölüm", user.teacherDepartment)
            InfoLine("Sınavlar", user.teacherExamTypes.joinToString(", ") { ExamSubjectHelper.displayName(it) })
            InfoLine("Branşlar", user.teacherSubjects.joinToString(", "))
            InfoLine("Takvim", if (user.publicSchedule) "Herkese açık" else "Gizli")
        }
    }
}

@Composable
private fun VerificationCard(user: User, hasDocument: Boolean?, onEditTeacherInfo: () -> Unit) {
    val (icon, color, title, body) = when {
        user.teacherVerified -> Quad(
            Icons.Default.Verified, AccentTeal,
            "Hesabın onaylandı",
            "Özel ders taleplerini görebilir ve öğrencilere teklif gönderebilirsin."
        )
        hasDocument == false -> Quad(
            Icons.Default.Warning, MaterialTheme.colorScheme.error,
            "Hesabın henüz aktif değil",
            "Diploma veya öğretmenlik belgeni yükle. Belgen incelenip onaylandığında hesabın aktifleşir ve özel ders taleplerini görmeye başlarsın."
        )
        else -> Quad(
            Icons.Default.HourglassTop, SecondaryOrange,
            "Belgen inceleniyor",
            "Onaylandığında hesabın aktifleşir ve özel ders taleplerini görmeye başlarsın. Bu sırada Keşfet'te soruları yanıtlayabilirsin."
        )
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = readableText(color))
                Spacer(modifier = Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (!user.teacherVerified && hasDocument == false) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onEditTeacherInfo,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Belge yükle") }
                }
            }
        }
    }
}

private data class Quad(val icon: ImageVector, val color: Color, val title: String, val body: String)

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value.ifEmpty { "—" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
