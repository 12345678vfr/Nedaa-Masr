package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.telemetry.Announcement
import com.example.telemetry.AnnouncementRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shows the live announcement from the dashboard (text or banner). Tapping it opens its link.
 * Shows nothing when there is no announcement or the user closed this one.
 */
@Composable
fun AnnouncementCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var announcement by remember { mutableStateOf(AnnouncementRepository.cached(context)) }
    var dismissedId by remember { mutableStateOf(AnnouncementRepository.dismissedId(context)) }
    var image by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { AnnouncementRepository.fetch(context) }
            .onSuccess { announcement = it.announcement }
    }
    val imageUrl = announcement?.imageUrl
    LaunchedEffect(imageUrl) {
        image = if (imageUrl == null) null else withContext(Dispatchers.IO) { AnnouncementRepository.loadImage(imageUrl) }
    }

    val current = announcement ?: return
    if (current.id == dismissedId) return
    if (current.isBanner && image == null) return // wait until the picture is ready

    fun open(ad: Announcement) {
        val link = ad.link ?: return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            e.printStackTrace() // no app can open the link
        }
    }

    val shape = RoundedCornerShape(16.dp)
    val tapModifier = if (current.link != null) Modifier.clickable { open(current) } else Modifier

    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("announcement_card")) {
        if (current.isBanner) {
            Image(
                bitmap = image!!.asImageBitmap(),
                contentDescription = current.title.ifBlank { "إعلان" },
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f)
                    .clip(shape)
                    .then(tapModifier)
            )
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().clip(shape).then(tapModifier),
                shape = shape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 44.dp, top = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (current.title.isNotBlank()) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (current.body.isNotBlank()) {
                        Text(
                            text = current.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (current.link != null) {
                        Row { Text(
                            text = "اضغط لمعرفة المزيد",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        ) }
                    }
                }
            }
        }
        IconButton(
            onClick = {
                AnnouncementRepository.dismiss(context, current.id)
                dismissedId = current.id
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .size(32.dp)
                .background(Color.Black.copy(alpha = if (current.isBanner) 0.45f else 0f), CircleShape)
                .testTag("announcement_close")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "إغلاق الإعلان",
                tint = if (current.isBanner) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
