package com.cotx.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.repository.AuthRepository
import kotlinx.coroutines.launch

/**
 * E-posta/şifre ile kayıt olup e-postasını doğrulamamış kullanıcıya gösterilen bant.
 * Doğrulanmadan soru/yorum paylaşılamaz ve mesaj gönderilemez (firestore.rules verifiedEmail).
 */
@Composable
fun EmailVerificationBanner(
    userId: String,
    authRepository: AuthRepository = remember { AuthRepository() }
) {
    var needsVerification by remember(userId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(userId) {
        needsVerification = userId.isNotEmpty() && authRepository.needsEmailVerification()
    }
    if (!needsVerification) return

    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = "E-postanı doğrula",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Soru paylaşmak, yorum yazmak ve mesaj göndermek için e-postana gelen bağlantıya tıkla.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val ok = authRepository.sendVerificationEmail().isSuccess
                            busy = false
                            Toast.makeText(
                                context,
                                if (ok) "Doğrulama e-postası gönderildi." else "E-posta gönderilemedi. Biraz sonra tekrar dene.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Tekrar gönder") }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val verified = authRepository.refreshEmailVerification().getOrDefault(false)
                            busy = false
                            if (verified) {
                                needsVerification = false
                                Toast.makeText(context, "E-postan doğrulandı.", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Henüz doğrulanmamış. E-postandaki bağlantıya tıkla.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Doğruladım") }
            }
        }
    }
}
