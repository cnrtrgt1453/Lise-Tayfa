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
import androidx.compose.material.icons.filled.PersonAdd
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
import com.cotx.app.data.model.ExternalStudent
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonConflicts
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Öğretmen ders daveti gönderir (v2 Aşama 4). [lessonId] verilirse yalnızca zaman değiştirilir
 * (yeniden planlama; ders tekrar öğrencinin onayına düşer).
 * [presetStudentId] sohbet ekranından gelindiğinde öğrenciyi önceden seçer; uygulama dışı öğrenci
 * için "ext:<kimlik>" biçimindedir.
 * Öğretmen uygulama dışındaki öğrencilerini de ekleyebilir: onların dersleri onaysız, doğrudan
 * programa eklenir ve kimseye bildirim gitmez.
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
    val conflictGuard = rememberLessonConflictGuard(teacher)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isReschedule = !lessonId.isNullOrEmpty()

    var students by remember { mutableStateOf<List<User>>(emptyList()) }
    var externals by remember { mutableStateOf<List<ExternalStudent>>(emptyList()) }
    var showAddExternal by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<Lesson?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var studentId by remember { mutableStateOf(presetStudentId.orEmpty()) }
    val subjectOptions = remember(teacher) { teacher.teacherSubjects.ifEmpty { ExamSubjectHelper.ALL_SUBJECTS } }
    var subject by remember { mutableStateOf(subjectOptions.firstOrNull().orEmpty()) }
    // Yeni derste varsayılan yarın 18:00 (Bugün/Yarın/Tarih seç ve saatle değiştirilir); zaman değiştirmede dersin kendi zamanı yüklenir
    var startAt by remember {
        mutableStateOf<Date?>(
            if (isReschedule) null
            else Calendar.getInstance().apply {
                add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.time
        )
    }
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
            val contactsResult = repository.getContactStudents(teacher.uid)
            val externalsResult = repository.getExternalStudents(teacher.uid)
            if (contactsResult.isFailure || externalsResult.isFailure) {
                loadError = "Öğrenci listesi yüklenemedi. Bağlantını kontrol et."
            } else {
                students = contactsResult.getOrThrow()
                externals = externalsResult.getOrThrow()
                val keys = students.map { it.uid } + externals.map { ExternalStudent.key(it.id) }
                if (studentId.isNotEmpty() && studentId !in keys) studentId = ""
                if (studentId.isEmpty() && keys.size == 1) studentId = keys.first()
            }
        }
        isLoading = false
    }

    // Tarih ve saat ayrı seçilir; gün için Bugün / Yarın kısayolları var. Saat seçilmemişse 18:00.
    fun withDay(base: Calendar): Date {
        val time = Calendar.getInstance().apply { time = startAt ?: Date() }
        if (startAt == null) { time.set(Calendar.HOUR_OF_DAY, 18); time.set(Calendar.MINUTE, 0) }
        base.set(Calendar.HOUR_OF_DAY, time.get(Calendar.HOUR_OF_DAY))
        base.set(Calendar.MINUTE, time.get(Calendar.MINUTE))
        base.set(Calendar.SECOND, 0)
        base.set(Calendar.MILLISECOND, 0)
        return base.time
    }

    fun setDayOffset(days: Int) {
        startAt = withDay(Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, days) })
    }

    fun pickDate() {
        val cal = Calendar.getInstance().apply {
            time = startAt ?: Date()
            if (startAt == null) add(Calendar.DAY_OF_MONTH, 2)
        }
        DatePickerDialog(context, { _, y, m, d ->
            startAt = withDay(Calendar.getInstance().apply { set(y, m, d) })
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - LessonConstants.MAX_DAYS_BACK * ScheduleRepository.DAY_MS
            datePicker.maxDate = System.currentTimeMillis() + (LessonConstants.MAX_DAYS_AHEAD - 1) * ScheduleRepository.DAY_MS
        }.show()
    }

    fun pickTime() {
        val cal = Calendar.getInstance().apply {
            time = startAt ?: Date()
            if (startAt == null) { add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0) }
        }
        TimePickerDialog(context, { _, h, min ->
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, min)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            startAt = cal.time
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }

    val selectedExternal = if (ExternalStudent.isKey(studentId)) {
        externals.firstOrNull { it.id == ExternalStudent.idFromKey(studentId) }
    } else null

    fun submit() {
        if (isSaving || conflictGuard.checking) return
        if (isReschedule) {
            val lesson = existing ?: return
            val start = startAt
            if (start == null) {
                Toast.makeText(context, "Tarih ve saat seç.", Toast.LENGTH_SHORT).show(); return
            }
            conflictGuard.check(LessonConflicts.Slot(start, duration), excludeId = lesson.id) {
            isSaving = true
            scope.launch {
                repository.reschedule(lesson, start, duration, teacher)
                    .onSuccess {
                        val text = if (lesson.external) "Dersin zamanı güncellendi." else "Yeni zaman öğrencinin onayına gönderildi."
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                    .onFailure { Toast.makeText(context, it.message ?: "Kaydedilemedi.", Toast.LENGTH_LONG).show() }
                isSaving = false
            }
            }
            return
        }
        val student = students.firstOrNull { it.uid == studentId }
        val draft = ScheduleRepository.LessonDraft(
            studentId = student?.uid.orEmpty(),
            studentName = selectedExternal?.name ?: student?.displayName.orEmpty(),
            studentPhotoUrl = student?.photoUrl.orEmpty(),
            subject = subject,
            startAt = startAt,
            durationMinutes = duration,
            fee = feeText.trim().toIntOrNull(),
            lessonMode = mode,
            note = note,
            repeatWeeks = repeatWeeks,
            externalStudentId = selectedExternal?.id.orEmpty()
        )
        repository.validate(draft)?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); return
        }
        // Haftalık tekrarda her hafta ayrı denetlenir
        val slots = (0 until draft.repeatWeeks).map { week ->
            LessonConflicts.Slot(Date(draft.startAt!!.time + week * ScheduleRepository.WEEK_MS), draft.durationMinutes)
        }
        conflictGuard.check(slots) {
        isSaving = true
        scope.launch {
            repository.inviteLessons(teacher, draft)
                .onSuccess { count ->
                    val text = when {
                        draft.externalStudentId.isNotEmpty() && count > 1 -> "$count ders programına eklendi."
                        draft.externalStudentId.isNotEmpty() -> "Ders programına eklendi."
                        count > 1 -> "$count derslik davet gönderildi."
                        else -> "Ders daveti gönderildi."
                    }
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    onDone()
                }
                .onFailure {
                    Toast.makeText(
                        context,
                        it.message?.takeIf { msg -> it is IllegalArgumentException && msg.isNotBlank() }
                            ?: if (draft.externalStudentId.isNotEmpty()) "Ders eklenemedi. Bağlantını kontrol et."
                            else "Davet gönderilemedi. Bağlantını kontrol et.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            isSaving = false
        }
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
        },
        bottomBar = {
            if (!isLoading && loadError == null) {
                val needStudent = !isReschedule && studentId.isEmpty()
                val studentName = selectedExternal?.name ?: students.firstOrNull { it.uid == studentId }?.displayName
                val summary = startAt?.let { s ->
                    val tr = Locale("tr", "TR")
                    listOfNotNull(
                        SimpleDateFormat("d MMMM EEEE HH:mm", tr).format(s),
                        "$duration dk",
                        if (!isReschedule && repeatWeeks > 1) "$repeatWeeks ders" else null,
                        studentName
                    ).joinToString(" · ")
                }
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (summary != null) {
                            Text(
                                summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        Button(
                            onClick = { submit() },
                            enabled = !isSaving && !conflictGuard.checking && !needStudent,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            if (isSaving || conflictGuard.checking) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            else Text(
                                when {
                                    needStudent -> "Önce öğrenci seç"
                                    isReschedule && existing?.external == true -> "Yeni Zamanı Kaydet"
                                    isReschedule -> "Yeni Zamanı Gönder"
                                    selectedExternal != null && repeatWeeks > 1 -> "Dersleri Programa Ekle"
                                    selectedExternal != null -> "Dersi Programa Ekle"
                                    else -> "Davet Gönder"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                loadError != null -> CenteredInfo(loadError!!)
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isReschedule) {
                        existing?.let { lesson ->
                            FormSection("Ders") {
                                Text("${lesson.studentName} · ${lesson.subject}", style = MaterialTheme.typography.titleSmall)
                                HintText(
                                    if (lesson.external) "Uygulama dışı öğrenci: yeni zaman doğrudan kaydedilir."
                                    else "Yeni zaman öğrencinin onayına gider; onaylayana kadar ders \"bekliyor\" görünür."
                                )
                            }
                        }
                    } else {
                        FormSection("1 · Öğrenci") {
                            if (students.isEmpty() && externals.isEmpty()) {
                                HintText("Uygulamadaki öğrencilerin bir teklifini kabul ettiğinde, ilanına başvurduğunda ya da sana mesaj yazdığında burada görünür. Uygulama dışındaki öğrencilerini de ekleyebilirsin.")
                            }
                            students.forEach { s ->
                                StudentOption(
                                    name = s.displayName,
                                    photoUrl = s.photoUrl,
                                    subtitle = s.examType.takeIf { it.isNotEmpty() }?.let { ExamSubjectHelper.displayName(it) }.orEmpty(),
                                    selected = s.uid == studentId
                                ) { studentId = s.uid }
                            }
                            externals.forEach { e ->
                                val key = ExternalStudent.key(e.id)
                                StudentOption(
                                    name = e.name,
                                    photoUrl = "",
                                    subtitle = listOf("Uygulama dışı", e.note).filter { it.isNotBlank() }.joinToString(" · "),
                                    selected = key == studentId
                                ) { studentId = key }
                            }
                            OutlinedButton(
                                onClick = { showAddExternal = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Uygulama dışı öğrenci ekle")
                            }
                            if (studentId.isNotEmpty()) {
                                HintText(
                                    if (selectedExternal != null) "Uygulama dışı öğrenci: ders onay beklemeden programına eklenir, bildirim gitmez."
                                    else "Davet öğrencinin onayına gider. Kabul ettiğinde ders ikinizin programına eklenir."
                                )
                            }
                        }
                        FormSection("2 · Ders") {
                            SingleChipRow(options = subjectOptions, selected = subject, edgePadding = 0.dp) { subject = it }
                        }
                    }

                    FormSection(if (isReschedule) "Yeni zaman" else "3 · Ne zaman") {
                        val dayOffset = startAt?.let { s ->
                            val c = Calendar.getInstance().apply { time = s }
                            val t = Calendar.getInstance()
                            when {
                                c.get(Calendar.YEAR) == t.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR) -> 0
                                else -> { t.add(Calendar.DAY_OF_MONTH, 1); if (c.get(Calendar.YEAR) == t.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)) 1 else -1 }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceButton("Bugün", dayOffset == 0, Modifier.weight(1f)) { setDayOffset(0) }
                            ChoiceButton("Yarın", dayOffset == 1, Modifier.weight(1f)) { setDayOffset(1) }
                            ChoiceButton(
                                if (dayOffset == -1 && startAt != null) SimpleDateFormat("d MMM EEE", Locale("tr", "TR")).format(startAt!!) else "Tarih seç",
                                dayOffset == -1,
                                Modifier.weight(1.3f)
                            ) { pickDate() }
                        }
                        OutlinedButton(
                            onClick = { pickTime() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                startAt?.let { "Saat " + SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(it) } ?: "Saat seç",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        SubLabel("Süre")
                        SingleChipRow(
                            options = LessonConstants.DURATIONS.map { it.toString() },
                            selected = duration.toString(),
                            label = { "$it dk" },
                            edgePadding = 0.dp
                        ) { duration = it.toInt() }
                        if (!isReschedule) {
                            SubLabel("Tekrar")
                            SingleChipRow(
                                options = LessonConstants.REPEAT_WEEKS.map { it.toString() },
                                selected = repeatWeeks.toString(),
                                label = { if (it == "1") "Tek ders" else "$it hafta" },
                                edgePadding = 0.dp
                            ) { repeatWeeks = it.toInt() }
                            if (repeatWeeks > 1 && startAt != null) {
                                val day = SimpleDateFormat("EEEE HH:mm", Locale("tr", "TR")).format(startAt!!)
                                HintText(
                                    if (selectedExternal != null) "$repeatWeeks hafta boyunca her $day için ayrı ders eklenir."
                                    else "$repeatWeeks hafta boyunca her $day için ayrı davet oluşur."
                                )
                            }
                        }
                    }

                    if (!isReschedule) {
                        FormSection("4 · Ücret ve şekil") {
                            OutlinedTextField(
                                value = feeText,
                                onValueChange = { v -> feeText = v.filter { it.isDigit() }.take(6) },
                                label = { Text("Bu dersin ücreti (₺)") },
                                supportingText = { Text("Aylık kazancın, yapıldı işaretlediğin derslerden hesaplanır.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(LessonConstants.MODE_ONLINE, LessonConstants.MODE_FACE_TO_FACE).forEach { m ->
                                    ChoiceButton(LessonConstants.modeLabel(m), mode == m, Modifier.weight(1f)) { mode = m }
                                }
                            }
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it.take(500) },
                                label = { Text("Not (isteğe bağlı)") },
                                placeholder = { Text("Örn. görüşme bağlantısı ya da buluşma yeri") },
                                supportingText = { Text("Tam ev adresi paylaşma; buluşma yerini mesajla netleştirin.") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    conflictGuard.Dialogs()

    if (showAddExternal) {
        AddExternalStudentDialog(
            onDismiss = { showAddExternal = false },
            onSave = { name, studentNote, onResult ->
                scope.launch {
                    repository.addExternalStudent(teacher.uid, name, studentNote)
                        .onSuccess { created ->
                            externals = (externals + created).sortedBy { it.name.lowercase(Locale("tr", "TR")) }
                            studentId = ExternalStudent.key(created.id)
                            showAddExternal = false
                            onResult(null)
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
}

/**
 * Uygulama dışı öğrenci ekleme penceresi. [onSave] sonucu bildirir: null başarı, metin hata.
 * Öğrencilerim ekranı da kullanır.
 */
@Composable
fun AddExternalStudentDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, note: String, onResult: (String?) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Uygulama dışı öğrenci", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "cotx kullanmayan öğrencinle yaptığın dersleri takip etmek için ekle. Bu bilgileri yalnızca sen görürsün.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ExternalStudent.MAX_NAME); error = null },
                    label = { Text("Ad (ör. Ayşe Y.)") },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(ExternalStudent.MAX_NOTE) },
                    label = { Text("Not (isteğe bağlı)") },
                    placeholder = { Text("Ör. 11. sınıf, YKS matematik") },
                    supportingText = { Text("Telefon, adres gibi kişisel bilgi yazma.") },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && name.isNotBlank(),
                onClick = {
                    saving = true
                    onSave(name, note) { result ->
                        saving = false
                        error = result
                    }
                }
            ) { Text(if (saving) "Ekleniyor…" else "Ekle", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Vazgeç") } }
    )
}

/** Formun numaralı bölüm kartı */
@Composable
private fun FormSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = com.cotx.app.ui.theme.appCardColors(),
        border = com.cotx.app.ui.theme.appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title.uppercase(Locale("tr", "TR")),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun HintText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Eşit genişlikli seçim butonu: seçiliyse dolu mor, değilse kenarlı */
@Composable
private fun ChoiceButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = modifier.height(44.dp)
        ) { Text(label, fontWeight = FontWeight.Bold, maxLines = 1) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = modifier.height(44.dp)
        ) { Text(label, color = MaterialTheme.colorScheme.onSurface, maxLines = 1) }
    }
}

@Composable
private fun StudentOption(name: String, photoUrl: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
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
            LessonAvatar(name, photoUrl, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PrimaryPurple)
        }
    }
}
