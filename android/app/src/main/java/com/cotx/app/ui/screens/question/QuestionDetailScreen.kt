package com.cotx.app.ui.screens.question

import com.cotx.app.ui.theme.readableText
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cotx.app.data.model.Question
import com.cotx.app.data.model.Solution
import com.cotx.app.data.repository.QuestionRepository
import com.cotx.app.domain.model.UserSummary
import com.cotx.app.ui.components.LikedUsersDialog
import com.cotx.app.ui.screens.feed.QuestionCard
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionDetailScreen(
    questionId: String,
    currentUser: UserSummary,
    followingUserIds: List<String> = emptyList(),
    // Yönetici uygunsuz soru ve yorumları silebilir (firestore.rules isAdmin)
    isAdmin: Boolean = false,
    repository: QuestionRepository = QuestionRepository(),
    onNavigateToProfile: (userId: String) -> Unit = {},
    onNavigateToExplore: () -> Unit = {},
    onNavigateToLikedUsers: (questionId: String) -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var question by remember { mutableStateOf<Question?>(null) }
    var solutions by remember { mutableStateOf<List<Solution>>(emptyList()) }
    var solutionText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var solutionToDelete by remember { mutableStateOf<Solution?>(null) }
    var solutionToReport by remember { mutableStateOf<Solution?>(null) }
    var replyingToSolution by remember { mutableStateOf<Solution?>(null) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        selectedImageUri = uri
    }

    fun loadData() {
        coroutineScope.launch {
            isLoading = true
            repository.getQuestionById(questionId).onSuccess { fetchedQuestion ->
                question = fetchedQuestion
            }.onFailure {
                question = null
            }
            if (question != null) {
                repository.getQuestionSolutions(questionId).onSuccess { list ->
                    solutions = list
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(questionId) {
        loadData()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Soru & Çözümler", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    if (question != null && (question?.authorId == currentUser.id || isAdmin)) {
                        IconButton(onClick = { showDeleteConfirmDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Soruyu Sil",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (question != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 1. Replying Banner
                        if (replyingToSolution != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PrimaryPurple.copy(alpha = 0.12f))
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Reply,
                                        contentDescription = null,
                                        tint = PrimaryPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "@${replyingToSolution?.authorName?.ifEmpty { "Öğrenci" }} kişisine yanıt veriliyor",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = PrimaryPurple,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { replyingToSolution = null },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Vazgeç",
                                        tint = PrimaryPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // 2. Selected Photo Preview Banner
                        if (selectedImageUri != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = selectedImageUri,
                                        contentDescription = "Seçilen Fotoğraf",
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Fotoğraf eklendi 📷",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                    )
                                }
                                IconButton(
                                    onClick = { selectedImageUri = null },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Fotoğrafı Kaldır",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // 3. Input Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Fotoğraf Ekle",
                                    tint = if (selectedImageUri != null) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            OutlinedTextField(
                                value = solutionText,
                                onValueChange = { if (it.length <= 500) solutionText = it },
                                placeholder = {
                                    Text(
                                        if (replyingToSolution != null) "@${replyingToSolution?.authorName}'a yanıt yaz..." else "Çözümünü veya adımını yaz..."
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(20.dp),
                                maxLines = 4
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            IconButton(
                                onClick = {
                                    if (solutionText.isNotBlank() || selectedImageUri != null) {
                                        val text = solutionText
                                        val targetReply = replyingToSolution
                                        val imageToSend = selectedImageUri
                                        solutionText = ""
                                        replyingToSolution = null
                                        selectedImageUri = null
                                        coroutineScope.launch {
                                            repository.addSolution(
                                                questionId = questionId,
                                                authorId = currentUser.id,
                                                authorName = currentUser.displayName,
                                                authorPhotoUrl = currentUser.avatarUrl ?: "",
                                                contentText = text,
                                                replyToSolutionId = targetReply?.id,
                                                replyToAuthorName = targetReply?.authorName,
                                                imageUri = imageToSend,
                                                context = context
                                            ).onFailure { e ->
                                                // Gönderilemeyen yanıt kaybolmasın: metni geri koy ve nedenini göster
                                                if (solutionText.isEmpty()) solutionText = text
                                                if (replyingToSolution == null) replyingToSolution = targetReply
                                                if (selectedImageUri == null) selectedImageUri = imageToSend
                                                val reason = if (e is IllegalArgumentException) e.message
                                                    else "Yanıtın gönderilemedi. Bağlantını kontrol edip tekrar dene."
                                                Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                                            }
                                            loadData()
                                        }
                                    }
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = PrimaryPurple)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Gönder", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (showDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text("Soruyu sil", fontWeight = FontWeight.Bold) },
                text = { Text("Bu soruyu silmek istediğinizden emin misiniz? Bu işlem geri alınamaz.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteConfirmDialog = false
                            coroutineScope.launch {
                                repository.deleteQuestion(questionId, currentUser.id, asAdmin = isAdmin).onSuccess {
                                    onNavigateBack()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Sil", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text("Vazgeç")
                    }
                }
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryPurple)
            }
        } else if (question == null) {
            var showDeletedPopup by remember { mutableStateOf(true) }

            if (showDeletedPopup) {
                AlertDialog(
                    onDismissRequest = {
                        showDeletedPopup = false
                        onNavigateBack()
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                    },
                    title = {
                        Text(
                            text = "Soru Bulunamadı",
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    },
                    text = {
                        Text(
                            text = "Bu soru sistemden silinmiştir veya süresi dolmuştur.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showDeletedPopup = false
                                onNavigateBack()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Tamam", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showDeletedPopup = false
                                onNavigateToExplore()
                            }
                        ) {
                            Text("Keşfet'e git")
                        }
                    }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Bu soru silinmiştir ⚠️",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Bu soru sistemden silinmiştir veya süresi dolmuştur. Keşfet sayfasındaki diğer soruları inceleyebilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { onNavigateToExplore() },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Keşfet'e git", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Question Card itself
                question?.let { currentQ ->
                    item {
                        QuestionCard(
                            question = currentQ,
                            currentUserId = currentUser.id,
                            isFollowingAuthor = followingUserIds.contains(currentQ.authorId),
                            onCardClick = {},
                            onAuthorClick = { onNavigateToProfile(currentQ.authorId) },
                            onLikeClick = {
                                val isCurrentlyLiked = currentQ.likedBy.contains(currentUser.id)
                                val newLikedBy = if (isCurrentlyLiked) currentQ.likedBy - currentUser.id else currentQ.likedBy + currentUser.id
                                question = currentQ.copy(
                                    likedBy = newLikedBy,
                                    likeCount = newLikedBy.size
                                )
                                coroutineScope.launch {
                                    repository.toggleLikeQuestion(
                                        questionId = currentQ.id,
                                        userId = currentUser.id,
                                        userName = currentUser.displayName,
                                        userPhotoUrl = currentUser.avatarUrl ?: "",
                                        isLiked = isCurrentlyLiked
                                    )
                                    repository.getQuestionById(questionId).onSuccess { updatedQ ->
                                        if (updatedQ != null) question = updatedQ
                                    }
                                }
                            },
                            onFollowToggleClick = {},
                            onDeleteQuestionClick = if (currentQ.authorId == currentUser.id || isAdmin) {
                                {
                                    coroutineScope.launch {
                                        repository.deleteQuestion(questionId, currentUser.id, asAdmin = isAdmin).onSuccess {
                                            onNavigateBack()
                                        }
                                    }
                                }
                            } else null,
                            onLikesListClick = {
                                onNavigateToLikedUsers(questionId)
                            }
                        )
                    }
                }

                // 2. Solutions Section Header
                item {
                    Text(
                        text = "Çözümler (${solutions.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                // 3. Solution Items
                items(solutions) { solution ->
                    SolutionItem(
                        solution = solution,
                        currentUserId = currentUser.id,
                        onAuthorClick = { userId -> onNavigateToProfile(userId) },
                        onLikeClick = {
                            val isCurrentlyLiked = solution.likedBy.contains(currentUser.id)
                            val newLikedBy = if (isCurrentlyLiked) solution.likedBy - currentUser.id else solution.likedBy + currentUser.id
                            solutions = solutions.map { s ->
                                if (s.id == solution.id) s.copy(likedBy = newLikedBy, likeCount = newLikedBy.size) else s
                            }
                            coroutineScope.launch {
                                repository.toggleLikeSolution(
                                    questionId = questionId,
                                    solutionId = solution.id,
                                    userId = currentUser.id,
                                    userName = currentUser.displayName,
                                    userPhotoUrl = currentUser.avatarUrl ?: "",
                                    isLiked = isCurrentlyLiked
                                )
                                repository.getQuestionSolutions(questionId).onSuccess { list ->
                                    solutions = list
                                }
                            }
                        },
                        onReplyClick = {
                            replyingToSolution = solution
                        },
                        onImageClick = { imageUrl ->
                            fullScreenImageUrl = imageUrl
                        },
                        onReportClick = { solutionToReport = solution },
                        // Yorumu sahibi, sorunun sahibi ya da yönetici silebilir
                        onDeleteClick = if (solution.authorId == currentUser.id ||
                            question?.authorId == currentUser.id || isAdmin
                        ) {
                            { solutionToDelete = solution }
                        } else null
                    )
                }
            }
        }

        if (solutionToDelete != null) {
            AlertDialog(
                onDismissRequest = { solutionToDelete = null },
                title = { Text("Yorumu sil", fontWeight = FontWeight.Bold) },
                text = { Text("Bu yorumu silmek istediğinizden emin misiniz? Bu işlem geri alınamaz.") },
                confirmButton = {
                    Button(
                        onClick = {
                            val target = solutionToDelete
                            solutionToDelete = null
                            if (target != null) {
                                coroutineScope.launch {
                                    repository.deleteSolution(questionId, target.id).onSuccess {
                                        solutions = solutions.filter { it.id != target.id }
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "Yorum silinemedi.", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Sil", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { solutionToDelete = null }) { Text("İptal") }
                }
            )
        }

        if (fullScreenImageUrl != null) {
            Dialog(onDismissRequest = { fullScreenImageUrl = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    AsyncImage(
                        model = com.cotx.app.util.ImageModelResolver.resolve(fullScreenImageUrl ?: ""),
                        contentDescription = "Tam Ekran Görsel",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 500.dp),
                        contentScale = ContentScale.Fit
                    )
                    IconButton(
                        onClick = { fullScreenImageUrl = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat", tint = Color.White)
                    }
                }
            }
        }

        if (solutionToReport != null) {
            com.cotx.app.ui.components.ReportDialog(
                title = "Çözümü Bildir 🚩",
                onDismissRequest = { solutionToReport = null },
                onConfirmReport = { reason, note ->
                    val targetSol = solutionToReport
                    solutionToReport = null
                    if (targetSol != null) {
                        coroutineScope.launch {
                            repository.reportSolution(
                                questionId = questionId,
                                solutionId = targetSol.id,
                                reporterId = currentUser.id,
                                reason = reason,
                                note = note
                            ).onSuccess {
                                Toast.makeText(context, "Çözüm bildirildi. İncelemeye alındı.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun SolutionItem(
    solution: Solution,
    currentUserId: String = "",
    onAuthorClick: (userId: String) -> Unit = {},
    onLikeClick: () -> Unit = {},
    onReplyClick: () -> Unit = {},
    onImageClick: (imageUrl: String) -> Unit = {},
    onReportClick: () -> Unit = {},
    onDeleteClick: (() -> Unit)? = null
) {
    val isLiked = solution.likedBy.contains(currentUserId)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (solution.isAcceptedAnswer) AccentTeal.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header: Author Avatar & Name & Status / Report
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onAuthorClick(solution.authorId) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(PrimaryPurple),
                        contentAlignment = Alignment.Center
                    ) {
                        if (solution.authorPhotoUrl.isNotEmpty()) {
                            AsyncImage(
                                model = com.cotx.app.util.ImageModelResolver.resolve(solution.authorPhotoUrl),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                text = solution.authorName.ifEmpty { "Ö" }.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column {
                        Text(
                            text = solution.authorName.ifEmpty { "Öğrenci" },
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp)
                        )
                        if (!solution.replyToAuthorName.isNullOrEmpty()) {
                            Text(
                                text = "↳ @${solution.replyToAuthorName} yanıtlandı",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = PrimaryPurple,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                if (solution.isAcceptedAnswer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Doğru Çözüm", tint = AccentTeal)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Doğru Çözüm", color = readableText(AccentTeal), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }

                if (onDeleteClick != null) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Yorumu sil",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (solution.authorId != currentUserId && currentUserId.isNotEmpty()) {
                    IconButton(
                        onClick = onReportClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Bildir",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Solution Text
            if (solution.contentText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = solution.contentText, style = MaterialTheme.typography.bodyMedium)
            }

            // Solution Photo (if attached)
            if (!solution.solutionImageUrl.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = com.cotx.app.util.ImageModelResolver.resolve(solution.solutionImageUrl),
                    contentDescription = "Çözüm Fotoğrafı",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onImageClick(solution.solutionImageUrl) },
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons: Like and Reply
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Like button & count
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onLikeClick() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Beğen",
                        tint = if (isLiked) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val displayLikeCount = if (solution.likedBy.isNotEmpty()) solution.likedBy.size else solution.likeCount
                    Text(
                        text = "$displayLikeCount",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (isLiked) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isLiked) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                }

                // Reply button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onReplyClick() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Reply,
                        contentDescription = "Yanıtla",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Yanıtla",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    }
}

