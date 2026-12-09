package com.cotx.app.ui.screens.schedule

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.Lesson
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.ScheduleRepository
import java.util.Locale

internal val TR = Locale("tr", "TR")

/** Önceki / sonraki dönem gezinme satırı (hafta ya da ay) */
@Composable
internal fun PeriodNavigator(title: String, isCurrent: Boolean, currentLabel: String, onPrev: () -> Unit, onNext: () -> Unit, onReset: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        IconButton(onClick = onPrev) { Icon(Icons.Default.ChevronLeft, contentDescription = "Önceki") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (!isCurrent) {
                TextButton(onClick = onReset, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text(currentLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, contentDescription = "Sonraki") }
    }
}

/** Kullanıcının tüm derslerini yükler; [reloadKey] değişince ya da ekrana dönülünce tazeler */
@Composable
internal fun rememberLessons(viewer: User): Triple<List<Lesson>, Boolean, String?> {
    val repository = remember { ScheduleRepository() }
    var lessons by remember { mutableStateOf<List<Lesson>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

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

    LaunchedEffect(viewer.uid, viewer.publicSchedule, reloadKey) {
        error = null
        repository.getMyLessons(viewer)
            .onSuccess {
                lessons = it
                if (viewer.isTeacher) repository.syncPublicCalendar(viewer, it)
            }
            .onFailure { error = "Dersler yüklenemedi. Bağlantını kontrol et." }
        isLoading = false
    }
    return Triple(lessons, isLoading, error)
}
