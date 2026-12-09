package com.cotx.app.ui.screens.teacher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.User
import com.cotx.app.ui.components.CotxBottomBar
import com.cotx.app.ui.components.CotxBottomTab
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper

/**
 * Öğretmenin ana ekranı. Aşama 1'de onay durumu ve öğretmen bilgilerini gösterir;
 * öğrenciler, takvim ve kazanç bölümleri sonraki aşamalarda doldurulur.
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
    onOpenEarnings: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Öğretmen Paneli", fontWeight = FontWeight.Black, color = PrimaryPurple) },
                actions = {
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
            VerificationCard(user = user, hasDocument = hasDocument, onEditTeacherInfo = onEditTeacherInfo)

            // Öğretmen bilgileri özeti
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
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

            if (user.teacherVerified) {
                PanelSummaryCard(user, onOpenCalendar = onOpenCalendar, onOpenEarnings = onOpenEarnings, onOpenMyLessons = onOpenMyLessons)
                Text("Özel Ders", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                PanelActionRow(Icons.Default.Inbox, "Özel ders talepleri", "Öğrencilerin açtığı talepleri gör ve teklif ver", onOpenLessonRequests)
                PanelActionRow(Icons.Default.Campaign, "İlanlarım", "Ders ilanı aç, başvuruları yönet", onOpenMyListings)
                PanelActionRow(Icons.Default.EventNote, "Derslerim", "Ders planla, davetleri ve ders programını gör", onOpenMyLessons)
            }

            if (user.teacherVerified) {
                Text("Program ve Kazanç", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                PanelActionRow(Icons.Default.Groups, "Öğrencilerim", "Özel ders verdiğin öğrenciler ve sıradaki dersleri", onOpenStudents)
                PanelActionRow(Icons.Default.CalendarMonth, "Haftalık takvim", "Hangi gün, hangi saatte dersin var", onOpenCalendar)
                PanelActionRow(Icons.Default.Payments, "Aylık kazanç", "Yapıldı işaretlediğin derslere göre kazancın", onOpenEarnings)
            }

            Text("Yakında", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            ComingSoonRow(Icons.Default.NotificationsActive, "Ders hatırlatıcısı", "Dersten 15 dakika önce telefonuna bildirim gelsin")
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
                Text(title, fontWeight = FontWeight.Bold, color = color)
                Spacer(modifier = Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (!user.teacherVerified && hasDocument == false) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onEditTeacherInfo,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(10.dp)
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

@Composable
private fun PanelActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PrimaryPurple.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = PrimaryPurple)
            Spacer(modifier = Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ComingSoonRow(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Bu hafta ders sayısı, bu ay kazanç ve onay bekleyen davetler (v2 Aşama 5) */
@Composable
private fun PanelSummaryCard(user: User, onOpenCalendar: () -> Unit, onOpenEarnings: () -> Unit, onOpenMyLessons: () -> Unit) {
    val (lessons, isLoadingLessons, loadError) = com.cotx.app.ui.screens.schedule.rememberLessons(user)
    // Yüklenemezse sıfır yerine "–" göster
    val isLoading = isLoadingLessons
    val failed = loadError != null
    val now = remember(lessons) { java.util.Date() }
    val weekStart = remember { com.cotx.app.util.LessonStats.weekStart() }
    val weekEnd = remember(weekStart) { com.cotx.app.util.LessonStats.addDays(weekStart, 7) }
    val month = remember { com.cotx.app.util.LessonStats.monthRange() }
    val weekCount = lessons.count {
        it.status in listOf(com.cotx.app.data.model.LessonConstants.LESSON_ACCEPTED, com.cotx.app.data.model.LessonConstants.LESSON_DONE) &&
            com.cotx.app.util.LessonStats.inRange(it, weekStart, weekEnd)
    }
    val summary = remember(lessons) { com.cotx.app.util.LessonStats.monthSummary(lessons, month.first, month.second, now) }
    val pending = lessons.count { it.status == com.cotx.app.data.model.LessonConstants.LESSON_INVITED }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SummaryTile("Bu hafta", if (isLoading) "…" else if (failed) "–" else "$weekCount ders", PrimaryPurple, Modifier.weight(1f), onOpenCalendar)
        SummaryTile("Bu ay", if (isLoading) "…" else if (failed) "–" else com.cotx.app.util.LessonStats.formatMoney(summary.earned), AccentTeal, Modifier.weight(1f), onOpenEarnings)
        SummaryTile("Onay bekleyen", if (isLoading) "…" else if (failed) "–" else "$pending", SecondaryOrange, Modifier.weight(1f), onOpenMyLessons)
    }
    if (!isLoading && summary.unmarkedCount > 0) {
        Text(
            "${summary.unmarkedCount} dersin saati geçti; yapıldıysa Derslerim'den işaretle.",
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryOrange,
            modifier = Modifier.clickable(onClick = onOpenMyLessons)
        )
    }
}

@Composable
private fun SummaryTile(label: String, value: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.Black, color = color, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}
