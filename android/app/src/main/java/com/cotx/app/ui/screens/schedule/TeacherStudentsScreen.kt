package com.cotx.app.ui.screens.schedule

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.screens.lesson.CenteredInfo
import com.cotx.app.ui.screens.lesson.InfoRow
import com.cotx.app.ui.screens.lesson.LessonAvatar
import com.cotx.app.ui.screens.lesson.LessonTag
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonStats
import java.util.Date

/**
 * Öğrencilerim (v2 Aşama 5): öğretmenle iletişim izni olan ya da ders yaptığı öğrenciler,
 * her biri için sıradaki ders, yapılan ders sayısı ve toplam ücret.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherStudentsScreen(
    teacher: User,
    onNavigateToProfile: (userId: String) -> Unit,
    onNavigateToDM: (userId: String, name: String) -> Unit,
    onScheduleLesson: (studentId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { ScheduleRepository() }
    val (lessons, lessonsLoading, lessonsError) = rememberLessons(teacher)
    var contacts by remember { mutableStateOf<List<User>>(emptyList()) }
    var contactsLoading by remember { mutableStateOf(true) }
    var contactsError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(teacher.uid) {
        repository.getContactStudents(teacher.uid)
            .onSuccess { contacts = it }
            .onFailure { contactsError = "Öğrenci listesi yüklenemedi. Bağlantını kontrol et." }
        contactsLoading = false
    }

    val now = remember(lessons) { Date() }
    val rows = remember(lessons, contacts) { buildRows(lessons, contacts, now) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Öğrencilerim", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            val error = lessonsError ?: contactsError
            when {
                lessonsLoading || contactsLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                error != null -> CenteredInfo(error)
                rows.isEmpty() -> CenteredInfo(
                    "Henüz öğrencin yok. Bir öğrenci teklifini kabul ettiğinde, ilanına başvurduğunda ya da sana mesaj yazdığında burada görünür."
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(rows, key = { it.studentId }) { row ->
                        StudentCard(
                            row = row,
                            onProfile = { onNavigateToProfile(row.studentId) },
                            onMessage = { onNavigateToDM(row.studentId, row.name) },
                            onSchedule = { onScheduleLesson(row.studentId) }
                        )
                    }
                }
            }
        }
    }
}

private data class StudentRow(
    val studentId: String,
    val name: String,
    val photoUrl: String,
    val examType: String,
    val nextLesson: Lesson?,
    val pendingInvites: Int,
    val doneCount: Int,
    val earned: Int,
    val lastLessonAt: Date?
)

private fun buildRows(lessons: List<Lesson>, contacts: List<User>, now: Date): List<StudentRow> {
    val byStudent = lessons.groupBy { it.studentId }
    val ids = (contacts.map { it.uid } + byStudent.keys).distinct()
    return ids.map { id ->
        val user = contacts.firstOrNull { it.uid == id }
        val list = byStudent[id].orEmpty()
        val sample = list.firstOrNull()
        val done = list.filter { it.status == LessonConstants.LESSON_DONE }
        StudentRow(
            studentId = id,
            name = user?.displayName ?: sample?.studentName.orEmpty(),
            photoUrl = user?.photoUrl ?: sample?.studentPhotoUrl.orEmpty(),
            examType = user?.examType.orEmpty(),
            nextLesson = list.filter {
                it.status == LessonConstants.LESSON_ACCEPTED && it.endAt?.after(now) == true
            }.minByOrNull { it.startAt!! },
            pendingInvites = list.count { it.status == LessonConstants.LESSON_INVITED },
            doneCount = done.size,
            earned = done.sumOf { it.fee },
            lastLessonAt = list.filter { LessonStats.isOnCalendar(it) }.mapNotNull { it.startAt }.maxOrNull()
        )
    }.sortedWith(
        compareBy<StudentRow> { it.nextLesson == null }
            .thenBy { it.nextLesson?.startAt }
            .thenByDescending { it.lastLessonAt }
            .thenBy { it.name.lowercase(TR) }
    )
}

@Composable
private fun StudentCard(row: StudentRow, onProfile: () -> Unit, onMessage: () -> Unit, onSchedule: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onProfile)) {
                LessonAvatar(row.name, row.photoUrl, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.name.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.Bold)
                    if (row.examType.isNotEmpty()) {
                        Text(
                            ExamSubjectHelper.displayName(row.examType),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (row.pendingInvites > 0) LessonTag("${row.pendingInvites} davet bekliyor", SecondaryOrange)
            }
            Spacer(Modifier.height(4.dp))
            InfoRow(
                "Sıradaki ders",
                row.nextLesson?.let { "${it.subject} · ${ScheduleRepository.formatDateTime(it.startAt)}" } ?: "Planlı ders yok"
            )
            InfoRow(
                "Yapılan",
                if (row.doneCount == 0) "Henüz yok" else "${row.doneCount} ders · ${LessonStats.formatMoney(row.earned)}"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                Button(onClick = onSchedule, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) {
                    Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ders planla")
                }
                OutlinedButton(onClick = onMessage) { Text("Mesaj") }
            }
        }
    }
}
