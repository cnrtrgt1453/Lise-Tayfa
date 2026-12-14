package com.cotx.app.ui.screens.study

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.StudyLog
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.StudyLogRepository
import com.cotx.app.ui.screens.lesson.CenteredInfo
import com.cotx.app.ui.screens.lesson.EmptyState
import com.cotx.app.ui.screens.lesson.SingleChipRow
import com.cotx.app.ui.screens.schedule.PeriodNavigator
import com.cotx.app.ui.screens.schedule.TR
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.readableText
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.StudyStats
import com.cotx.app.util.StudyStats.Period
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/**
 * Soru çözüm takibi: öğrenci çözdüğü soruları elle kaydeder; günlük / haftalık / aylık toplamlar
 * ve ders dağılımı görülür. Veriler yalnızca öğrencinin kendisine açıktır (users/{uid}/study_logs).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyLogScreen(
    student: User,
    onNavigateBack: () -> Unit
) {
    val repository = remember { StudyLogRepository() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var logs by remember { mutableStateOf<List<StudyLog>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var periodName by rememberSaveable { mutableStateOf(Period.WEEK.name) }
    val period = Period.valueOf(periodName)
    var offset by rememberSaveable { mutableIntStateOf(0) }
    // null: kapalı, id'si boş kayıt: yeni kayıt
    var editing by remember { mutableStateOf<StudyLog?>(null) }

    LaunchedEffect(student.uid) {
        error = null
        repository.getLogs(student.uid)
            .onSuccess { logs = it }
            .onFailure { error = "Kayıtlar yüklenemedi. Bağlantını kontrol et." }
        isLoading = false
    }

    val now = remember(logs) { Date() }
    val range = remember(period, offset, now) { StudyStats.range(period, now, offset) }
    val inPeriod = remember(logs, range) {
        logs.filter { StudyStats.inRange(it, range.first, range.second) }
            .sortedWith(compareByDescending<StudyLog> { it.date }.thenByDescending { it.createdAt })
    }
    val totals = remember(inPeriod) { StudyStats.totals(inPeriod) }
    val subjects = remember(inPeriod) { StudyStats.bySubject(inPeriod) }
    val quick = remember(logs, now) {
        Period.entries.map { p ->
            val r = StudyStats.range(p, now, 0)
            p to StudyStats.totals(logs.filter { StudyStats.inRange(it, r.first, r.second) }).solved
        }
    }
    val history = remember(logs, now) { StudyStats.dailyHistory(logs, 14, now) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Soru Takibi", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        },
        floatingActionButton = {
            if (!isLoading && error == null) {
                ExtendedFloatingActionButton(
                    onClick = { editing = StudyLog(date = defaultDateFor(range, now)) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Kayıt ekle") },
                    containerColor = PrimaryPurple,
                    contentColor = androidx.compose.ui.graphics.Color.White
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Spacer(Modifier.height(4.dp))
            SingleChipRow(
                options = Period.entries.map { it.name },
                selected = period.name,
                label = { Period.valueOf(it).label },
                onSelect = { periodName = it; offset = 0 }
            )
            PeriodNavigator(
                title = periodTitle(period, range),
                isCurrent = offset == 0,
                currentLabel = when (period) {
                    Period.DAY -> "Bugüne dön"
                    Period.WEEK -> "Bu haftaya dön"
                    Period.MONTH -> "Bu aya dön"
                },
                onPrev = { offset-- },
                onNext = { if (offset < 0) offset++ },
                onReset = { offset = 0 }
            )
            Box(Modifier.fillMaxSize()) {
                when {
                    isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                    error != null -> CenteredInfo(error!!)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item { QuickTotalsRow(quick) }
                        item { PeriodTotalCard(totals, period) }
                        if (logs.isNotEmpty()) {
                            item { DailyChart(history) }
                        }
                        if (subjects.isNotEmpty()) {
                            item { SubjectBreakdownCard(subjects, totals.solved) }
                        }
                        if (inPeriod.isNotEmpty()) {
                            item {
                                ListCard(title = "Kayıtlar") {
                                    inPeriod.forEachIndexed { i, log ->
                                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        LogRow(log, onClick = { editing = log })
                                    }
                                }
                            }
                        } else {
                            item {
                                EmptyState(
                                    text = if (logs.isEmpty()) "Çözdüğün soruları kaydet; günlük, haftalık ve aylık toplamların burada görünsün."
                                    else "Bu dönemde kayıt yok.",
                                    icon = Icons.Outlined.EditNote,
                                    actionLabel = "Kayıt ekle",
                                    onAction = { editing = StudyLog(date = defaultDateFor(range, now)) }
                                )
                            }
                        }
                        item {
                            Text(
                                "Kayıtlarını yalnızca sen görürsün. Hesabını silersen bunlar da silinir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    editing?.let { current ->
        StudyLogEditorDialog(
            initial = current,
            subjects = (ExamSubjectHelper.getSubjectsForExam(student.examType.ifEmpty { null }) +
                listOfNotNull(current.subject.takeIf { it.isNotEmpty() })).distinct(),
            onDismiss = { editing = null },
            onSave = { draft, done ->
                scope.launch {
                    repository.save(student.uid, draft)
                        .onSuccess { saved ->
                            logs = (logs.filterNot { it.id == saved.id } + saved).sortedByDescending { it.date }
                            editing = null
                            snackbar.showSnackbar(if (draft.id.isEmpty()) "Kayıt eklendi" else "Kayıt güncellendi")
                        }
                        .onFailure { done(it.message?.takeIf { m -> it is IllegalArgumentException && m.isNotEmpty() } ?: "Kaydedilemedi. Bağlantını kontrol et.") }
                }
            },
            onDelete = if (current.id.isEmpty()) null else { done ->
                scope.launch {
                    repository.delete(student.uid, current.id)
                        .onSuccess {
                            logs = logs.filterNot { it.id == current.id }
                            editing = null
                            snackbar.showSnackbar("Kayıt silindi")
                        }
                        .onFailure { done("Silinemedi. Bağlantını kontrol et.") }
                }
            }
        )
    }
}

/** Yeni kaydın varsayılan günü: bakılan dönem bugünü içeriyorsa bugün, değilse dönemin son günü */
private fun defaultDateFor(range: Pair<Date, Date>, now: Date): Date =
    if (!now.before(range.first) && now.before(range.second)) now else Date(range.second.time - 1)

private fun periodTitle(period: Period, range: Pair<Date, Date>): String {
    val lastDay = Date(range.second.time - 1)
    return when (period) {
        Period.DAY -> SimpleDateFormat("d MMMM yyyy, EEEE", TR).format(range.first)
        Period.WEEK -> {
            val sameMonth = SimpleDateFormat("yyyyMM", TR).let { it.format(range.first) == it.format(lastDay) }
            val startFmt = if (sameMonth) "d" else "d MMMM"
            SimpleDateFormat(startFmt, TR).format(range.first) + " – " + SimpleDateFormat("d MMMM yyyy", TR).format(lastDay)
        }
        Period.MONTH -> SimpleDateFormat("MMMM yyyy", TR).format(range.first)
    }
}

/** Bugün / bu hafta / bu ay: bakılan dönemden bağımsız, her zaman güncel toplamlar */
@Composable
private fun QuickTotalsRow(quick: List<Pair<Period, Int>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        quick.forEach { (p, solved) ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = appCardColors(),
                border = appCardBorder(),
                modifier = Modifier.weight(1f)
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        when (p) { Period.DAY -> "Bugün"; Period.WEEK -> "Bu hafta"; Period.MONTH -> "Bu ay" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("$solved", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("soru", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PeriodTotalCard(totals: StudyStats.Totals, period: Period) {
    Card(shape = RoundedCornerShape(20.dp), colors = appCardColors(), border = appCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Çözülen soru", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${totals.solved}", style = MaterialTheme.typography.displaySmall)
                val parts = buildList {
                    add("${totals.entries} kayıt")
                    if (period != Period.DAY) add("${totals.activeDays} gün çalışıldı")
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (totals.gradedSolved > 0) {
                val total = totals.gradedSolved.toFloat()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    listOf(totals.correct to AccentTeal, totals.wrong to SecondaryOrange, totals.blank to MaterialTheme.colorScheme.outline)
                        .filter { it.first > 0 }
                        .forEach { (n, color) -> Box(Modifier.fillMaxHeight().weight(n / total).background(color)) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LegendRow(AccentTeal, "Doğru", totals.correct)
                    LegendRow(SecondaryOrange, "Yanlış", totals.wrong)
                    if (totals.blank > 0) LegendRow(MaterialTheme.colorScheme.outline, "Boş", totals.blank)
                }
                totals.accuracy?.let {
                    Text(
                        "Doğru oranı %$it" + if (totals.gradedSolved < totals.solved) " (doğru/yanlış girilen ${totals.gradedSolved} soruda)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendRow(color: androidx.compose.ui.graphics.Color, label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("$value", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/** Son 14 günün günlük soru sayısı; bugün koyu */
@Composable
private fun DailyChart(history: List<Pair<Date, Int>>) {
    val max = history.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val dayFmt = SimpleDateFormat("d", TR)
    val description = "Son 14 gün: " + history.joinToString(", ") { (d, n) -> SimpleDateFormat("d MMMM", TR).format(d) + " $n soru" }
    Card(shape = RoundedCornerShape(20.dp), colors = appCardColors(), border = appCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Son 14 gün", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = description }
            ) {
                history.forEachIndexed { i, (day, n) ->
                    val isToday = i == history.lastIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        val fraction = if (n == 0) 0f else n.toFloat() / max
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(if (n == 0) 3.dp else (80 * fraction).coerceAtLeast(5f).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(
                                    when {
                                        n == 0 -> MaterialTheme.colorScheme.outlineVariant
                                        isToday -> PrimaryPurple
                                        else -> PrimaryPurple.copy(alpha = 0.35f)
                                    }
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            dayFmt.format(day),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectBreakdownCard(subjects: List<StudyStats.SubjectShare>, totalSolved: Int) {
    val max = subjects.maxOf { it.totals.solved }.coerceAtLeast(1)
    ListCard(title = "Derslere göre") {
        subjects.forEach { s ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.subject, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    s.totals.accuracy?.let {
                        Text("%$it doğru · ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${s.totals.solved}", fontWeight = FontWeight.Bold)
                    if (totalSolved > 0) {
                        Text(
                            "  %${s.totals.solved * 100 / totalSolved}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(s.totals.solved.toFloat() / max)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(PrimaryPurple)
                    )
                }
            }
        }
    }
}

@Composable
private fun LogRow(log: StudyLog, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(log.subject, fontWeight = FontWeight.SemiBold)
            val details = buildList {
                add(SimpleDateFormat("d MMMM EEEE", TR).format(log.date))
                if (log.correct != null || log.wrong != null) add("${log.correct ?: 0} D · ${log.wrong ?: 0} Y")
            }
            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (log.note.isNotEmpty()) {
                Text(log.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("${log.solved} soru", fontWeight = FontWeight.Bold, color = readableText(PrimaryPurple))
    }
}

@Composable
private fun ListCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = appCardColors(), border = appCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

/**
 * Kayıt ekleme / düzenleme penceresi. [onSave] ve [onDelete] başarısız olursa verilen geri çağrıyla
 * hata metnini döndürür; başarılıysa pencereyi çağıran kapatır.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StudyLogEditorDialog(
    initial: StudyLog,
    subjects: List<String>,
    onDismiss: () -> Unit,
    onSave: (StudyLog, (String) -> Unit) -> Unit,
    onDelete: (((String) -> Unit) -> Unit)?
) {
    val context = LocalContext.current
    var subject by remember { mutableStateOf(initial.subject) }
    var date by remember { mutableStateOf(initial.date) }
    var solved by remember { mutableStateOf(if (initial.solved > 0) initial.solved.toString() else "") }
    var correct by remember { mutableStateOf(initial.correct?.toString().orEmpty()) }
    var wrong by remember { mutableStateOf(initial.wrong?.toString().orEmpty()) }
    var note by remember { mutableStateOf(initial.note) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun digits(v: String, maxLen: Int = 4) = v.filter { it.isDigit() }.take(maxLen)

    fun pickDate() {
        val cal = Calendar.getInstance().apply { time = date }
        DatePickerDialog(context, { _, y, m, d ->
            date = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.time
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    fun submit() {
        val s = solved.toIntOrNull()
        error = when {
            subject.isEmpty() -> "Bir ders seç."
            s == null || s < 1 -> "Kaç soru çözdüğünü yaz."
            s > StudyLog.MAX_SOLVED -> "Soru sayısı en fazla ${StudyLog.MAX_SOLVED} olabilir."
            (correct.toIntOrNull() ?: 0) + (wrong.toIntOrNull() ?: 0) > s -> "Doğru ve yanlış toplamı $s soruyu aşamaz."
            else -> null
        }
        if (error != null) return
        busy = true
        onSave(
            initial.copy(
                subject = subject,
                date = date,
                solved = s!!,
                correct = correct.toIntOrNull(),
                wrong = wrong.toIntOrNull(),
                note = note
            )
        ) { busy = false; error = it }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Kayıt silinsin mi?") },
            text = { Text("${initial.subject}, ${initial.solved} soru. Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    busy = true
                    onDelete { busy = false; error = it }
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (initial.id.isEmpty()) "Soru kaydı ekle" else "Kaydı düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ders", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    subjects.forEach { option ->
                        FilterChip(
                            selected = option == subject,
                            onClick = { subject = option },
                            label = { Text(option) }
                        )
                    }
                }
                OutlinedButton(onClick = { pickDate() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(SimpleDateFormat("d MMMM yyyy, EEEE", TR).format(date))
                }
                OutlinedTextField(
                    value = solved,
                    onValueChange = { solved = digits(it) },
                    label = { Text("Çözülen soru sayısı") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = correct,
                        onValueChange = { correct = digits(it) },
                        label = { Text("Doğru") },
                        placeholder = { Text("İsteğe bağlı") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wrong,
                        onValueChange = { wrong = digits(it) },
                        label = { Text("Yanlış") },
                        placeholder = { Text("İsteğe bağlı") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(StudyLog.MAX_NOTE) },
                    label = { Text("Not (isteğe bağlı)") },
                    supportingText = { Text("${note.length}/${StudyLog.MAX_NOTE}") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = !busy) { Text("Kaydet", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Text("Sil", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss, enabled = !busy) { Text("Vazgeç") }
            }
        }
    )
}
