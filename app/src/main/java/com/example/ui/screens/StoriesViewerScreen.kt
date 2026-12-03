package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroMediaImage
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.VyroBrushes
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesViewerScreen(
    stories: List<Story>,
    startIndex: Int,
    myProfile: UserProfile,
    viewModel: VyroViewModel,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    if (stories.isEmpty()) {
        onClose()
        return
    }

    var currentIndex by remember { mutableIntStateOf(startIndex.coerceIn(0, stories.lastIndex)) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }

    val profilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val profilesById = remember(profilesState) {
        (profilesState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }

    val story = stories[currentIndex]
    val isOwner = story.authorId == viewModel.currentUserId

    LaunchedEffect(story.id) {
        progress = 0f
        viewModel.recordStoryView(story, myProfile)
        val steps = 60
        for (i in 1..steps) {
            while (isPaused || showViewersSheet) {
                delay(100)
            }
            delay(85)
            progress = i.toFloat() / steps.toFloat()
        }
        if (currentIndex < stories.lastIndex) {
            currentIndex++
        } else {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VyroBrushes.accentGradient(story.gradientKey)),
    ) {
        if (story.mediaData.isNotBlank()) {
            VyroMediaImage(
                mediaData = story.mediaData,
                contentDescription = story.textContent.ifBlank { "Story photo" },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top & bottom scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x88000000), Color.Transparent, Color(0xBB000000))
                    )
                ),
        )

        // Tap left/right invisible zones for story navigation
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxSize()
                    .clickable {
                        if (currentIndex > 0) currentIndex-- else progress = 0f
                    }
            )
            Box(
                modifier = Modifier
                    .weight(0.3f)
                    .fillMaxSize()
                    .clickable { isPaused = !isPaused }
            )
            Box(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxSize()
                    .clickable {
                        if (currentIndex < stories.lastIndex) currentIndex++ else onClose()
                    }
            )
        }

        // Centered story text overlay
        if (story.textContent.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = if (story.mediaData.isNotBlank()) Color(0x88090811) else Color.Transparent,
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        text = story.textContent,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        // Top Progress Indicators + Author Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                stories.forEachIndexed { idx, _ ->
                    val segProgress = when {
                        idx < currentIndex -> 1f
                        idx == currentIndex -> progress
                        else -> 0f
                    }
                    LinearProgressIndicator(
                        progress = { segProgress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VyroAvatar(
                    avatarData = story.authorAvatar,
                    name = story.authorName.ifBlank { story.authorUsername },
                    size = 38.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${story.authorUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatRelativeTime(story.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                        if (story.musicLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Text(
                                text = story.musicLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }

                if (!isOwner) {
                    IconButton(
                        onClick = {
                            viewModel.muteUser(story.authorId, story.authorUsername)
                            onClose()
                        }
                    ) {
                        Icon(Icons.Filled.VolumeOff, contentDescription = "Mute user stories", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("story_close_button"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close story", tint = Color.White)
                }
            }
        }

        // Bottom Controls: Owner Viewers Button OR Quick Emoji Reactions + Reply Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isOwner) {
                Surface(
                    color = Color(0x99141124),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .clickable { showViewersSheet = true }
                        .testTag("story_viewers_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.RemoveRedEye, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${story.viewsCount} viewers • Tap to inspect",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    listOf("🔥", "❤️", "👏", "😂", "✨").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 26.sp,
                            modifier = Modifier
                                .clickable {
                                    viewModel.recordStoryView(story, myProfile, reaction = emoji)
                                    viewModel.emitMessage("Reacted $emoji")
                                }
                                .padding(8.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it.take(300) },
                        placeholder = { Text("Reply to @${story.authorUsername}...", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                viewModel.replyToStory(story, myProfile, profilesById[story.authorId], replyText)
                                replyText = ""
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send story reply", tint = Color.White)
                    }
                }
            }
        }
    }

    if (showViewersSheet && isOwner) {
        val viewersFlow = remember(story.id) { viewModel.observeStoryViewers(story.id) }
        val viewers by viewersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        ModalBottomSheet(onDismissRequest = { showViewersSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Story Viewers (${viewers.size})", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(12.dp))
                if (viewers.isEmpty()) {
                    Text(
                        "No viewers yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(viewers, key = { it.id }) { viewer ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VyroAvatar(avatarData = "", name = viewer.viewerName, size = 36.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(viewer.viewerName, style = MaterialTheme.typography.titleMedium)
                                    Text("@${viewer.viewerUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (viewer.reaction.isNotBlank()) {
                                    Text(viewer.reaction, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
