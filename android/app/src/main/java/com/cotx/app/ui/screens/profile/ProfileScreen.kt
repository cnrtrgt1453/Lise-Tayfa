package com.cotx.app.ui.screens.profile

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import com.cotx.app.ui.theme.readableText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cotx.app.data.model.Question
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.AuthRepository
import com.cotx.app.data.repository.QuestionRepository
import com.cotx.app.ui.components.CotxBottomBar
import com.cotx.app.ui.components.CotxBottomTab
import com.cotx.app.ui.components.LikedUsersDialog
import com.cotx.app.ui.screens.feed.QuestionCard
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    currentUserId: String,
    targetUserId: String? = null,
    unreadNotificationCount: Int = 0,
    unreadMessageCount: Int = 0,
    onNavigateToEditProfile: () -> Unit,
    onNavigateToExplore: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToProfile: (userId: String?) -> Unit = {},
    onNavigateToDM: (receiverId: String, receiverName: String) -> Unit,
    onNavigateToDMList: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToQuestionDetail: (questionId: String) -> Unit,
    onDeleteAccount: () -> Unit,
    onLogout: () -> Unit,
    onNavigateToReportUser: (targetUserId: String, targetUserName: String) -> Unit = { _, _ -> },
    onNavigateToFollowList: (userId: String, initialTab: Int) -> Unit = { _, _ -> },
    onNavigateToLikedUsers: (questionId: String) -> Unit = {},
    onNavigateToBlockedUsers: () -> Unit = {},
    onNavigateToTeacherInfo: () -> Unit = {},
    onNavigateToStudyLog: () -> Unit = {},
    isAdmin: Boolean = false,
    onNavigateToAdmin: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val authRepository = remember { AuthRepository() }
    val questionRepository = remember { QuestionRepository() }

    val scope = rememberCoroutineScope()

    val effectiveTargetUserId = if (targetUserId.isNullOrEmpty()) currentUserId else targetUserId
    val isOwnProfile = effectiveTargetUserId == currentUserId

    // The acting/session identity (uid, displayName, photoUrl) used to attribute
    // follow/like/report mutations - fetched here rather than passed in from NavGraph.
    var myUser by remember(currentUserId) { mutableStateOf(User(uid = currentUserId, displayName = "Öğrenci")) }
    var displayedUser by remember(effectiveTargetUserId) { mutableStateOf(User(uid = effectiveTargetUserId, displayName = "Öğrenci")) }
    var userQuestions by remember(effectiveTargetUserId) { mutableStateOf<List<Question>>(emptyList()) }
    var isLoadingQuestions by remember(effectiveTargetUserId) { mutableStateOf(true) }

    var currentUserFollowing by remember(myUser.following) { mutableStateOf(myUser.following) }
    var currentUserBlockedList by remember(myUser.blockedUsers) { mutableStateOf(myUser.blockedUsers) }
    val isFollowingTarget = currentUserFollowing.contains(displayedUser.uid)
    val isTargetBlocked = currentUserBlockedList.contains(displayedUser.uid)

    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showBlockConfirmationDialog by remember { mutableStateOf(false) }
    var showOtherUserMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var showPrivacySubmenu by remember { mutableStateOf(false) }

    // Fetch acting-user identity (for mutation attribution) + Target User Info & Questions
    LaunchedEffect(currentUserId, effectiveTargetUserId) {
        val myProfileResult = authRepository.getCurrentUserProfile()
        myProfileResult.onSuccess { fetchedUser ->
            if (fetchedUser != null) myUser = fetchedUser
        }

        if (isOwnProfile) {
            myProfileResult.onSuccess { fetchedUser ->
                if (fetchedUser != null) {
                    displayedUser = fetchedUser
                    currentUserFollowing = fetchedUser.following
                    currentUserBlockedList = fetchedUser.blockedUsers
                }
            }
        } else {
            authRepository.getUserProfile(effectiveTargetUserId).onSuccess { fetchedUser ->
                if (fetchedUser != null) {
                    displayedUser = fetchedUser
                }
            }
        }
        questionRepository.getUserQuestions(effectiveTargetUserId).onSuccess { questions ->
            userQuestions = questions
            isLoadingQuestions = false
        }.onFailure {
            isLoadingQuestions = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(displayedUser.displayName.ifEmpty { "Profil" }, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    // Kendi profilin alt menü sekmesi: geri oku yalnızca başkasının profilinde
                    if (!isOwnProfile) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Geri")
                        }
                    }
                },
                actions = {
                    if (isOwnProfile) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menü")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = {
                                    showMenu = false
                                    showPrivacySubmenu = false
                                }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Profili Düzenle") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onNavigateToEditProfile()
                                    }
                                )
                                if (displayedUser.isTeacher) {
                                    DropdownMenuItem(
                                        text = { Text("Öğretmen Bilgilerim") },
                                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            onNavigateToTeacherInfo()
                                        }
                                    )
                                }
                                if (!displayedUser.isTeacher) {
                                    DropdownMenuItem(
                                        text = { Text("Soru Takibi") },
                                        leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            onNavigateToStudyLog()
                                        }
                                    )
                                }
                                if (isAdmin) {
                                    DropdownMenuItem(
                                        text = { Text("Yönetici: Öğretmen Onayları") },
                                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = PrimaryPurple) },
                                        onClick = {
                                            showMenu = false
                                            onNavigateToAdmin()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Çıkış yap") },
                                    leadingIcon = { Icon(Icons.Default.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        onLogout()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Gizlilik ve İzinler") },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null) },
                                    trailingIcon = { Icon(Icons.Default.ArrowRight, contentDescription = null) },
                                    onClick = {
                                        showPrivacySubmenu = !showPrivacySubmenu
                                    }
                                )
                                if (showPrivacySubmenu) {
                                    DropdownMenuItem(
                                        text = { Text("Engellenen Kullanıcılar") },
                                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showPrivacySubmenu = false
                                            onNavigateToBlockedUsers()
                                        },
                                        modifier = Modifier.padding(start = 16.dp)
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Hesabı Sil", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showMenu = false
                                            showPrivacySubmenu = false
                                            showDeleteConfirmation = true
                                        },
                                        modifier = Modifier.padding(start = 16.dp)
                                    )
                                }
                            }
                        }
                    } else if (currentUserId.isNotEmpty()) {
                        // Other user's profile - 3-line hamburger menu
                        Box {
                            IconButton(onClick = { showOtherUserMenu = true }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menü")
                            }
                            DropdownMenu(
                                expanded = showOtherUserMenu,
                                onDismissRequest = { showOtherUserMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Kullanıcıyı Bildir") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOtherUserMenu = false
                                        onNavigateToReportUser(displayedUser.uid, displayedUser.displayName)
                                    }
                                )
                                if (isTargetBlocked) {
                                    DropdownMenuItem(
                                        text = { Text("Engeli Kaldır") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showOtherUserMenu = false
                                            scope.launch {
                                                authRepository.unblockUser(currentUserId, displayedUser.uid).onSuccess {
                                                    currentUserBlockedList = currentUserBlockedList - displayedUser.uid
                                                    android.widget.Toast.makeText(context, "Kullanıcının engeli kaldırıldı", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Kullanıcıyı Engelle", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showOtherUserMenu = false
                                            showBlockConfirmationDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (isOwnProfile) {
                CotxBottomBar(
                    currentTab = CotxBottomTab.PROFILE,
                    unreadNotificationCount = unreadNotificationCount,
                    unreadMessageCount = unreadMessageCount,
                    onTabSelected = { tab ->
                        when (tab) {
                            CotxBottomTab.EXPLORE -> onNavigateToExplore()
                            CotxBottomTab.HOME -> onNavigateToHome()
                            CotxBottomTab.MESSAGES -> onNavigateToDMList()
                            CotxBottomTab.NOTIFICATIONS -> onNavigateToNotifications()
                            CotxBottomTab.NOTE -> {} // Not sekmesi alt menüden kendisi açılır
                            CotxBottomTab.PROFILE -> {}
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // 1. Profile Header Box
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (displayedUser.photoUrl.isNotEmpty()) {
                        AsyncImage(
                            model = com.cotx.app.util.ImageModelResolver.resolve(displayedUser.photoUrl),
                            contentDescription = "Profil Fotoğrafı",
                            modifier = Modifier
                                .size(90.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .clip(CircleShape)
                                .background(PrimaryPurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayedUser.displayName.take(1).uppercase().ifEmpty { "Ö" },
                                style = MaterialTheme.typography.headlineLarge.copy(color = Color.White, fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = displayedUser.displayName.ifEmpty { "Öğrenci" },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )

                    if (displayedUser.isTeacher) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = SecondaryOrange.copy(alpha = 0.15f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "👩‍🏫 Öğretmen",
                                    style = MaterialTheme.typography.labelLarge.copy(color = readableText(SecondaryOrange), fontWeight = FontWeight.Bold)
                                )
                                if (displayedUser.teacherVerified) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Onaylı öğretmen",
                                        tint = com.cotx.app.ui.theme.AccentTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (displayedUser.field.isNotEmpty()) {
                        Text(
                            text = displayedUser.field,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (displayedUser.bio.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = displayedUser.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Instagram Style Counters (Sorular | Takipçi | Takip Edilen)
                    Row(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${userQuestions.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(text = "Sorular", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        VerticalDivider(modifier = Modifier.height(24.dp))

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                onNavigateToFollowList(displayedUser.uid, 0)
                            }
                        ) {
                            Text(
                                text = "${displayedUser.followers.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(text = "Takipçi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        VerticalDivider(modifier = Modifier.height(24.dp))

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                onNavigateToFollowList(displayedUser.uid, 1)
                            }
                        ) {
                            Text(
                                text = "${displayedUser.following.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(text = "Takip Edilen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Action buttons for other user's profile
                    if (!isOwnProfile) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(0.95f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isTargetBlocked) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            authRepository.unblockUser(currentUserId, displayedUser.uid).onSuccess {
                                                currentUserBlockedList = currentUserBlockedList - displayedUser.uid
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Engeli Kaldır", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                // Follow / Unfollow Button
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (isFollowingTarget) {
                                                authRepository.unfollowUser(currentUserId, displayedUser.uid).onSuccess {
                                                    currentUserFollowing = currentUserFollowing - displayedUser.uid
                                                    displayedUser = displayedUser.copy(followers = displayedUser.followers - currentUserId)
                                                }
                                            } else {
                                                 authRepository.followUser(
                                                     currentUserId = currentUserId,
                                                     targetUserId = displayedUser.uid,
                                                     currentUserName = myUser.displayName,
                                                     currentUserPhotoUrl = myUser.photoUrl
                                                 ).onSuccess {
                                                    currentUserFollowing = currentUserFollowing + displayedUser.uid
                                                    displayedUser = displayedUser.copy(followers = displayedUser.followers + currentUserId)
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isFollowingTarget) MaterialTheme.colorScheme.surfaceVariant else PrimaryPurple
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (isFollowingTarget) "Takipte" else "+ Takip Et",
                                        color = if (isFollowingTarget) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // Message Button
                                OutlinedButton(
                                    onClick = { onNavigateToDM(displayedUser.uid, displayedUser.displayName) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp), tint = SecondaryOrange)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Mesaj", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2a. Öğretmen bilgileri (mezuniyet, sınavlar, branşlar)
            if (displayedUser.isTeacher) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SecondaryOrange.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.School, contentDescription = null, tint = SecondaryOrange)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Öğretmen Bilgileri",
                                    style = MaterialTheme.typography.titleSmall.copy(color = readableText(SecondaryOrange), fontWeight = FontWeight.Bold)
                                )
                            }
                            val graduation = listOf(displayedUser.teacherUniversity, displayedUser.teacherDepartment)
                                .filter { it.isNotEmpty() }.joinToString(" - ")
                            if (graduation.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "🎓 $graduation",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (displayedUser.teacherExamTypes.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Sınavlar: " + displayedUser.teacherExamTypes.joinToString(", ") {
                                        com.cotx.app.util.ExamSubjectHelper.displayName(it)
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (displayedUser.teacherSubjects.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Branşlar: " + displayedUser.teacherSubjects.joinToString(", "),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // 2c. Herkese açık ders takvimi (v2 Aşama 5): yalnızca dolu saatler
            if (displayedUser.isTeacher && displayedUser.teacherVerified && displayedUser.publicSchedule) {
                item(key = "public_schedule_${displayedUser.uid}") {
                    com.cotx.app.ui.screens.schedule.PublicScheduleCard(teacherId = displayedUser.uid)
                }
            }

            // 2b. Öğretmen önyazısı ve sosyal medya bağlantıları
            if (displayedUser.isTeacher && (displayedUser.teacherAbout.isNotEmpty() || displayedUser.socialLinks.isNotEmpty())) {
                item {
                    TeacherAboutCard(
                        about = displayedUser.teacherAbout,
                        socialLinks = displayedUser.socialLinks
                    )
                }
            }

            // 2a. Soru çözüm takibi girişi (yalnızca öğrencinin kendi profilinde)
            if (isOwnProfile && !displayedUser.isTeacher) {
                item(key = "study_log_entry") {
                    Card(
                        onClick = onNavigateToStudyLog,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = appCardColors(),
                        border = appCardBorder()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EditNote, contentDescription = null, tint = PrimaryPurple)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Soru Takibi", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    "Çözdüğün soruları kaydet, günlük ve haftalık toplamlarını gör",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // 2. Target Box
            if (!displayedUser.isTeacher && (displayedUser.targetUniversity.isNotEmpty() || displayedUser.targetMajor.isNotEmpty())) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PrimaryPurple.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, contentDescription = "Hedef", tint = SecondaryOrange)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (displayedUser.examType) {
                                        "LGS" -> "Hedef Lise"
                                        "KPSS" -> "KPSS Hedefi"
                                        else -> "Sınav / Üniversite Hedefi"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(color = readableText(SecondaryOrange), fontWeight = FontWeight.Bold)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = listOf(displayedUser.targetUniversity, displayedUser.targetMajor).filter { it.isNotEmpty() }.joinToString(" - "),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // 3. Visible Badges Section
            val badgesToShow = if (displayedUser.visibleBadges != null) {
                displayedUser.visibleBadges!!
            } else {
                displayedUser.badges
            }
            if (badgesToShow.isNotEmpty()) {
                item {
                    Column {
                        Text("Rozetler", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(badgesToShow) { badgeName ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = SecondaryOrange.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = badgeName,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium.copy(color = readableText(SecondaryOrange), fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Posted Questions Section
            item {
                Text(
                    text = if (isOwnProfile) "Paylaştığım Sorular (${userQuestions.size})" else "${displayedUser.displayName} Tarafından Paylaşılan Sorular (${userQuestions.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (isLoadingQuestions) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryPurple)
                    }
                }
            } else if (userQuestions.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Henüz paylaşılan soru bulunmuyor.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(userQuestions) { question ->
                    QuestionCard(
                        question = question,
                        currentUserId = currentUserId,
                        isFollowingAuthor = currentUserFollowing.contains(question.authorId),
                        onCardClick = { onNavigateToQuestionDetail(question.id) },
                        onLikeClick = {
                            val isCurrentlyLiked = question.likedBy.contains(currentUserId)
                            val newLikedBy = if (isCurrentlyLiked) question.likedBy - currentUserId else question.likedBy + currentUserId
                            userQuestions = userQuestions.map { q ->
                                if (q.id == question.id) q.copy(likedBy = newLikedBy, likeCount = newLikedBy.size) else q
                            }
                            scope.launch {
                                questionRepository.toggleLikeQuestion(
                                    questionId = question.id,
                                    userId = currentUserId,
                                    userName = myUser.displayName,
                                    userPhotoUrl = myUser.photoUrl,
                                    isLiked = isCurrentlyLiked
                                )
                                questionRepository.getUserQuestions(effectiveTargetUserId).onSuccess { userQuestions = it }
                            }
                        },
                        onFollowToggleClick = {
                            scope.launch {
                                if (currentUserFollowing.contains(question.authorId)) {
                                    authRepository.unfollowUser(currentUserId, question.authorId).onSuccess {
                                        currentUserFollowing = currentUserFollowing - question.authorId
                                    }
                                } else {
                                     authRepository.followUser(
                                         currentUserId = currentUserId,
                                         targetUserId = question.authorId,
                                         currentUserName = myUser.displayName,
                                         currentUserPhotoUrl = myUser.photoUrl
                                     ).onSuccess {
                                        currentUserFollowing = currentUserFollowing + question.authorId
                                    }
                                }
                            }
                        },
                        onDeleteQuestionClick = if (question.authorId == currentUserId) {
                            {
                                scope.launch {
                                    questionRepository.deleteQuestion(question.id, currentUserId).onSuccess {
                                        questionRepository.getUserQuestions(effectiveTargetUserId).onSuccess { userQuestions = it }
                                    }
                                }
                            }
                        } else null,
                        onLikesListClick = {
                            onNavigateToLikedUsers(question.id)
                        }
                    )
                }
            }
        }
    }


    // Delete Account Confirmation Dialog
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Hesabı Sil", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
            text = { Text("Hesabınızı silmek istediğinize emin misiniz? Bu işlem geri alınamaz.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmation = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Evet, Sil", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text("Vazgeç")
                }
            }
        )
    }

    // Block User Confirmation Dialog
    if (showBlockConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmationDialog = false },
            title = { Text("Kullanıcıyı Engelle", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
            text = { Text("${displayedUser.displayName.ifEmpty { "Bu kullanıcıyı" }} engellemek istediğinize emin misiniz? Engellediğinizde birbirinizin paylaşımlarını ve mesajlarını göremezsiniz.") },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirmationDialog = false
                        scope.launch {
                            authRepository.blockUser(currentUserId, displayedUser.uid).onSuccess {
                                currentUserBlockedList = currentUserBlockedList + displayedUser.uid
                                currentUserFollowing = currentUserFollowing - displayedUser.uid
                                displayedUser = displayedUser.copy(
                                    followers = displayedUser.followers - currentUserId,
                                    following = displayedUser.following - currentUserId
                                )
                                android.widget.Toast.makeText(context, "Kullanıcı engellendi", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Evet, Engelle", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmationDialog = false }) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherAboutCard(about: String, socialLinks: Map<String, String>) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (about.isNotEmpty()) {
                Text(
                    text = "Hakkımda",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = about, style = MaterialTheme.typography.bodyMedium)
            }
            // Yalnızca tanınan platformlar ve doğrulanmış https bağlantıları gösterilir
            val links = com.cotx.app.util.SocialLinks.Platform.values().mapNotNull { platform ->
                val url = socialLinks[platform.key]
                if (url != null && url.startsWith("https://")) platform to url else null
            }
            if (links.isNotEmpty()) {
                if (about.isNotEmpty()) Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    links.forEach { (platform, url) ->
                        AssistChip(
                            onClick = { runCatching { uriHandler.openUri(url) } },
                            label = {
                                Text(
                                    "${platform.label} ${com.cotx.app.util.SocialLinks.displayHandle(url)}",
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryPurple)
                            }
                        )
                    }
                }
            }
        }
    }
}
