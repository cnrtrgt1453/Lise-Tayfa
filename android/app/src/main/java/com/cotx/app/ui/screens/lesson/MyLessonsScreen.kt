package com.cotx.app.ui.screens.lesson

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.History
import com.cotx.app.ui.theme.readableText
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.SuccessTextLight
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Derslerim (v2 Aşama 4): öğretmen ve öğrenci için ortak ekran.
 * Sekmeler: davetler (bekleyen) · yaklaşan · geçmiş.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyLessonsScreen(
    viewer: User,
    onScheduleLesson: (() -> Unit)?,
    onReschedule: (lessonId: String) -> Unit,
    onNavigateToProfile: (userId: String) -> Unit,
    onNavigateToDM: (userId: String, name: String) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenCalendar: () -> Unit = {}
) {
    val repository = remember { ScheduleRepository() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTeacher = viewer.isTeacher

    var lessons by remember { mutableStateOf<List<Lesson>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, Lesson>?>(null) } // ("cancel" | "delete", ders)

    // Form ekranından dönünce tazele
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var first = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (first) first = false else reloadKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reloadKey) {
        isLoading = lessons.isEmpty()
        loadError = null
        repository.getMyLessons(viewer)
            .onSuccess {
                lessons = it
                if (isTeacher) repository.syncPublicCalendar(viewer, it)
            }
            .onFailure { loadError = "Derslerin yüklenemedi. Bağlantını kontrol et." }
        isLoading = false
    }

    val now = remember(lessons) { Date() }
    val pending = lessons.filter { it.status == LessonConstants.LESSON_INVITED }.sortedBy { it.startAt }
    val upcoming = lessons.filter {
        it.status == LessonConstants.LESSON_ACCEPTED && (it.endAt?.after(now) ?: false)
    }.sortedBy { it.startAt }
    val past = (lessons - pending.toSet() - upcoming.toSet()).sortedByDescending { it.startAt }
    val shown = when (selectedTab) { 0 -> pending; 1 -> upcoming; else -> past }

    fun run(lesson: Lesson, action: suspend () -> Result<Unit>, successText: String) {
        if (busyId != null) return
        busyId = lesson.id
        scope.launch {
            action()
                .onSuccess {
                    Toast.makeText(context, successText, Toast.LENGTH_SHORT).show()
                    reloadKey++
                }
                .onFailure { Toast.makeText(context, "İşlem yapılamadı. Bağlantını kontrol edip tekrar dene.", Toast.LENGTH_LONG).show() }
            busyId = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Derslerim", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    IconButton(onClick = onOpenCalendar) { Icon(Icons.Default.CalendarMonth, contentDescription = "Haftalık takvim") }
                    IconButton(onClick = { reloadKey++ }) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
                }
            )
        },
        floatingActionButton = {
            if (onScheduleLesson != null) {
                ExtendedFloatingActionButton(
                    onClick = onScheduleLesson,
                    containerColor = PrimaryPurple,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Ders Planla", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, contentColor = PrimaryPurple) {
                val firstLabel = if (isTeacher) "Bekleyen" else "Davetler"
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 },
                    text = { Text(if (pending.isEmpty()) firstLabel else "$firstLabel (${pending.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 },
                    text = { Text(if (upcoming.isEmpty()) "Yaklaşan" else "Yaklaşan (${upcoming.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Geçmiş") })
            }
            ReminderToggleRow(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp))
            Box(Modifier.fillMaxSize()) {
                when {
                    isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                    loadError != null -> CenteredInfo(loadError!!)
                    shown.isEmpty() -> EmptyState(
                        text = emptyText(selectedTab, isTeacher),
                        icon = if (selectedTab == 2) Icons.Outlined.History else Icons.Outlined.EventAvailable,
                        // Öğretmende sağ alttaki "Ders Planla" butonu zaten var; ikinci buton gereksiz
                    )
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(shown, key = { it.id }) { lesson ->
                            LessonSessionCard(
                                lesson = lesson,
                                viewer = viewer,
                                now = now,
                                busy = busyId == lesson.id,
                                onOpenProfile = onNavigateToProfile,
                                onMessage = onNavigateToDM,
                                onAccept = { run(lesson, { repository.respond(lesson, true, viewer) }, "Ders kabul edildi.") },
                                onDecline = { run(lesson, { repository.respond(lesson, false, viewer) }, "Davet reddedildi.") },
                                onCancel = { confirm = "cancel" to lesson },
                                onDelete = { confirm = "delete" to lesson },
                                onReschedule = { onReschedule(lesson.id) },
                                onMarkDone = { done ->
                                    run(lesson, { repository.setDone(lesson, done) },
                                        if (done) "Ders yapıldı olarak işaretlendi." else "İşaret geri alındı.")
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    confirm?.let { (kind, lesson) ->
        val isCancel = kind == "cancel"
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (isCancel) "Ders iptal edilsin mi?" else "Ders silinsin mi?") },
            text = {
                Text(
                    when {
                        isCancel && lesson.external -> "${lesson.subject} · ${ScheduleRepository.formatDateTime(lesson.startAt)}"
                        isCancel -> "${lesson.subject} · ${ScheduleRepository.formatDateTime(lesson.startAt)}\nKarşı tarafa iptal bildirimi gider."
                        lesson.status == LessonConstants.LESSON_DONE -> "Bu ders listenden kalıcı olarak silinir ve aylık kazancından düşer."
                        else -> "Bu ders listenden kalıcı olarak silinir."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (isCancel) run(lesson, { repository.cancel(lesson, viewer) }, "Ders iptal edildi.")
                    else run(lesson, { repository.deleteLesson(lesson.id) }, "Ders silindi.")
                }) { Text(if (isCancel) "İptal et" else "Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } }
        )
    }
}

private fun emptyText(tab: Int, isTeacher: Boolean) = when (tab) {
    0 -> if (isTeacher) "Onay bekleyen davetin yok. \"Ders Planla\" ile öğrencine ders daveti gönder ya da uygulama dışındaki öğrencinin dersini ekle."
    else "Bekleyen ders davetin yok. Öğretmenin ders planladığında burada görünür."
    1 -> "Yaklaşan dersin yok."
    else -> "Geçmiş dersin yok."
}

@Composable
private fun LessonStatusBadge(status: String, ended: Boolean) {
    val (label, color) = when (status) {
        LessonConstants.LESSON_INVITED -> "Onay bekliyor" to SecondaryOrange
        LessonConstants.LESSON_ACCEPTED -> if (ended) "İşaretle" to SecondaryOrange else "Kabul edildi" to PrimaryPurple
        LessonConstants.LESSON_DECLINED -> "Reddedildi" to Color.Gray
        LessonConstants.LESSON_CANCELLED -> "İptal edildi" to Color.Gray
        LessonConstants.LESSON_DONE -> "Yapıldı" to AccentTeal
        else -> status to Color.Gray
    }
    LessonTag(label, color)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonSessionCard(
    lesson: Lesson,
    viewer: User,
    now: Date,
    busy: Boolean,
    onOpenProfile: (String) -> Unit,
    onMessage: (String, String) -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onReschedule: () -> Unit,
    onMarkDone: (Boolean) -> Unit
) {
    val isTeacher = viewer.uid == lesson.teacherId
    val otherId = if (isTeacher) lesson.studentId else lesson.teacherId
    val otherName = if (isTeacher) lesson.studentName else lesson.teacherName
    val otherPhoto = if (isTeacher) lesson.studentPhotoUrl else lesson.teacherPhotoUrl
    val started = lesson.startAt?.let { !it.after(now) } ?: false
    val ended = lesson.endAt?.let { !it.after(now) } ?: false
    val tr = Locale("tr", "TR")
    val timeText = lesson.startAt?.let { start ->
        SimpleDateFormat("d MMMM EEEE, HH:mm", tr).format(start) + "–" +
            SimpleDateFormat("HH:mm", tr).format(lesson.endAt!!)
    }.orEmpty()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).then(
                        if (lesson.external) Modifier else Modifier.clickable { onOpenProfile(otherId) }
                    )
                ) {
                    LessonAvatar(otherName, otherPhoto, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(otherName.ifEmpty { if (isTeacher) "Öğrenci" else "Öğretmen" }, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                lesson.external -> "Uygulama dışı öğrencin"
                                isTeacher -> "Öğrencin"
                                else -> "Öğretmenin"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LessonStatusBadge(lesson.status, ended)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LessonTag(lesson.subject, SecondaryOrange)
                if (lesson.seriesId.isNotEmpty()) LessonTag("Haftalık", AccentTeal)
            }
            Text(timeText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            InfoRow("Süre", "${lesson.durationMinutes} dk")
            InfoRow("Ücret", if (lesson.fee == 0) "Ücretsiz" else "${lesson.fee} ₺")
            InfoRow("Ders şekli", LessonConstants.modeLabel(lesson.lessonMode))
            InfoRow("Not", lesson.note)
            if (lesson.status == LessonConstants.LESSON_CANCELLED && lesson.cancelledBy.isNotEmpty()) {
                InfoRow("İptal eden", if (lesson.cancelledBy == viewer.uid) "Sen" else otherName)
            }
            if (isTeacher && lesson.status == LessonConstants.LESSON_ACCEPTED && ended) {
                Text(
                    "Ders yapıldıysa işaretle; aylık kazancına eklenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = readableText(SecondaryOrange)
                )
            }

            if (busy) {
                LinearProgressIndicator(color = PrimaryPurple, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    when {
                        // Öğrenci: daveti yanıtla
                        !isTeacher && lesson.status == LessonConstants.LESSON_INVITED -> {
                            Button(onClick = onAccept, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) { Text("Kabul et") }
                            OutlinedButton(onClick = onDecline) { Text("Reddet") }
                        }
                        !isTeacher && lesson.status == LessonConstants.LESSON_ACCEPTED && !started -> {
                            OutlinedButton(onClick = onCancel) { Text("İptal et") }
                        }
                        isTeacher && lesson.status == LessonConstants.LESSON_INVITED -> {
                            OutlinedButton(onClick = onReschedule) { Text("Zamanı değiştir") }
                            OutlinedButton(onClick = onCancel) { Text("Daveti geri çek") }
                        }
                        isTeacher && lesson.status == LessonConstants.LESSON_ACCEPTED -> {
                            if (started) {
                                Button(onClick = { onMarkDone(true) }, colors = ButtonDefaults.buttonColors(containerColor = SuccessTextLight)) { Text("Yapıldı") }
                            }
                            if (!ended) OutlinedButton(onClick = onReschedule) { Text("Zamanı değiştir") }
                            OutlinedButton(onClick = onCancel) { Text("İptal et") }
                        }
                        isTeacher && lesson.status == LessonConstants.LESSON_DONE -> {
                            TextButton(onClick = { onMarkDone(false) }) { Text("Yapıldı işaretini geri al") }
                            // Uygulama dışı dersler yalnızca öğretmenin kaydıdır; yanlış girileni silebilir
                            if (lesson.external) TextButton(onClick = onDelete) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                        }
                        isTeacher && lesson.status in listOf(LessonConstants.LESSON_DECLINED, LessonConstants.LESSON_CANCELLED) -> {
                            TextButton(onClick = onDelete) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    if (!lesson.external) TextButton(onClick = { onMessage(otherId, otherName) }) { Text("Mesaj") }
                }
            }
        }
    }
}
