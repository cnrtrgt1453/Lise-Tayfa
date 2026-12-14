package com.cotx.app.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cotx.app.data.model.ChatMessage
import com.cotx.app.data.repository.AuthRepository
import com.cotx.app.data.repository.ChatRepository
import com.cotx.app.data.repository.DmLockedException
import com.cotx.app.data.repository.DmStatus
import com.cotx.app.data.repository.MessageRequestInfo
import com.cotx.app.data.repository.dmStatus
import com.cotx.app.domain.model.UserSummary
import com.cotx.app.ui.theme.PrimaryPurple
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectMessageScreen(
    receiverId: String,
    receiverName: String,
    receiverPhotoUrl: String = "",
    currentUser: UserSummary,
    isBlockedByMe: Boolean,
    // Öğretmen, öğretmen olmayan birine yalnızca o kişinin açtığı iletişim izniyle yazabilir
    isTeacher: Boolean = false,
    authRepository: AuthRepository = remember { AuthRepository() },
    chatRepository: ChatRepository = remember { ChatRepository() },
    onNavigateToReportUser: (targetUserId: String, targetUserName: String) -> Unit = { _, _ -> },
    // Öğretmen, iletişim izni olan öğrenciye buradan ders planlayabilir (v2 Aşama 4)
    onScheduleLesson: ((studentId: String) -> Unit)? = null,
    onNavigateBack: () -> Unit
) {
    var messageText by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var hasBlockedMe by remember { mutableStateOf(false) }
    var teacherLocked by remember { mutableStateOf(false) }
    var canScheduleLesson by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showTopMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val isChatBlocked = isBlockedByMe || hasBlockedMe

    // Mesaj isteği: öğretmen olmayan iki kişi arasında, alıcı beni takip etmiyorsa ilk mesaj istek olur
    var openByRelation by remember { mutableStateOf(true) }
    var messageRequest by remember { mutableStateOf<MessageRequestInfo?>(null) }
    val requestStatus = dmStatus(currentUser.id, openByRelation, messageRequest)

    val roomId = remember(currentUser.id, receiverId) {
        chatRepository.getRoomId(currentUser.id, receiverId)
    }

    LaunchedEffect(receiverId) {
        authRepository.getUserProfile(receiverId).onSuccess { userObj ->
            hasBlockedMe = userObj?.blockedUsers?.contains(currentUser.id) == true
            if (isTeacher && userObj != null && !userObj.isTeacher) {
                teacherLocked = !com.cotx.app.data.repository.LessonRepository().hasContact(receiverId, currentUser.id)
                canScheduleLesson = !teacherLocked
            }
        }
    }

    LaunchedEffect(roomId) {
        if (currentUser.id.isNotEmpty() && roomId.isNotEmpty()) {
            chatRepository.markConversationAsRead(currentUser.id, roomId)
        }
    }

    LaunchedEffect(receiverId) {
        openByRelation = runCatching { chatRepository.isOpenByRelation(currentUser.id, receiverId) }.getOrDefault(true)
    }

    DisposableEffect(roomId) {
        val requestListener = chatRepository.listenRequest(roomId) { messageRequest = it }
        onDispose { requestListener.remove() }
    }

    DisposableEffect(roomId) {
        val listener: ListenerRegistration = chatRepository.listenPrivateMessages(roomId) { list ->
            messages = list
            if (currentUser.id.isNotEmpty()) {
                coroutineScope.launch {
                    chatRepository.markConversationAsRead(currentUser.id, roomId)
                }
            }
        }
        onDispose {
            listener.remove()
        }
    }

    val sortedMessages = remember(messages) {
        messages.sortedBy { it.createdAt?.time ?: Long.MAX_VALUE }
    }

    com.cotx.app.ui.components.KeepAtBottomOnResize(listState)

    LaunchedEffect(sortedMessages.size) {
        if (sortedMessages.isNotEmpty()) {
            listState.animateScrollToItem(sortedMessages.size * 2)
        }
    }

    var messageToDelete by remember { mutableStateOf<ChatMessage?>(null) }

    if (messageToDelete != null) {
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            title = { Text("Mesajı sil") },
            text = { Text("Bu mesajı silmek istediğinize emin misiniz?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetMsg = messageToDelete
                        messageToDelete = null
                        if (targetMsg != null) {
                            coroutineScope.launch {
                                chatRepository.deletePrivateMessage(roomId, targetMsg.id)
                            }
                        }
                    }
                ) {
                    Text("Sil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) {
                    Text("İptal")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(receiverName.ifEmpty { "Öğrenci" }, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    if (canScheduleLesson && onScheduleLesson != null && !isChatBlocked) {
                        IconButton(onClick = { onScheduleLesson(receiverId) }) {
                            Icon(imageVector = Icons.Default.EventAvailable, contentDescription = "Ders planla", tint = com.cotx.app.ui.theme.PrimaryPurple)
                        }
                    }
                    Box {
                        IconButton(onClick = { showTopMenu = true }) {
                            Icon(imageVector = Icons.Default.MoreVert, contentDescription = "Menü")
                        }
                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Kullanıcıyı bildir", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showTopMenu = false
                                    onNavigateToReportUser(receiverId, receiverName)
                                }
                            )
                            if (!isBlockedByMe) {
                                DropdownMenuItem(
                                    text = { Text("Kullanıcıyı engelle", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(imageVector = Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showTopMenu = false
                                        coroutineScope.launch {
                                            authRepository.blockUser(currentUser.id, receiverId).onSuccess {
                                                android.widget.Toast.makeText(context, "Kullanıcı engellendi.", android.widget.Toast.LENGTH_SHORT).show()
                                                onNavigateBack()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                if (isChatBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(imageVector = Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Engelleme nedeniyle bu sohbet kapalıdır.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (teacherLocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Öğrencilere ancak teklifin kabul edildikten, ilanına başvurduktan ya da sana yazdıktan sonra mesaj gönderebilirsin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (requestStatus == DmStatus.PENDING_SENT || requestStatus == DmStatus.DECLINED_SENT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (requestStatus == DmStatus.PENDING_SENT) {
                                "Mesaj isteğin gönderildi. ${receiverName.ifEmpty { "Karşı taraf" }} kabul edene kadar yeni mesaj gönderemezsin."
                            } else {
                                "${receiverName.ifEmpty { "Karşı taraf" }} mesaj isteğini kabul etmedi."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (requestStatus == DmStatus.PENDING_RECEIVED || requestStatus == DmStatus.DECLINED_RECEIVED) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = if (requestStatus == DmStatus.PENDING_RECEIVED) {
                                "${receiverName.ifEmpty { "Bu kişi" }} sana mesaj göndermek istiyor. Kabul edersen birbirinize yazabilirsiniz."
                            } else {
                                "Bu mesaj isteğini reddettin. ${receiverName.ifEmpty { "Bu kişi" }} sana yeni mesaj gönderemez."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (requestStatus == DmStatus.PENDING_RECEIVED) {
                                OutlinedButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            chatRepository.respondToRequest(roomId, accept = false).onFailure {
                                                android.widget.Toast.makeText(context, "İşlem yapılamadı. Tekrar dene.", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reddet") }
                            }
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        chatRepository.respondToRequest(roomId, accept = true).onFailure {
                                            android.widget.Toast.makeText(context, "İşlem yapılamadı. Tekrar dene.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                                modifier = Modifier.weight(1f)
                            ) { Text("Kabul et") }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (requestStatus == DmStatus.NEED_REQUEST) {
                            Text(
                                text = "İlk mesajın mesaj isteği olarak gidecek; kabul edilene kadar yenisini gönderemezsin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { if (it.length <= 1000) messageText = it },
                                placeholder = { Text("Mesajını yaz...") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(20.dp),
                                trailingIcon = {
                                    IconButton(onClick = { showEmojiPicker = !showEmojiPicker }) {
                                        Text("😊", fontSize = 20.sp)
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    if (messageText.isNotBlank()) {
                                        val txt = messageText
                                        messageText = ""
                                        showEmojiPicker = false
                                        coroutineScope.launch {
                                            chatRepository.sendPrivateMessage(
                                                senderId = currentUser.id,
                                                senderName = currentUser.displayName.ifEmpty { "Öğrenci" },
                                                senderPhotoUrl = currentUser.avatarUrl ?: "",
                                                receiverId = receiverId,
                                                receiverName = receiverName,
                                                receiverPhotoUrl = receiverPhotoUrl,
                                                text = txt
                                            ).onFailure { e ->
                                                if (messageText.isEmpty()) messageText = txt
                                                val reason = if (e is DmLockedException) e.message else "Mesaj gönderilemedi. Tekrar dene."
                                                android.widget.Toast.makeText(context, reason, android.widget.Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = PrimaryPurple)
                            ) {
                                Icon(imageVector = Icons.Default.Send, contentDescription = "Gönder", tint = Color.White)
                            }
                        }

                        if (showEmojiPicker) {
                            com.cotx.app.ui.components.EmojiPickerPanel(
                                onEmojiSelect = { emoji ->
                                    messageText += emoji
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sortedMessages.forEachIndexed { index, msg ->
                val msgDate = msg.createdAt
                val prevDate = if (index > 0) sortedMessages[index - 1].createdAt else null
                val showHeader = msgDate != null && (prevDate == null || !isSameDay(msgDate, prevDate))

                if (showHeader && msgDate != null) {
                    item(key = "header_${msgDate.time}_$index") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = formatHeaderDate(msgDate),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item(key = msg.id) {
                    MessageBubble(
                        message = msg,
                        isMine = msg.senderId == currentUser.id,
                        onDelete = { messageToDelete = msg }
                    )
                }
            }
        }
    }
}

private fun isSameDay(date1: Date?, date2: Date?): Boolean {
    if (date1 == null || date2 == null) return false
    val cal1 = java.util.Calendar.getInstance().apply { time = date1 }
    val cal2 = java.util.Calendar.getInstance().apply { time = date2 }
    return cal1.get(java.util.Calendar.YEAR) == cal2.get(java.util.Calendar.YEAR) &&
            cal1.get(java.util.Calendar.DAY_OF_YEAR) == cal2.get(java.util.Calendar.DAY_OF_YEAR)
}

private fun formatHeaderDate(date: Date): String {
    val today = java.util.Calendar.getInstance()
    val msgCal = java.util.Calendar.getInstance().apply { time = date }
    val yesterday = java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, -1)
    }

    return when {
        msgCal.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR) &&
                msgCal.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR) -> "Bugün"

        msgCal.get(java.util.Calendar.YEAR) == yesterday.get(java.util.Calendar.YEAR) &&
                msgCal.get(java.util.Calendar.DAY_OF_YEAR) == yesterday.get(java.util.Calendar.DAY_OF_YEAR) -> "Dün"

        else -> java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("tr")).format(date)
    }
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    onDelete: () -> Unit
) {
    val dateFormat = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale("tr")) }
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = if (isMine) PrimaryPurple else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .widthIn(max = 280.dp)
                // Yalnızca kendi mesajı silinebilir (firestore.rules)
                .clickable(enabled = isMine) { showMenu = true }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = message.text,
                    color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                message.createdAt?.let { time ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = dateFormat.format(time),
                        color = if (isMine) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Mesajı Sil", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    showMenu = false
                    onDelete()
                }
            )
        }
    }
}
