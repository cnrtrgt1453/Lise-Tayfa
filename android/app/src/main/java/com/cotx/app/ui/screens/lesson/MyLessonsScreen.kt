package com.cotx.app.ui.screens.lesson

import com.cotx.app.ui.theme.WarningTextLight
import com.cotx.app.util.LessonStats
import com.cotx.app.util.LessonConflicts
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.MoreVert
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
    val conflictGuard = rememberLessonConflictGuard(viewer)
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
    var declining by remember { mutableStateOf<Lesson?>(null) }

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
    // Saati geçmiş ama "yapıldı" işaretlenmemiş dersler (yalnızca öğretmen işaretler)
    val unmarkedCount = if (isTeacher) past.count { it.status == LessonConstants.LESSON_ACCEPTED } else 0

    // Öğretmenin bekleyen daveti yok ama işaretlenecek dersi varsa ekran doğrudan Geçmiş'te açılır
    var autoTabDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (!isLoading && !autoTabDone) {
            autoTabDone = true
            if (selectedTab == 0 && pending.isEmpty() && unmarkedCount > 0) selectedTab = 2
        }
    }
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

    declining?.let { lesson ->
        DeclineReasonDialog(
            onDismiss = { declining = null },
            onConfirm = { reason ->
                declining = null
                run(lesson, { repository.respond(lesson, false, viewer, reason) }, "Davet reddedildi, açıklaman öğretmene iletildi.")
            }
        )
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
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Geçmiş")
                        if (unmarkedCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Badge(containerColor = WarningTextLight, contentColor = Color.White) { Text("$unmarkedCount") }
                        }
                    }
                })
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
                        lessonGroups(shown, selectedTab, isTeacher, now).forEach { (title, group) ->
                            if (title != null) item(key = "header_$title") { GroupHeader(title) }
                            items(group, key = { it.id }) { lesson ->
                            LessonSessionCard(
                                lesson = lesson,
                                viewer = viewer,
                                now = now,
                                busy = busyId == lesson.id || conflictGuard.checking,
                                onOpenProfile = onNavigateToProfile,
                                onMessage = onNavigateToDM,
                                onAccept = {
                                    val slot = lesson.startAt?.let { LessonConflicts.Slot(it, lesson.durationMinutes) }
                                    conflictGuard.check(slot, excludeId = lesson.id) {
                                        run(lesson, { repository.respond(lesson, true, viewer) }, "Ders kabul edildi.")
                                    }
                                },
                                onDecline = { declining = lesson },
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
    }

    conflictGuard.Dialogs()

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

private const val UNMARKED_TITLE = "İşaretlenmeyi bekliyor"

/**
 * Sekmedeki dersleri başlıklı gruplara ayırır.
 * Yaklaşan: bu hafta / gelecek hafta / daha sonra. Geçmiş (öğretmen): önce işaretlenmeyi bekleyenler.
 */
private fun lessonGroups(shown: List<Lesson>, tab: Int, isTeacher: Boolean, now: Date): List<Pair<String?, List<Lesson>>> {
    val groups: List<Pair<String?, List<Lesson>>> = when {
        tab == 1 -> {
            val thisWeekEnd = LessonStats.weekStart(now, 1)
            val nextWeekEnd = LessonStats.weekStart(now, 2)
            listOf(
                "Bu hafta" to shown.filter { l -> l.startAt?.before(thisWeekEnd) ?: true },
                "Gelecek hafta" to shown.filter { l -> l.startAt?.let { !it.before(thisWeekEnd) && it.before(nextWeekEnd) } ?: false }
            ) + byMonth(shown.filter { l -> l.startAt?.let { !it.before(nextWeekEnd) } ?: false })
        }
        tab == 2 && isTeacher -> {
            val unmarked = shown.filter { it.status == LessonConstants.LESSON_ACCEPTED }
            listOf(UNMARKED_TITLE to unmarked.sortedBy { it.startAt }) + byMonth(shown - unmarked.toSet())
        }
        tab == 2 -> byMonth(shown)
        else -> listOf(null to shown)
    }
    return groups.filter { it.second.isNotEmpty() }
}

/** Dersleri sırayı bozmadan ay başlıklarına böler ("Ocak 2027") */
private fun byMonth(lessons: List<Lesson>): List<Pair<String?, List<Lesson>>> {
    val fmt = SimpleDateFormat("MMMM yyyy", Locale("tr", "TR"))
    return lessons.groupBy { l -> l.startAt?.let { fmt.format(it) } ?: "Tarihsiz" }
        .map { (month, list) -> month to list }
}

@Composable
private fun GroupHeader(title: String) {
    Text(
        title.uppercase(Locale("tr", "TR")),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = androidx.compose.ui.unit.TextUnit(0.6f, androidx.compose.ui.unit.TextUnitType.Sp),
        color = if (title == UNMARKED_TITLE) readableText(SecondaryOrange) else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/** Kartın solundaki tarih bloğu: gün adı, gün ve başlangıç saati */
@Composable
private fun DateBlock(start: Date?, background: Color, foreground: Color) {
    val tr = Locale("tr", "TR")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(vertical = 8.dp)
    ) {
        if (start == null) {
            Text("–", color = foreground, fontWeight = FontWeight.Bold)
        } else {
            Text(SimpleDateFormat("EEE", tr).format(start).uppercase(tr), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = foreground)
            Text(SimpleDateFormat("d", tr).format(start), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = foreground)
            Text(SimpleDateFormat("HH:mm", tr).format(start), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = foreground)
        }
    }
}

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
    val otherName = (if (isTeacher) lesson.studentName else lesson.teacherName).ifEmpty { if (isTeacher) "Öğrenci" else "Öğretmen" }
    val otherPhoto = if (isTeacher) lesson.studentPhotoUrl else lesson.teacherPhotoUrl
    val started = lesson.startAt?.let { !it.after(now) } ?: false
    val ended = lesson.endAt?.let { !it.after(now) } ?: false
    val status = lesson.status
    val needsMark = isTeacher && status == LessonConstants.LESSON_ACCEPTED && ended
    val inactive = status == LessonConstants.LESSON_DECLINED || status == LessonConstants.LESSON_CANCELLED

    val (blockBg, blockFg) = when {
        needsMark || status == LessonConstants.LESSON_INVITED -> SecondaryOrange.copy(alpha = 0.14f) to readableText(SecondaryOrange)
        status == LessonConstants.LESSON_DONE -> AccentTeal.copy(alpha = 0.16f) to readableText(AccentTeal)
        inactive -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) to MaterialTheme.colorScheme.onSurfaceVariant
        else -> PrimaryPurple.copy(alpha = 0.10f) to readableText(PrimaryPurple)
    }
    val meta = listOf(
        lesson.subject,
        "${lesson.durationMinutes} dk",
        LessonConstants.modeLabel(lesson.lessonMode),
        if (lesson.fee == 0) "Ücretsiz" else LessonStats.formatMoney(lesson.fee)
    ).filter { it.isNotBlank() }.joinToString(" · ")

    // Kartın altındaki ana işlemler; geri kalanlar ⋮ menüsünde
    val menu = buildList<Triple<String, Boolean, () -> Unit>> { // (etiket, yıkıcı mı, işlem)
        when {
            !isTeacher && status == LessonConstants.LESSON_ACCEPTED && !started -> add(Triple("Dersi iptal et", true, onCancel))
            isTeacher && status == LessonConstants.LESSON_INVITED -> {
                add(Triple("Zamanı değiştir", false, onReschedule))
                add(Triple("Daveti geri çek", true, onCancel))
            }
            isTeacher && status == LessonConstants.LESSON_ACCEPTED -> {
                if (!ended) add(Triple("Zamanı değiştir", false, onReschedule))
                add(Triple("Dersi iptal et", true, onCancel))
            }
            isTeacher && status == LessonConstants.LESSON_DONE -> {
                add(Triple("Yapıldı işaretini geri al", false) { onMarkDone(false) })
                // Uygulama dışı dersler yalnızca öğretmenin kaydıdır; yanlış girileni silebilir
                if (lesson.external) add(Triple("Sil", true, onDelete))
            }
            isTeacher && inactive -> add(Triple("Sil", true, onDelete))
        }
        if (!lesson.external) add(Triple("Mesaj gönder", false) { onMessage(otherId, otherName) })
    }
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(),
        border = if (needsMark) androidx.compose.foundation.BorderStroke(1.dp, SecondaryOrange.copy(alpha = 0.45f)) else appCardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                DateBlock(lesson.startAt, blockBg, blockFg)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false).then(
                                if (lesson.external) Modifier else Modifier.clickable { onOpenProfile(otherId) }
                            )
                        ) {
                            LessonAvatar(otherName, otherPhoto, size = 24.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                otherName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // Yaklaşan derslerin hepsi kabul edilmiş; o etiketi tekrar tekrar göstermeye gerek yok
                        if (!(status == LessonConstants.LESSON_ACCEPTED && !ended)) {
                            Spacer(Modifier.width(6.dp))
                            LessonStatusBadge(status, ended)
                        }
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (lesson.external || lesson.seriesId.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (lesson.external) LessonTag("Uygulama dışı", Color.Gray)
                            if (lesson.seriesId.isNotEmpty()) LessonTag("Haftalık", AccentTeal)
                        }
                    }
                    if (lesson.note.isNotBlank()) {
                        Text(
                            "Not: ${lesson.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (status == LessonConstants.LESSON_DECLINED && lesson.declineReason.isNotBlank()) {
                        Text(
                            "Ret nedeni: ${lesson.declineReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (status == LessonConstants.LESSON_CANCELLED && lesson.cancelledBy.isNotEmpty()) {
                        Text(
                            "İptal eden: " + if (lesson.cancelledBy == viewer.uid) "Sen" else otherName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!busy && menu.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Ders seçenekleri", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            menu.forEach { (label, destructive, action) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                                    onClick = { menuOpen = false; action() }
                                )
                            }
                        }
                    }
                }
            }

            if (needsMark) {
                Text(
                    "Ders yapıldıysa işaretle; aylık kazancına eklenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = readableText(SecondaryOrange)
                )
            }

            if (busy) {
                LinearProgressIndicator(color = PrimaryPurple, modifier = Modifier.fillMaxWidth())
            } else {
                when {
                    // Öğrenci: daveti yanıtla
                    !isTeacher && status == LessonConstants.LESSON_INVITED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onAccept,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            modifier = Modifier.weight(1f)
                        ) { Text("Kabul et") }
                        OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text("Reddet") }
                    }
                    // Öğretmen: başlamış dersi işaretle
                    isTeacher && status == LessonConstants.LESSON_ACCEPTED && started -> Button(
                        onClick = { onMarkDone(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessTextLight),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Yapıldı olarak işaretle") }
                }
            }
        }
    }
}
