package com.cotx.app.ui.screens.lesson

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.ExamSubjectHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Öğretmen ders daveti gönderir (v2 Aşama 4). [lessonId] verilirse yalnızca zaman değiştirilir
 * (yeniden planlama; ders tekrar öğrencinin onayına düşer).
 * [presetStudentId] sohbet ekranından gelindiğinde öğrenciyi önceden seçer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleLessonScreen(
    teacher: User,
    presetStudentId: String?,
    lessonId: String?,
    onDone: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { ScheduleRepository() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isReschedule = !lessonId.isNullOrEmpty()

    var students by remember { mutableStateOf<List<User>>(emptyList()) }
    var existing by remember { mutableStateOf<Lesson?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var studentId by remember { mutableStateOf(presetStudentId.orEmpty()) }
    val subjectOptions = remember(teacher) { teacher.teacherSubjects.ifEmpty { ExamSubjectHelper.ALL_SUBJECTS } }
    var subject by remember { mutableStateOf(subjectOptions.firstOrNull().orEmpty()) }
    var startAt by remember { mutableStateOf<Date?>(null) }
    var duration by remember { mutableIntStateOf(60) }
    var feeText by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(LessonConstants.MODE_ONLINE) }
    var note by remember { mutableStateOf("") }
    var repeatWeeks by remember { mutableIntStateOf(1) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(lessonId) {
        isLoading = true
        if (isReschedule) {
            repository.getLesson(lessonId!!)
                .onSuccess { lesson ->
                    existing = lesson
                    if (lesson == null) loadError = "Ders bulunamadı."
                    else {
                        startAt = lesson.startAt
                        duration = lesson.durationMinutes
                    }
                }
                .onFailure { loadError = "Ders yüklenemedi. Bağlantını kontrol et." }
        } else {
            repository.getContactStudents(teacher.uid)
                .onSuccess { list ->
                    students = list
                    if (studentId.isNotEmpty() && list.none { it.uid == studentId }) studentId = ""
                    if (studentId.isEmpty() && list.size == 1) studentId = list.first().uid
                }
                .onFailure { loadError = "Öğrenci listesi yüklenemedi. Bağlantını kontrol et." }
        }
        isLoading = false
    }

    fun pickDateTime() {
        val cal = Calendar.getInstance()
        val current = startAt
        if (current != null) {
            cal.time = current
        } else {
            // Varsayılan: yarın 18:00
            cal.add(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 18)
            cal.set(Calendar.MINUTE, 0)
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        DatePickerDialog(context, { _, y, m, d ->
            cal.set(y, m, d)
            TimePickerDialog(context, { _, h, min ->
                cal.set(Calendar.HOUR_OF_DAY, h)
                cal.set(Calendar.MINUTE, min)
                startAt = cal.time
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - LessonConstants.MAX_DAYS_BACK * ScheduleRepository.DAY_MS
            datePicker.maxDate = System.currentTimeMillis() + (LessonConstants.MAX_DAYS_AHEAD - 1) * ScheduleRepository.DAY_MS
        }.show()
    }

    fun submit() {
        if (isSaving) return
        if (isReschedule) {
            val lesson = existing ?: return
            val start = startAt
            if (start == null) {
                Toast.makeText(context, "Tarih ve saat seç.", Toast.LENGTH_SHORT).show(); return
            }
            isSaving = true
            scope.launch {
                repository.reschedule(lesson, start, duration, teacher)
                    .onSuccess {
                        Toast.makeText(context, "Yeni zaman öğrencinin onayına gönderildi.", Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                    .onFailure { Toast.makeText(context, it.message ?: "Kaydedilemedi.", Toast.LENGTH_LONG).show() }
                isSaving = false
            }
            return
        }
        val student = students.firstOrNull { it.uid == studentId }
        val draft = ScheduleRepository.LessonDraft(
            studentId = student?.uid.orEmpty(),
            studentName = student?.displayName.orEmpty(),
            studentPhotoUrl = student?.photoUrl.orEmpty(),
            subject = subject,
            startAt = startAt,
            durationMinutes = duration,
            fee = feeText.trim().toIntOrNull(),
            lessonMode = mode,
            note = note,
            repeatWeeks = repeatWeeks
        )
        repository.validate(draft)?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); return
        }
        isSaving = true
        scope.launch {
            repository.inviteLessons(teacher, draft)
                .onSuccess { count ->
                    val text = if (count > 1) "$count derslik davet gönderildi." else "Ders daveti gönderildi."
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    onDone()
                }
                .onFailure {
                    Toast.makeText(
                        context,
                        it.message?.takeIf { msg -> it is IllegalArgumentException && msg.isNotBlank() }
                            ?: "Davet gönderilemedi. Bağlantını kontrol et.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            isSaving = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isReschedule) "Zamanı Değiştir" else "Ders Planla", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                loadError != null -> CenteredInfo(loadError!!)
                !isReschedule && students.isEmpty() -> CenteredInfo(
                    "Henüz ders planlayabileceğin öğrenci yok. Bir öğrenci teklifini kabul ettiğinde, ilanına başvurduğunda ya da sana mesaj yazdığında burada görünür."
                )
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isReschedule) {
                        existing?.let { lesson ->
                            Text(
                                "${lesson.studentName} · ${lesson.subject}\nYeni zaman öğrencinin onayına gider; onaylayana kadar ders \"bekliyor\" görünür.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        Text(
                            "Davet öğrencinin onayına gider. Kabul ettiğinde ders ikinizin programına eklenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        FormLabel("Öğrenci")
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            students.forEach { s ->
                                StudentOption(s, selected = s.uid == studentId) { studentId = s.uid }
                            }
                        }
                        FormLabel("Ders")
                        SingleChipRow(options = subjectOptions, selected = subject) { subject = it }
                    }

                    FormLabel("Tarih ve saat")
                    OutlinedButton(
                        onClick = { pickDateTime() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(startAt?.let { ScheduleRepository.formatDateTime(it) } ?: "Tarih ve saat seç")
                    }

                    FormLabel("Süre")
                    SingleChipRow(
                        options = LessonConstants.DURATIONS.map { it.toString() },
                        selected = duration.toString(),
                        label = { "$it dk" }
                    ) { duration = it.toInt() }

                    if (!isReschedule) {
                        OutlinedTextField(
                            value = feeText,
                            onValueChange = { v -> feeText = v.filter { it.isDigit() }.take(6) },
                            label = { Text("Bu dersin ücreti (₺)") },
                            supportingText = { Text("Aylık kazancın, yapıldı işaretlediğin derslerin ücretlerinden hesaplanır.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        )

                        FormLabel("Ders şekli")
                        SingleChipRow(
                            options = listOf(LessonConstants.MODE_ONLINE, LessonConstants.MODE_FACE_TO_FACE),
                            selected = mode,
                            label = { LessonConstants.modeLabel(it) }
                        ) { mode = it }

                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it.take(500) },
                            label = { Text("Not (isteğe bağlı)") },
                            placeholder = { Text("Örn. görüşme bağlantısı ya da buluşma yeri") },
                            supportingText = { Text("Tam ev adresi paylaşma; buluşma yerini mesajla netleştirin.") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        )

                        FormLabel("Tekrar")
                        SingleChipRow(
                            options = LessonConstants.REPEAT_WEEKS.map { it.toString() },
                            selected = repeatWeeks.toString(),
                            label = { if (it == "1") "Tek ders" else "$it hafta, her hafta" }
                        ) { repeatWeeks = it.toInt() }
                        if (repeatWeeks > 1 && startAt != null) {
                            val day = SimpleDateFormat("EEEE HH:mm", Locale("tr", "TR")).format(startAt!!)
                            Text(
                                "$repeatWeeks hafta boyunca her $day için ayrı davet oluşur.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { submit() },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp)
                    ) {
                        if (isSaving) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        else {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isReschedule) "Yeni Zamanı Gönder" else "Davet Gönder", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun StudentOption(student: User, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PrimaryPurple.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) PrimaryPurple else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            LessonAvatar(student.displayName, student.photoUrl, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(student.displayName, fontWeight = FontWeight.SemiBold)
                if (student.examType.isNotEmpty()) {
                    Text(
                        ExamSubjectHelper.displayName(student.examType),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryPurple)
        }
    }
}
