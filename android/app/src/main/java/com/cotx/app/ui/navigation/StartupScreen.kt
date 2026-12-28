package com.cotx.app.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cotx.app.R

/** Oturum kontrol edilirken gösterilen açılış ekranı; profil okunamazsa tekrar denetir */
@Composable
fun StartupScreen(failed: Boolean, onRetry: () -> Unit, onLogout: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(R.drawable.app_logo), contentDescription = "cotx", modifier = Modifier.size(120.dp))
        if (failed) {
            Text(
                "Profilin yüklenemedi. İnternet bağlantını kontrol edip tekrar dene.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Button(onClick = onRetry) { Text("Tekrar dene") }
            TextButton(onClick = onLogout) { Text("Çıkış yap") }
        } else {
            CircularProgressIndicator()
        }
    }
}
