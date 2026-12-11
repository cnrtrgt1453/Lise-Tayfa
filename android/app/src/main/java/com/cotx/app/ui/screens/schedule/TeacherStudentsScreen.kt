package com.cotx.app.ui.screens.schedule

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import androidx.compose.material.icons.outlined.Groups
import com.cotx.app.ui.screens.lesson.EmptyState
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.ExternalStudent
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.screens.lesson.AddExternalStudentDialog
import com.cotx.app.ui.screens.lesson.CenteredInfo
import com.cotx.app.ui.screens.lesson.InfoRow
import com.cotx.app.ui.screens.lesson.LessonAvatar
import com.cotx.app.ui.screens.lesson.LessonTag
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonStats
import kotlinx.coroutines.launch
import java.util.Date

/**
 * Öğrencilerim (v2 Aşama 5): öğretmenle iletişim izni olan ya da ders yaptığı öğrenciler,
 * her biri için sıradaki ders, yapılan ders sayısı ve toplam ücret.
 * Öğretmenin uygulama dışındaki öğrencileri de burada listelenir, eklenir ve kaldırılır.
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (lessons, lessonsLoading, lessonsError) = rememberLessons(teacher)
    var contacts by remember { mutableStateOf<List<User>>(emptyList()) }
    var externals by remember { mutableStateOf<List<ExternalStudent>>(emptyList()) }
    var contactsLoading by remember { mutableStateOf(true) }
    var contactsError by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<StudentRow?>(null) }

    LaunchedEffect(teacher.uid) {
        val contactsResult = repository.getContactStudents(teacher.uid)
        val externalsResult = repository.getExternalStudents(teacher.uid)
        if (contactsResult.isFailure || externalsResult.isFailure) {
            contactsError = "Öğrenci listesi yüklenemedi. Bağlantını kontrol et."
        } else {
            contacts = contactsResult.getOrThrow()
            externals = externalsResult.getOrThrow()
        }
        contactsLoading = false
    }

    val now = remember(lessons) { Date() }
    val rows = remember(lessons, contacts, externals) { buildRows(lessons, contacts, externals, now) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Öğrencilerim", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        },
        floatingActionButton = {
            if (!lessonsLoading && !contactsLoading && (lessonsError ?: contactsError) == null) {
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = PrimaryPurple,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                    text = { Text("Öğrenci Ekle", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            val error = lessonsError ?: contactsError
            when {
                lessonsLoading || contactsLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                error != null -> CenteredInfo(error)
                rows.isEmpty() -> EmptyState(
                    text = "Henüz öğrencin yok. Bir öğrenci teklifini kabul ettiğinde, ilanına başvurduğunda ya da sana mesaj yazdığında burada görünür. " +
                        "Uygulama dışındaki öğrencilerini de ekleyip derslerini takip edebilirsin.",
                    icon = Icons.Outlined.Groups,
                    actionLabel = "Öğrenci ekle",
                    onAction = { showAdd = true }
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(rows, key = { it.key }) { row ->
                        StudentCard(
                            row = row,
                            onProfile = { if (!row.external) onNavigateToProfile(row.key) },
                            onMessage = { onNavigateToDM(row.key, row.name) },
                            onSchedule = { onScheduleLesson(row.key) },
                            onRemove = { toRemove = row }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddExternalStudentDialog(
            onDismiss = { showAdd = false },
            onSave = { name, note, onResult ->
                scope.launch {
                    repository.addExternalStudent(teacher.uid, name, note)
                        .onSuccess { created ->
                            externals = externals + created
                            showAdd = false
                            onResult(null)
                            Toast.makeText(context, "${created.name} eklendi.", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            onResult(
                                it.message?.takeIf { msg -> it is IllegalArgumentException && msg.isNotBlank() }
                                    ?: "Öğrenci eklenemedi. Bağlantını kontrol et."
                            )
                        }
                }
            }
        )
    }

    toRemove?.let { row ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("${row.name} listeden kaldırılsın mı?") },
            text = {
                Text(
                    if (row.nextLesson != null) "Planlı dersleri silinmez; istersen Derslerim'den iptal et. Yapılan dersler ve kazancın korunur."
                    else "Yapılan dersler ve kazancın korunur."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    toRemove = null
                    scope.launch {
                        repository.deleteExternalStudent(teacher.uid, ExternalStudent.idFromKey(row.key))
                            .onSuccess { externals = externals.filter { ExternalStudent.key(it.id) != row.key } }
                            .onFailure { Toast.makeText(context, "Kaldırılamadı. Bağlantını kontrol et.", Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Kaldır", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Vazgeç") } }
        )
    }
}

private data class StudentRow(
    /** Uygulamadaki öğrencide UID, uygulama dışında "ext:<kimlik>" */
    val key: String,
    val name: String,
    val photoUrl: String,
    val subtitle: String,
    val external: Boolean,
    /** Uygulama dışı öğrenci hâlâ listede mi (kaldırıldıysa yalnız geçmiş dersleri görünür) */
    val active: Boolean,
    val nextLesson: Lesson?,
    val pendingInvites: Int,
    val doneCount: Int,
    val earned: Int,
    val lastLessonAt: Date?
)

private fun buildRows(
    lessons: List<Lesson>,
    contacts: List<User>,
    externals: List<ExternalStudent>,
    now: Date
): List<StudentRow> {
    val byStudent = lessons.groupBy { it.studentKey }
    val keys = (contacts.map { it.uid } + externals.map { ExternalStudent.key(it.id) } + byStudent.keys)
        .filter { it.isNotEmpty() }
        .distinct()
    return keys.map { key ->
        val external = ExternalStudent.isKey(key)
        val user = if (external) null else contacts.firstOrNull { it.uid == key }
        val ext = if (external) externals.firstOrNull { ExternalStudent.key(it.id) == key } else null
        val list = byStudent[key].orEmpty()
        val sample = list.firstOrNull()
        val done = list.filter { it.status == LessonConstants.LESSON_DONE }
        StudentRow(
            key = key,
            name = user?.displayName ?: ext?.name ?: sample?.studentName.orEmpty(),
            photoUrl = user?.photoUrl ?: sample?.studentPhotoUrl.orEmpty(),
            subtitle = if (external) {
                listOf("Uygulama dışı", ext?.note.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            } else {
                user?.examType?.takeIf { it.isNotEmpty() }?.let { ExamSubjectHelper.displayName(it) }.orEmpty()
            },
            external = external,
            active = !external || ext != null,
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
private fun StudentCard(
    row: StudentRow,
    onProfile: () -> Unit,
    onMessage: () -> Unit,
    onSchedule: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (row.external) Modifier else Modifier.clickable(onClick = onProfile)
            ) {
                LessonAvatar(row.name, row.photoUrl, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.name.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.Bold)
                    if (row.subtitle.isNotEmpty()) {
                        Text(
                            row.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (row.pendingInvites > 0) LessonTag("${row.pendingInvites} davet bekliyor", SecondaryOrange)
                else if (row.external) LessonTag("Uygulama dışı", AccentTeal)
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
            if (row.active) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Button(onClick = onSchedule, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (row.external) "Ders ekle" else "Ders planla")
                    }
                    if (row.external) {
                        TextButton(onClick = onRemove) { Text("Kaldır", color = MaterialTheme.colorScheme.error) }
                    } else {
                        OutlinedButton(onClick = onMessage) { Text("Mesaj") }
                    }
                }
            } else {
                Text(
                    "Listeden kaldırıldı; geçmiş dersleri gösteriliyor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
