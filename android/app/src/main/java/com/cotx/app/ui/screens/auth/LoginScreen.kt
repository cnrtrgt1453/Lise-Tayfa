package com.cotx.app.ui.screens.auth

import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import com.cotx.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.util.DebugErrorDialog
import com.cotx.app.util.AuthErrorReporting
import com.cotx.app.util.DebugErrorInfo
import com.cotx.app.util.GoogleCredentialAuth
import com.cotx.app.util.GoogleSignInCancelled
import com.cotx.app.viewmodel.AuthUiState
import com.cotx.app.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var errorDialogMessage by remember { mutableStateOf<String?>(null) }
    // Ham Google/Play Services hatası için ekran içi pop-up (yalnızca debug derlemede dolar).
    var debugErrorInfo by remember { mutableStateOf<DebugErrorInfo?>(null) }

    // --- Credential Manager tabanlı "Google ile Giriş" akışı ---
    fun launchGoogleSignIn() {
        scope.launch {
            try {
                val idToken = GoogleCredentialAuth.requestGoogleIdToken(context)
                viewModel.loginWithGoogle(idToken, context)
            } catch (e: GoogleSignInCancelled) {
                // Kullanıcı hesap seçim ekranını kapattığında/iptal ettiğinde hata pop-up'ı çıkartma
            } catch (e: Exception) {
                viewModel.setError(
                    AuthErrorReporting.userMessage(e, AuthErrorReporting.GENERIC_GOOGLE_LOGIN_ERROR),
                    AuthErrorReporting.debugInfoOrNull(e, context)
                )
            }
        }
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is AuthUiState.Success -> onLoginSuccess()
            is AuthUiState.Error -> {
                if (state.debugInfo != null) {
                    debugErrorInfo = state.debugInfo
                } else {
                    errorDialogMessage = state.message
                }
            }
            else -> {}
        }
    }

    // --- Ham Hata Pop-Up'ı: yalnızca debug derlemede dolu gelir (bkz. AuthErrorReporting) ---
    debugErrorInfo?.let { info ->
        DebugErrorDialog(
            info = info,
            onDismiss = {
                debugErrorInfo = null
                viewModel.resetState()
            }
        )
    }

    // --- Detaylı Hata Pop-Up Dialog ---
    if (errorDialogMessage != null && debugErrorInfo == null) {
        AlertDialog(
            onDismissRequest = { errorDialogMessage = null },
            title = {
                Text(
                    text = "⚠️ Google Giriş Hatası Detayı",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                SelectionContainer {
                    Text(
                        text = errorDialogMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { errorDialogMessage = null }
                ) {
                    Text("Tamam")
                }
            }
        )
    }

    // Sade giriş ekranı: logo, kısa tanıtım, ne yapılabileceği ve tek buton
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(PrimaryPurple.copy(alpha = 0.10f), MaterialTheme.colorScheme.background)
                )
            )
    ) {
      BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Kısa ekranda kaydırılır; uzun ekranda üst blok ortada, giriş butonu altta kalır
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
          Spacer(modifier = Modifier.height(8.dp))
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.app_logo),
                contentDescription = "cotx Academy",
                modifier = Modifier
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Soruların, dersin, takibin tek yerde",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Lise öğrencileri ve öğretmenler için soru yardımlaşma ve özel ders platformu.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LoginFeature(Icons.Outlined.QuestionAnswer, "Sorunu paylaş, akranların ve öğretmenler çözsün")
                LoginFeature(Icons.Outlined.School, "Onaylı öğretmenlerden özel ders bul")
                LoginFeature(Icons.Outlined.EventAvailable, "Derslerini ve programını takip et")
            }
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 28.dp)) {

            if (uiState is AuthUiState.Error) {
                Text(
                    text = (uiState as AuthUiState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            Button(
                onClick = { launchGoogleSignIn() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                enabled = uiState !is AuthUiState.Loading
            ) {
                if (uiState is AuthUiState.Loading) {
                    CircularProgressIndicator(
                        color = PrimaryPurple,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.ic_google),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Google ile devam et",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Google hesabınla güvenli giriş; şifre gerekmez.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
          }
        }
      }
    }
}

@Composable
private fun LoginFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PrimaryPurple.copy(alpha = 0.12f))
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryPurple, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
