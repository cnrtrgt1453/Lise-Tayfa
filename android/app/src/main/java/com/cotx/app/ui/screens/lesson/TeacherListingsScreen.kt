package com.cotx.app.ui.screens.lesson

import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.LessonRepository
import com.cotx.app.ui.theme.PrimaryPurple

/** Öğretmenin kendi ilanları */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherListingsScreen(
    teacher: User,
    onOpenListing: (listingId: String) -> Unit,
    onCreateListing: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val repository = remember { LessonRepository() }
    var listings by remember { mutableStateOf<List<LessonListing>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    // Form ya da ilan ekranından dönünce tazele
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
        repository.getMyListings(teacher.uid)
            .onSuccess { listings = it }
            .onFailure { loadError = "İlanların yüklenemedi. Bağlantını kontrol et." }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("İlanlarım", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Geri") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateListing,
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Yeni İlan", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                isLoading -> CircularProgressIndicator(color = PrimaryPurple, modifier = Modifier.align(Alignment.Center))
                loadError != null -> CenteredInfo(loadError!!)
                listings.isEmpty() -> EmptyState(
                    text = "Henüz ilanın yok. Verdiğin dersleri, ücretini ve ders şeklini paylaş; öğrenciler başvursun.",
                    icon = Icons.Outlined.Campaign,
                    actionLabel = "İlan aç",
                    onAction = onCreateListing
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(listings, key = { it.id }) { listing ->
                        ListingCard(listing = listing, onClick = { onOpenListing(listing.id) }, showStatus = true)
                    }
                }
            }
        }
    }
}
