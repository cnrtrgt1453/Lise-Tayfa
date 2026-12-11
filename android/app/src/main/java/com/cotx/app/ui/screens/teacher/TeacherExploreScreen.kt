package com.cotx.app.ui.screens.teacher

import com.cotx.app.ui.theme.appCardColors
import com.cotx.app.ui.theme.appCardBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.FilterAltOff
import com.cotx.app.ui.screens.lesson.EmptyState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cotx.app.data.model.User
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.LessonRequest
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.data.repository.TeacherRepository
import com.cotx.app.ui.screens.lesson.ListingCard
import com.cotx.app.ui.screens.lesson.RequestCard
import com.cotx.app.ui.theme.AccentTeal
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper
import com.cotx.app.util.ImageModelResolver
import com.cotx.app.util.TeacherFilter

/**
 * Öğrencinin "Özel Ders" ekranı (v2 Aşama 2–3). Üç sekme:
 * - Öğretmenler: onaylı öğretmenler; sınav, branş ve ada göre süzülür, karta dokununca profil açılır
 * - İlanlar: onaylı öğretmenlerin açık ilanları; karta dokununca ilan ve başvuru ekranı açılır
 * - Taleplerim: öğrencinin açtığı talepler ve "Talep Aç" butonu
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherExploreScreen(
    viewer: User?,
    onNavigateToProfile: (userId: String) -> Unit,
    onOpenListing: (listingId: String) -> Unit,
    onOpenRequest: (requestId: String) -> Unit,
    onCreateRequest: () -> Unit,
    onNavigateBack: () -> Unit,
    // Derslerim (v2 Aşama 4): bekleyen ders daveti sayısı rozet olarak gösterilir
    pendingLessonInvites: Int = 0,
    onOpenMyLessons: () -> Unit = {}
) {
    val repository = remember { TeacherRepository() }
    val lessonRepository = remember { LessonRepository() }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 öğretmenler, 1 ilanlar, 2 taleplerim
    var allTeachers by remember { mutableStateOf<List<User>>(emptyList()) }
    var allListings by remember { mutableStateOf<List<LessonListing>>(emptyList()) }
    var myRequests by remember { mutableStateOf<List<LessonRequest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var selectedExam by rememberSaveable { mutableStateOf(TeacherFilter.defaultExam(viewer?.examType)) }
    var selectedSubject by rememberSaveable { mutableStateOf(TeacherFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val clearFilters: () -> Unit = {
        selectedExam = TeacherFilter.ALL
        selectedSubject = TeacherFilter.ALL
        query = ""
    }

    // Talep ya da başvuru ekranından dönünce listeler tazelensin
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var first = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (first) first = false else reloadKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reloadKey) {
        isLoading = true
        loadError = null
        repository.getVerifiedTeachers()
            .onSuccess { allTeachers = it }
            .onFailure { loadError = "Öğretmenler yüklenemedi. İnternet bağlantını kontrol edip yenile." }
        lessonRepository.getActiveListings().onSuccess { allListings = it }
        viewer?.uid?.takeIf { it.isNotEmpty() }?.let { uid ->
            lessonRepository.getMyRequests(uid).onSuccess { myRequests = it }
        }
        isLoading = false
    }

    val subjectOptions = remember(selectedExam) { TeacherFilter.subjectOptions(selectedExam) }
    // Sınav değişince o sınavda olmayan branş seçili kalmasın
    LaunchedEffect(subjectOptions) {
        if (selectedSubject !in subjectOptions) selectedSubject = TeacherFilter.ALL
    }

    val teachers = remember(allTeachers, selectedExam, selectedSubject, query, viewer) {
        TeacherFilter.apply(allTeachers, selectedExam, selectedSubject, query, viewer)
    }
    val listings = remember(allListings, allTeachers, selectedExam, selectedSubject, query, viewer) {
        TeacherFilter.applyListings(allListings, allTeachers, selectedExam, selectedSubject, query, viewer)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Özel Ders", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    TextButton(onClick = onOpenMyLessons) {
                        BadgedBox(badge = {
                            if (pendingLessonInvites > 0) Badge { Text(pendingLessonInvites.toString()) }
                        }) {
                            Icon(Icons.Default.EventNote, contentDescription = null, tint = PrimaryPurple)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Derslerim", color = PrimaryPurple, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { reloadKey++ }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Yenile")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 2) {
                ExtendedFloatingActionButton(
                    onClick = onCreateRequest,
                    containerColor = PrimaryPurple,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Talep Aç", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Öğretmenler") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("İlanlar") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Taleplerim") })
            }

            if (selectedTab != 2) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { if (it.length <= 50) query = it },
                    placeholder = { Text(if (selectedTab == 0) "Ad, üniversite veya bölüm ara" else "İlan başlığı veya öğretmen ara") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Temizle")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                // Sınav filtresi
                ChipRow(
                    options = listOf(TeacherFilter.ALL) + ExamSubjectHelper.ALL_EXAMS,
                    selected = selectedExam,
                    label = { if (it == TeacherFilter.ALL) "Tüm sınavlar" else ExamSubjectHelper.displayName(it) },
                    onSelect = { selectedExam = it }
                )
                // Branş filtresi
                ChipRow(
                    options = subjectOptions,
                    selected = selectedSubject,
                    label = { if (it == TeacherFilter.ALL) "Tüm branşlar" else it },
                    onSelect = { selectedSubject = it }
                )

                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
            }

            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryPurple)
                }
                loadError != null -> CenteredMessage(loadError!!)
                selectedTab == 0 -> if (teachers.isEmpty()) EmptyState(
                    text = if (allTeachers.isEmpty()) "Henüz onaylı öğretmen yok. Yakında burada olacaklar!"
                    else "Bu filtrelere uyan öğretmen bulunamadı.",
                    icon = if (allTeachers.isEmpty()) Icons.Outlined.School else Icons.Outlined.FilterAltOff,
                    actionLabel = if (allTeachers.isEmpty()) null else "Filtreleri temizle",
                    onAction = clearFilters
                ) else LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item { CountLabel("${teachers.size} öğretmen") }
                    items(teachers, key = { it.uid }) { teacher ->
                        TeacherCard(teacher = teacher, onClick = { onNavigateToProfile(teacher.uid) })
                    }
                }
                selectedTab == 1 -> if (listings.isEmpty()) EmptyState(
                    text = if (allListings.isEmpty()) "Henüz öğretmen ilanı yok. Kendi talebini açarak öğretmenlerden teklif alabilirsin."
                    else "Bu filtrelere uyan ilan bulunamadı.",
                    icon = if (allListings.isEmpty()) Icons.Outlined.Campaign else Icons.Outlined.FilterAltOff,
                    actionLabel = if (allListings.isEmpty()) "Talep aç" else "Filtreleri temizle",
                    onAction = if (allListings.isEmpty()) onCreateRequest else clearFilters
                ) else LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item { CountLabel("${listings.size} ilan") }
                    items(listings, key = { it.id }) { listing ->
                        ListingCard(listing = listing, onClick = { onOpenListing(listing.id) })
                    }
                }
                else -> if (myRequests.isEmpty()) EmptyState(
                    text = "Henüz talebin yok. Hangi derste yardım istediğini yaz; onaylı öğretmenler sana teklif göndersin.",
                    icon = Icons.Outlined.EditNote,
                    actionLabel = "Talep aç",
                    onAction = onCreateRequest
                ) else LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(myRequests, key = { it.id }) { request ->
                        RequestCard(request = request, showStudent = false, onClick = { onOpenRequest(request.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CountLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChipRow(
    options: List<String>,
    selected: String,
    label: (String) -> String,
    onSelect: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option), fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.15f),
                    selectedLabelColor = PrimaryPurple
                )
            )
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherCard(teacher: User, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = appCardColors(), border = appCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (teacher.photoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = ImageModelResolver.resolve(teacher.photoUrl),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(SecondaryOrange),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            teacher.displayName.take(1).uppercase().ifEmpty { "Ö" },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            teacher.displayName.ifEmpty { "Öğretmen" },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Onaylı öğretmen",
                            tint = AccentTeal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    val school = listOf(teacher.teacherUniversity, teacher.teacherDepartment)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (school.isNotEmpty()) {
                        Text(
                            "🎓 $school",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val tags = teacher.teacherExamTypes.map { ExamSubjectHelper.displayName(it) to true } +
                teacher.teacherSubjects.map { it to false }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { (text, isExam) ->
                        val color = if (isExam) PrimaryPurple else SecondaryOrange
                        Text(
                            text,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(color.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (teacher.teacherAbout.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    teacher.teacherAbout,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
