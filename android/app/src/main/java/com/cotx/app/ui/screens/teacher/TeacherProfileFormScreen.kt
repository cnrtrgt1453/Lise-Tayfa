package com.cotx.app.ui.screens.teacher

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cotx.app.data.model.User
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.SocialLinks

/** Formdan kaydedilecek veriler */
data class TeacherFormData(
    val displayName: String,
    val photoUri: Uri?,
    val about: String,
    val university: String,
    val department: String,
    val subjects: List<String>,
    val examTypes: List<String>,
    val socialLinks: Map<String, String>,
    val publicSchedule: Boolean,
    val documentUri: Uri?
)

private const val ABOUT_MAX_LENGTH = 1000

/**
 * Öğretmen başvuru formu (isOnboarding = true) ve öğretmen bilgilerini düzenleme ekranı.
 * Başvuruda belge fotoğrafı zorunludur; düzenlemede yalnızca yenilemek istenirse seçilir.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeacherProfileFormScreen(
    user: User,
    isOnboarding: Boolean,
    hasExistingDocument: Boolean,
    onSave: (data: TeacherFormData, onResult: (errorMessage: String?) -> Unit) -> Unit,
    onNavigateBack: () -> Unit
) {
    var displayName by remember { mutableStateOf(user.displayName) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var about by remember { mutableStateOf(user.teacherAbout) }
    val socialInputs = remember {
        mutableStateMapOf<SocialLinks.Platform, String>().apply {
            SocialLinks.Platform.values().forEach { platform ->
                put(platform, user.socialLinks[platform.key].orEmpty())
            }
        }
    }
    var university by remember { mutableStateOf(user.teacherUniversity) }
    var department by remember { mutableStateOf(user.teacherDepartment) }
    val selectedSubjects = remember { mutableStateListOf<String>().apply { addAll(user.teacherSubjects) } }
    val selectedExams = remember { mutableStateListOf<String>().apply { addAll(user.teacherExamTypes) } }
    var publicSchedule by remember { mutableStateOf(user.publicSchedule) }
    var documentUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) photoUri = uri
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) documentUri = uri
    }

    // Onaylı öğretmenin belgesi onaydan 30 gün sonra silinir; bu durumda yeniden yükleme istenmez
    val documentDeletedAfterApproval = !isOnboarding && !hasExistingDocument && user.teacherVerified
    // Belge isteğe bağlı: öğretmen kaydını belgesiz tamamlayabilir, Panel'den sonra yükler.
    // Belge yüklenip yönetici onaylayana kadar hesap aktif olmaz (özel ders taleplerini göremez).
    val documentMissing = !hasExistingDocument && !user.teacherVerified

    fun validate(): String? = when {
        displayName.isBlank() -> "Adını ve soyadını yaz."
        about.trim().length < 30 -> "Önyazına en az 30 karakter yaz; öğrenciler seni buradan tanıyacak."
        university.isBlank() -> "Mezun olduğun üniversiteyi yaz."
        department.isBlank() -> "Mezun olduğun bölümü yaz."
        selectedExams.isEmpty() -> "Hazırladığın en az bir sınav grubunu seç."
        selectedSubjects.isEmpty() -> "En az bir branş dersi seç."
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isOnboarding) "Öğretmen Başvurusu 👩‍🏫" else "Öğretmen Bilgilerim",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !isSaving) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            if (isOnboarding) {
                Text(
                    "Bu bilgiler profilinde görünür ve öğrenciler seni bunlarla tanır. Belgen yalnızca cotx ekibi tarafından incelenir, başka kimse göremez.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Profil fotoğrafı
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(PrimaryPurple.copy(alpha = 0.15f))
                        .clickable(enabled = !isSaving) {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val newPhoto = photoUri
                    when {
                        newPhoto != null -> AsyncImage(
                            model = newPhoto,
                            contentDescription = "Yeni profil fotoğrafı",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        user.photoUrl.isNotEmpty() -> AsyncImage(
                            model = com.cotx.app.util.ImageModelResolver.resolve(user.photoUrl),
                            contentDescription = "Profil fotoğrafı",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        else -> Icon(Icons.Default.AddAPhoto, contentDescription = "Fotoğraf seç", tint = PrimaryPurple)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Profil fotoğrafı", fontSize = 12.sp, color = PrimaryPurple, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 30) displayName = it },
                label = { Text("Ad Soyad") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = about,
                onValueChange = { if (it.length <= ABOUT_MAX_LENGTH) about = it },
                label = { Text("Önyazı") },
                placeholder = {
                    Text("Kendinden bahset: kaç yıldır ders veriyorsun, nasıl çalışıyorsun, öğrencilerin neler başardı...")
                },
                minLines = 4,
                maxLines = 10,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${about.length}/$ABOUT_MAX_LENGTH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 2.dp, end = 4.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = university,
                onValueChange = { if (it.length <= 80) university = it },
                label = { Text("Mezun olduğun üniversite") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = department,
                onValueChange = { if (it.length <= 80) department = it },
                label = { Text("Bölüm (Örn: Matematik Öğretmenliği)") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("Hazırladığın sınavlar")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExamSubjectHelper.ALL_EXAMS.forEach { exam ->
                    val selected = selectedExams.contains(exam)
                    FilterChip(
                        selected = selected,
                        onClick = { if (selected) selectedExams.remove(exam) else selectedExams.add(exam) },
                        label = { Text(ExamSubjectHelper.displayName(exam), fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionTitle("Branş derslerin")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExamSubjectHelper.ALL_SUBJECTS.forEach { subject ->
                    val selected = selectedSubjects.contains(subject)
                    FilterChip(
                        selected = selected,
                        onClick = { if (selected) selectedSubjects.remove(subject) else selectedSubjects.add(subject) },
                        label = { Text(subject) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SecondaryOrange,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("Sosyal medya (isteğe bağlı)")
            Text(
                "Kullanıcı adını veya profil bağlantını yaz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SocialLinks.Platform.values().forEach { platform ->
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = socialInputs[platform].orEmpty(),
                    onValueChange = { if (it.length <= 200) socialInputs[platform] = it },
                    label = { Text(platform.label) },
                    placeholder = { Text("@kullaniciadi") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { publicSchedule = !publicSchedule }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ders takvimimi herkese göster", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Profilinde yalnızca dolu saatlerin görünür, öğrenci adları gizli kalır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = publicSchedule,
                    onCheckedChange = { publicSchedule = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimaryPurple)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("Onay belgesi")
            Text(
                if (documentMissing) {
                    "Diploma, öğretmenlik belgesi veya kurum kimliğinin fotoğrafı. TC kimlik numaranı kapatabilirsin. " +
                        "Şimdi yüklemek zorunda değilsin; ama belgen yüklenip onaylanana kadar hesabın aktif olmaz."
                } else {
                    "Diploma, öğretmenlik belgesi veya kurum kimliğinin fotoğrafı. TC kimlik numaranı kapatabilirsin."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isSaving) {
                        documentPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                shape = RoundedCornerShape(14.dp),
                color = PrimaryPurple.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.5f))
            ) {
                val uri = documentUri
                if (uri != null) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Seçilen belge",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (hasExistingDocument || documentDeletedAfterApproval) Icons.Default.CheckCircle else Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = PrimaryPurple
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            when {
                                hasExistingDocument -> "Belgen yüklendi. Yenilemek için dokun."
                                documentDeletedAfterApproval -> "Hesabın onaylı. Belgen gizliliğin için onaydan sonra silindi."
                                else -> "Belge fotoğrafı seç"
                            },
                            color = PrimaryPurple,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            errorMessage?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    val validationError = validate()
                    if (validationError != null) {
                        errorMessage = validationError
                        return@Button
                    }
                    errorMessage = null
                    isSaving = true
                    // Sınav ve dersleri ekrandaki sırayla kaydet
                    val exams = ExamSubjectHelper.ALL_EXAMS.filter { selectedExams.contains(it) }
                    val subjects = ExamSubjectHelper.ALL_SUBJECTS.filter { selectedSubjects.contains(it) }
                    // Sosyal medya bağlantılarını doğrula ve https bağlantısına çevir
                    val links = mutableMapOf<String, String>()
                    for (platform in SocialLinks.Platform.values()) {
                        when (val result = SocialLinks.normalize(platform, socialInputs[platform].orEmpty())) {
                            is SocialLinks.Result.Valid -> links[platform.key] = result.url
                            is SocialLinks.Result.Invalid -> {
                                isSaving = false
                                errorMessage = result.message
                                return@Button
                            }
                            SocialLinks.Result.Empty -> {}
                        }
                    }
                    val data = TeacherFormData(
                        displayName = displayName.trim(),
                        photoUri = photoUri,
                        about = about.trim(),
                        university = university,
                        department = department,
                        subjects = subjects,
                        examTypes = exams,
                        socialLinks = links,
                        publicSchedule = publicSchedule,
                        documentUri = documentUri
                    )
                    onSave(data) { error ->
                        isSaving = false
                        errorMessage = error
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isOnboarding) "Başvuruyu Gönder" else "Kaydet", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    )
    Spacer(modifier = Modifier.height(6.dp))
}
