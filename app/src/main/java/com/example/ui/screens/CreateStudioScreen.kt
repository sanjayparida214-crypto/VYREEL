package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MediaUtils
import com.example.data.model.AccentThemes
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.VyroMediaImage
import com.example.ui.theme.VyroBrushes
import kotlinx.coroutines.launch

@Composable
fun CreateStudioScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    initialMode: Int = 0, // 0 = Post, 1 = Reel, 2 = Story
    onPublished: (mode: Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var mode by remember(initialMode) { mutableIntStateOf(initialMode) }

    // Post state
    var caption by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var tagInput by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("public") }
    var mediaItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var accentKey by remember { mutableStateOf(AccentThemes.keys.first().first) }

    // Reel state
    var reelAudio by remember { mutableStateOf("Original Audio • @${myProfile.username}") }
    var reelDuration by remember { mutableFloatStateOf(20f) }

    // Story state
    var storyMusic by remember { mutableStateOf("") }
    var storyPrivacy by remember { mutableStateOf(myProfile.storyPrivacy) }

    var isProcessingMedia by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingMedia = true
                val compressed = uris.mapNotNull { uri ->
                    MediaUtils.compressUriToDataUri(context, uri, lowDataMode = prefs.lowDataMode)
                }
                mediaItems = (mediaItems + compressed).take(5)
                isProcessingMedia = false
            }
        }
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingMedia = true
                val compressed = MediaUtils.compressUriToDataUri(context, uri, lowDataMode = prefs.lowDataMode)
                if (compressed != null) {
                    mediaItems = listOf(compressed)
                }
                isProcessingMedia = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Create Studio", style = MaterialTheme.typography.headlineMedium)

            // Mode selector: Post / Reel / Story
            val modes = listOf("Post", "Reel", "24h Story")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = mode == idx,
                        onClick = { mode = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        modifier = Modifier.testTag("create_mode_$idx"),
                    ) {
                        Text(label)
                    }
                }
            }

            // Media Picker Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when (mode) {
                                0 -> "Photos / Carousel (${mediaItems.size}/5)"
                                1 -> "Reel Cover Visual"
                                else -> "Story Photo (Optional)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (mode == 0) {
                                        multiPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } else {
                                        singlePhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("create_pick_media_button"),
                            ) {
                                Icon(
                                    imageVector = if (mode == 0) Icons.Filled.Collections else Icons.Filled.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (mode == 0) "Pick Photos" else "Pick Visual")
                            }
                        }
                    }

                    if (isProcessingMedia) {
                        Row(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Optimizing media for mobile...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (mediaItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(mediaItems) { idx, data ->
                                Box(
                                    modifier = Modifier
                                        .size(110.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                ) {
                                    VyroMediaImage(
                                        mediaData = data,
                                        contentDescription = "Selected media ${idx + 1}",
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    IconButton(
                                        onClick = { mediaItems = mediaItems.filterIndexed { i, _ -> i != idx } },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(28.dp)
                                            .background(Color(0xAA000000), CircleShape),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Or pick a VYREEL Aurora gradient backdrop:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AccentThemes.keys) { (key, label) ->
                                val selected = accentKey == key
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(VyroBrushes.accentGradient(key))
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(14.dp))
                                            else Modifier
                                        )
                                        .clickable { accentKey = key }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Caption / Text Input
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(if (mode == 2) 400 else 2200) },
                label = {
                    Text(
                        when (mode) {
                            0 -> "Write a caption & #hashtags"
                            1 -> "Reel caption & #hashtags"
                            else -> "Story text overlay"
                        }
                    )
                },
                placeholder = { Text("Share what's happening... #vyreel #moments") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_caption_input"),
            )

            // Mode-specific fields
            when (mode) {
                0 -> {
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it.take(100) },
                        label = { Text("Location (optional)") },
                        leadingIcon = { Icon(Icons.Filled.LocationOn, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { tagInput = it.take(150) },
                        label = { Text("Tag people (comma-separated usernames)") },
                        leadingIcon = { Icon(Icons.Filled.PersonAdd, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to "Public", "followers" to "Followers", "private" to "Only Me").forEach { (k, label) ->
                            FilterChip(
                                selected = visibility == k,
                                onClick = { visibility = k },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = reelAudio,
                        onValueChange = { reelAudio = it.take(100) },
                        label = { Text("Audio track label") },
                        leadingIcon = { Icon(Icons.Filled.MusicNote, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column {
                        Text("Clip duration: ${reelDuration.toInt()}s", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = reelDuration,
                            onValueChange = { reelDuration = it },
                            valueRange = 5f..60f,
                        )
                    }
                }
                2 -> {
                    OutlinedTextField(
                        value = storyMusic,
                        onValueChange = { storyMusic = it.take(100) },
                        label = { Text("Music sticker (optional)") },
                        leadingIcon = { Icon(Icons.Filled.MusicNote, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to "Public Story", "followers" to "Followers Only").forEach { (k, label) ->
                            FilterChip(
                                selected = storyPrivacy == k,
                                onClick = { storyPrivacy = k },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            // Publish & Draft Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mode == 0) {
                    OutlinedButton(
                        onClick = {
                            isSubmitting = true
                            val tags = tagInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            viewModel.createPost(
                                author = myProfile,
                                caption = caption,
                                mediaItems = mediaItems,
                                mediaType = if (mediaItems.size > 1) "carousel" else if (mediaItems.size == 1) "photo" else "text",
                                accentKey = accentKey,
                                location = location,
                                taggedUsernames = tags,
                                visibility = visibility,
                                isDraft = true,
                            ) {
                                isSubmitting = false
                                caption = ""
                                location = ""
                                tagInput = ""
                                mediaItems = emptyList()
                                onPublished(0)
                            }
                        },
                        enabled = !isSubmitting && !isProcessingMedia,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("create_save_draft_button"),
                    ) {
                        Text("Save Draft")
                    }
                }

                Button(
                    onClick = {
                        isSubmitting = true
                        when (mode) {
                            0 -> {
                                val tags = tagInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                viewModel.createPost(
                                    author = myProfile,
                                    caption = caption,
                                    mediaItems = mediaItems,
                                    mediaType = if (mediaItems.size > 1) "carousel" else if (mediaItems.size == 1) "photo" else "text",
                                    accentKey = accentKey,
                                    location = location,
                                    taggedUsernames = tags,
                                    visibility = visibility,
                                    isDraft = false,
                                ) {
                                    isSubmitting = false
                                    caption = ""
                                    location = ""
                                    tagInput = ""
                                    mediaItems = emptyList()
                                    onPublished(0)
                                }
                            }
                            1 -> {
                                viewModel.createReel(
                                    author = myProfile,
                                    caption = caption,
                                    mediaData = mediaItems.firstOrNull(),
                                    audioTitle = reelAudio,
                                    accentKey = accentKey,
                                    durationSec = reelDuration.toInt(),
                                ) {
                                    isSubmitting = false
                                    caption = ""
                                    mediaItems = emptyList()
                                    onPublished(1)
                                }
                            }
                            else -> {
                                val type = if (mediaItems.isNotEmpty()) "photo" else "text"
                                viewModel.createStory(
                                    author = myProfile,
                                    storyType = type,
                                    mediaData = mediaItems.firstOrNull(),
                                    textContent = caption,
                                    gradientKey = accentKey,
                                    musicLabel = storyMusic,
                                    privacy = storyPrivacy,
                                ) {
                                    isSubmitting = false
                                    caption = ""
                                    storyMusic = ""
                                    mediaItems = emptyList()
                                    onPublished(2)
                                }
                            }
                        }
                    },
                    enabled = !isSubmitting && !isProcessingMedia,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("create_publish_button"),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            when (mode) {
                                0 -> "Publish Post"
                                1 -> "Publish Reel"
                                else -> "Share Story"
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
