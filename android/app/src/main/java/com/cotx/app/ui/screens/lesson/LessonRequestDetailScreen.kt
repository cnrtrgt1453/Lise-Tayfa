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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.LessonOffer
import com.cotx.app.data.model.LessonRequest
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.LessonConflicts
import kotlinx.coroutines.launch

/**
 * Talep ayrıntısı. Talep sahibi öğrenci teklifleri görür, kabul/ret eder, talebi kapatır.
 * Onaylı öğretmen talebi görür ve teklif verir / düzenler / geri çeker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonRequestDetailScreen(
    requestId: String,
    viewer: User,
    onNavigateToProfile: (userId: String) -> Unit,
    onNavigateToDM: (userId: String, name: String) -> Unit,
    onNavigateBack: () -> Unit,
    onScheduleLesson: (studentId: String) -> Unit = {}
) {
    val repository = remember { LessonRepository() }
    val conflictGuard = rememberLessonConflictGuard(viewer)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var request by remember { mutableStateOf<LessonRequest?>(null) }
    var offers by remember { mutableStateOf<List<LessonOffer>>(emptyList()) }
    var myOffer by remember { mutableStateOf<LessonOffer?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var offerToAccept by remember { mutableStateOf<LessonOffer?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val isOwner = request?.studentId == viewer.uid

    LaunchedEffect(reloadKey) {
        isLoading = true
        loadError = null
        repository.getRequest(requestId)
            .onSuccess { r ->
                request = r
                if (r == null) loadError = "Bu talep silinmiş."
                else if (r.studentId == viewer.uid) {
                    offers = repository.getOffers(requestId).getOrDefault(emptyList())
                } else if (viewer.isTeacher) {
                    myOffer = repository.getMyOffer(requestId, viewer.uid).getOrNull()
                }
            }
            .onFailure { loadError = "Talep yüklenemedi. Bu talebi görme iznin olmayabilir ya da bağlantın kesik." }
        isLoading = false
    }

    fun runAction(successMessage: String?, block: suspend () -> Result<Unit>) {
        busy = true
        scope.launch {
            block()
                .onSuccess {
                    successMessage?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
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
                title = { Text("Ders Talebi", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    val r = request
                    if (isOwner && r != null) {
                        Box {
                            IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Seçenekler") }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                when (r.status) {
                                    LessonConstants.REQUEST_OPEN, LessonConstants.REQUEST_MATCHED -> DropdownMenuItem(
                                        text = { Text("Talebi kapat") },
                                        onClick = {
                                            showMenu = false
                                            runAction("Talep kapatıldı") { repository.setRequestStatus(r.id, LessonConstants.REQUEST_CLOSED) }
                                        }
                                    )
                                    LessonConstants.REQUEST_CLOSED -> if (r.acceptedTeacherId.isEmpty()) DropdownMenuItem(
                                        text = { Text("Talebi yeniden aç") },
                                        onClick = {
                                            showMenu = false
                                            runAction("Talep yeniden açıldı") { repository.setRequestStatus(r.id, LessonConstants.REQUEST_OPEN) }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Talebi sil", color = MaterialTheme.colorScheme.error) },
                                    onClick = { showMenu = false; confirmDelete = true }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val r = request
        when {
            isLoading && r == null -> Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryPurple)
            }
            r == null -> CenteredInfo(loadError ?: "Talep bulunamadı.", Modifier.padding(innerPadding))
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RequestInfoCard(r, showStudent = !isOwner, onStudentClick = { onNavigateToProfile(r.studentId) })

                if (isOwner) {
                    OwnerOffersSection(
                        request = r,
                        offers = offers,
                        busy = busy || conflictGuard.checking,
                        onOpenProfile = onNavigateToProfile,
                        onAccept = { offerToAccept = it },
                        onReject = { o -> runAction("Teklif reddedildi") { repository.rejectOffer(r.id, o.teacherId) } },
                        onMessage = { o -> onNavigateToDM(o.teacherId, o.teacherName) }
                    )
                } else if (viewer.isTeacher) {
                    TeacherOfferSection(
                        request = r,
                        myOffer = myOffer,
                        viewerId = viewer.uid,
                        busy = busy || conflictGuard.checking,
                        onSubmit = { fee, msg, slot ->
                            // Önerilen zaman öğretmenin kendi dersleriyle denetlenir
                            val check = slot?.takeIf { it.startAt.time > System.currentTimeMillis() }
                                ?.let { LessonConflicts.Slot(it.startAt, it.durationMinutes) }
                            conflictGuard.check(check) {
                                runAction(if (myOffer == null) "Teklifin gönderildi" else "Teklifin güncellendi") {
                                    repository.submitOffer(r, viewer, fee, msg, slot)
                                }
                            }
                        },
                        onWithdraw = { runAction("Teklifin geri çekildi") { repository.withdrawOffer(r.id, viewer.uid) } },
                        onMessage = { onNavigateToDM(r.studentId, r.studentName) },
                        onSchedule = if (viewer.teacherVerified) { { onScheduleLesson(r.studentId) } } else null
                    )
                }
            }
        }
    }

    offerToAccept?.let { offer ->
        AlertDialog(
            onDismissRequest = { offerToAccept = null },
            title = { Text("Teklifi kabul et", fontWeight = FontWeight.Bold) },
            text = {
                val start = offer.proposedStartAt
                val slotText = if (start != null && start.after(java.util.Date())) {
                    " Ders ${com.cotx.app.data.repository.ScheduleRepository.formatDateTime(start)} (${offer.proposedDurationMinutes} dk) için iki tarafın programına da eklenir."
                } else ""
                Text(
                    "${offer.teacherName} öğretmenin ${offer.hourlyFee} ₺/saat teklifini kabul edeceksin. Talep kapanır ve diğer öğretmenler artık teklif veremez. " +
                        "Mesaj kutunda öğretmenle bir sohbet açılır.$slotText"
                )
            },
            confirmButton = {
                TextButton(enabled = !conflictGuard.checking, onClick = {
                    val r = request ?: return@TextButton
                    // Kabulde ders oluşacaksa (ileri tarihli öneri) öğrencinin dersleriyle denetlenir
                    val start = offer.proposedStartAt
                    val slot = if (start != null && start.time > System.currentTimeMillis() && offer.proposedDurationMinutes in 15..300) {
                        LessonConflicts.Slot(start, offer.proposedDurationMinutes)
                    } else null
                    conflictGuard.check(slot, excludeId = r.id) {
                    offerToAccept = null
                    busy = true
                    scope.launch {
                        repository.acceptOffer(r, offer, viewer)
                            .onSuccess { lessonCreated ->
                                Toast.makeText(
                                    context,
                                    if (lessonCreated) "Teklif kabul edildi 🎉 Ders Derslerim'e eklendi."
                                    else "Teklif kabul edildi 🎉 Öğretmenle mesajlaşabilirsin.",
                                    Toast.LENGTH_LONG
                                ).show()
                                reloadKey++
                            }
                            .onFailure { Toast.makeText(context, "İşlem yapılamadı. Tekrar dene.", Toast.LENGTH_LONG).show() }
                        busy = false
                    }
                    }
                }) { Text("Kabul et", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { offerToAccept = null }) { Text("Vazgeç") } }
        )
    }

    conflictGuard.Dialogs()

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Talebi sil", fontWeight = FontWeight.Bold) },
            text = { Text("Talep ve bilgileri silinecek. Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        repository.deleteRequest(requestId)
                            .onSuccess { onNavigateBack() }
                            .onFailure { Toast.makeText(context, "Talep silinemedi.", Toast.LENGTH_LONG).show() }
                    }
                }) { Text("Sil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestInfoCard(r: LessonRequest, showStudent: Boolean, onStudentClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showStudent) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onStudentClick)) {
                    LessonAvatar(r.studentName, r.studentPhotoUrl, size = 36.dp, color = PrimaryPurple)
                    Spacer(Modifier.width(8.dp))
                    Text(r.studentName.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    StatusBadge(r.status)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatLessonDate(r.createdAt), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    StatusBadge(r.status)
                }
            }
            Text(r.topic, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LessonTag(ExamSubjectHelper.displayName(r.examType))
                LessonTag(r.subject, com.cotx.app.ui.theme.SecondaryOrange)
            }
            Text(r.description, style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            InfoRow("Bütçe", LessonConstants.feeRange(r.budgetMin, r.budgetMax))
            InfoRow("Ders şekli", locationText(r.lessonMode, r.city, r.district))
            InfoRow("Uygun günler", r.availableDays.joinToString(", "))
            InfoRow("Uygun saatler", r.availableTimes.joinToString(", "))
        }
    }
}

@Composable
private fun OwnerOffersSection(
    request: LessonRequest,
    offers: List<LessonOffer>,
    busy: Boolean,
    onOpenProfile: (String) -> Unit,
    onAccept: (LessonOffer) -> Unit,
    onReject: (LessonOffer) -> Unit,
    onMessage: (LessonOffer) -> Unit
) {
    SectionTitle("Gelen teklifler (${offers.size})")
    if (offers.isEmpty()) {
        Text(
            if (request.status == LessonConstants.REQUEST_OPEN) "Henüz teklif yok. Öğretmenler talebini gördükçe teklifler burada görünecek."
            else "Bu talep için teklif yok.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryPurple)
    offers.forEach { offer ->
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = appCardColors(), border = appCardBorder()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onOpenProfile(offer.teacherId) }) {
                    LessonAvatar(offer.teacherName, offer.teacherPhotoUrl, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(offer.teacherName.ifEmpty { "Öğretmen" }, fontWeight = FontWeight.Bold)
                        Text("Profili gör", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple)
                    }
                    Text("${offer.hourlyFee} ₺/saat", fontWeight = FontWeight.Black, color = PrimaryPurple)
                }
                Text(offer.message, style = MaterialTheme.typography.bodyMedium)
                offer.proposedStartAt?.let { start ->
                    InfoRow("Önerilen ders", "${com.cotx.app.data.repository.ScheduleRepository.formatDateTime(start)} · ${offer.proposedDurationMinutes} dk")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(offer.status)
                    Spacer(Modifier.weight(1f))
                    when {
                        offer.status == LessonConstants.STATUS_ACCEPTED -> Button(
                            onClick = { onMessage(offer) },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mesaj gönder")
                        }
                        offer.status == LessonConstants.STATUS_PENDING && request.status == LessonConstants.REQUEST_OPEN -> {
                            TextButton(onClick = { onReject(offer) }, enabled = !busy) { Text("Reddet") }
                            Button(
                                onClick = { onAccept(offer) },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                            ) { Text("Kabul et") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherOfferSection(
    request: LessonRequest,
    myOffer: LessonOffer?,
    viewerId: String,
    busy: Boolean,
    onSubmit: (fee: Int, message: String, slot: LessonRepository.ProposedSlot?) -> Unit,
    onWithdraw: () -> Unit,
    onMessage: () -> Unit,
    onSchedule: (() -> Unit)?
) {
    // Teklifim kabul edildiyse
    if (request.acceptedTeacherId == viewerId) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PrimaryPurple.copy(alpha = 0.1f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Teklifin kabul edildi", fontWeight = FontWeight.Bold, color = PrimaryPurple)
                val start = myOffer?.proposedStartAt
                Text(
                    if (start != null) "Önerdiğin ders (${com.cotx.app.data.repository.ScheduleRepository.formatDateTime(start)}) Derslerim'e eklendi. Düzenli dersler için öğrenciyle anlaşıp ders planlayabilirsin."
                    else "Öğrenciyle mesajlaşarak ders gününü ve saatini belirleyin, sonra dersi planla; öğrenci onaylayınca iki tarafın programına eklenir.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onMessage, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mesaj gönder")
                    }
                    onSchedule?.let { ScheduleShortcutButton(onClick = it) }
                }
            }
        }
        return
    }

    if (request.status != LessonConstants.REQUEST_OPEN) {
        SectionTitle("Teklifin")
        Text(
            if (myOffer != null) "Bu talep artık açık değil. Teklifin: ${myOffer.hourlyFee} ₺/saat (${if (myOffer.status == LessonConstants.STATUS_REJECTED) "reddedildi" else "kabul edilmedi"})."
            else "Bu talep artık teklif almıyor.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    if (myOffer?.status == LessonConstants.STATUS_REJECTED) {
        SectionTitle("Teklifin")
        Text("Öğrenci bu teklifi reddetti.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    var fee by remember(myOffer) { mutableStateOf(myOffer?.hourlyFee?.toString() ?: "") }
    var message by remember(myOffer) { mutableStateOf(myOffer?.message ?: "") }
    var slot by remember(myOffer) {
        mutableStateOf(myOffer?.proposedStartAt?.let { LessonRepository.ProposedSlot(it, myOffer.proposedDurationMinutes) })
    }

    SectionTitle(if (myOffer == null) "Teklif ver" else "Teklifin (düzenleyebilirsin)")
    Text(
        "Öğrenci teklifini kabul edene kadar ona doğrudan mesaj atamazsın. Kendini ve ders planını kısaca anlat.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedTextField(
        value = fee,
        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) fee = v },
        label = { Text("Saatlik ücret (₺)") },
        supportingText = { Text("Öğrencinin bütçesi: ${LessonConstants.feeRange(request.budgetMin, request.budgetMax)}") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = message,
        onValueChange = { if (it.length <= 500) message = it },
        label = { Text("Öğrenciye mesajın") },
        supportingText = { Text("${message.length}/500") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
    )
    key(myOffer) {
        ProposedSlotPicker(
            initialStart = myOffer?.proposedStartAt,
            initialDuration = myOffer?.proposedDurationMinutes ?: 60,
            hint = "Tek seferlik ders için zaman önerebilirsin; öğrenci teklifi kabul edince ders iki tarafın programına eklenir. Düzenli dersleri mesajla anlaştıktan sonra planla.",
            onChange = { slot = it }
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (myOffer != null) {
            OutlinedButton(onClick = onWithdraw, enabled = !busy) { Text("Teklifi geri çek") }
        }
        Button(
            onClick = { onSubmit(fee.toIntOrNull() ?: -1, message, slot) },
            enabled = !busy && fee.isNotBlank() && message.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
            modifier = Modifier.weight(1f)
        ) { Text(if (myOffer == null) "Teklif gönder" else "Teklifi güncelle", fontWeight = FontWeight.Bold) }
    }
}
