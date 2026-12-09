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
import androidx.compose.runtime.saveable.rememberSaveable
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

/** Öğrencinin özel ders talebi açtığı form */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonRequestFormScreen(
    student: User,
    onCreated: (requestId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { LessonRepository() }
    val scope = rememberCoroutineScope()

    var examType by rememberSaveable {
        mutableStateOf(student.examType.takeIf { it in ExamSubjectHelper.ALL_EXAMS } ?: ExamSubjectHelper.EXAM_YKS)
    }
    val subjects = remember(examType) { ExamSubjectHelper.getSubjectsForExam(examType) }
    var subject by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var budgetMin by rememberSaveable { mutableStateOf("") }
    var budgetMax by rememberSaveable { mutableStateOf("") }
    var lessonMode by rememberSaveable { mutableStateOf(LessonConstants.MODE_ONLINE) }
    var city by rememberSaveable { mutableStateOf("") }
    var district by rememberSaveable { mutableStateOf("") }
    val days = remember { mutableStateListOf<String>() }
    val times = remember { mutableStateListOf<String>() }

    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(subjects) { if (subject !in subjects) subject = "" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Özel Ders Talebi Aç", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Talebini tüm onaylı öğretmenler görür ve sana teklif gönderebilir. Bir teklifi kabul edince o öğretmenle mesajlaşabilirsin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            FormLabel("Sınav")
            SingleChipRow(
                options = ExamSubjectHelper.ALL_EXAMS,
                selected = examType,
                label = { ExamSubjectHelper.displayName(it) },
                onSelect = { examType = it }
            )

            FormLabel("Ders")
            SingleChipRow(options = subjects, selected = subject, onSelect = { subject = it })

            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { if (it.length <= 100) topic = it },
                    label = { Text("Konu (örn. Türev, Paragraf)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 1000) description = it },
                    label = { Text("Açıklama") },
                    placeholder = { Text("Neye ihtiyacın var? Seviyen, hedefin, kaç saat ders istediğin...") },
                    supportingText = { Text("${description.length}/1000") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                )

                Text("Saatlik bütçe (₺)", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = budgetMin,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) budgetMin = v },
                        label = { Text("En az") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = budgetMax,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) budgetMax = v },
                        label = { Text("En çok") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Ders şekli", fontWeight = FontWeight.SemiBold)
            }
            SingleChipRow(
                options = LessonConstants.MODES,
                selected = lessonMode,
                label = { LessonConstants.modeLabel(it) },
                onSelect = { lessonMode = it }
            )

            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (lessonMode != LessonConstants.MODE_ONLINE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { if (it.length <= 50) city = it },
                            label = { Text("Şehir") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = district,
                            onValueChange = { if (it.length <= 50) district = it },
                            label = { Text("İlçe (isteğe bağlı)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        "Güvenliğin için açık adresini paylaşma; buluşma yerini öğretmenle mesajlaşarak, bir velinle birlikte belirle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text("Uygun günler", fontWeight = FontWeight.SemiBold)
                MultiChipSelector(
                    options = LessonConstants.DAYS,
                    selected = days,
                    onToggle = { if (it in days) days.remove(it) else days.add(it) }
                )
                Text("Uygun saatler", fontWeight = FontWeight.SemiBold)
                MultiChipSelector(
                    options = LessonConstants.TIME_SLOTS,
                    selected = times,
                    onToggle = { if (it in times) times.remove(it) else times.add(it) }
                )

                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                Button(
                    onClick = {
                        val draft = LessonRepository.RequestDraft(
                            examType = examType,
                            subject = subject,
                            topic = topic,
                            description = description,
                            budgetMin = budgetMin.toIntOrNull() ?: -1,
                            budgetMax = budgetMax.toIntOrNull() ?: -1,
                            lessonMode = lessonMode,
                            city = city,
                            district = district,
                            availableDays = days.toList(),
                            availableTimes = times.toList()
                        )
                        val problem = when {
                            budgetMin.isBlank() || budgetMax.isBlank() -> "Saatlik bütçe aralığını yaz."
                            else -> repository.validateRequest(draft)
                        }
                        if (problem != null) {
                            error = problem
                            return@Button
                        }
                        error = null
                        saving = true
                        scope.launch {
                            repository.createRequest(student, draft)
                                .onSuccess { onCreated(it) }
                                .onFailure { error = it.message?.takeIf { _ -> it is IllegalArgumentException } ?: "Talep gönderilemedi. Tekrar dene." }
                            saving = false
                        }
                    },
                    enabled = !saving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (saving) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Talebi Yayınla", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun FormLabel(text: String) {
    Text(text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp))
}
