package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val fullName: String = "",
    val bio: String = "",
    val location: String = "",
    val website: String = "",
    val avatarData: String = "",
    val privateAccount: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    val accountStatus: String = "active",
    val showActivityStatus: Boolean = true,
    val allowMessagesFrom: String = "everyone",
    val allowCommentsFrom: String = "everyone",
    val storyPrivacy: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateAccountInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val phoneVerified: Boolean = false,
    val linkedProviders: List<String> = emptyList(),
    val ageVerified: Boolean = false,
    val birthYear: Long = 2000L,
    val tosAccepted: Boolean = false,
    val notifyLikes: Boolean = true,
    val notifyComments: Boolean = true,
    val notifyFollows: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyAnnouncements: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val caption: String = "",
    val hashtags: List<String> = emptyList(),
    val mediaItems: List<String> = emptyList(),
    val mediaType: String = "text", // photo, carousel, video, text
    val accentKey: String = "violet_pulse",
    val location: String = "",
    val taggedUsernames: List<String> = emptyList(),
    val visibility: String = "public", // public, followers, private
    val status: String = "published", // published, draft, removed
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val savesCount: Long = 0L,
    val sharesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Comment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val text: String = "",
    val parentCommentId: String = "",
    val likesCount: Long = 0L,
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Reel(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val caption: String = "",
    val hashtags: List<String> = emptyList(),
    val mediaData: String = "",
    val audioTitle: String = "Original Audio",
    val accentKey: String = "electric_cyan",
    val durationSec: Long = 15L,
    val status: String = "published",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val viewsCount: Long = 0L,
    val savesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val storyType: String = "text", // photo, text
    val mediaData: String = "",
    val textContent: String = "",
    val gradientKey: String = "aurora_magenta",
    val musicLabel: String = "",
    val privacy: String = "public",
    val status: String = "active",
    val expiresAtMillis: Long = 0L,
    val viewsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StoryView(
    @DocumentId val id: String = "",
    val storyId: String = "",
    val storyAuthorId: String = "",
    val viewerId: String = "",
    val viewerUsername: String = "",
    val viewerName: String = "",
    val reaction: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FollowRecord(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    val followerUsername: String = "",
    val followerName: String = "",
    val followingUsername: String = "",
    val followingName: String = "",
    val status: String = "accepted", // accepted, pending
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantUsernames: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    val status: String = "active", // active, request
    val typingUserId: String = "",
    val mutedBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    val mediaData: String = "",
    val messageType: String = "text", // text, photo
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val actorName: String = "",
    val type: String = "like",
    val targetId: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val collectionId: String = "all",
    val postCaption: String = "",
    val postAuthorUsername: String = "",
    val postMediaPreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedCollection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val itemCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUserId: String = "",
    val blockedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MutedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mutedUserId: String = "",
    val mutedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class HiddenPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SafetyReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "post",
    val targetId: String = "",
    val reason: String = "spam",
    val details: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val authorId: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminLog(
    @DocumentId val id: String = "",
    val adminId: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

object ReportReasons {
    val all: List<Pair<String, String>> = listOf(
        "spam" to "Spam or misleading",
        "harassment" to "Harassment or bullying",
        "hate" to "Hate speech or abuse",
        "nudity" to "Nudity or sexual content",
        "violence" to "Violence or dangerous content",
        "fake_account" to "Fake account or impersonation",
        "copyright" to "Copyright violation",
        "other" to "Other safety concern",
    )
}

object AccentThemes {
    val keys: List<Pair<String, String>> = listOf(
        "violet_pulse" to "Violet Pulse",
        "electric_cyan" to "Electric Cyan",
        "aurora_magenta" to "Aurora Magenta",
        "midnight_indigo" to "Midnight Indigo",
        "sunset_prism" to "Sunset Prism",
        "emerald_wave" to "Emerald Wave",
    )
}
