package com.cotx.app.ui.screens.schedule

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AccessTime
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.appCardColors
import androidx.compose.material.icons.outlined.Payments
import com.cotx.app.ui.screens.lesson.EmptyState
import com.cotx.app.ui.theme.readableText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.User
import com.cotx.app.ui.screens.lesson.CenteredInfo
import com.cotx.app.ui.screens.lesson.SectionTitle
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.LessonStats
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Aylık kazanç (v2 Aşama 5): seçilen ayda "yapıldı" işaretlenen derslerin ücret toplamı.
 * Uygulama ödeme almaz; bu ekran öğretmenin kendi kaydıdır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarningsScreen(
    teacher: User,
    onOpenLessons: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val (lessons, isLoading, error) = rememberLessons(teacher)
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    val now = remember(lessons) { Date() }
    val range = remember(monthOffset) { LessonStats.monthRange(Date(), monthOffset) }
    val summary = remember(lessons, range) { LessonStats.monthSummary(lessons, range.first, range.second, now) }
    val history = remember(lessons) { LessonStats.monthlyHistory(lessons, 6, now) }
    val doneInMonth = remember(lessons, range) {
        lessons.filter { it.status == LessonConstants.LESSON_DONE && LessonStats.inRange(it, range.first, range.second) }
            .sortedByDescending { it.startAt }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kazanç", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PeriodNavigator(
                title = SimpleDateFormat("MMMM yyyy", TR).format(range.first),
                isCurrent = monthOffset == 0,
                currentLabel = "Bu aya dön",
                onPrev = { monthOffset-- },
                onNext = { monthOffset++ },
                onReset = { monthOffset = 0 }
            )
            Box(Modifier.fillMaxSize()) {
                when {
                    isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                    error != null -> CenteredInfo(error)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item { MonthTotalCard(summary) }
                        if (summary.unmarkedCount > 0) {
                            item { UnmarkedRow(summary.unmarkedCount, onOpenLessons) }
                        }
                        item { HistoryChart(history, selected = range.first) }
                        if (summary.byStudent.isNotEmpty()) {
                            item {
                                ListCard(title = "Öğrencilere göre") {
                                    summary.byStudent.forEachIndexed { i, s ->
                                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(s.studentName.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Text("${s.count} ders · ", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                            Text(LessonStats.formatMoney(s.fee), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        if (doneInMonth.isNotEmpty()) {
                            item {
                                ListCard(title = "Yapılan dersler") {
                                    doneInMonth.forEachIndexed { i, l ->
                                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${l.studentName} · ${l.subject}", fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    SimpleDateFormat("d MMMM EEEE, HH:mm", TR).format(l.startAt!!) + " · ${l.durationMinutes} dk",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(LessonStats.formatMoney(l.fee), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else if (summary.unmarkedCount == 0) {
                            item {
                                EmptyState(
                                    text = "Bu ay yapıldı olarak işaretlenmiş ders yok.",
                                    icon = Icons.Outlined.Payments,
                                    actionLabel = "Derslerime git",
                                    onAction = onOpenLessons
                                )
                            }
                        }
                        item {
                            Text(
                                "Kazanç, \"yapıldı\" işaretlediğin derslerin ücretlerinden hesaplanır. Ödemeler uygulama üzerinden alınmaz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ayın toplamı: büyük rakam, yapılan / işaret bekleyen / planlı dağılımı ve ay sonu öngörüsü */
@Composable
private fun MonthTotalCard(summary: LessonStats.MonthSummary) {
    val total = (summary.earned + summary.unmarkedFee + summary.plannedFee).coerceAtLeast(1)
    val doneColor = PrimaryPurple
    val unmarkedColor = SecondaryOrange
    val plannedColor = PrimaryPurple.copy(alpha = 0.25f)
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = appCardColors(),
        border = appCardBorder()
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Kazanılan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(LessonStats.formatMoney(summary.earned), style = MaterialTheme.typography.displaySmall)
                Text(
                    "${summary.doneCount} ders · ${LessonStats.hoursText(summary.doneMinutes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (summary.unmarkedFee > 0 || summary.plannedFee > 0) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    listOf(summary.earned to doneColor, summary.unmarkedFee to unmarkedColor, summary.plannedFee to plannedColor)
                        .filter { it.first > 0 }
                        .forEach { (amount, color) ->
                            Box(Modifier.fillMaxHeight().weight(amount.toFloat() / total).background(color))
                        }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LegendRow(doneColor, "Yapıldı", summary.earned)
                    if (summary.unmarkedFee > 0) LegendRow(unmarkedColor, "İşaret bekliyor", summary.unmarkedFee)
                    if (summary.plannedFee > 0) LegendRow(plannedColor, "Planlı ${summary.plannedCount} ders", summary.plannedFee)
                }
                Text(
                    "Hepsi yapılırsa ay sonunda ${LessonStats.formatMoney(summary.earned + summary.unmarkedFee + summary.plannedFee)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String, amount: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(LessonStats.formatMoney(amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnmarkedRow(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SecondaryOrange.copy(alpha = 0.12f))
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = readableText(SecondaryOrange))
            Spacer(Modifier.width(10.dp))
            Text("$count dersi işaretle", fontWeight = FontWeight.Bold, color = readableText(SecondaryOrange), modifier = Modifier.weight(1f))
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = readableText(SecondaryOrange))
        }
    }
}

@Composable
private fun ListCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = appCardColors(),
        border = appCardBorder()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

/** Son 6 ayın kazancı, dikey sütunlarla; seçili ay koyu, değeri üstünde */
@Composable
private fun HistoryChart(history: List<Pair<Date, Int>>, selected: Date) {
    val max = history.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val monthFmt = SimpleDateFormat("MMM", TR)
    val keyFmt = SimpleDateFormat("yyyy-MM", TR)
    val selectedKey = keyFmt.format(selected)
    val description = "Son 6 ayın kazancı: " + history.joinToString(", ") { (m, a) ->
        SimpleDateFormat("MMMM", TR).format(m) + " " + LessonStats.formatMoney(a)
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = appCardColors(),
        border = appCardBorder()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Son 6 ay", style = MaterialTheme.typography.titleSmall)
            val empty = history.all { it.second == 0 }
            if (empty) {
                Text(
                    "Yapıldı işaretlediğin dersler oldukça aylık kazancın burada sütunlarla görünür.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (empty) 40.dp else 170.dp)
                    .semantics { contentDescription = description }
            ) {
                history.forEach { (month, amount) ->
                    val isSelected = keyFmt.format(month) == selectedKey
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        if (isSelected && amount > 0) {
                            Text(
                                LessonStats.formatMoney(amount).removeSuffix(" ₺"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = readableText(PrimaryPurple),
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        val fraction = if (amount == 0) 0f else amount.toFloat() / max
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(if (amount == 0) 4.dp else (120 * fraction).coerceAtLeast(6f).dp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(
                                    when {
                                        amount == 0 -> MaterialTheme.colorScheme.outlineVariant
                                        isSelected -> PrimaryPurple
                                        else -> PrimaryPurple.copy(alpha = 0.3f)
                                    }
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            monthFmt.format(month).replaceFirstChar { it.titlecase(TR) },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
