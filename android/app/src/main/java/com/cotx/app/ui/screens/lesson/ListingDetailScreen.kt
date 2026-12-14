package com.cotx.app.ui.screens.lesson

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.ListingApplication
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonConflicts
import kotlinx.coroutines.launch

/**
 * İlan ayrıntısı. Öğrenci ilana başvurur (ya da başvurusunu görür / geri çeker).
 * İlan sahibi öğretmen ilanı düzenler, yayından kaldırır, siler ve başvuruları kabul/ret eder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingDetailScreen(
    listingId: String,
    viewer: User,
    onNavigateToProfile: (userId: String) -> Unit,
    onNavigateToDM: (userId: String, name: String) -> Unit,
    onEdit: (listingId: String) -> Unit,
    onNavigateBack: () -> Unit,
    onScheduleLesson: (studentId: String) -> Unit = {}
) {
    val repository = remember { LessonRepository() }
    val conflictGuard = rememberLessonConflictGuard(viewer)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var listing by remember { mutableStateOf<LessonListing?>(null) }
    var applications by remember { mutableStateOf<List<ListingApplication>>(emptyList()) }
    var myApplication by remember { mutableStateOf<ListingApplication?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var applicationToAccept by remember { mutableStateOf<ListingApplication?>(null) }

    val isOwner = listing?.teacherId == viewer.uid

    // Düzenleme ekranından dönünce tazele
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
        isLoading = true
        val l = repository.getListing(listingId).getOrNull()
        listing = l
        if (l != null) {
            if (l.teacherId == viewer.uid) {
                applications = repository.getApplications(listingId).getOrDefault(emptyList())
            } else if (!viewer.isTeacher) {
                myApplication = repository.getMyApplication(listingId, viewer.uid).getOrNull()
            }
        }
        isLoading = false
    }

    fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        busy = true
        scope.launch {
            block()
                .onSuccess {
                    Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
                    reloadKey++
                }
                .onFailure {
                    val msg = if (it is IllegalArgumentException) it.message else "İşlem yapılamadı. Tekrar dene."
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            busy = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Öğretmen İlanı", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    val l = listing
                    if (isOwner && l != null) {
                        IconButton(onClick = { onEdit(l.id) }) { Icon(Icons.Default.Edit, contentDescription = "Düzenle") }
                        Box {
                            IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Seçenekler") }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (l.active) "Yayından kaldır" else "Yeniden yayınla") },
                                    onClick = {
                                        showMenu = false
                                        runAction(if (l.active) "İlan yayından kaldırıldı" else "İlan yeniden yayında") {
                                            repository.setListingActive(l.id, !l.active)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("İlanı sil", color = MaterialTheme.colorScheme.error) },
                                    onClick = { showMenu = false; confirmDelete = true }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val l = listing
        when {
            isLoading && l == null -> Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryPurple)
            }
            l == null -> CenteredInfo("Bu ilan kaldırılmış.", Modifier.padding(innerPadding))
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ListingInfoCard(l, onTeacherClick = { onNavigateToProfile(l.teacherId) })
                when {
                    isOwner -> OwnerApplicationsSection(
                        applications = applications,
                        busy = busy,
                        onOpenProfile = onNavigateToProfile,
                        onAccept = { app -> applicationToAccept = app },
                        onReject = { app ->
                            runAction("Başvuru reddedildi") {
                                repository.setApplicationStatus(l, app, LessonConstants.STATUS_REJECTED, viewer)
                            }
                        },
                        onMessage = { app -> onNavigateToDM(app.studentId, app.studentName) },
                        onSchedule = if (viewer.teacherVerified) { { app -> onScheduleLesson(app.studentId) } } else null
                    )
                    viewer.isTeacher -> Text(
                        "Öğretmen hesapları ilanlara başvuramaz.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> StudentApplySection(
                        listing = l,
                        myApplication = myApplication,
                        busy = busy,
                        onApply = { msg -> runAction("Başvurun gönderildi 🎉") { repository.applyToListing(l, viewer, msg) } },
                        onWithdraw = { runAction("Başvurun geri çekildi") { repository.withdrawApplication(l.id, viewer.uid) } },
                        onMessage = { onNavigateToDM(l.teacherId, l.teacherName) }
                    )
                }
            }
        }
    }

    applicationToAccept?.let { app ->
        val l = listing
        if (l != null) AcceptApplicationDialog(
            listing = l,
            application = app,
            onDismiss = { applicationToAccept = null },
            onConfirm = { slot, subject ->
                // Davet edilecek zaman öğretmenin kendi dersleriyle denetlenir; engel varsa pencere açık kalır
                conflictGuard.check(slot?.let { LessonConflicts.Slot(it.startAt, it.durationMinutes) }) {
                    applicationToAccept = null
                    runAction(if (slot != null) "Başvuru kabul edildi, ders daveti gönderildi 📅" else "Başvuru kabul edildi. Mesaj kutunda sohbet açıldı.") {
                        repository.setApplicationStatus(l, app, LessonConstants.STATUS_ACCEPTED, viewer, slot, subject)
                    }
                }
            }
        )
    }

    conflictGuard.Dialogs()

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("İlanı sil", fontWeight = FontWeight.Bold) },
            text = { Text("İlan silinecek ve öğrenciler artık göremeyecek. Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        repository.deleteListing(listingId)
                            .onSuccess { onNavigateBack() }
                            .onFailure { Toast.makeText(context, "İlan silinemedi.", Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Sil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListingInfoCard(l: LessonListing, onTeacherClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onTeacherClick)) {
                LessonAvatar(l.teacherName, l.teacherPhotoUrl, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.teacherName.ifEmpty { "Öğretmen" }, fontWeight = FontWeight.Bold)
                    Text("Profili gör", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple)
                }
                if (!l.active) LessonTag("Yayında değil", androidx.compose.ui.graphics.Color.Gray)
            }
            Text(l.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                l.examTypes.forEach { LessonTag(ExamSubjectHelper.displayName(it)) }
                l.subjects.forEach { LessonTag(it, SecondaryOrange) }
            }
            Text(l.description, style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            InfoRow("Ücret", "${l.hourlyFee} ₺/saat")
            InfoRow("Ders şekli", locationText(l.lessonMode, l.city))
            InfoRow("Yayın tarihi", formatLessonDate(l.createdAt))
        }
    }
}

@Composable
private fun StudentApplySection(
    listing: LessonListing,
    myApplication: ListingApplication?,
    busy: Boolean,
    onApply: (String) -> Unit,
    onWithdraw: () -> Unit,
    onMessage: () -> Unit
) {
    if (myApplication != null) {
        SectionTitle("Başvurun")
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PrimaryPurple.copy(alpha = 0.08f))
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusBadge(myApplication.status)
                Text(myApplication.message, style = MaterialTheme.typography.bodyMedium)
                Text(
                    when (myApplication.status) {
                        LessonConstants.STATUS_ACCEPTED -> "Öğretmen başvurunu kabul etti. Ders daveti gelirse Derslerim'den onaylayabilirsin; ders gününü mesajlaşarak da belirleyebilirsiniz."
                        LessonConstants.STATUS_REJECTED -> "Öğretmen bu başvuruyu kabul etmedi."
                        else -> "Öğretmen başvurunu inceleyecek. Bu sırada ona mesaj da gönderebilirsin."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (myApplication.status == LessonConstants.STATUS_PENDING) {
                        OutlinedButton(onClick = onWithdraw, enabled = !busy) { Text("Geri çek") }
                    }
                    if (myApplication.status != LessonConstants.STATUS_REJECTED) {
                        Button(onClick = onMessage, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mesaj gönder")
                        }
                    }
                }
            }
        }
        return
    }

    if (!listing.active) {
        Text("Bu ilan şu an başvuru almıyor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    var message by remember { mutableStateOf("") }
    SectionTitle("Başvur")
    Text(
        "Başvurduğunda öğretmen sana mesaj atabilir hâle gelir. Kendinden, hedefinden ve uygun olduğun zamanlardan kısaca bahset.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedTextField(
        value = message,
        onValueChange = { if (it.length <= 500) message = it },
        label = { Text("Öğretmene mesajın") },
        supportingText = { Text("${message.length}/500") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
    )
    Button(
        onClick = { onApply(message) },
        enabled = !busy && message.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) { Text("Başvuruyu Gönder", fontWeight = FontWeight.Bold) }
}

@Composable
private fun OwnerApplicationsSection(
    applications: List<ListingApplication>,
    busy: Boolean,
    onOpenProfile: (String) -> Unit,
    onAccept: (ListingApplication) -> Unit,
    onReject: (ListingApplication) -> Unit,
    onMessage: (ListingApplication) -> Unit,
    onSchedule: ((ListingApplication) -> Unit)?
) {
    SectionTitle("Başvurular (${applications.size})")
    if (applications.isEmpty()) {
        Text("Henüz başvuru yok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryPurple)
    applications.forEach { app ->
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = appCardColors(), border = appCardBorder()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onOpenProfile(app.studentId) }) {
                    LessonAvatar(app.studentName, app.studentPhotoUrl, size = 36.dp, color = PrimaryPurple)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.studentName.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.Bold)
                        Text(formatLessonDate(app.createdAt), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusBadge(app.status)
                }
                Text(app.message, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onMessage(app) }) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mesaj")
                    }
                    Spacer(Modifier.weight(1f))
                    if (app.status == LessonConstants.STATUS_ACCEPTED && onSchedule != null) {
                        ScheduleShortcutButton(onClick = { onSchedule(app) })
                    }
                    if (app.status == LessonConstants.STATUS_PENDING) {
                        TextButton(onClick = { onReject(app) }, enabled = !busy) { Text("Reddet") }
                        Button(
                            onClick = { onAccept(app) },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) { Text("Kabul et") }
                    }
                }
            }
        }
    }
}

/** Başvuruyu kabul ederken öğretmen isteğe bağlı olarak tek seferlik ders zamanı önerir */
@Composable
private fun AcceptApplicationDialog(
    listing: LessonListing,
    application: ListingApplication,
    onDismiss: () -> Unit,
    onConfirm: (slot: com.cotx.app.data.repository.LessonRepository.ProposedSlot?, subject: String) -> Unit
) {
    var slot by remember { mutableStateOf<com.cotx.app.data.repository.LessonRepository.ProposedSlot?>(null) }
    var subject by remember { mutableStateOf(listing.subjects.firstOrNull().orEmpty()) }
    val slotInvalid = slot?.let { it.startAt.time <= System.currentTimeMillis() } ?: false
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Başvuruyu kabul et", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("${application.studentName.ifEmpty { "Öğrenci" }} ile mesaj kutunuzda bir sohbet açılır.")
                ProposedSlotPicker(
                    initialStart = null,
                    initialDuration = 60,
                    title = "Ders daveti gönder",
                    hint = "Tek seferlik ders için zaman seç; öğrenci Derslerim'den kabul ederse ders iki tarafın programına eklenir. Düzenli dersleri anlaştıktan sonra planla.",
                    onChange = { slot = it }
                )
                if (slot != null && listing.subjects.size > 1) {
                    SingleChipRow(options = listing.subjects, selected = subject, edgePadding = 0.dp) { subject = it }
                }
                if (slot != null) {
                    Text(
                        "Ders ücreti: ${LessonConstants.lessonFee(listing.hourlyFee, slot!!.durationMinutes)} ₺",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(slot, subject) }, enabled = !slotInvalid && (slot == null || subject.isNotBlank())) {
                Text("Kabul et", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}
