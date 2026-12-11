package com.cotx.app.ui.screens.schedule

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
                title = { Text("Aylık Kazanç", fontWeight = FontWeight.Bold) },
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
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = PrimaryPurple)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    Text("Kazanç", color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        LessonStats.formatMoney(summary.earned),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                    Text(
                                        "${summary.doneCount} ders · ${LessonStats.hoursText(summary.doneMinutes)}",
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                        if (summary.unmarkedCount > 0) {
                            item {
                                InfoCard(
                                    color = SecondaryOrange,
                                    title = "${summary.unmarkedCount} ders işaretlenmeyi bekliyor",
                                    text = "Bu derslerin saati geçti ama \"yapıldı\" işaretlenmedi. İşaretlersen kazanca " +
                                        "${LessonStats.formatMoney(summary.unmarkedFee)} eklenir.",
                                    action = "Derslerime git",
                                    onAction = onOpenLessons
                                )
                            }
                        }
                        if (summary.plannedCount > 0) {
                            item {
                                InfoCard(
                                    color = AccentTeal,
                                    title = "Bu ay ${summary.plannedCount} ders daha planlı",
                                    text = "Hepsi yapılırsa ${LessonStats.formatMoney(summary.plannedFee)} daha eklenir.",
                                    action = null,
                                    onAction = {}
                                )
                            }
                        }
                        item { HistoryChart(history) }
                        if (summary.byStudent.isNotEmpty()) {
                            item { SectionTitle("Öğrencilere göre") }
                            items(summary.byStudent.size) { i ->
                                val s = summary.byStudent[i]
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.studentName.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text("${s.count} ders", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(12.dp))
                                    Text(LessonStats.formatMoney(s.fee), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (doneInMonth.isNotEmpty()) {
                            item { SectionTitle("Yapılan dersler") }
                            items(doneInMonth.size) { i ->
                                val l = doneInMonth[i]
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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

@Composable
private fun InfoCard(color: Color, title: String, text: String, action: String?, onAction: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = readableText(color))
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) { Text(action, color = readableText(color), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Son 6 ayın kazancı, yatay çubuklarla */
@Composable
private fun HistoryChart(history: List<Pair<Date, Int>>) {
    val max = history.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle("Son 6 ay")
        history.reversed().forEach { (month, amount) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(SimpleDateFormat("MMM yy", TR).format(month), modifier = Modifier.width(64.dp),
                    style = MaterialTheme.typography.bodySmall)
                Box(Modifier.weight(1f).height(14.dp)) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(if (amount == 0) 0.01f else amount.toFloat() / max)
                            .clip(RoundedCornerShape(4.dp))
                            .background(PrimaryPurple.copy(alpha = if (amount == 0) 0.2f else 0.8f))
                    )
                }
                Text(LessonStats.formatMoney(amount), modifier = Modifier.width(88.dp).padding(start = 8.dp),
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
