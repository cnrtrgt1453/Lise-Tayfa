package com.cotx.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.cotx.app.data.model.User
import com.cotx.app.domain.model.UserSummary
import com.cotx.app.ui.screens.auth.LoginScreen
import com.cotx.app.ui.screens.auth.RegisterScreen
import com.cotx.app.ui.screens.chat.DirectMessageScreen
import com.cotx.app.ui.screens.chat.MessagesMainScreen
import com.cotx.app.ui.screens.feed.FeedScreen
import com.cotx.app.ui.screens.notification.NotificationScreen
import com.cotx.app.ui.screens.profile.BlockedUsersScreen
import com.cotx.app.ui.screens.profile.EditProfileScreen
import com.cotx.app.ui.screens.profile.FollowListScreen
import com.cotx.app.ui.screens.profile.ProfileScreen
import com.cotx.app.ui.screens.question.AddQuestionScreen
import com.cotx.app.ui.screens.question.LikedUsersScreen
import com.cotx.app.ui.screens.question.QuestionDetailScreen
import com.cotx.app.ui.screens.report.ReportUserScreen
import com.cotx.app.ui.screens.role.RoleSelectionScreen
import com.cotx.app.ui.screens.admin.AdminTeachersScreen
import com.cotx.app.data.repository.AdminRepository
import com.cotx.app.ui.screens.teacher.TeacherPanelScreen
import com.cotx.app.ui.screens.teacher.TeacherExploreScreen
import com.cotx.app.ui.screens.lesson.LessonRequestDetailScreen
import com.cotx.app.ui.screens.lesson.LessonRequestFormScreen
import com.cotx.app.ui.screens.lesson.ListingDetailScreen
import com.cotx.app.ui.screens.lesson.ListingFormScreen
import com.cotx.app.ui.screens.lesson.TeacherListingsScreen
import com.cotx.app.ui.screens.lesson.MyLessonsScreen
import com.cotx.app.ui.screens.lesson.ScheduleLessonScreen
import kotlinx.coroutines.flow.map
import com.cotx.app.ui.screens.lesson.TeacherRequestsScreen
import com.cotx.app.ui.screens.teacher.TeacherProfileFormScreen
import com.cotx.app.ui.screens.teacher.TeacherVerificationGateScreen
import com.cotx.app.ui.components.CotxBottomTab
import androidx.navigation.compose.currentBackStackEntryAsState
import com.cotx.app.ui.components.LocalTeacherNav
import com.cotx.app.ui.components.TeacherNavState
import com.cotx.app.viewmodel.AddQuestionViewModel
import com.cotx.app.viewmodel.AuthViewModel
import com.cotx.app.viewmodel.ChatViewModel
import com.cotx.app.viewmodel.FeedTab
import com.cotx.app.viewmodel.FeedViewModel
import com.cotx.app.viewmodel.NotificationViewModel

@Composable
fun CotxNavGraph(
    navController: NavHostController,
    initialQuestionId: String? = null,
    // Ders hatırlatıcısı bildirimine dokunulunca artar → Derslerim açılır
    openLessonsRequest: Int = 0,
    authViewModel: AuthViewModel = viewModel(),
    feedViewModel: FeedViewModel = viewModel(),
    addQuestionViewModel: AddQuestionViewModel = viewModel(),
    notificationViewModel: NotificationViewModel = viewModel(),
    chatViewModel: ChatViewModel = viewModel()
) {
    val currentUser by authViewModel.currentUser.collectAsState()
    val unreadNotificationCount by notificationViewModel.unreadCount.collectAsState()
    val unreadMessageCount by chatViewModel.unreadMessageCount.collectAsState()
    // Öğrencinin bekleyen ders davetleri: uygulama içi canlı dinleyici (Cloud Functions yok)
    // Kullanıcının dersleri, uygulama içi canlı dinleyiciyle (Cloud Functions yok):
    // öğrencide bekleyen davet rozeti, iki tarafta da 15 dk önce ders hatırlatıcısı
    val myLessons by androidx.compose.runtime.remember(currentUser?.uid, currentUser?.role, currentUser?.teacherVerified) {
        val u = currentUser
        val canHaveLessons = u != null && u.uid.isNotEmpty() && (!u.isTeacher || u.teacherVerified)
        if (!canHaveLessons) kotlinx.coroutines.flow.flowOf<List<com.cotx.app.data.model.Lesson>?>(null)
        else com.cotx.app.data.repository.ScheduleRepository().listenLessons(u!!).map<List<com.cotx.app.data.model.Lesson>, List<com.cotx.app.data.model.Lesson>?> { it }
    }.collectAsState(initial = null)
    val pendingLessonInvites = if (currentUser?.isTeacher == true) 0
        else myLessons.orEmpty().count { it.status == com.cotx.app.data.model.LessonConstants.LESSON_INVITED }
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(myLessons) {
        val list = myLessons
        val uid = currentUser?.uid
        if (list != null && !uid.isNullOrEmpty()) com.cotx.app.reminder.LessonReminders.sync(context, uid, list)
    }
    // Ders hatırlatıcısına dokunulduysa, ana ekran (Panel/akış) kurulduktan sonra bir kez Derslerim'i aç
    var handledOpenLessons by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(currentUser?.uid) {
        val uid = currentUser?.uid ?: ""
        if (uid.isNotEmpty()) {
            chatViewModel.initListeners(uid)
            notificationViewModel.initRealtimeListener(uid, context)
        }
    }

    androidx.compose.runtime.LaunchedEffect(currentUser, initialQuestionId) {
        if (currentUser != null && !initialQuestionId.isNullOrEmpty()) {
            navController.navigate(Screen.QuestionDetail.createRoute(initialQuestionId))
        }
    }

    // Girişten sonra gidilecek ana ekran: rol seçilmediyse seçim ekranı, öğretmense Panel, öğrenciyse akış
    fun homeRouteFor(user: User?): String = when {
        user == null -> Screen.Login.route
        user.role.isEmpty() -> Screen.RoleSelection.route
        user.isTeacher -> Screen.TeacherPanel.route
        else -> Screen.Feed.route
    }

    fun navigateHomeClearingStack() {
        navController.navigate(homeRouteFor(authViewModel.currentUser.value)) {
            popUpTo(0) { inclusive = true }
        }
    }

    // Rolü olmayan (yeni veya eski sürümden gelen) kullanıcıyı bir kez rol seçimine yönlendir
    androidx.compose.runtime.LaunchedEffect(currentUser?.uid, currentUser?.role) {
        val user = currentUser ?: return@LaunchedEffect
        if (user.role.isEmpty()) {
            val route = navController.currentDestination?.route
            if (route != Screen.RoleSelection.route && route != Screen.TeacherOnboarding.route) {
                navController.navigate(Screen.RoleSelection.route) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    val startDestination = homeRouteFor(currentUser)

    // Yönetici mi? (admins/{uid} belgesi Console'dan elle oluşturulur). Yalnızca menü girişini gösterir;
    // asıl yetki kontrolü firestore.rules'ta.
    val isAdmin by androidx.compose.runtime.produceState(initialValue = false, currentUser?.uid) {
        value = AdminRepository().isAdmin(currentUser?.uid.orEmpty())
    }

    val isTeacher = currentUser?.isTeacher == true
    val isStudent = currentUser?.let { it.role.isNotEmpty() && !it.isTeacher } == true
    val teacherNavState = androidx.compose.runtime.remember(isTeacher, isStudent, pendingLessonInvites) {
        TeacherNavState(
            isTeacher = isTeacher,
            onOpenPanel = {
                navController.navigate(Screen.TeacherPanel.route) {
                    popUpTo(Screen.TeacherPanel.route) { inclusive = true }
                    launchSingleTop = true
                }
            },
            showNote = isStudent,
            onOpenNote = {
                navController.navigate(Screen.StudentNote.route) {
                    popUpTo(Screen.StudentNote.route) { inclusive = true }
                    launchSingleTop = true
                }
            },
            noteBadgeCount = pendingLessonInvites
        )
    }

    // Onaylanmamış öğretmen: öğretmen ekranlarının (akış, sorular, mesajlar, Panel) üzerine onay ekranı çizilir.
    // Profil, bildirimler ve ayarlar açık kalır. Bu kısıtlama arayüz düzeyindedir; özel ders talepleri gibi
    // yalnızca onaylı öğretmenlere açık veriler ayrıca firestore.rules ile korunur.
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    androidx.compose.runtime.LaunchedEffect(openLessonsRequest, currentBackStackEntry?.destination?.route, currentUser?.uid) {
        val user = currentUser ?: return@LaunchedEffect
        if (openLessonsRequest <= handledOpenLessons) return@LaunchedEffect
        // Açılışta giriş ekranı ana ekrana yönlendirip yığını sıfırlıyor; rota yerleşene kadar bekle
        // (rota değişirse bu efekt iptal olup yeniden başlar)
        kotlinx.coroutines.delay(800)
        if (currentBackStackEntry?.destination?.route == homeRouteFor(user)) {
            handledOpenLessons = openLessonsRequest
            navController.navigate(Screen.MyLessons.route)
        }
    }
    val gateTab: CotxBottomTab? = when (currentBackStackEntry?.destination?.route) {
        Screen.TeacherPanel.route, Screen.TeacherRequests.route, Screen.TeacherListings.route,
        Screen.ListingForm.route, Screen.MyLessons.route, Screen.ScheduleLesson.route,
        Screen.TeacherStudents.route, Screen.WeeklyCalendar.route, Screen.Earnings.route -> CotxBottomTab.HOME
        Screen.Feed.route, Screen.AddQuestion.route, Screen.QuestionDetail.route,
        Screen.LikedUsers.route, Screen.FollowList.route -> CotxBottomTab.EXPLORE
        Screen.Messages.route, Screen.DirectMessage.route -> CotxBottomTab.MESSAGES
        else -> null
    }
    val showTeacherGate = currentUser?.let { it.isTeacher && !it.teacherVerified } == true && gateTab != null

    // Yığının en altındaki ekranda (Panel, Keşfet vb.) geri tuşu uygulamayı hemen kapatmasın:
    // ilk basışta uyarı, 2 saniye içinde ikinci basışta çıkış.
    val backContext = androidx.compose.ui.platform.LocalContext.current
    var lastBackPress by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    BackHandler(enabled = currentBackStackEntry != null && navController.previousBackStackEntry == null) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastBackPress < 2000L) {
            (backContext as? android.app.Activity)?.finish()
        } else {
            lastBackPress = now
            android.widget.Toast.makeText(backContext, "Çıkmak için tekrar geri bas", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalTeacherNav provides teacherNavState) {
    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
    // Klavye açılınca içerik klavyenin üstünde kalacak kadar kısalır (manifestte adjustResize);
    // böylece mesaj kutusu gibi alttaki alanlar klavyenin hemen üstünde durur, ekran yukarı kaymaz.
    androidx.compose.foundation.layout.Column(modifier = androidx.compose.ui.Modifier.fillMaxSize().imePadding()) {
    // E-postasını doğrulamamış kullanıcıya üstte uyarı bandı (giriş yapılmışsa)
    com.cotx.app.ui.components.EmailVerificationBanner(userId = currentUser?.uid.orEmpty())
    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.weight(1f)) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Login.route) {
            LoginScreen(
                viewModel = authViewModel,
                onLoginSuccess = { navigateHomeClearingStack() },
                onNavigateToRegister = {
                    navController.navigate(Screen.Register.route)
                }
            )
        }

        composable(Screen.Register.route) {
            RegisterScreen(
                viewModel = authViewModel,
                onRegisterSuccess = { navigateHomeClearingStack() },
                onNavigateToLogin = {
                    navController.navigate(Screen.Login.route)
                }
            )
        }

        composable(Screen.Feed.route) {
            val user = currentUser ?: User(displayName = "Öğrenci")
            androidx.compose.runtime.LaunchedEffect(user.uid) {
                if (user.uid.isNotEmpty()) {
                    notificationViewModel.loadNotifications(user.uid)
                }
            }
            // Öğretmenlerde "Anasayfa" (takip edilenler) yerine Panel var; akış her zaman Keşfet'te açılır
            androidx.compose.runtime.LaunchedEffect(user.isTeacher) {
                if (user.isTeacher) feedViewModel.selectTab(FeedTab.EXPLORE)
            }

            FeedScreen(
                viewModel = feedViewModel,
                currentUser = UserSummary(id = user.uid, displayName = user.displayName, avatarUrl = user.photoUrl),
                examType = user.examType,
                myFollowingUserIds = user.following,
                myBlockedUserIds = user.blockedUsers,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onExamSelected = { selectedExam ->
                    authViewModel.updateExamType(selectedExam)
                },
                onNavigateToAddQuestion = { navController.navigate(Screen.AddQuestion.route) },
                onNavigateToQuestionDetail = { questionId ->
                    navController.navigate(Screen.QuestionDetail.createRoute(questionId))
                },
                onNavigateToProfile = { targetUserId ->
                    navController.navigate(Screen.Profile.createRoute(targetUserId))
                },
                onNavigateToNotifications = {
                    if (user.uid.isNotEmpty()) notificationViewModel.markAllAsRead(user.uid)
                    navController.navigate(Screen.Notifications.route)
                },
                onNavigateToDMList = {
                    if (user.uid.isNotEmpty()) chatViewModel.markAllConversationsAsRead(user.uid)
                    navController.navigate(Screen.Messages.route)
                },
                onNavigateToLikedUsers = { questionId ->
                    navController.navigate(Screen.LikedUsers.createRoute(questionId))
                },
                onNavigateToTeacherExplore = if (user.isTeacher) null else {
                    { navController.navigate(Screen.TeacherExplore.route) }
                },
                pendingLessonInvites = pendingLessonInvites
            )
        }

        composable(Screen.TeacherExplore.route) {
            TeacherExploreScreen(
                viewer = currentUser,
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onOpenListing = { navController.navigate(Screen.ListingDetail.createRoute(it)) },
                onOpenRequest = { navController.navigate(Screen.LessonRequestDetail.createRoute(it)) },
                onCreateRequest = { navController.navigate(Screen.LessonRequestForm.route) },
                onNavigateBack = { navController.popBackStack() },
                pendingLessonInvites = pendingLessonInvites,
                onOpenMyLessons = { navController.navigate(Screen.MyLessons.route) }
            )
        }

        // ---------- Ders programı (v2 Aşama 4) ----------
        composable(Screen.MyLessons.route) {
            val user = currentUser ?: return@composable
            MyLessonsScreen(
                viewer = user,
                onScheduleLesson = if (user.isTeacher && user.teacherVerified) {
                    { navController.navigate(Screen.ScheduleLesson.createRoute()) }
                } else null,
                onReschedule = { navController.navigate(Screen.ScheduleLesson.createRoute(lessonId = it)) },
                onNavigateToProfile = { navController.navigate(Screen.Profile.createRoute(it)) },
                onNavigateToDM = { id, name -> navController.navigate(Screen.DirectMessage.createRoute(id, name)) },
                onNavigateBack = { navController.popBackStack() },
                onOpenCalendar = { navController.navigate(Screen.WeeklyCalendar.route) }
            )
        }

        // ---------- Öğretmen paneli: program ve kazanç (v2 Aşama 5) ----------
        composable(Screen.TeacherStudents.route) {
            val user = currentUser ?: return@composable
            com.cotx.app.ui.screens.schedule.TeacherStudentsScreen(
                teacher = user,
                onNavigateToProfile = { navController.navigate(Screen.Profile.createRoute(it)) },
                onNavigateToDM = { id, name -> navController.navigate(Screen.DirectMessage.createRoute(id, name)) },
                onScheduleLesson = { navController.navigate(Screen.ScheduleLesson.createRoute(studentId = it)) },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(Screen.WeeklyCalendar.route) {
            val user = currentUser ?: return@composable
            com.cotx.app.ui.screens.schedule.WeeklyCalendarScreen(
                viewer = user,
                onOpenLessons = {
                    if (!navController.popBackStack(Screen.MyLessons.route, inclusive = false)) {
                        navController.navigate(Screen.MyLessons.route)
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(Screen.StudentNote.route) {
            val user = currentUser ?: return@composable
            com.cotx.app.ui.screens.study.StudentNoteScreen(
                user = user,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onTabSelected = { tab ->
                    fun openFeed(feedTab: FeedTab) {
                        feedViewModel.selectTab(feedTab)
                        if (!navController.popBackStack(Screen.Feed.route, inclusive = false)) {
                            navController.navigate(Screen.Feed.route) { launchSingleTop = true }
                        }
                    }
                    when (tab) {
                        CotxBottomTab.HOME -> openFeed(FeedTab.FOLLOWING)
                        CotxBottomTab.EXPLORE -> openFeed(FeedTab.EXPLORE)
                        CotxBottomTab.NOTE -> {}
                        CotxBottomTab.MESSAGES -> {
                            if (user.uid.isNotEmpty()) chatViewModel.markAllConversationsAsRead(user.uid)
                            navController.navigate(Screen.Messages.route)
                        }
                        CotxBottomTab.NOTIFICATIONS -> {
                            if (user.uid.isNotEmpty()) notificationViewModel.markAllAsRead(user.uid)
                            navController.navigate(Screen.Notifications.route)
                        }
                        CotxBottomTab.PROFILE -> navController.navigate(Screen.Profile.createRoute(null))
                    }
                },
                onOpenMyLessons = { navController.navigate(Screen.MyLessons.route) },
                onOpenCalendar = { navController.navigate(Screen.WeeklyCalendar.route) },
                onOpenStudyLog = { navController.navigate(Screen.StudyLog.route) },
                onFindTeacher = { navController.navigate(Screen.TeacherExplore.route) },
                onCreateRequest = { navController.navigate(Screen.LessonRequestForm.route) }
            )
        }

        composable(Screen.StudyLog.route) {
            val user = currentUser ?: return@composable
            com.cotx.app.ui.screens.study.StudyLogScreen(
                student = user,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Earnings.route) {
            val user = currentUser ?: return@composable
            com.cotx.app.ui.screens.schedule.EarningsScreen(
                teacher = user,
                onOpenLessons = { navController.navigate(Screen.MyLessons.route) },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ScheduleLesson.route,
            arguments = listOf(
                navArgument("studentId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("lessonId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val user = currentUser ?: return@composable
            ScheduleLessonScreen(
                teacher = user,
                presetStudentId = backStackEntry.arguments?.getString("studentId"),
                lessonId = backStackEntry.arguments?.getString("lessonId"),
                onDone = {
                    // Derslerim'e dön; sohbetten gelindiyse Derslerim'i aç
                    if (!navController.popBackStack(Screen.MyLessons.route, inclusive = false)) {
                        navController.navigate(Screen.MyLessons.route) {
                            popUpTo(Screen.ScheduleLesson.route) { inclusive = true }
                        }
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ---------- Özel ders (v2 Aşama 3) ----------
        composable(Screen.LessonRequestForm.route) {
            val user = currentUser ?: return@composable
            LessonRequestFormScreen(
                student = user,
                onCreated = { requestId ->
                    navController.navigate(Screen.LessonRequestDetail.createRoute(requestId)) {
                        popUpTo(Screen.LessonRequestForm.route) { inclusive = true }
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.LessonRequestDetail.route,
            arguments = listOf(navArgument("requestId") { type = NavType.StringType })
        ) { backStackEntry ->
            val user = currentUser ?: return@composable
            val requestId = backStackEntry.arguments?.getString("requestId").orEmpty()
            LessonRequestDetailScreen(
                requestId = requestId,
                viewer = user,
                onNavigateToProfile = { navController.navigate(Screen.Profile.createRoute(it)) },
                onNavigateToDM = { id, name -> navController.navigate(Screen.DirectMessage.createRoute(id, name)) },
                onNavigateBack = { navController.popBackStack() },
                onScheduleLesson = { navController.navigate(Screen.ScheduleLesson.createRoute(studentId = it)) }
            )
        }

        composable(Screen.TeacherRequests.route) {
            val user = currentUser ?: return@composable
            TeacherRequestsScreen(
                teacher = user,
                onOpenRequest = { navController.navigate(Screen.LessonRequestDetail.createRoute(it)) },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.TeacherListings.route) {
            val user = currentUser ?: return@composable
            TeacherListingsScreen(
                teacher = user,
                onOpenListing = { navController.navigate(Screen.ListingDetail.createRoute(it)) },
                onCreateListing = { navController.navigate(Screen.ListingForm.createRoute()) },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ListingForm.route,
            arguments = listOf(navArgument("listingId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { backStackEntry ->
            val user = currentUser ?: return@composable
            val listingId = backStackEntry.arguments?.getString("listingId")
            ListingFormScreen(
                teacher = user,
                listingId = listingId,
                onSaved = { savedId ->
                    navController.popBackStack()
                    if (listingId.isNullOrEmpty()) navController.navigate(Screen.ListingDetail.createRoute(savedId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ListingDetail.route,
            arguments = listOf(navArgument("listingId") { type = NavType.StringType })
        ) { backStackEntry ->
            val user = currentUser ?: return@composable
            val listingId = backStackEntry.arguments?.getString("listingId").orEmpty()
            ListingDetailScreen(
                listingId = listingId,
                viewer = user,
                onNavigateToProfile = { navController.navigate(Screen.Profile.createRoute(it)) },
                onNavigateToDM = { id, name -> navController.navigate(Screen.DirectMessage.createRoute(id, name)) },
                onEdit = { navController.navigate(Screen.ListingForm.createRoute(it)) },
                onNavigateBack = { navController.popBackStack() },
                onScheduleLesson = { navController.navigate(Screen.ScheduleLesson.createRoute(studentId = it)) }
            )
        }

        composable(Screen.AddQuestion.route) {
            val user = currentUser ?: User(displayName = "Öğrenci")
            AddQuestionScreen(
                viewModel = addQuestionViewModel,
                currentUser = UserSummary(id = user.uid, displayName = user.displayName, avatarUrl = user.photoUrl),
                examType = user.examType,
                isTeacher = user.isTeacher,
                onNavigateBack = { navController.popBackStack() },
                onQuestionUploaded = {
                    feedViewModel.loadFeed()
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Screen.QuestionDetail.route,
            arguments = listOf(navArgument("questionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val questionId = backStackEntry.arguments?.getString("questionId") ?: ""
            val user = currentUser ?: User(displayName = "Öğrenci")
            QuestionDetailScreen(
                questionId = questionId,
                currentUser = UserSummary(id = user.uid, displayName = user.displayName, avatarUrl = user.photoUrl),
                followingUserIds = user.following,
                isAdmin = isAdmin,
                onNavigateToProfile = { targetUserId ->
                    navController.navigate(Screen.Profile.createRoute(targetUserId))
                },
                onNavigateToExplore = {
                    feedViewModel.selectTab(FeedTab.EXPLORE)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToLikedUsers = { qId ->
                    navController.navigate(Screen.LikedUsers.createRoute(qId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.DirectMessage.route,
            arguments = listOf(
                navArgument("receiverId") { type = NavType.StringType },
                navArgument("receiverName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val receiverId = backStackEntry.arguments?.getString("receiverId") ?: ""
            val receiverName = backStackEntry.arguments?.getString("receiverName") ?: "Öğrenci"
            val user = currentUser ?: User(displayName = "Öğrenci")
            DirectMessageScreen(
                receiverId = receiverId,
                receiverName = receiverName,
                currentUser = UserSummary(id = user.uid, displayName = user.displayName, avatarUrl = user.photoUrl),
                isBlockedByMe = user.blockedUsers.contains(receiverId),
                isTeacher = user.isTeacher,
                onNavigateToReportUser = { targetId, name ->
                    navController.navigate(Screen.ReportUser.createRoute(targetId, name))
                },
                onScheduleLesson = if (user.isTeacher && user.teacherVerified) {
                    { studentId -> navController.navigate(Screen.ScheduleLesson.createRoute(studentId = studentId)) }
                } else null,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Messages.route) {
            val user = currentUser ?: User(displayName = "Öğrenci")
            MessagesMainScreen(
                viewModel = chatViewModel,
                currentUser = UserSummary(id = user.uid, displayName = user.displayName, avatarUrl = user.photoUrl),
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onNavigateToPrivateDM = { receiverId, receiverName ->
                    navController.navigate(Screen.DirectMessage.createRoute(receiverId, receiverName))
                },
                onNavigateToExplore = {
                    feedViewModel.selectTab(FeedTab.EXPLORE)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    feedViewModel.selectTab(FeedTab.FOLLOWING)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToNotifications = {
                    if (user.uid.isNotEmpty()) notificationViewModel.markAllAsRead(user.uid)
                    navController.navigate(Screen.Notifications.route)
                },
                onNavigateToProfile = { targetUserId ->
                    navController.navigate(Screen.Profile.createRoute(targetUserId))
                }
            )
        }

        composable(
            route = Screen.Profile.route,
            arguments = listOf(navArgument("userId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { backStackEntry ->
            val targetUserId = backStackEntry.arguments?.getString("userId")
            val myUserId = currentUser?.uid ?: ""

            ProfileScreen(
                currentUserId = myUserId,
                targetUserId = targetUserId,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onNavigateToEditProfile = {
                    navController.navigate(Screen.EditProfile.route)
                },
                onNavigateToExplore = {
                    feedViewModel.selectTab(FeedTab.EXPLORE)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    feedViewModel.selectTab(FeedTab.FOLLOWING)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateToDM = { receiverId, receiverName ->
                    navController.navigate(Screen.DirectMessage.createRoute(receiverId, receiverName))
                },
                onNavigateToDMList = {
                    if (myUserId.isNotEmpty()) chatViewModel.markAllConversationsAsRead(myUserId)
                    navController.navigate(Screen.Messages.route)
                },
                onNavigateToNotifications = {
                    if (myUserId.isNotEmpty()) notificationViewModel.markAllAsRead(myUserId)
                    navController.navigate(Screen.Notifications.route)
                },
                onNavigateToQuestionDetail = { questionId ->
                    navController.navigate(Screen.QuestionDetail.createRoute(questionId))
                },
                onDeleteAccount = {
                    authViewModel.deleteAccount {
                        com.cotx.app.reminder.LessonReminders.clear(context)
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onLogout = {
                    com.cotx.app.reminder.LessonReminders.clear(context)
                    authViewModel.logout()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToReportUser = { targetId, name ->
                    navController.navigate(Screen.ReportUser.createRoute(targetId, name))
                },
                onNavigateToFollowList = { uid, initialTab ->
                    navController.navigate(Screen.FollowList.createRoute(uid, initialTab))
                },
                onNavigateToLikedUsers = { questionId ->
                    navController.navigate(Screen.LikedUsers.createRoute(questionId))
                },
                onNavigateToBlockedUsers = {
                    navController.navigate(Screen.BlockedUsers.route)
                },
                onNavigateToTeacherInfo = {
                    navController.navigate(Screen.TeacherProfileEdit.route)
                },
                onNavigateToStudyLog = {
                    navController.navigate(Screen.StudyLog.route)
                },
                isAdmin = isAdmin,
                onNavigateToAdmin = {
                    navController.navigate(Screen.AdminTeachers.route)
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.EditProfile.route) {
            val myUserId = currentUser?.uid ?: ""
            val context = androidx.compose.ui.platform.LocalContext.current

            EditProfileScreen(
                userId = myUserId,
                onUpdateProfile = { displayName, bio, field, examType, targetSchool, targetDepartment, visibleBadges, newImageUri, onFinished ->
                    authViewModel.updateProfile(
                        context = context,
                        displayName = displayName,
                        bio = bio,
                        field = field,
                        examType = examType,
                        targetUniversity = targetSchool,
                        targetMajor = targetDepartment,
                        visibleBadges = visibleBadges,
                        imageUri = newImageUri,
                        onSuccess = {
                            onFinished()
                            navController.popBackStack()
                        },
                        onError = {
                            onFinished()
                        }
                    )
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Notifications.route) {
            val myUserId = currentUser?.uid ?: ""
            androidx.compose.runtime.LaunchedEffect(myUserId) {
                if (myUserId.isNotEmpty()) {
                    notificationViewModel.markAllAsRead(myUserId)
                }
            }

            NotificationScreen(
                viewModel = notificationViewModel,
                currentUserId = myUserId,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onNavigateToQuestionDetail = { questionId ->
                    navController.navigate(Screen.QuestionDetail.createRoute(questionId))
                },
                onNavigateToExplore = {
                    feedViewModel.selectTab(FeedTab.EXPLORE)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    feedViewModel.selectTab(FeedTab.FOLLOWING)
                    navController.navigate(Screen.Feed.route) {
                        popUpTo(Screen.Feed.route) { inclusive = true }
                    }
                },
                onNavigateToDMList = {
                    if (myUserId.isNotEmpty()) chatViewModel.markAllConversationsAsRead(myUserId)
                    navController.navigate(Screen.Messages.route)
                },
                onNavigateToProfile = { targetUserId ->
                    navController.navigate(Screen.Profile.createRoute(targetUserId))
                },
                onNavigateToLesson = { type, targetId ->
                    val route = when (type) {
                        in com.cotx.app.data.model.LessonConstants.SCHEDULE_NOTIFICATIONS -> Screen.MyLessons.route
                        com.cotx.app.data.model.LessonConstants.NOTIF_OFFER,
                        com.cotx.app.data.model.LessonConstants.NOTIF_OFFER_ACCEPTED -> Screen.LessonRequestDetail.createRoute(targetId)
                        else -> Screen.ListingDetail.createRoute(targetId)
                    }
                    navController.navigate(route)
                },
                onNavigateToTeacherPanel = {
                    if (currentUser?.isTeacher == true) {
                        navController.navigate(Screen.TeacherPanel.route) {
                            popUpTo(Screen.TeacherPanel.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ReportUser.route,
            arguments = listOf(
                navArgument("targetUserId") { type = NavType.StringType },
                navArgument("userName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val targetUserId = backStackEntry.arguments?.getString("targetUserId") ?: ""
            val rawUserName = backStackEntry.arguments?.getString("userName")
            val targetUserName = if (!rawUserName.isNullOrEmpty()) {
                try {
                    java.net.URLDecoder.decode(rawUserName, "UTF-8")
                } catch (_: Exception) {
                    rawUserName
                }
            } else ""
            val myUserId = currentUser?.uid ?: ""

            ReportUserScreen(
                targetUserId = targetUserId,
                targetUserName = targetUserName,
                currentUserId = myUserId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.FollowList.route,
            arguments = listOf(
                navArgument("userId") { type = NavType.StringType },
                navArgument("initialTab") {
                    type = NavType.IntType
                    defaultValue = 0
                }
            )
        ) { backStackEntry ->
            val targetUserId = backStackEntry.arguments?.getString("userId") ?: ""
            val initialTab = backStackEntry.arguments?.getInt("initialTab") ?: 0
            val myUserId = currentUser?.uid ?: ""

            FollowListScreen(
                targetUserId = targetUserId,
                currentUserId = myUserId,
                initialTab = initialTab,
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.LikedUsers.route,
            arguments = listOf(
                navArgument("questionId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val questionId = backStackEntry.arguments?.getString("questionId") ?: ""
            LikedUsersScreen(
                questionId = questionId,
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.RoleSelection.route) {
            RoleSelectionScreen(
                onStudentSelected = { onError ->
                    authViewModel.chooseStudentRole(
                        onSuccess = { navigateHomeClearingStack() },
                        onError = onError
                    )
                },
                onTeacherSelected = {
                    navController.navigate(Screen.TeacherOnboarding.route)
                },
                onLogout = {
                    com.cotx.app.reminder.LessonReminders.clear(context)
                    authViewModel.logout()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.TeacherOnboarding.route) {
            val user = currentUser ?: return@composable
            TeacherProfileFormScreen(
                user = user,
                isOnboarding = true,
                hasExistingDocument = false,
                onSave = { data, onResult ->
                    authViewModel.saveTeacherProfile(
                        context = context,
                        university = data.university,
                        department = data.department,
                        subjects = data.subjects,
                        examTypes = data.examTypes,
                        publicSchedule = data.publicSchedule,
                        documentUri = data.documentUri,
                        displayName = data.displayName,
                        about = data.about,
                        socialLinks = data.socialLinks,
                        photoUri = data.photoUri,
                        onSuccess = {
                            onResult(null)
                            navigateHomeClearingStack()
                        },
                        onError = { message -> onResult(message) }
                    )
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.TeacherProfileEdit.route) {
            val user = currentUser ?: return@composable
            val hasDocument by androidx.compose.runtime.produceState<Boolean?>(initialValue = null, user.uid) {
                value = authViewModel.hasTeacherDocument()
            }
            val loadedHasDocument = hasDocument
            if (loadedHasDocument == null) {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else {
                TeacherProfileFormScreen(
                    user = user,
                    isOnboarding = false,
                    hasExistingDocument = loadedHasDocument,
                    onSave = { data, onResult ->
                        authViewModel.saveTeacherProfile(
                            context = context,
                            university = data.university,
                            department = data.department,
                            subjects = data.subjects,
                            examTypes = data.examTypes,
                            publicSchedule = data.publicSchedule,
                            documentUri = data.documentUri,
                            displayName = data.displayName,
                            about = data.about,
                            socialLinks = data.socialLinks,
                            photoUri = data.photoUri,
                            onSuccess = {
                                onResult(null)
                                navController.popBackStack()
                            },
                            onError = { message -> onResult(message) }
                        )
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }

        composable(Screen.TeacherPanel.route) {
            val user = currentUser ?: return@composable
            var refreshKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val hasDocument by androidx.compose.runtime.produceState<Boolean?>(initialValue = null, user.uid, refreshKey) {
                value = authViewModel.hasTeacherDocument()
            }
            TeacherPanelScreen(
                user = user,
                hasDocument = hasDocument,
                unreadNotificationCount = unreadNotificationCount,
                unreadMessageCount = unreadMessageCount,
                onRefreshStatus = {
                    authViewModel.refreshCurrentUser()
                    refreshKey++
                },
                onEditTeacherInfo = { navController.navigate(Screen.TeacherProfileEdit.route) },
                onNavigateToExplore = {
                    feedViewModel.selectTab(FeedTab.EXPLORE)
                    navController.navigate(Screen.Feed.route)
                },
                onNavigateToDMList = {
                    if (user.uid.isNotEmpty()) chatViewModel.markAllConversationsAsRead(user.uid)
                    navController.navigate(Screen.Messages.route)
                },
                onNavigateToNotifications = {
                    if (user.uid.isNotEmpty()) notificationViewModel.markAllAsRead(user.uid)
                    navController.navigate(Screen.Notifications.route)
                },
                onNavigateToProfile = { navController.navigate(Screen.Profile.createRoute(null)) },
                onOpenLessonRequests = { navController.navigate(Screen.TeacherRequests.route) },
                onOpenMyListings = { navController.navigate(Screen.TeacherListings.route) },
                onOpenMyLessons = { navController.navigate(Screen.MyLessons.route) },
                onOpenStudents = { navController.navigate(Screen.TeacherStudents.route) },
                onOpenCalendar = { navController.navigate(Screen.WeeklyCalendar.route) },
                onOpenEarnings = { navController.navigate(Screen.Earnings.route) },
                onScheduleLesson = { navController.navigate(Screen.ScheduleLesson.createRoute()) }
            )
        }

        composable(Screen.AdminTeachers.route) {
            val user = currentUser ?: return@composable
            AdminTeachersScreen(
                adminUser = user,
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.BlockedUsers.route) {
            val myUserId = currentUser?.uid ?: ""
            BlockedUsersScreen(
                currentUserId = myUserId,
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
    } // Box (weight)
    } // Column

    if (showTeacherGate && gateTab != null) {
        TeacherVerificationGateScreen(
            currentTab = gateTab,
            unreadNotificationCount = unreadNotificationCount,
            unreadMessageCount = unreadMessageCount,
            loadHasDocument = { authViewModel.hasTeacherDocument() },
            onUploadDocument = { uri, onResult ->
                authViewModel.uploadTeacherDocument(
                    context = context,
                    documentUri = uri,
                    onSuccess = { onResult(null) },
                    onError = { message -> onResult(message) }
                )
            },
            onRefreshStatus = { authViewModel.refreshCurrentUser() },
            onTabSelected = { tab ->
                val uid = currentUser?.uid.orEmpty()
                when (tab) {
                    CotxBottomTab.EXPLORE -> {
                        feedViewModel.selectTab(FeedTab.EXPLORE)
                        navController.navigate(Screen.Feed.route) { launchSingleTop = true }
                    }
                    CotxBottomTab.HOME -> {} // Öğretmende Panel; alt menü kendisi yönlendirir
                    CotxBottomTab.MESSAGES -> {
                        if (uid.isNotEmpty()) chatViewModel.markAllConversationsAsRead(uid)
                        navController.navigate(Screen.Messages.route) { launchSingleTop = true }
                    }
                    CotxBottomTab.NOTIFICATIONS -> {
                        if (uid.isNotEmpty()) notificationViewModel.markAllAsRead(uid)
                        navController.navigate(Screen.Notifications.route)
                    }
                    CotxBottomTab.NOTE -> {} // Not sekmesi alt menüden kendisi açılır
                    CotxBottomTab.PROFILE -> navController.navigate(Screen.Profile.createRoute(null))
                }
            }
        )
    }
    } // Box
    }
}
