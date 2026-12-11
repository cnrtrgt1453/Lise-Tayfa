package com.cotx.app.ui.screens.lesson

import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonRequest
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.TeacherFilter

/** Onaylı öğretmenin gördüğü açık özel ders talepleri */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherRequestsScreen(
    teacher: User,
    onOpenRequest: (requestId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { LessonRepository() }
    var allRequests by remember { mutableStateOf<List<LessonRequest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    // Öğretmen tek sınava hazırlıyorsa filtre onunla başlar
    var selectedExam by rememberSaveable {
        mutableStateOf(teacher.teacherExamTypes.singleOrNull() ?: TeacherFilter.ALL)
    }
    var selectedSubject by rememberSaveable { mutableStateOf(TeacherFilter.ALL) }
    val subjectOptions = remember(selectedExam) { TeacherFilter.subjectOptions(selectedExam) }
    LaunchedEffect(subjectOptions) { if (selectedSubject !in subjectOptions) selectedSubject = TeacherFilter.ALL }

    LaunchedEffect(reloadKey) {
        isLoading = true
        loadError = null
        repository.getOpenRequests()
            .onSuccess { allRequests = it }
            .onFailure { loadError = "Talepler yüklenemedi. Hesabının onaylı olduğundan ve bağlantından emin olup yenile." }
        isLoading = false
    }

    val requests = remember(allRequests, selectedExam, selectedSubject, teacher) {
        TeacherFilter.applyRequests(allRequests, selectedExam, selectedSubject, teacher)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Özel Ders Talepleri", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    IconButton(onClick = { reloadKey++ }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Yenile")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Spacer(Modifier.height(8.dp))
            SingleChipRow(
                options = listOf(TeacherFilter.ALL) + ExamSubjectHelper.ALL_EXAMS,
                selected = selectedExam,
                label = { if (it == TeacherFilter.ALL) "Tüm sınavlar" else ExamSubjectHelper.displayName(it) },
                onSelect = { selectedExam = it }
            )
            SingleChipRow(
                options = subjectOptions,
                selected = selectedSubject,
                label = { if (it == TeacherFilter.ALL) "Tüm dersler" else it },
                onSelect = { selectedSubject = it }
            )
            HorizontalDivider(Modifier.padding(top = 4.dp))

            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryPurple)
                }
                loadError != null -> CenteredInfo(loadError!!)
                requests.isEmpty() -> EmptyState(
                    text = if (allRequests.isEmpty()) "Şu an açık talep yok. Öğrenciler talep açtıkça burada görünecek."
                    else "Bu filtrelere uyan talep yok.",
                    icon = if (allRequests.isEmpty()) Icons.Outlined.Inbox else Icons.Outlined.FilterAltOff,
                    actionLabel = if (allRequests.isEmpty()) null else "Filtreleri temizle",
                    onAction = { selectedExam = TeacherFilter.ALL; selectedSubject = TeacherFilter.ALL }
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Text("${requests.size} açık talep", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(requests, key = { it.id }) { request ->
                        RequestCard(request = request, showStudent = true, onClick = { onOpenRequest(request.id) })
                    }
                }
            }
        }
    }
}
