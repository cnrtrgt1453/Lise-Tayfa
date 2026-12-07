package com.cotx.app.ui.screens.teacher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.cotx.app.ui.components.CotxBottomBar
import com.cotx.app.ui.components.CotxBottomTab
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import java.io.File

/**
 * Onaylanmamış öğretmenlerin öğretmen ekranları yerine gördüğü ekran.
 * Öğretmen diploma / öğretmenlik belgesini kamerayla çeker ya da galeriden seçip onaya gönderir.
 * Bu ekran arayüz düzeyinde bir kısıtlamadır; yalnızca onaylı öğretmenlere açık veriler
 * (ör. özel ders talepleri) ayrıca firestore.rules'ta teacherVerified ile korunur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherVerificationGateScreen(
    currentTab: CotxBottomTab,
    unreadNotificationCount: Int,
    unreadMessageCount: Int,
    loadHasDocument: suspend () -> Boolean,
    onUploadDocument: (uri: Uri, onResult: (errorMessage: String?) -> Unit) -> Unit,
    onRefreshStatus: () -> Unit,
    onTabSelected: (CotxBottomTab) -> Unit
) {
    val context = LocalContext.current

    var refreshKey by remember { mutableIntStateOf(0) }
    var hasDocument by remember { mutableStateOf<Boolean?>(null) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Ekran her açıldığında onay durumunu tazele (yönetici bu arada onaylamış olabilir)
    LaunchedEffect(refreshKey) {
        onRefreshStatus()
        hasDocument = loadHasDocument()
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) selectedUri = pendingCameraUri
    }

    fun launchCamera() {
        val uri = createCameraFileUri(context)
        pendingCameraUri = uri
        takePicture.launch(uri)
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            errorMessage = "Fotoğraf çekmek için kamera izni gerekiyor. İstersen galeriden de seçebilirsin."
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedUri = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hesabını Onayla", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { refreshKey++ }, enabled = !isUploading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Yenile")
                    }
                }
            )
        },
        bottomBar = {
            CotxBottomBar(
                currentTab = currentTab,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onTabSelected = { tab -> if (tab != currentTab) onTabSelected(tab) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val waitingForReview = hasDocument == true && selectedUri == null

            Icon(
                if (waitingForReview) Icons.Default.HourglassTop else Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = if (waitingForReview) SecondaryOrange else PrimaryPurple,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Uygulamayı tam verimli kullanabilmek için hesabınızı onaylayın",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))

            when {
                hasDocument == null -> {
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(color = PrimaryPurple)
                }
                waitingForReview -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SecondaryOrange.copy(alpha = 0.12f))
                    ) {
                        Text(
                            "Belgen bize ulaştı ve inceleniyor. Onaylandığında bildirim alacaksın ve tüm öğretmen ekranları açılacak.",
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Yanlış bir fotoğraf mı gönderdin? Yenisini yükleyebilirsin:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                else -> {
                    Text(
                        "Diploma, öğretmenlik belgesi veya kurum kimliğinin fotoğrafını çek ya da galeriden seç. " +
                            "TC kimlik numaranı kapatabilirsin. Belgeni yalnızca cotx ekibi görür ve onaydan 30 gün sonra silinir.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (hasDocument != null) {
                Spacer(Modifier.height(20.dp))

                selectedUri?.let { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = "Seçilen belge",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(12.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                launchCamera()
                            } else {
                                cameraPermission.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !isUploading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fotoğraf çek")
                    }
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isUploading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeriden")
                    }
                }

                if (selectedUri != null) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val uri = selectedUri ?: return@Button
                            errorMessage = null
                            isUploading = true
                            onUploadDocument(uri) { error ->
                                isUploading = false
                                if (error == null) {
                                    // Kamera ile çekilen geçici dosyayı sil
                                    if (uri == pendingCameraUri) deleteCameraFile(context, uri)
                                    selectedUri = null
                                    hasDocument = true
                                } else {
                                    errorMessage = error
                                }
                            }
                        },
                        enabled = !isUploading,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Onaya Gönder", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                errorMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun createCameraFileUri(context: Context): Uri {
    val dir = File(context.cacheDir, "teacher_documents").apply { mkdirs() }
    val file = File(dir, "belge_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun deleteCameraFile(context: Context, uri: Uri) {
    runCatching {
        val name = uri.lastPathSegment ?: return
        File(File(context.cacheDir, "teacher_documents"), name).delete()
    }
}
