package com.cotx.app.ui.navigation

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Register : Screen("register")
    object Feed : Screen("feed")
    object AddQuestion : Screen("add_question")
    object QuestionDetail : Screen("question_detail/{questionId}") {
        fun createRoute(questionId: String) = "question_detail/$questionId"
    }
    object DirectMessage : Screen("direct_message/{receiverId}/{receiverName}") {
        fun createRoute(receiverId: String, receiverName: String) = "direct_message/$receiverId/$receiverName"
    }
    object Profile : Screen("profile?userId={userId}") {
        fun createRoute(userId: String? = null) = if (!userId.isNullOrEmpty()) "profile?userId=$userId" else "profile"
    }
    object EditProfile : Screen("edit_profile")
    object Notifications : Screen("notifications")
    object Messages : Screen("messages")
    object ReportUser : Screen("report_user/{targetUserId}?userName={userName}") {
        fun createRoute(targetUserId: String, userName: String = ""): String {
            val encodedName = if (userName.isNotEmpty()) {
                try {
                    java.net.URLEncoder.encode(userName, "UTF-8")
                } catch (_: Exception) {
                    userName
                }
            } else ""
            return "report_user/$targetUserId?userName=$encodedName"
        }
    }
    object FollowList : Screen("follow_list/{userId}?initialTab={initialTab}") {
        fun createRoute(userId: String, initialTab: Int = 0) = "follow_list/$userId?initialTab=$initialTab"
    }
    object LikedUsers : Screen("liked_users/{questionId}") {
        fun createRoute(questionId: String) = "liked_users/$questionId"
    }
    object BlockedUsers : Screen("blocked_users")
    object RoleSelection : Screen("role_selection")
    object TeacherOnboarding : Screen("teacher_onboarding")
    object TeacherProfileEdit : Screen("teacher_profile_edit")
    object TeacherPanel : Screen("teacher_panel")
    object AdminTeachers : Screen("admin_teachers")
    object TeacherExplore : Screen("teacher_explore")
    object LessonRequestForm : Screen("lesson_request_form")
    object LessonRequestDetail : Screen("lesson_request/{requestId}") {
        fun createRoute(requestId: String) = "lesson_request/$requestId"
    }
    object TeacherRequests : Screen("teacher_requests")
    object TeacherListings : Screen("teacher_listings")
    object ListingForm : Screen("listing_form?listingId={listingId}") {
        fun createRoute(listingId: String? = null) = if (listingId.isNullOrEmpty()) "listing_form" else "listing_form?listingId=$listingId"
    }
    object MyLessons : Screen("my_lessons")
    object TeacherStudents : Screen("teacher_students")
    object WeeklyCalendar : Screen("weekly_calendar")
    object Earnings : Screen("earnings")
    object StudyLog : Screen("study_log")
    /** Öğrencinin Not ekranı: özel dersler, takvim ve soru çözüm takibi bir arada */
    object StudentNote : Screen("student_note")
    object ScheduleLesson : Screen("schedule_lesson?studentId={studentId}&lessonId={lessonId}") {
        fun createRoute(studentId: String? = null, lessonId: String? = null): String {
            val params = listOfNotNull(
                studentId?.takeIf { it.isNotEmpty() }?.let { "studentId=$it" },
                lessonId?.takeIf { it.isNotEmpty() }?.let { "lessonId=$it" }
            )
            return if (params.isEmpty()) "schedule_lesson" else "schedule_lesson?" + params.joinToString("&")
        }
    }
    object ListingDetail : Screen("listing/{listingId}") {
        fun createRoute(listingId: String) = "listing/$listingId"
    }
}
