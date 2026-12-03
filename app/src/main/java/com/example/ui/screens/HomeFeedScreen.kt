package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Announcement
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.SaveCollectionDialog
import com.example.ui.components.ShareHelper
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroEmptyState
import com.example.ui.components.VyroPostCard
import com.example.ui.components.VyroWordmark
import com.example.ui.theme.VyroBrushes
import com.example.ui.theme.VyroMagenta

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    onOpenNotifications: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenCreateStory: () -> Unit,
    onOpenCreatePost: () -> Unit,
    onOpenStoryViewer: (List<Story>, Int) -> Unit,
    onOpenProfile: (String) -> Unit,
    onSearchHashtag: (String) -> Unit,
) {
    val context = LocalContext.current
    val publicPostsState by viewModel.publicPostsState.collectAsStateWithLifecycle()
    val storiesState by viewModel.storiesState.collectAsStateWithLifecycle()
    val followingState by viewModel.myFollowingState.collectAsStateWithLifecycle()
    val profilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val savedPostsState by viewModel.savedPostsState.collectAsStateWithLifecycle()
    val collectionsState by viewModel.collectionsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val mutedState by viewModel.mutedUsersState.collectAsStateWithLifecycle()
    val hiddenState by viewModel.hiddenPostsState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    var feedTab by remember { mutableStateOf("for_you") } // "for_you" | "following"
    var activeCommentPost by remember { mutableStateOf<Post?>(null) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // targetType to targetId
    var saveDialogPost by remember { mutableStateOf<Post?>(null) }
    var editPostTarget by remember { mutableStateOf<Post?>(null) }

    val followingRecords = (followingState as? UiState.Success)?.data.orEmpty()
    val acceptedFollowingIds = remember(followingRecords) {
        followingRecords.filter { it.status == "accepted" }.map { it.followingId }.toSet()
    }
    val profilesById = remember(profilesState) {
        (profilesState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }
    val savedPostIds = remember(savedPostsState) {
        (savedPostsState as? UiState.Success)?.data.orEmpty().map { it.postId }.toSet()
    }
    val blockedIds = remember(blockedState) {
        (blockedState as? UiState.Success)?.data.orEmpty().map { it.blockedUserId }.toSet()
    }
    val mutedIds = remember(mutedState) {
        (mutedState as? UiState.Success)?.data.orEmpty().map { it.mutedUserId }.toSet()
    }
    val hiddenIds = remember(hiddenState) {
        (hiddenState as? UiState.Success)?.data.orEmpty().map { it.postId }.toSet()
    }
    val unreadNotifications = remember(notificationsState) {
        (notificationsState as? UiState.Success)?.data.orEmpty().count { !it.read }
    }
    val activeStories = remember(storiesState, blockedIds, mutedIds) {
        (storiesState as? UiState.Success)?.data.orEmpty()
            .filter { it.authorId !in blockedIds && it.authorId !in mutedIds }
    }
    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VyroWordmark(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("home_notifications_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotifications > 0) {
                                Badge(containerColor = VyroMagenta) {
                                    Text(if (unreadNotifications > 9) "9+" else unreadNotifications.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = stringResource(R.string.cd_notifications),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenMessages,
                    modifier = Modifier.testTag("home_messages_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = stringResource(R.string.cd_messages),
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshFeed() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 24-Hour Stories Rail
                    item(key = "stories_rail") {
                        StoriesRail(
                            myProfile = myProfile,
                            stories = activeStories,
                            onAddStory = onOpenCreateStory,
                            onStoryClick = { index -> onOpenStoryViewer(activeStories, index) },
                        )
                    }

                    // Admin Announcements Banner
                    if (announcements.isNotEmpty()) {
                        item(key = "announcement_banner") {
                            AnnouncementBanner(announcement = announcements.first())
                        }
                    }

                    // Feed Filter Tabs (For You / Following)
                    item(key = "feed_tabs") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = feedTab == "for_you",
                                onClick = { feedTab = "for_you" },
                                label = { Text("For You") },
                                modifier = Modifier.testTag("feed_tab_for_you"),
                            )
                            FilterChip(
                                selected = feedTab == "following",
                                onClick = { feedTab = "following" },
                                label = { Text("Following") },
                                modifier = Modifier.testTag("feed_tab_following"),
                            )
                        }
                    }

                    // Feed Content
                    when (val state = publicPostsState) {
                        is UiState.Loading -> {
                            item(key = "feed_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                        is UiState.Error -> {
                            item(key = "feed_error") {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        }
                        is UiState.Success -> {
                            val filteredPosts = state.data.filter { post ->
                                post.id !in hiddenIds &&
                                    post.authorId !in blockedIds &&
                                    post.authorId !in mutedIds &&
                                    (feedTab == "for_you" || post.authorId == viewModel.currentUserId || post.authorId in acceptedFollowingIds)
                            }

                            if (filteredPosts.isEmpty()) {
                                item(key = "feed_empty") {
                                    VyroEmptyState(
                                        title = if (feedTab == "following") "Your Following feed is quiet" else "Share the first moment on VYREEL",
                                        subtitle = if (feedTab == "following") {
                                            "Follow creators in Explore or publish your own post to light up your feed."
                                        } else {
                                            "Post photos, multi-photo carousels, or glowing text cards with #hashtags."
                                        },
                                        actionLabel = "Create Post",
                                        onAction = onOpenCreatePost,
                                    )
                                }
                            } else {
                                items(filteredPosts, key = { it.id }) { post ->
                                    LaunchedEffect(post.id) {
                                        viewModel.syncPostLikeState(post.id)
                                    }
                                    val authorProfile = profilesById[post.authorId]
                                    val existingFollow = followingRecords.firstOrNull { it.followingId == post.authorId }
                                    val isSaved = post.id in savedPostIds
                                    VyroPostCard(
                                        post = post,
                                        currentUserId = viewModel.currentUserId,
                                        isLiked = post.id in likedPostIds,
                                        isSaved = isSaved,
                                        isFollowingAuthor = existingFollow != null,
                                        onAuthorClick = { onOpenProfile(post.authorId) },
                                        onFollowClick = {
                                            if (authorProfile != null) {
                                                viewModel.followOrUnfollow(myProfile, authorProfile, existingFollow)
                                            }
                                        },
                                        onLikeClick = { viewModel.togglePostLike(post, myProfile) },
                                        onCommentClick = { activeCommentPost = post },
                                        onShareClick = {
                                            viewModel.incrementPostShares(post)
                                            ShareHelper.shareText(
                                                context = context,
                                                title = "Share VYREEL Post",
                                                text = "@${post.authorUsername} on VYREEL: ${post.caption}\nhttps://vyreel.app/p/${post.id}",
                                            )
                                        },
                                        onSaveClick = {
                                            if (isSaved) {
                                                viewModel.toggleSavePost(post, isCurrentlySaved = true)
                                            } else {
                                                saveDialogPost = post
                                            }
                                        },
                                        onHashtagClick = onSearchHashtag,
                                        onHideClick = { viewModel.hidePost(post.id) },
                                        onReportClick = { reportTarget = "post" to post.id },
                                        onEditClick = if (post.authorId == viewModel.currentUserId) {
                                            { editPostTarget = post }
                                        } else null,
                                        onDeleteClick = if (post.authorId == viewModel.currentUserId) {
                                            { viewModel.deletePost(post) }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Comments Sheet
    activeCommentPost?.let { post ->
        val commentsFlow = remember(post.id) { viewModel.observeComments(post.id) }
        val commentsState by commentsFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
        CommentsBottomSheet(
            post = post,
            currentUserId = viewModel.currentUserId,
            commentsState = commentsState,
            onDismiss = { activeCommentPost = null },
            onAddComment = { text, parentId -> viewModel.addComment(post, myProfile, text, parentId) },
            onLikeComment = { comment -> viewModel.likeComment(post.id, comment) },
            onDeleteComment = { commentId -> viewModel.deleteComment(post, commentId) },
            onReportComment = { comment ->
                activeCommentPost = null
                reportTarget = "comment" to comment.id
            },
        )
    }

    // Save to Collection Dialog
    saveDialogPost?.let { post ->
        val collections = (collectionsState as? UiState.Success)?.data.orEmpty()
        SaveCollectionDialog(
            collections = collections,
            onDismiss = { saveDialogPost = null },
            onSelectCollection = { colId ->
                viewModel.toggleSavePost(post, isCurrentlySaved = false, collectionId = colId)
                saveDialogPost = null
            },
            onCreateCollection = { name -> viewModel.createCollection(name) },
        )
    }

    // Report Dialog
    reportTarget?.let { (type, id) ->
        ReportContentDialog(
            targetLabel = type,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details ->
                viewModel.submitReport(type, id, reason, details)
                reportTarget = null
            },
        )
    }

    // Edit Own Post Dialog
    editPostTarget?.let { post ->
        var editedCaption by remember(post.id) { mutableStateOf(post.caption) }
        var editedLocation by remember(post.id) { mutableStateOf(post.location) }
        AlertDialog(
            onDismissRequest = { editPostTarget = null },
            title = { Text("Edit Post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedCaption,
                        onValueChange = { editedCaption = it.take(2200) },
                        label = { Text("Caption & #hashtags") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editedLocation,
                        onValueChange = { editedLocation = it.take(100) },
                        label = { Text("Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePost(post.id, editedCaption, editedLocation, post.visibility) {
                            editPostTarget = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editPostTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StoriesRail(
    myProfile: UserProfile,
    stories: List<Story>,
    onAddStory: () -> Unit,
    onStoryClick: (Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "add_story") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clickable(onClick = onAddStory)
                    .testTag("add_story_button"),
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    VyroAvatar(
                        avatarData = myProfile.avatarData,
                        name = myProfile.fullName.ifBlank { myProfile.username },
                        size = 58.dp,
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(VyroBrushes.primaryGradient)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add story",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Your Story",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        items(stories.indices.toList(), key = { stories[it].id }) { index ->
            val story = stories[index]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clickable { onStoryClick(index) }
                    .testTag("story_item_${story.id}"),
            ) {
                VyroAvatar(
                    avatarData = story.authorAvatar,
                    name = story.authorName.ifBlank { story.authorUsername },
                    size = 54.dp,
                    showRing = true,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = story.authorUsername,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AnnouncementBanner(announcement: Announcement) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.Campaign,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = announcement.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}
