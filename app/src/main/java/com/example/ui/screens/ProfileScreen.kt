package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MediaUtils
import com.example.data.model.Post
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.ShareHelper
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroEmptyState
import com.example.ui.components.VyroMediaImage
import com.example.ui.theme.VyroBrushes
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    targetUserId: String,
    isSubScreen: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenSocialGraph: (initialTab: Int) -> Unit,
    onOpenChat: (conversationId: String) -> Unit,
    onOpenAdmin: () -> Unit,
) {
    if (isSubScreen) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOwnProfile = targetUserId == viewModel.currentUserId

    val activeProfilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val myPostsState by viewModel.myPostsState.collectAsStateWithLifecycle()
    val publicPostsState by viewModel.publicPostsState.collectAsStateWithLifecycle()
    val followingState by viewModel.myFollowingState.collectAsStateWithLifecycle()
    val followersState by viewModel.myFollowersState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()

    val targetProfile = remember(isOwnProfile, myProfile, activeProfilesState, targetUserId) {
        if (isOwnProfile) myProfile
        else (activeProfilesState as? UiState.Success)?.data.orEmpty().firstOrNull { it.userId == targetUserId }
    }

    val followingRecords = (followingState as? UiState.Success)?.data.orEmpty()
    val followerRecords = (followersState as? UiState.Success)?.data.orEmpty()
    val pendingRequestCount = remember(followerRecords) { followerRecords.count { it.status == "pending" } }
    val followToTarget = remember(followingRecords, targetUserId) {
        followingRecords.firstOrNull { it.followingId == targetUserId }
    }

    val allOwnPosts = (myPostsState as? UiState.Success)?.data.orEmpty()
    val targetPosts = remember(isOwnProfile, allOwnPosts, publicPostsState, targetUserId) {
        if (isOwnProfile) allOwnPosts.filter { it.status == "published" }
        else (publicPostsState as? UiState.Success)?.data.orEmpty().filter { it.authorId == targetUserId }
    }
    val myDrafts = remember(allOwnPosts) { allOwnPosts.filter { it.status == "draft" } }

    var profileTab by remember { mutableIntStateOf(0) } // 0 = Posts, 1 = Drafts (own only)
    var showEditDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var selectedPostPreview by remember { mutableStateOf<Post?>(null) }

    if (targetProfile == null) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            if (isSubScreen) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            }
            VyroEmptyState(
                title = "Profile unavailable",
                subtitle = "This account may be private, suspended, or no longer active.",
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar
            item(key = "profile_topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isSubScreen) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@${targetProfile.username}",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (targetProfile.privateAccount) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Private account",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (isOwnProfile) {
                        if (isAdmin) {
                            IconButton(
                                onClick = onOpenAdmin,
                                modifier = Modifier.testTag("profile_admin_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = "Admin console",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSaved,
                            modifier = Modifier.testTag("profile_saved_button"),
                        ) {
                            Icon(Icons.Filled.Bookmark, contentDescription = "Saved posts")
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("profile_settings_button"),
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_settings))
                        }
                    } else {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Share profile") },
                                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                                    onClick = {
                                        menuOpen = false
                                        ShareHelper.shareText(context, "VYREEL Profile", "Follow @${targetProfile.username} on VYREEL: https://vyreel.app/u/${targetProfile.username}")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Mute @${targetProfile.username}") },
                                    leadingIcon = { Icon(Icons.Filled.VolumeOff, null) },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.muteUser(targetProfile.userId, targetProfile.username)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Block @${targetProfile.username}", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.blockUser(targetProfile.userId, targetProfile.username)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Report user", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Flag, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        showReportDialog = true
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Profile Hero Card
            item(key = "profile_hero") {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VyroAvatar(
                                avatarData = targetProfile.avatarData,
                                name = targetProfile.fullName.ifBlank { targetProfile.username },
                                size = 76.dp,
                                showRing = true,
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                ProfileStat(count = targetPosts.size.toLong(), label = "Posts", onClick = {})
                                ProfileStat(
                                    count = targetProfile.followersCount,
                                    label = "Followers",
                                    onClick = { if (isOwnProfile) onOpenSocialGraph(0) },
                                )
                                ProfileStat(
                                    count = targetProfile.followingCount,
                                    label = "Following",
                                    onClick = { if (isOwnProfile) onOpenSocialGraph(1) },
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = targetProfile.fullName.ifBlank { targetProfile.username },
                                style = MaterialTheme.typography.titleLarge,
                            )
                            if (targetProfile.bio.isNotBlank()) {
                                Text(
                                    text = targetProfile.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (targetProfile.location.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.LocationOn, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = targetProfile.location,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (targetProfile.website.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        val url = if (targetProfile.website.startsWith("http")) targetProfile.website else "https://${targetProfile.website}"
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (_: Exception) {
                                            viewModel.emitMessage("Invalid website link")
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.Link, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = targetProfile.website,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }

                        // Action Buttons Row
                        if (isOwnProfile) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { showEditDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_profile_button"),
                                ) {
                                    Icon(Icons.Filled.Edit, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit Profile")
                                }
                                OutlinedButton(
                                    onClick = {
                                        ShareHelper.shareText(
                                            context,
                                            "Share VYREEL Profile",
                                            "Connect with @${targetProfile.username} on VYREEL: https://vyreel.app/u/${targetProfile.username}",
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Share, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            if (pendingRequestCount > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenSocialGraph(2) },
                                ) {
                                    Text(
                                        text = "$pendingRequestCount pending follow request${if (pendingRequestCount == 1) "" else "s"} • Review",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (followToTarget != null) {
                                    OutlinedButton(
                                        onClick = { viewModel.followOrUnfollow(myProfile, targetProfile, followToTarget) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (followToTarget.status == "pending") "Requested" else "Following")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.followOrUnfollow(myProfile, targetProfile, null) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(if (targetProfile.privateAccount) "Request Follow" else "Follow")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (targetProfile.allowMessagesFrom == "nobody") {
                                            viewModel.emitMessage("@${targetProfile.username} has disabled direct messages.")
                                        } else {
                                            viewModel.startConversation(myProfile, targetProfile, onOpenChat)
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Message")
                                }
                            }
                        }
                    }
                }
            }

            // Grid / Drafts Selector
            if (isOwnProfile) {
                item(key = "profile_tabs") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = profileTab == 0,
                            onClick = { profileTab = 0 },
                            leadingIcon = { Icon(Icons.Filled.GridView, null, Modifier.size(16.dp)) },
                            label = { Text("Posts (${targetPosts.size})") },
                        )
                        FilterChip(
                            selected = profileTab == 1,
                            onClick = { profileTab = 1 },
                            leadingIcon = { Icon(Icons.Filled.Drafts, null, Modifier.size(16.dp)) },
                            label = { Text("Drafts (${myDrafts.size})") },
                        )
                    }
                }
            }

            // Grid Content
            if (profileTab == 0) {
                if (targetPosts.isEmpty()) {
                    item(key = "profile_posts_empty") {
                        VyroEmptyState(
                            title = if (isOwnProfile) "Your gallery is waiting" else "No posts yet",
                            subtitle = if (isOwnProfile) "Create your first photo post, carousel, or quote card from the Create tab." else "@${targetProfile.username} hasn't shared any public posts yet.",
                        )
                    }
                } else {
                    val rows = targetPosts.chunked(3)
                    items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowPosts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowPosts.forEach { post ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(VyroBrushes.accentGradient(post.accentKey))
                                        .clickable { selectedPostPreview = post },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (post.mediaItems.isNotEmpty()) {
                                        VyroMediaImage(
                                            mediaData = post.mediaItems.first(),
                                            contentDescription = post.caption,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Text(
                                            text = post.caption.take(45),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowPosts.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                if (myDrafts.isEmpty()) {
                    item(key = "profile_drafts_empty") {
                        Text(
                            text = "No saved drafts. Tap \"Save Draft\" in Create Studio anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    items(myDrafts, key = { "draft_${it.id}" }) { draft ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Draft • ${draft.visibility}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = draft.caption.ifBlank { "${draft.mediaItems.size} photo(s)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(onClick = { viewModel.deletePost(draft) }) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
                                Button(
                                    onClick = {
                                        viewModel.updatePost(draft.id, draft.caption, draft.location, draft.visibility, publishDraft = true)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("Publish")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    // Post Preview Dialog
    selectedPostPreview?.let { post ->
        AlertDialog(
            onDismissRequest = { selectedPostPreview = null },
            title = { Text("@${post.authorUsername}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (post.mediaItems.isNotEmpty()) {
                        VyroMediaImage(
                            mediaData = post.mediaItems.first(),
                            contentDescription = post.caption,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Text(post.caption.ifBlank { "Shared moment" }, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${post.likesCount} likes • ${post.commentsCount} comments",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                if (post.authorId == viewModel.currentUserId) {
                    TextButton(
                        onClick = {
                            viewModel.deletePost(post)
                            selectedPostPreview = null
                        }
                    ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = { selectedPostPreview = null }) { Text("Close") }
            },
        )
    }

    // Edit Profile Dialog
    if (showEditDialog) {
        var name by remember { mutableStateOf(myProfile.fullName) }
        var bio by remember { mutableStateOf(myProfile.bio) }
        var location by remember { mutableStateOf(myProfile.location) }
        var website by remember { mutableStateOf(myProfile.website) }
        var privateAcc by remember { mutableStateOf(myProfile.privateAccount) }
        var avatar by remember { mutableStateOf(myProfile.avatarData) }

        val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    MediaUtils.compressUriToDataUri(context, uri, maxDimension = 256)?.let { avatar = it }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VyroAvatar(avatarData = avatar, name = name, size = 54.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        OutlinedButton(onClick = {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Text("Change Photo")
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it.take(220) }, label = { Text("Bio") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it.take(80) }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = website, onValueChange = { website = it.take(200) }, label = { Text("Website") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Private account", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = privateAcc, onCheckedChange = { privateAcc = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateProfile(name, bio, location, website, avatar, privateAcc) {
                            showEditDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showReportDialog) {
        ReportContentDialog(
            targetLabel = "user @${targetProfile.username}",
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                viewModel.submitReport("user", targetProfile.userId, reason, details)
                showReportDialog = false
            },
        )
    }
}

@Composable
private fun ProfileStat(count: Long, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
