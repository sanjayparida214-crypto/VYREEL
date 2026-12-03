package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Reel
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.ShareHelper
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroEmptyState
import com.example.ui.components.VyroMediaImage
import com.example.ui.theme.VyroBrushes
import com.example.ui.theme.VyroMagenta

@Composable
fun ReelsScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    onCreateReel: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val context = LocalContext.current
    val reelsState by viewModel.reelsState.collectAsStateWithLifecycle()
    val likedReelIds by viewModel.likedReelIds.collectAsStateWithLifecycle()
    val followingState by viewModel.myFollowingState.collectAsStateWithLifecycle()
    val profilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()

    var isMuted by remember { mutableStateOf(false) }
    var reportReelId by remember { mutableStateOf<String?>(null) }

    val blockedIds = remember(blockedState) {
        (blockedState as? UiState.Success)?.data.orEmpty().map { it.blockedUserId }.toSet()
    }
    val followingByTarget = remember(followingState) {
        (followingState as? UiState.Success)?.data.orEmpty().associateBy { it.followingId }
    }
    val profilesById = remember(profilesState) {
        (profilesState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }

    when (val state = reelsState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val visibleReels = state.data.filter { it.authorId !in blockedIds }
            if (visibleReels.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VyroEmptyState(
                        title = "VYREEL Reels awaits your first clip",
                        subtitle = "Swipe-ready vertical reels optimized for smooth playback across Android devices.",
                        actionLabel = "Create Reel",
                        onAction = onCreateReel,
                    )
                }
            } else {
                val pagerState = rememberPagerState(pageCount = { visibleReels.size })
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val reel = visibleReels[page]
                        val isActivePage = pagerState.currentPage == page
                        ReelPage(
                            reel = reel,
                            isActivePage = isActivePage,
                            isMuted = isMuted,
                            isLiked = reel.id in likedReelIds,
                            isSelf = reel.authorId == viewModel.currentUserId,
                            isFollowing = followingByTarget.containsKey(reel.authorId),
                            onToggleMute = { isMuted = !isMuted },
                            onLike = { viewModel.toggleReelLike(reel, myProfile) },
                            onShare = {
                                ShareHelper.shareText(
                                    context,
                                    "Share VYREEL Reel",
                                    "Watch @${reel.authorUsername}'s reel on VYREEL: ${reel.caption}\nhttps://vyreel.app/r/${reel.id}",
                                )
                            },
                            onFollow = {
                                val target = profilesById[reel.authorId]
                                if (target != null) {
                                    viewModel.followOrUnfollow(myProfile, target, followingByTarget[reel.authorId])
                                }
                            },
                            onOpenCreator = { onOpenProfile(reel.authorId) },
                            onReport = { reportReelId = reel.id },
                            onBlockCreator = { viewModel.blockUser(reel.authorId, reel.authorUsername) },
                            onViewed = { viewModel.markReelViewed(reel) },
                        )
                    }

                    // Top bar overlay
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "VYREEL Reels",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Surface(
                            color = Color(0x88141124),
                            shape = CircleShape,
                            modifier = Modifier
                                .clickable(onClick = onCreateReel)
                                .testTag("reels_create_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Create reel", tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Create", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    reportReelId?.let { id ->
        ReportContentDialog(
            targetLabel = "reel",
            onDismiss = { reportReelId = null },
            onSubmit = { reason, details ->
                viewModel.submitReport("reel", id, reason, details)
                reportReelId = null
            },
        )
    }
}

@Composable
private fun ReelPage(
    reel: Reel,
    isActivePage: Boolean,
    isMuted: Boolean,
    isLiked: Boolean,
    isSelf: Boolean,
    isFollowing: Boolean,
    onToggleMute: () -> Unit,
    onLike: () -> Unit,
    onShare: () -> Unit,
    onFollow: () -> Unit,
    onOpenCreator: () -> Unit,
    onReport: () -> Unit,
    onBlockCreator: () -> Unit,
    onViewed: () -> Unit,
) {
    var isPaused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(reel.id, isActivePage) {
        if (isActivePage) {
            onViewed()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "reel_progress")
    val playbackProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (reel.durationSec.coerceIn(5, 60) * 1000).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "reel_playhead",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VyroBrushes.accentGradient(reel.accentKey))
            .clickable { isPaused = !isPaused },
    ) {
        if (reel.mediaData.isNotBlank()) {
            VyroMediaImage(
                mediaData = reel.mediaData,
                contentDescription = reel.caption,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = reel.caption,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
            }
        }

        // Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x55000000), Color.Transparent, Color(0xCC090811))
                    )
                ),
        )

        if (isPaused) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(Color(0x99000000)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Paused", tint = Color.White, modifier = Modifier.size(38.dp))
            }
        }

        // Right engagement rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like reel",
                        tint = if (isLiked) VyroMagenta else Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(reel.likesCount.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Share reel", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Text("Share", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.RemoveRedEye, contentDescription = "Views", tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.height(2.dp))
                Text(reel.viewsCount.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }

            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Reel options", tint = Color.White)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Report reel") },
                        leadingIcon = { Icon(Icons.Filled.Flag, null) },
                        onClick = {
                            menuOpen = false
                            onReport()
                        },
                    )
                    if (!isSelf) {
                        DropdownMenuItem(
                            text = { Text("Block @${reel.authorUsername}", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onBlockCreator()
                            },
                        )
                    }
                }
            }
        }

        // Bottom creator overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.clickable(onClick = onOpenCreator),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VyroAvatar(
                        avatarData = reel.authorAvatar,
                        name = reel.authorName.ifBlank { reel.authorUsername },
                        size = 38.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "@${reel.authorUsername}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                if (!isSelf) {
                    Spacer(modifier = Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = onFollow,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        Text(if (isFollowing) "Following" else "Follow", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (reel.caption.isNotBlank()) {
                Text(
                    text = reel.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 3,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = reel.audioTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        // Animated playback progress bar at bottom
        LinearProgressIndicator(
            progress = { if (isActivePage && !isPaused) playbackProgress else 0f },
            color = VyroMagenta,
            trackColor = Color.White.copy(alpha = 0.25f),
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .align(Alignment.BottomCenter),
        )
    }
}
