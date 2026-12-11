package com.cotx.app.ui.screens.lesson

import com.cotx.app.ui.theme.readableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ImageModelResolver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Özel ders ekranlarında ortak kullanılan küçük bileşenler */

@Composable
fun LessonAvatar(name: String, photoUrl: String, size: Dp = 44.dp, color: Color = SecondaryOrange) {
    if (photoUrl.isNotEmpty()) {
        AsyncImage(
            model = ImageModelResolver.resolve(photoUrl),
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier.size(size).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(name.take(1).uppercase().ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun LessonTag(text: String, color: Color = PrimaryPurple) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = readableText(color),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** Talep / teklif / başvuru durum rozeti */
@Composable
fun StatusBadge(status: String) {
    val (label, color) = when (status) {
        LessonConstants.REQUEST_OPEN -> "Açık" to AccentTeal
        LessonConstants.REQUEST_MATCHED -> "Eşleşti" to PrimaryPurple
        LessonConstants.REQUEST_CLOSED -> "Kapalı" to Color.Gray
        LessonConstants.STATUS_PENDING -> "Bekliyor" to SecondaryOrange
        LessonConstants.STATUS_ACCEPTED -> "Kabul edildi" to PrimaryPurple
        LessonConstants.STATUS_REJECTED -> "Reddedildi" to Color.Gray
        else -> status to Color.Gray
    }
    LessonTag(label, color)
}

@Composable
fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun CenteredInfo(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Boş liste durumu: yumuşak zeminli simge, açıklama ve isteğe bağlı bir sonraki adım butonu.
 * Kullanıcıya yalnızca "yok" demek yerine ne yapabileceğini gösterir.
 */
@Composable
fun EmptyState(
    text: String,
    icon: ImageVector = Icons.Outlined.Inbox,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(PrimaryPurple.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryPurple, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text(actionLabel, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Seçili chip: dolu mor zemin, beyaz yazı ve tik; seçili olmayandan bir bakışta ayrılır. */
@Composable
internal fun selectedChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = PrimaryPurple,
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White
)

@Composable
internal fun SelectedCheck() {
    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
}

/** Yatay kaydırılan tek seçimli çip satırı */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleChipRow(
    options: List<String>,
    selected: String,
    label: (String) -> String = { it },
    edgePadding: androidx.compose.ui.unit.Dp = 16.dp,
    onSelect: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = edgePadding)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option), fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal) },
                leadingIcon = if (option == selected) { { SelectedCheck() } } else null,
                colors = selectedChipColors()
            )
        }
    }
}

/** Satır kaydırmalı çok seçimli çipler (formlar için) */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiChipSelector(
    options: List<String>,
    selected: List<String>,
    label: (String) -> String = { it },
    onToggle: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { option ->
            val isSelected = option in selected
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(option) },
                label = { Text(label(option)) },
                leadingIcon = if (isSelected) { { SelectedCheck() } } else null,
                colors = selectedChipColors()
            )
        }
    }
}

fun formatLessonDate(date: Date?): String =
    date?.let { SimpleDateFormat("d MMMM yyyy", Locale("tr", "TR")).format(it) }.orEmpty()

/** Ders şekli ve konum metni: "Online" ya da "Yüz yüze · İzmir / Buca" */
fun locationText(mode: String, city: String, district: String = ""): String {
    val place = listOf(city, district).filter { it.isNotBlank() }.joinToString(" / ")
    return if (place.isEmpty()) LessonConstants.modeLabel(mode) else "${LessonConstants.modeLabel(mode)} · $place"
}

/** "Dersten 15 dk önce hatırlat" anahtarı (v2 Aşama 6); ayar cihazda saklanır */
@Composable
fun ReminderToggleRow(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var enabled by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.cotx.app.reminder.LessonReminders.isEnabled(context)) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Ders hatırlatıcısı", fontWeight = FontWeight.SemiBold)
            Text(
                "Kabul edilen derslerden ${com.cotx.app.reminder.LessonReminders.LEAD_MINUTES} dakika önce bildirim gelir",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                enabled = it
                com.cotx.app.reminder.LessonReminders.setEnabled(context, it)
            },
            colors = SwitchDefaults.colors(checkedTrackColor = PrimaryPurple)
        )
    }
}
