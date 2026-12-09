package com.cotx.app.ui.screens.lesson

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cotx.app.data.model.LessonConstants
import com.cotx.app.data.model.LessonListing
import com.cotx.app.data.model.LessonRequest
import com.cotx.app.ui.theme.PrimaryPurple
import com.cotx.app.ui.theme.SecondaryOrange
import com.cotx.app.util.ExamSubjectHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListingCard(listing: LessonListing, onClick: () -> Unit, showStatus: Boolean = false) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LessonAvatar(listing.teacherName, listing.teacherPhotoUrl, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(listing.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listing.teacherName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text("${listing.hourlyFee} ₺/saat", fontWeight = FontWeight.Black, color = PrimaryPurple)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listing.examTypes.forEach { LessonTag(ExamSubjectHelper.displayName(it)) }
                listing.subjects.forEach { LessonTag(it, SecondaryOrange) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    locationText(listing.lessonMode, listing.city),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (showStatus) {
                    LessonTag(if (listing.active) "Yayında" else "Durduruldu", if (listing.active) com.cotx.app.ui.theme.AccentTeal else androidx.compose.ui.graphics.Color.Gray)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestCard(request: LessonRequest, showStudent: Boolean, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showStudent) {
                    LessonAvatar(request.studentName, request.studentPhotoUrl, size = 32.dp, color = PrimaryPurple)
                    Spacer(Modifier.width(8.dp))
                    Text(request.studentName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(formatLessonDate(request.createdAt), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                }
                StatusBadge(request.status)
            }
            Text(request.topic, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LessonTag(ExamSubjectHelper.displayName(request.examType))
                LessonTag(request.subject, SecondaryOrange)
            }
            Text(request.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${LessonConstants.feeRange(request.budgetMin, request.budgetMax)} · ${locationText(request.lessonMode, request.city, request.district)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
