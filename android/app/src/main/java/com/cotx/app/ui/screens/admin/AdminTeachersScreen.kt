package com.cotx.app.ui.screens.admin

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.AdminRepository
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.SuccessTextLight
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.ImageModelResolver
import kotlinx.coroutines.launch

/**
 * Yönetici ekranı: öğretmen başvurularını inceleme, onaylama ve reddetme.
 * Yetki sunucuda firestore.rules ile kontrol edilir; yönetici olmayan biri bu ekrana
 * bir şekilde ulaşsa bile belgeleri okuyamaz ve onay veremez.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTeachersScreen(
    adminUser: User,
    onNavigateToProfile: (userId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { AdminRepository() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: bekleyen, 1: onaylı
    var teachers by remember { mutableStateOf<List<User>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var busyTeacherId by remember { mutableStateOf<String?>(null) }

    var documentTeacher by remember { mutableStateOf<User?>(null) }
    var rejectTeacher by remember { mutableStateOf<User?>(null) }
    var revokeTeacher by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(selectedTab, reloadKey) {
        isLoading = true
        loadError = null
        repository.getTeachers(verified = selectedTab == 1)
            .onSuccess { teachers = it }
            .onFailure {
                teachers = emptyList()
                loadError = "Liste yüklenemedi: ${it.localizedMessage ?: "bilinmeyen hata"}"
            }
        isLoading = false
    }

    fun runAction(teacher: User, successMessage: String, action: suspend () -> Result<Unit>) {
        scope.launch {
            busyTeacherId = teacher.uid
            action()
                .onSuccess {
                    teachers = teachers.filterNot { it.uid == teacher.uid }
                    snackbarHostState.showSnackbar(successMessage)
                }
                .onFailure {
                    snackbarHostState.showSnackbar("İşlem başarısız: ${it.localizedMessage ?: "bilinmeyen hata"}")
                }
            busyTeacherId = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Öğretmen Onayları", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    IconButton(onClick = { reloadKey++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Yenile")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Bekleyenler") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Onaylılar") })
            }

            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryPurple)
                }
                loadError != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                teachers.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (selectedTab == 0) "Onay bekleyen öğretmen yok 🎉" else "Henüz onaylı öğretmen yok.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(teachers, key = { it.uid }) { teacher ->
                        TeacherReviewCard(
                            teacher = teacher,
                            isPendingTab = selectedTab == 0,
                            isBusy = busyTeacherId == teacher.uid,
                            onOpenProfile = { onNavigateToProfile(teacher.uid) },
                            onViewDocument = { documentTeacher = teacher },
                            onApprove = {
                                runAction(teacher, "${teacher.displayName} onaylandı") {
                                    repository.approveTeacher(teacher, adminUser)
                                }
                            },
                            onReject = { rejectTeacher = teacher },
                            onRevoke = { revokeTeacher = teacher }
                        )
                    }
                }
            }
        }
    }

    documentTeacher?.let { teacher ->
        TeacherDocumentDialog(
            teacher = teacher,
            repository = repository,
            onDismiss = { documentTeacher = null }
        )
    }

    rejectTeacher?.let { teacher ->
        var reason by remember(teacher.uid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTeacher = null },
            title = { Text("Başvuruyu reddet", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "${teacher.displayName} adlı öğretmenin belgesi silinecek ve yeni belge yüklemesi istenecek. " +
                            "Öğretmene bildirim gider."
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { if (it.length <= AdminRepository.MAX_REASON_LENGTH) reason = it },
                        label = { Text("Neden (öğretmen görecek)") },
                        placeholder = { Text("Örn: Belge okunmuyor, adın görünmüyor") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    rejectTeacher = null
                    runAction(teacher, "${teacher.displayName} reddedildi") {
                        repository.rejectTeacher(teacher, adminUser, reason)
                    }
                }) { Text("Reddet", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { rejectTeacher = null }) { Text("Vazgeç") } }
        )
    }

    revokeTeacher?.let { teacher ->
        AlertDialog(
            onDismissRequest = { revokeTeacher = null },
            title = { Text("Onayı kaldır", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${teacher.displayName} artık özel ders taleplerini göremeyecek ve Bekleyenler listesine dönecek. " +
                        "Belgesi silinmez, bildirim gönderilmez."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    revokeTeacher = null
                    runAction(teacher, "${teacher.displayName} onayı kaldırıldı") {
                        repository.revokeTeacher(teacher)
                    }
                }) { Text("Onayı kaldır", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { revokeTeacher = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun TeacherReviewCard(
    teacher: User,
    isPendingTab: Boolean,
    isBusy: Boolean,
    onOpenProfile: () -> Unit,
    onViewDocument: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onRevoke: () -> Unit
) {
    var expanded by remember(teacher.uid) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onOpenProfile() }
            ) {
                if (teacher.photoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = ImageModelResolver.resolve(teacher.photoUrl),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(SecondaryOrange),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(teacher.displayName.take(1).uppercase().ifEmpty { "Ö" }, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(teacher.displayName.ifEmpty { "(adsız)" }, fontWeight = FontWeight.Bold)
                    Text(
                        listOf(teacher.teacherUniversity, teacher.teacherDepartment).filter { it.isNotEmpty() }.joinToString(" - "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Sınavlar: " + teacher.teacherExamTypes.joinToString(", ") { ExamSubjectHelper.displayName(it) }.ifEmpty { "—" },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Branşlar: " + teacher.teacherSubjects.joinToString(", ").ifEmpty { "—" },
                style = MaterialTheme.typography.bodySmall
            )
            if (teacher.teacherAbout.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    teacher.teacherAbout,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded }
                )
            }
            if (teacher.socialLinks.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    teacher.socialLinks.values.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryPurple)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onViewDocument, modifier = Modifier.weight(1f)) { Text("Belge") }
                    if (isPendingTab) {
                        OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) {
                            Text("Reddet", color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessTextLight),
                            modifier = Modifier.weight(1f)
                        ) { Text("Onayla") }
                    } else {
                        OutlinedButton(onClick = onRevoke, modifier = Modifier.weight(1.4f)) {
                            Text("Onayı kaldır", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherDocumentDialog(
    teacher: User,
    repository: AdminRepository,
    onDismiss: () -> Unit
) {
    // null: yükleniyor, Result: sonuç (değer null ise belge yüklenmemiş)
    val documentResult by produceState<Result<String?>?>(initialValue = null, teacher.uid) {
        value = repository.getTeacherDocument(teacher.uid)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.85f),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text("${teacher.displayName} – Belge", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val result = documentResult
                    when {
                        result == null -> CircularProgressIndicator(color = PrimaryPurple)
                        result.isFailure -> Text(
                            "Belge okunamadı: ${result.exceptionOrNull()?.localizedMessage}",
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        result.getOrNull() == null -> Text(
                            if (teacher.teacherVerified) {
                                "Belge yok. Onaylı öğretmenlerin belgesi onaydan 30 gün sonra silinir."
                            } else {
                                "Bu öğretmen henüz belge yüklemedi."
                            },
                            textAlign = TextAlign.Center
                        )
                        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            AsyncImage(
                                model = ImageModelResolver.resolve(result.getOrNull()),
                                contentDescription = "Öğretmen belgesi",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Kapat") }
            }
        }
    }
}
