package com.cotx.app.ui.screens.lesson

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.ui.theme.PrimaryPurple
import java.util.Calendar
import java.util.Date

/**
 * Tek seferlik ders zamanı önerisi: tarih, saat ve süre. enabled kapalıyken alanlar gizlenir
 * ve onChange(null) gönderilir (zaman sonra mesajlaşarak belirlenir).
 */
@Composable
fun ProposedSlotPicker(
    initialStart: Date?,
    initialDuration: Int,
    title: String = "Ders zamanı öner (isteğe bağlı)",
    hint: String = "Tek seferlik ders için tarih ve saat önerebilirsin. Düzenli dersleri anlaştıktan sonra Derslerim'den planla.",
    onChange: (LessonRepository.ProposedSlot?) -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(initialStart != null) }
    var start by remember { mutableStateOf(initialStart) }
    var duration by remember { mutableIntStateOf(if (initialDuration in LessonConstants.DURATIONS) initialDuration else 60) }

    fun publish() {
        val s = start
        onChange(if (enabled && s != null) LessonRepository.ProposedSlot(s, duration) else null)
    }

    fun pickDate() {
        val cal = Calendar.getInstance().apply {
            time = start ?: Date()
            if (start == null) { add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0) }
        }
        DatePickerDialog(context, { _, y, m, d ->
            cal.set(y, m, d)
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            start = cal.time
            publish()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis()
            datePicker.maxDate = System.currentTimeMillis() + (LessonConstants.MAX_DAYS_AHEAD - 1) * ScheduleRepository.DAY_MS
        }.show()
    }

    fun pickTime() {
        val cal = Calendar.getInstance().apply {
            time = start ?: Date()
            if (start == null) { add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0) }
        }
        TimePickerDialog(context, { _, h, min ->
            cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, min)
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            start = cal.time
            publish()
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { enabled = it; publish() })
        }
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = ::pickDate, modifier = Modifier.weight(1f)) {
                    Text(start?.let { formatLessonDate(it) } ?: "Tarih seç")
                }
                OutlinedButton(onClick = ::pickTime, modifier = Modifier.weight(1f)) {
                    Text(start?.let { java.text.SimpleDateFormat("HH:mm", java.util.Locale("tr", "TR")).format(it) } ?: "Saat seç")
                }
            }
            SingleChipRow(
                options = LessonConstants.DURATIONS.map { it.toString() },
                selected = duration.toString(),
                label = { "$it dk" },
                edgePadding = 0.dp
            ) { duration = it.toInt(); publish() }
            if (start != null && start!!.time <= System.currentTimeMillis()) {
                Text("Seçtiğin zaman geçmişte kaldı.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Davet reddi için zorunlu açıklama penceresi. Açıklama öğretmene bildirimle gider ve derste görünür.
 */
@Composable
fun DeclineReasonDialog(
    title: String = "Daveti reddet",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    val valid = reason.trim().length >= LessonConstants.DECLINE_REASON_MIN
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Öğretmene neden katılamayacağını kısaca yaz. Açıklama öğretmene iletilir.")
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= LessonConstants.DECLINE_REASON_MAX) reason = it },
                    label = { Text("Açıklama") },
                    supportingText = { Text("${reason.length}/${LessonConstants.DECLINE_REASON_MAX}") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason.trim()) }, enabled = valid) {
                Text("Reddet", color = if (valid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

/** Kabul edilen eşleşmede öğretmene düzenli ders planlama kısayolu */
@Composable
fun ScheduleShortcutButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Text("📅 Ders planla", color = PrimaryPurple, fontWeight = FontWeight.SemiBold)
    }
}
