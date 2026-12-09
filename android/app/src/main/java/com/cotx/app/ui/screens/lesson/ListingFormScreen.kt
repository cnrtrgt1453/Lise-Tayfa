package com.cotx.app.ui.screens.lesson

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.ExamSubjectHelper
import kotlinx.coroutines.launch

/** Öğretmenin ilan açtığı / düzenlediği form. listingId boşsa yeni ilan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingFormScreen(
    teacher: User,
    listingId: String?,
    onSaved: (listingId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { LessonRepository() }
    val scope = rememberCoroutineScope()
    val isEdit = !listingId.isNullOrEmpty()

    var loaded by remember { mutableStateOf(!isEdit) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val exams = remember { mutableStateListOf<String>().apply { addAll(teacher.teacherExamTypes) } }
    val subjects = remember { mutableStateListOf<String>().apply { addAll(teacher.teacherSubjects.take(10)) } }
    var fee by remember { mutableStateOf("") }
    var lessonMode by remember { mutableStateOf(LessonConstants.MODE_ONLINE) }
    var city by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(listingId) {
        if (isEdit) {
            repository.getListing(listingId!!).onSuccess { l ->
                if (l != null) {
                    title = l.title
                    description = l.description
                    exams.clear(); exams.addAll(l.examTypes)
                    subjects.clear(); subjects.addAll(l.subjects)
                    fee = l.hourlyFee.toString()
                    lessonMode = l.lessonMode
                    city = l.city
                    active = l.active
                }
            }.onFailure { error = "İlan yüklenemedi." }
            loaded = true
        }
    }

    // Seçili sınavların dersleri (öğretmenin branşları önde)
    val subjectOptions = remember(exams.toList()) {
        val fromExams = (if (exams.isEmpty()) ExamSubjectHelper.ALL_SUBJECTS else exams.flatMap { ExamSubjectHelper.getSubjectsForExam(it) }).distinct()
        (teacher.teacherSubjects.filter { it in fromExams } + fromExams).distinct()
    }
    LaunchedEffect(subjectOptions) { subjects.retainAll { it in subjectOptions } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEdit) "İlanı Düzenle" else "Yeni İlan", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryPurple)
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "İlanın tüm öğrencilere görünür. Öğrenciler başvurduğunda bildirim alırsın ve onlarla mesajlaşabilirsin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 100) title = it },
                label = { Text("Başlık (örn. YKS Matematik – Türev ve İntegral)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 1500) description = it },
                label = { Text("Açıklama") },
                placeholder = { Text("Ders içeriği, yöntemin, deneyimin, kimler için uygun...") },
                supportingText = { Text("${description.length}/1500") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp)
            )

            Text("Sınavlar", fontWeight = FontWeight.SemiBold)
            MultiChipSelector(
                options = ExamSubjectHelper.ALL_EXAMS,
                selected = exams,
                label = { ExamSubjectHelper.displayName(it) },
                onToggle = { if (it in exams) exams.remove(it) else exams.add(it) }
            )
            Text("Dersler (en fazla 10)", fontWeight = FontWeight.SemiBold)
            MultiChipSelector(
                options = subjectOptions,
                selected = subjects,
                onToggle = {
                    if (it in subjects) subjects.remove(it) else if (subjects.size < 10) subjects.add(it)
                }
            )

            OutlinedTextField(
                value = fee,
                onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) fee = v },
                label = { Text("Saatlik ücret (₺)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Ders şekli", fontWeight = FontWeight.SemiBold)
            MultiChipSelector(
                options = LessonConstants.MODES,
                selected = listOf(lessonMode),
                label = { LessonConstants.modeLabel(it) },
                onToggle = { lessonMode = it }
            )
            if (lessonMode != LessonConstants.MODE_ONLINE) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= 50) city = it },
                    label = { Text("Şehir") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("İlan yayında", fontWeight = FontWeight.SemiBold)
                    Text("Kapatırsan öğrenciler ilanı görmez ve başvuramaz.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = active, onCheckedChange = { active = it })
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    val draft = LessonRepository.ListingDraft(
                        title = title,
                        description = description,
                        examTypes = exams.toList(),
                        subjects = subjects.toList(),
                        hourlyFee = fee.toIntOrNull() ?: -1,
                        lessonMode = lessonMode,
                        city = city,
                        active = active
                    )
                    val problem = if (fee.isBlank()) "Saatlik ücreti yaz." else repository.validateListing(draft)
                    if (problem != null) {
                        error = problem
                        return@Button
                    }
                    error = null
                    saving = true
                    scope.launch {
                        repository.saveListing(listingId, teacher, draft)
                            .onSuccess { onSaved(it) }
                            .onFailure { error = it.message?.takeIf { _ -> it is IllegalArgumentException } ?: "İlan kaydedilemedi. Hesabının onaylı olduğundan emin ol." }
                        saving = false
                    }
                },
                enabled = !saving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (saving) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Text(if (isEdit) "Kaydet" else "İlanı Yayınla", fontWeight = FontWeight.Bold)
            }
        }
    }
}
