package com.cotx.app.ui.screens.role

import com.cotx.app.ui.theme.readableText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange

private enum class RoleChoice { STUDENT, TEACHER }

/**
 * İlk girişten sonra (ve rolü olmayan mevcut kullanıcılarda bir kez) gösterilir.
 * Seçim kalıcıdır: firestore.rules rol bir kez yazıldıktan sonra değiştirilmesine izin vermez.
 */
@Composable
fun RoleSelectionScreen(
    onStudentSelected: (onError: (String) -> Unit) -> Unit,
    onTeacherSelected: () -> Unit,
    onLogout: () -> Unit
) {
    var pendingChoice by remember { mutableStateOf<RoleChoice?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Geri tuşu bu ekranı atlatmamalı
    BackHandler(enabled = true) { }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "👋", fontSize = 44.sp)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "cotx'e nasıl katılıyorsun?",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sana uygun ekranları hazırlayabilmemiz için seç. Bu seçim daha sonra değiştirilemez.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            RoleOptionCard(
                emoji = "🎒",
                title = "Öğrenciyim",
                description = "Soru sor, çözümleri incele, özel ders talebi oluştur.",
                color = PrimaryPurple,
                enabled = !isSaving,
                onClick = { pendingChoice = RoleChoice.STUDENT }
            )

            Spacer(modifier = Modifier.height(16.dp))

            RoleOptionCard(
                emoji = "👩‍🏫",
                title = "Öğretmenim",
                description = "Öğrencilerin sorularını yanıtla, özel ders ver ve derslerini takip et. " +
                    "Hesabın, yükleyeceğin belge incelendikten sonra onaylanır.",
                color = SecondaryOrange,
                enabled = !isSaving,
                onClick = { pendingChoice = RoleChoice.TEACHER }
            )

            errorMessage?.let {
                Spacer(modifier = Modifier.height(16.dp))
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }

            if (isSaving) {
                Spacer(modifier = Modifier.height(20.dp))
                CircularProgressIndicator(color = PrimaryPurple)
            }

            Spacer(modifier = Modifier.height(32.dp))
            TextButton(onClick = onLogout, enabled = !isSaving) {
                Text("Çıkış yap", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    pendingChoice?.let { choice ->
        val isTeacher = choice == RoleChoice.TEACHER
        AlertDialog(
            onDismissRequest = { pendingChoice = null },
            title = { Text(if (isTeacher) "Öğretmen olarak devam et?" else "Öğrenci olarak devam et?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isTeacher) {
                        "Sonraki adımda profilini ve branşlarını gireceksin. Diploma veya öğretmenlik belgeni şimdi ya da daha sonra " +
                            "Panel'den yükleyebilirsin. Belgen onaylanınca hesabın aktifleşir. Bu seçim daha sonra değiştirilemez."
                    } else {
                        "Öğrenci olarak devam edeceksin. Bu seçim daha sonra değiştirilemez."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingChoice = null
                    errorMessage = null
                    if (isTeacher) {
                        onTeacherSelected()
                    } else {
                        isSaving = true
                        onStudentSelected { message ->
                            isSaving = false
                            errorMessage = message
                        }
                    }
                }) { Text("Devam et", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingChoice = null }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun RoleOptionCard(
    emoji: String,
    title: String,
    description: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.5.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 36.sp)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black, color = readableText(color))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
