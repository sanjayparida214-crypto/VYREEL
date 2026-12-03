package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocalAppPreferences
import com.example.data.PreferencesRepository
import com.example.data.friendlyFirestoreMessage
import com.example.data.model.AdminLog
import com.example.data.model.Announcement
import com.example.data.model.BlockedUser
import com.example.data.model.ChatMessage
import com.example.data.model.Comment
import com.example.data.model.Conversation
import com.example.data.model.FollowRecord
import com.example.data.model.HiddenPost
import com.example.data.model.MutedUser
import com.example.data.model.NotificationItem
import com.example.data.model.Post
import com.example.data.model.PrivateAccountInfo
import com.example.data.model.Reel
import com.example.data.model.SafetyReport
import com.example.data.model.SavedCollection
import com.example.data.model.SavedPost
import com.example.data.model.Story
import com.example.data.model.StoryView
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.SocialFeedRepository
import com.example.data.repository.SocialGraphRepository
import com.example.ui.auth.PhoneAuthHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class VyroViewModel(
    private val feedRepo: SocialFeedRepository,
    private val graphRepo: SocialGraphRepository,
    private val prefsRepo: PreferencesRepository,
    val currentUserId: String,
    val currentUserEmail: String?,
    val currentUserDisplayName: String?,
    val currentUserPhone: String? = null,
) : ViewModel() {

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _liveEmail = MutableStateFlow(Firebase.auth.currentUser?.email ?: currentUserEmail)
    val liveEmail: StateFlow<String?> = _liveEmail.asStateFlow()

    private val _livePhoneNumber = MutableStateFlow(Firebase.auth.currentUser?.phoneNumber ?: currentUserPhone)
    val livePhoneNumber: StateFlow<String?> = _livePhoneNumber.asStateFlow()

    private val _linkedProviders = MutableStateFlow(PhoneAuthHelper.currentProviderIds())
    val linkedProviders: StateFlow<List<String>> = _linkedProviders.asStateFlow()

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds: StateFlow<Set<String>> = _likedPostIds.asStateFlow()

    private val _likedReelIds = MutableStateFlow<Set<String>>(emptySet())
    val likedReelIds: StateFlow<Set<String>> = _likedReelIds.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private fun <T> Flow<T>.toSafeUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(friendlyFirestoreMessage(rootError, "Unable to load $label")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val preferences: StateFlow<LocalAppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalAppPreferences())

    val myProfileState: StateFlow<UiState<UserProfile?>> = feedRepo.observeMyProfile(currentUserId)
        .toSafeUiState("profile")

    val privateAccountState: StateFlow<UiState<PrivateAccountInfo?>> = feedRepo.observePrivateAccount(currentUserId)
        .toSafeUiState("account settings")

    val activeProfilesState: StateFlow<UiState<List<UserProfile>>> = feedRepo.observeActiveProfiles(currentUserId)
        .toSafeUiState("creators")

    val publicPostsState: StateFlow<UiState<List<Post>>> = feedRepo.observePublicPosts(currentUserId)
        .toSafeUiState("feed")

    val myPostsState: StateFlow<UiState<List<Post>>> = feedRepo.observeMyPosts(currentUserId)
        .toSafeUiState("your posts")

    val reelsState: StateFlow<UiState<List<Reel>>> = feedRepo.observeReels(currentUserId)
        .toSafeUiState("reels")

    val storiesState: StateFlow<UiState<List<Story>>> = feedRepo.observeActiveStories(currentUserId)
        .toSafeUiState("stories")

    val myFollowingState: StateFlow<UiState<List<FollowRecord>>> = graphRepo.observeMyFollowing(currentUserId)
        .toSafeUiState("following")

    val myFollowersState: StateFlow<UiState<List<FollowRecord>>> = graphRepo.observeMyFollowers(currentUserId)
        .toSafeUiState("followers")

    val conversationsState: StateFlow<UiState<List<Conversation>>> = graphRepo.observeConversations(currentUserId)
        .toSafeUiState("messages")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> = graphRepo.observeNotifications(currentUserId)
        .toSafeUiState("notifications")

    val savedPostsState: StateFlow<UiState<List<SavedPost>>> = graphRepo.observeSavedPosts(currentUserId)
        .toSafeUiState("saved posts")

    val collectionsState: StateFlow<UiState<List<SavedCollection>>> = graphRepo.observeCollections(currentUserId)
        .toSafeUiState("collections")

    val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> = graphRepo.observeBlockedUsers(currentUserId)
        .toSafeUiState("blocked users")

    val mutedUsersState: StateFlow<UiState<List<MutedUser>>> = graphRepo.observeMutedUsers(currentUserId)
        .toSafeUiState("muted users")

    val hiddenPostsState: StateFlow<UiState<List<HiddenPost>>> = graphRepo.observeHiddenPosts(currentUserId)
        .toSafeUiState("hidden posts")

    val announcementsState: StateFlow<UiState<List<Announcement>>> = graphRepo.observeAnnouncements(currentUserId)
        .toSafeUiState("announcements")

    val adminReportsState: StateFlow<UiState<List<SafetyReport>>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) graphRepo.observeAllReportsForAdmin(currentUserId) else flowOf(emptyList())
        }
        .toSafeUiState("reports")

    val adminLogsState: StateFlow<UiState<List<AdminLog>>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) graphRepo.observeAdminLogs(currentUserId) else flowOf(emptyList())
        }
        .toSafeUiState("admin logs")

    init {
        viewModelScope.launch {
            _isAdmin.value = graphRepo.checkIsAdmin()
        }
    }

    fun emitMessage(message: String) {
        _snackbar.tryEmit(message)
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _isRefreshing.value = true
            kotlinx.coroutines.delay(550)
            _isRefreshing.value = false
        }
    }

    // --- PREFERENCES ---

    fun setThemeMode(mode: String) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setLowDataMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setLowDataMode(enabled)
            emitMessage(if (enabled) "Low-data mode enabled" else "Standard media quality restored")
        }
    }

    fun setLanguage(language: String) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            emitMessage("Language updated to $language")
        }
    }

    fun addRecentSearch(query: String) {
        viewModelScope.launch { prefsRepo.addRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            prefsRepo.clearRecentSearches()
            emitMessage("Search history cleared")
        }
    }

    // --- PROFILE & ONBOARDING ---

    suspend fun checkUsernameAvailability(handle: String): Result<Boolean> =
        feedRepo.isUsernameAvailable(handle, currentUserId)

    fun refreshAndSyncAuthIdentity() {
        val user = Firebase.auth.currentUser ?: return
        val email = user.email?.takeIf { it.isNotBlank() } ?: currentUserEmail
        val phone = user.phoneNumber?.takeIf { it.isNotBlank() } ?: currentUserPhone
        val providers = PhoneAuthHelper.currentProviderIds()
        _liveEmail.value = email
        _livePhoneNumber.value = phone
        _linkedProviders.value = providers
        viewModelScope.launch {
            feedRepo.syncVerifiedAuthInfo(
                email = email,
                phoneNumber = phone,
                phoneVerified = !phone.isNullOrBlank(),
                linkedProviders = providers,
            )
        }
    }

    fun completeProfileSetup(
        username: String,
        fullName: String,
        bio: String,
        avatarData: String?,
        privateAccount: Boolean,
        birthYear: Int,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            val email = user?.email?.takeIf { it.isNotBlank() } ?: currentUserEmail
            val phone = user?.phoneNumber?.takeIf { it.isNotBlank() } ?: currentUserPhone
            val providers = PhoneAuthHelper.currentProviderIds()
            _liveEmail.value = email
            _livePhoneNumber.value = phone
            _linkedProviders.value = providers

            val result = feedRepo.completeProfileSetup(
                usernameRaw = username,
                fullName = fullName,
                bio = bio,
                avatarData = avatarData,
                privateAccount = privateAccount,
                birthYear = birthYear,
                email = email,
                phoneNumber = phone,
                phoneVerified = !phone.isNullOrBlank(),
                linkedProviders = providers,
            )
            result.fold(
                onSuccess = {
                    emitMessage("Welcome to VYREEL, @$username!")
                    onSuccess()
                },
                onFailure = { onError(friendlyFirestoreMessage(it, it.message ?: "Could not save profile.")) },
            )
        }
    }

    fun updateProfile(
        fullName: String,
        bio: String,
        location: String,
        website: String,
        avatarData: String?,
        privateAccount: Boolean,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            feedRepo.updateProfile(fullName, bio, location, website, avatarData, privateAccount).fold(
                onSuccess = {
                    emitMessage("Profile updated")
                    onComplete()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update profile.")) },
            )
        }
    }

    fun updatePrivacySettings(
        privateAccount: Boolean,
        showActivityStatus: Boolean,
        allowMessagesFrom: String,
        allowCommentsFrom: String,
        storyPrivacy: String,
    ) {
        viewModelScope.launch {
            feedRepo.updatePrivacySettings(privateAccount, showActivityStatus, allowMessagesFrom, allowCommentsFrom, storyPrivacy).fold(
                onSuccess = { emitMessage("Privacy settings saved") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not save privacy settings.")) },
            )
        }
    }

    fun updateNotificationPrefs(
        likes: Boolean,
        comments: Boolean,
        follows: Boolean,
        messages: Boolean,
        announcements: Boolean,
    ) {
        viewModelScope.launch {
            feedRepo.updateNotificationPreferences(likes, comments, follows, messages, announcements).fold(
                onSuccess = { emitMessage("Notification preferences saved") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update notifications.")) },
            )
        }
    }

    // --- POSTS, COMMENTS & LIKES ---

    fun createPost(
        author: UserProfile,
        caption: String,
        mediaItems: List<String>,
        mediaType: String,
        accentKey: String,
        location: String,
        taggedUsernames: List<String>,
        visibility: String,
        isDraft: Boolean,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            feedRepo.createPost(author, caption, mediaItems, mediaType, accentKey, location, taggedUsernames, visibility, isDraft).fold(
                onSuccess = {
                    emitMessage(if (isDraft) "Saved to drafts" else "Post shared to VYREEL!")
                    onSuccess()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, it.message ?: "Could not publish post.")) },
            )
        }
    }

    fun updatePost(postId: String, caption: String, location: String, visibility: String, publishDraft: Boolean = false, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            feedRepo.updatePost(postId, caption, location, visibility, publishDraft).fold(
                onSuccess = {
                    emitMessage(if (publishDraft) "Draft published!" else "Post updated")
                    onSuccess()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update post.")) },
            )
        }
    }

    fun deletePost(post: Post) {
        viewModelScope.launch {
            feedRepo.deletePost(post).fold(
                onSuccess = { emitMessage("Post deleted") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not delete post.")) },
            )
        }
    }

    fun syncPostLikeState(postId: String) {
        viewModelScope.launch {
            if (feedRepo.hasLikedPost(postId, currentUserId)) {
                _likedPostIds.value = _likedPostIds.value + postId
            }
        }
    }

    fun togglePostLike(post: Post, actor: UserProfile) {
        val currentlyLiked = post.id in _likedPostIds.value
        _likedPostIds.value = if (currentlyLiked) _likedPostIds.value - post.id else _likedPostIds.value + post.id
        viewModelScope.launch {
            feedRepo.togglePostLike(post, actor, currentlyLiked).fold(
                onSuccess = { nowLiked ->
                    if (nowLiked && post.authorId != currentUserId) {
                        graphRepo.sendNotification(
                            recipientId = post.authorId,
                            actor = actor,
                            type = "like",
                            targetId = post.id,
                            message = "@${actor.username} liked your post",
                        )
                    }
                },
                onFailure = {
                    // Revert optimistic toggle
                    _likedPostIds.value = if (currentlyLiked) _likedPostIds.value + post.id else _likedPostIds.value - post.id
                    emitMessage(friendlyFirestoreMessage(it, "Could not update like."))
                },
            )
        }
    }

    fun incrementPostShares(post: Post) {
        viewModelScope.launch { feedRepo.incrementPostShares(post) }
    }

    fun observeComments(postId: String): Flow<UiState<List<Comment>>> =
        feedRepo.observeComments(postId, currentUserId)
            .map<List<Comment>, UiState<List<Comment>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(friendlyFirestoreMessage(firestoreError ?: error, "Unable to load comments")))
            }

    fun addComment(post: Post, actor: UserProfile, text: String, parentCommentId: String? = null) {
        viewModelScope.launch {
            feedRepo.addComment(post, actor, text, parentCommentId).fold(
                onSuccess = {
                    if (post.authorId != currentUserId) {
                        graphRepo.sendNotification(
                            recipientId = post.authorId,
                            actor = actor,
                            type = if (parentCommentId != null) "reply" else "comment",
                            targetId = post.id,
                            message = "@${actor.username} commented: ${text.take(60)}",
                        )
                    }
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not post comment.")) },
            )
        }
    }

    fun deleteComment(post: Post, commentId: String) {
        viewModelScope.launch {
            feedRepo.deleteComment(post, commentId).fold(
                onSuccess = { emitMessage("Comment deleted") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not delete comment.")) },
            )
        }
    }

    fun likeComment(postId: String, comment: Comment) {
        viewModelScope.launch { feedRepo.likeComment(postId, comment) }
    }

    // --- REELS & STORIES ---

    fun createReel(
        author: UserProfile,
        caption: String,
        mediaData: String?,
        audioTitle: String,
        accentKey: String,
        durationSec: Int,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            feedRepo.createReel(author, caption, mediaData, audioTitle, accentKey, durationSec).fold(
                onSuccess = {
                    emitMessage("Reel published!")
                    onSuccess()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, it.message ?: "Could not publish reel.")) },
            )
        }
    }

    fun toggleReelLike(reel: Reel, actor: UserProfile) {
        val currentlyLiked = reel.id in _likedReelIds.value
        _likedReelIds.value = if (currentlyLiked) _likedReelIds.value - reel.id else _likedReelIds.value + reel.id
        viewModelScope.launch {
            feedRepo.toggleReelLike(reel, currentlyLiked).fold(
                onSuccess = { nowLiked ->
                    if (nowLiked && reel.authorId != currentUserId) {
                        graphRepo.sendNotification(
                            recipientId = reel.authorId,
                            actor = actor,
                            type = "like",
                            targetId = reel.id,
                            message = "@${actor.username} liked your reel",
                        )
                    }
                },
                onFailure = {
                    _likedReelIds.value = if (currentlyLiked) _likedReelIds.value + reel.id else _likedReelIds.value - reel.id
                    emitMessage(friendlyFirestoreMessage(it, "Could not update reel like."))
                },
            )
        }
    }

    fun markReelViewed(reel: Reel) {
        viewModelScope.launch { feedRepo.incrementReelView(reel) }
    }

    fun createStory(
        author: UserProfile,
        storyType: String,
        mediaData: String?,
        textContent: String,
        gradientKey: String,
        musicLabel: String,
        privacy: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            feedRepo.createStory(author, storyType, mediaData, textContent, gradientKey, musicLabel, privacy).fold(
                onSuccess = {
                    emitMessage("Story posted for 24 hours!")
                    onSuccess()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, it.message ?: "Could not share story.")) },
            )
        }
    }

    fun recordStoryView(story: Story, viewer: UserProfile, reaction: String? = null) {
        viewModelScope.launch {
            feedRepo.recordStoryView(story, viewer, reaction)
            if (!reaction.isNullOrBlank() && story.authorId != currentUserId) {
                graphRepo.sendNotification(
                    recipientId = story.authorId,
                    actor = viewer,
                    type = "story_reply",
                    targetId = story.id,
                    message = "@${viewer.username} reacted $reaction to your story",
                )
            }
        }
    }

    fun replyToStory(story: Story, sender: UserProfile, targetProfile: UserProfile?, replyText: String) {
        val clean = replyText.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            if (targetProfile != null && story.authorId != currentUserId) {
                graphRepo.getOrCreateConversation(sender, targetProfile).onSuccess { convoId ->
                    val convo = Conversation(
                        id = convoId,
                        participantIds = listOf(currentUserId, targetProfile.userId).sorted(),
                    )
                    graphRepo.sendMessage(convo, sender, "Replied to story: $clean")
                }
            }
            graphRepo.sendNotification(
                recipientId = story.authorId,
                actor = sender,
                type = "story_reply",
                targetId = story.id,
                message = "@${sender.username} replied to your story: ${clean.take(60)}",
            )
            emitMessage("Reply sent")
        }
    }

    fun observeStoryViewers(storyId: String): Flow<List<StoryView>> =
        feedRepo.observeStoryViewers(storyId, currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }

    // --- FOLLOWS ---

    fun followOrUnfollow(actor: UserProfile, target: UserProfile, existingFollow: FollowRecord?) {
        viewModelScope.launch {
            if (existingFollow == null) {
                graphRepo.followUser(actor, target).fold(
                    onSuccess = { status ->
                        emitMessage(if (status == "pending") "Follow request sent" else "Following @${target.username}")
                    },
                    onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not follow user.")) },
                )
            } else {
                graphRepo.unfollowUser(actor, target, existingFollow.status == "accepted").fold(
                    onSuccess = {
                        emitMessage(if (existingFollow.status == "pending") "Request cancelled" else "Unfollowed @${target.username}")
                    },
                    onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update follow.")) },
                )
            }
        }
    }

    fun respondToFollowRequest(record: FollowRecord, me: UserProfile, accept: Boolean) {
        viewModelScope.launch {
            graphRepo.respondToFollowRequest(record, me, accept).fold(
                onSuccess = { emitMessage(if (accept) "Accepted @${record.followerUsername}" else "Request removed") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update request.")) },
            )
        }
    }

    // --- DIRECT MESSAGES ---

    fun startConversation(me: UserProfile, other: UserProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            val isRequest = other.allowMessagesFrom == "followers"
            graphRepo.getOrCreateConversation(me, other, isRequest).fold(
                onSuccess = { onOpened(it) },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Unable to open conversation.")) },
            )
        }
    }

    fun observeMessages(conversationId: String): Flow<UiState<List<ChatMessage>>> =
        graphRepo.observeMessages(conversationId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(friendlyFirestoreMessage(firestoreError ?: error, "Unable to load chat")))
            }

    fun sendMessage(conversation: Conversation, sender: UserProfile, text: String, mediaData: String? = null) {
        viewModelScope.launch {
            graphRepo.sendMessage(conversation, sender, text, mediaData).onFailure {
                emitMessage(friendlyFirestoreMessage(it, "Message failed to send."))
            }
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            graphRepo.deleteMessage(conversationId, messageId).fold(
                onSuccess = { emitMessage("Message deleted") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not delete message.")) },
            )
        }
    }

    fun setTypingIndicator(conversationId: String, isTyping: Boolean) {
        viewModelScope.launch {
            graphRepo.setTypingIndicator(conversationId, if (isTyping) currentUserId else "")
        }
    }

    fun toggleMuteConversation(conversation: Conversation) {
        viewModelScope.launch {
            graphRepo.toggleMuteConversation(conversation).fold(
                onSuccess = { muted -> emitMessage(if (muted) "Conversation muted" else "Conversation unmuted") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update mute state.")) },
            )
        }
    }

    fun markMessagesRead(conversationId: String, messages: List<ChatMessage>) {
        viewModelScope.launch { graphRepo.markMessagesRead(conversationId, messages) }
    }

    // --- NOTIFICATIONS, SAVES & SAFETY ---

    fun markAllNotificationsRead(items: List<NotificationItem>) {
        viewModelScope.launch {
            graphRepo.markAllNotificationsRead(items).onSuccess { emitMessage("All notifications marked read") }
        }
    }

    fun toggleSavePost(post: Post, isCurrentlySaved: Boolean, collectionId: String = "all") {
        viewModelScope.launch {
            if (isCurrentlySaved) {
                graphRepo.unsavePost(post.id).fold(
                    onSuccess = { emitMessage("Removed from saved") },
                    onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not remove bookmark.")) },
                )
            } else {
                graphRepo.savePost(post, collectionId).fold(
                    onSuccess = { emitMessage("Saved privately") },
                    onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not save post.")) },
                )
            }
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            graphRepo.createCollection(name).fold(
                onSuccess = { emitMessage("Collection \"$name\" created") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not create collection.")) },
            )
        }
    }

    fun blockUser(targetUid: String, targetUsername: String) {
        viewModelScope.launch {
            graphRepo.blockUser(targetUid, targetUsername).fold(
                onSuccess = { emitMessage("Blocked @$targetUsername") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not block user.")) },
            )
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            graphRepo.unblockUser(targetUid).fold(
                onSuccess = { emitMessage("User unblocked") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not unblock user.")) },
            )
        }
    }

    fun muteUser(targetUid: String, targetUsername: String) {
        viewModelScope.launch {
            graphRepo.muteUser(targetUid, targetUsername).fold(
                onSuccess = { emitMessage("Muted @$targetUsername") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not mute user.")) },
            )
        }
    }

    fun unmuteUser(targetUid: String) {
        viewModelScope.launch {
            graphRepo.unmuteUser(targetUid).fold(
                onSuccess = { emitMessage("User unmuted") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not unmute user.")) },
            )
        }
    }

    fun hidePost(postId: String) {
        viewModelScope.launch {
            graphRepo.hidePost(postId).fold(
                onSuccess = { emitMessage("Post hidden from your feed") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not hide post.")) },
            )
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String) {
        viewModelScope.launch {
            graphRepo.submitReport(targetType, targetId, reason, details).fold(
                onSuccess = { emitMessage("Report submitted for moderation review") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not submit report.")) },
            )
        }
    }

    // --- ADMIN MODERATION ---

    fun adminSetUserStatus(targetUid: String, status: String, note: String) {
        viewModelScope.launch {
            graphRepo.adminSetUserStatus(targetUid, status, note).fold(
                onSuccess = { emitMessage("User status updated to $status") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Admin action failed.")) },
            )
        }
    }

    fun adminResolveReport(report: SafetyReport, status: String, removeContent: Boolean) {
        viewModelScope.launch {
            graphRepo.adminResolveReport(report, status, removeContent).fold(
                onSuccess = { emitMessage(if (removeContent) "Content removed & report resolved" else "Report marked $status") },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not update report.")) },
            )
        }
    }

    fun adminPublishAnnouncement(title: String, body: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            graphRepo.adminPublishAnnouncement(title, body).fold(
                onSuccess = {
                    emitMessage("Announcement published")
                    onSuccess()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not publish announcement.")) },
            )
        }
    }

    fun deleteAccountData(profile: UserProfile?, onComplete: () -> Unit) {
        viewModelScope.launch {
            graphRepo.deleteAccountData(profile).fold(
                onSuccess = {
                    emitMessage("Account data deleted")
                    onComplete()
                },
                onFailure = { emitMessage(friendlyFirestoreMessage(it, "Could not delete account data.")) },
            )
        }
    }

    private companion object {
        const val TAG = "VyroViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
