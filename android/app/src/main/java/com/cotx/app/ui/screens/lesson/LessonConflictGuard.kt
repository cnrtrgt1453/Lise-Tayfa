package com.cotx.app.ui.screens.lesson

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import com.cotx.app.util.LessonConflicts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Ders oluşturma/kabul öncesi aynı gün uyarısı ve saat çakışması engeli.
 * [check] kullanıcının güncel derslerini yükler ve:
 * - saat çakışıyorsa engel penceresi gösterir (devam yok),
 * - aynı günde başka ders varsa uyarı gösterir (kullanıcı "Yine de devam et" diyebilir),
 * - ikisi de yoksa [check]'e verilen işlemi hemen çalıştırır.
 * Dersler yüklenemezse işlem engellenmez (denetim yalnızca istemci tarafında bir kolaylıktır).
 * Ekran, pencereler için [Dialogs]'u çağırmalı.
 */
class LessonConflictGuard internal constructor(
    private val viewer: User,
    private val scope: CoroutineScope,
    private val repository: ScheduleRepository
) {
    private class Pending(val result: LessonConflicts.Result, val multiDay: Boolean, val proceed: () -> Unit)

    private var pending by mutableStateOf<Pending?>(null)

    /** Dersler yüklenirken true; butonları kilitlemek için */
    var checking by mutableStateOf(false)
        private set

    fun check(slots: List<LessonConflicts.Slot>, excludeId: String? = null, proceed: () -> Unit) {
        if (checking) return
        if (slots.isEmpty()) { proceed(); return }
        checking = true
        scope.launch {
            val lessons = repository.getMyLessons(viewer).getOrNull()
            checking = false
            val result = lessons?.let { LessonConflicts.check(it, slots, excludeId) }
            if (result == null || result.isClear) proceed()
            else pending = Pending(result, multiDay = slots.size > 1, proceed = proceed)
        }
    }

    fun check(slot: LessonConflicts.Slot?, excludeId: String? = null, proceed: () -> Unit) =
        check(listOfNotNull(slot), excludeId, proceed)

    @Composable
    fun Dialogs() {
        val p = pending ?: return
        val dismiss = { pending = null }
        if (p.result.hasConflict) {
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("Saatler çakışıyor", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            if (p.result.conflicts.size == 1) "Seçtiğin saat şu dersinle çakışıyor:"
                            else "Seçtiğin saat şu derslerinle çakışıyor:"
                        )
                        LessonConflicts.conflictLines(p.result.conflicts, viewer.isTeacher).forEach {
                            Text("• $it", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Aynı saatte iki ders olamaz. Başka bir saat seç ya da önce diğer dersi değiştir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = { TextButton(onClick = dismiss) { Text("Tamam", fontWeight = FontWeight.Bold) } }
            )
        } else {
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("Aynı gün başka dersin var", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        LessonConflicts.sameDayLines(p.result.sameDay, viewer.isTeacher, p.multiDay).forEach { Text(it) }
                        Text(
                            "Saatler çakışmıyor; istersen devam edebilirsin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pending = null; p.proceed() }) {
                        Text("Yine de devam et", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } }
            )
        }
    }
}

@Composable
fun rememberLessonConflictGuard(viewer: User): LessonConflictGuard {
    val scope = rememberCoroutineScope()
    return remember(viewer.uid, viewer.isTeacher) { LessonConflictGuard(viewer, scope, ScheduleRepository()) }
}
