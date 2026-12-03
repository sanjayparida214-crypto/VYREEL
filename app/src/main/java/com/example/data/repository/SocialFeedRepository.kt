package com.example.data.repository

import com.example.data.MediaUtils
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.Comment
import com.example.data.model.Post
import com.example.data.model.PrivateAccountInfo
import com.example.data.model.Reel
import com.example.data.model.Story
import com.example.data.model.StoryView
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SocialFeedRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- PROFILES & USERNAME REGISTRY ---

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "profiles/$uid"
        emitAll(
            db.collection("profiles").document(uid)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(UserProfile::class.java, estimate) else null }
                .logAndRethrow(OperationType.GET, path, uid)
        )
    }

    fun observePrivateAccount(uid: String): Flow<PrivateAccountInfo?> = flow {
        val path = "users/$uid/private/account"
        emitAll(
            db.collection("users").document(uid).collection("private").document("account")
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toObject(PrivateAccountInfo::class.java, estimate) else null }
                .logAndRethrow(OperationType.GET, path, uid)
        )
    }

    fun observeActiveProfiles(uid: String): Flow<List<UserProfile>> = flow {
        val path = "profiles"
        emitAll(
            db.collection("profiles")
                .whereEqualTo("accountStatus", "active")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, estimate)
                        .sortedByDescending { it.followersCount }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun isUsernameAvailable(rawHandle: String, currentUid: String): Result<Boolean> {
        val handle = MediaUtils.sanitizeUsername(rawHandle)
        if (!MediaUtils.isValidUsername(handle)) return Result.success(false)
        val path = "usernames/$handle"
        return try {
            requireUserId()
            val snap = db.collection("usernames").document(handle).get().await()
            val available = !snap.exists() || snap.getString("userId") == currentUid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun completeProfileSetup(
        usernameRaw: String,
        fullName: String,
        bio: String,
        avatarData: String?,
        privateAccount: Boolean,
        birthYear: Int,
        email: String?,
        phoneNumber: String? = null,
        phoneVerified: Boolean = false,
        linkedProviders: List<String> = emptyList(),
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val handle = MediaUtils.sanitizeUsername(usernameRaw)
        if (!MediaUtils.isValidUsername(handle)) {
            return Result.failure(IllegalArgumentException("Username must be 3-24 lowercase letters, numbers, or underscores."))
        }
        val cleanName = fullName.trim().take(80)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Full name is required."))
        }
        if (birthYear !in 1900..2013) {
            return Result.failure(IllegalArgumentException("You must be at least 13 years old to join VYREEL."))
        }
        return try {
            val usernameDoc = db.collection("usernames").document(handle).get().await()
            if (usernameDoc.exists() && usernameDoc.getString("userId") != uid) {
                return Result.failure(IllegalStateException("That username is already taken."))
            }

            val profilePayload = mapOf(
                "userId" to uid,
                "username" to handle,
                "usernameLower" to handle,
                "fullName" to cleanName,
                "bio" to bio.trim().take(220),
                "avatarData" to avatarData?.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "privateAccount" to privateAccount,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "postsCount" to 0L,
                "accountStatus" to "active",
                "showActivityStatus" to true,
                "allowMessagesFrom" to "everyone",
                "allowCommentsFrom" to "everyone",
                "storyPrivacy" to if (privateAccount) "followers" else "public",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val cleanPhone = phoneNumber?.trim()?.takeIf { it.isNotBlank() }?.take(24)
            val cleanProviders = linkedProviders.filter { it.isNotBlank() }.distinct().take(5)
            val privatePayload = mapOf(
                "userId" to uid,
                "email" to email?.trim()?.takeIf { it.isNotBlank() }?.take(160),
                "phoneNumber" to cleanPhone,
                "phoneVerified" to (phoneVerified && cleanPhone != null),
                "linkedProviders" to cleanProviders,
                "ageVerified" to true,
                "birthYear" to birthYear.toLong(),
                "tosAccepted" to true,
                "notifyLikes" to true,
                "notifyComments" to true,
                "notifyFollows" to true,
                "notifyMessages" to true,
                "notifyAnnouncements" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val reservationPayload = mapOf(
                "userId" to uid,
                "username" to handle,
                "createdAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            if (!usernameDoc.exists()) {
                batch.set(db.collection("usernames").document(handle), reservationPayload)
            }
            batch.set(db.collection("profiles").document(uid), profilePayload)
            batch.set(
                db.collection("users").document(uid).collection("private").document("account"),
                privatePayload,
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun syncVerifiedAuthInfo(
        email: String?,
        phoneNumber: String?,
        phoneVerified: Boolean,
        linkedProviders: List<String>,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("private").document("account")
        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                return Result.success(Unit)
            }
            val updates = mutableMapOf<String, Any>(
                "phoneVerified" to (phoneVerified && !phoneNumber.isNullOrBlank()),
                "linkedProviders" to linkedProviders.filter { it.isNotBlank() }.distinct().take(5),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val cleanEmail = email?.trim()?.takeIf { it.isNotBlank() }?.take(160)
            if (cleanEmail != null) {
                updates["email"] = cleanEmail
            }
            val cleanPhone = phoneNumber?.trim()?.takeIf { it.isNotBlank() }?.take(24)
            if (cleanPhone != null) {
                updates["phoneNumber"] = cleanPhone
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        fullName: String,
        bio: String,
        location: String,
        website: String,
        avatarData: String?,
        privateAccount: Boolean,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanName = fullName.trim().take(80)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Name cannot be blank."))
        val path = "profiles/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "bio" to bio.trim().take(220),
                "location" to location.trim().take(80),
                "website" to website.trim().take(200),
                "privateAccount" to privateAccount,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (avatarData != null && avatarData.length <= 175_000) {
                updates["avatarData"] = avatarData
            }
            db.collection("profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        privateAccount: Boolean,
        showActivityStatus: Boolean,
        allowMessagesFrom: String,
        allowCommentsFrom: String,
        storyPrivacy: String,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "profiles/$uid"
        return try {
            db.collection("profiles").document(uid).update(
                mapOf(
                    "privateAccount" to privateAccount,
                    "showActivityStatus" to showActivityStatus,
                    "allowMessagesFrom" to allowMessagesFrom,
                    "allowCommentsFrom" to allowCommentsFrom,
                    "storyPrivacy" to storyPrivacy,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateNotificationPreferences(
        notifyLikes: Boolean,
        notifyComments: Boolean,
        notifyFollows: Boolean,
        notifyMessages: Boolean,
        notifyAnnouncements: Boolean,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/private/account"
        return try {
            db.collection("users").document(uid).collection("private").document("account").update(
                mapOf(
                    "notifyLikes" to notifyLikes,
                    "notifyComments" to notifyComments,
                    "notifyFollows" to notifyFollows,
                    "notifyMessages" to notifyMessages,
                    "notifyAnnouncements" to notifyAnnouncements,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- POSTS, COMMENTS & LIKES ---

    fun observePublicPosts(uid: String): Flow<List<Post>> = flow {
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("status", "published")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeMyPosts(uid: String): Flow<List<Post>> = flow {
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("authorId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, estimate)
                        .filter { it.status != "removed" }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun createPost(
        author: UserProfile,
        caption: String,
        mediaItems: List<String>,
        mediaType: String,
        accentKey: String,
        location: String,
        taggedUsernames: List<String>,
        visibility: String,
        isDraft: Boolean,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val trimmedCaption = caption.trim().take(2200)
        if (trimmedCaption.isBlank() && mediaItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add a caption or select at least one photo."))
        }
        val docRef = db.collection("posts").document()
        val hashtags = MediaUtils.extractHashtags(trimmedCaption)
        val status = if (isDraft) "draft" else "published"
        val resolvedMediaType = when {
            mediaItems.size > 1 -> "carousel"
            mediaItems.size == 1 -> if (mediaType == "video") "video" else "photo"
            else -> "text"
        }
        return try {
            val payload = mapOf(
                "authorId" to uid,
                "authorUsername" to author.username,
                "authorName" to author.fullName.ifBlank { author.username },
                "authorAvatar" to author.avatarData.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "caption" to trimmedCaption,
                "hashtags" to hashtags,
                "mediaItems" to mediaItems.take(5),
                "mediaType" to resolvedMediaType,
                "accentKey" to accentKey.ifBlank { "violet_pulse" },
                "location" to location.trim().take(100).takeIf { it.isNotEmpty() },
                "taggedUsernames" to taggedUsernames.map { MediaUtils.sanitizeUsername(it) }.filter { it.isNotEmpty() }.take(10),
                "visibility" to visibility,
                "status" to status,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "savesCount" to 0L,
                "sharesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(docRef, payload)
            if (!isDraft) {
                batch.update(
                    db.collection("profiles").document(uid),
                    mapOf("postsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePost(
        postId: String,
        caption: String,
        location: String,
        visibility: String,
        publishDraft: Boolean = false,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "posts/$postId"
        return try {
            val trimmed = caption.trim().take(2200)
            val updates = mutableMapOf<String, Any>(
                "caption" to trimmed,
                "hashtags" to MediaUtils.extractHashtags(trimmed),
                "location" to location.trim().take(100),
                "visibility" to visibility,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (publishDraft) {
                updates["status"] = "published"
            }
            db.collection("posts").document(postId).update(updates).await()
            if (publishDraft) {
                db.collection("profiles").document(uid).update(
                    mapOf("postsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(post: Post): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "posts/${post.id}"
        return try {
            val batch = db.batch()
            batch.delete(db.collection("posts").document(post.id))
            if (post.status == "published" && post.authorId == uid) {
                val nextCount = maxOf(0L, post.likesCount) // placeholder check avoided; decrement only if > 0 via profile read
                val profileSnap = db.collection("profiles").document(uid).get().await()
                val currentPosts = profileSnap.getLong("postsCount") ?: 0L
                if (currentPosts > 0L) {
                    batch.update(
                        db.collection("profiles").document(uid),
                        mapOf("postsCount" to (currentPosts - 1L), "updatedAt" to FieldValue.serverTimestamp()),
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePostLike(post: Post, actor: UserProfile, currentlyLiked: Boolean): Result<Boolean> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val likeRef = db.collection("posts").document(post.id).collection("likes").document(uid)
        val postRef = db.collection("posts").document(post.id)
        return try {
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                val nextCount = maxOf(0L, post.likesCount - 1L)
                batch.update(postRef, mapOf("likesCount" to nextCount, "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                batch.set(
                    likeRef,
                    mapOf("userId" to uid, "targetId" to post.id, "createdAt" to FieldValue.serverTimestamp()),
                )
                batch.update(postRef, mapOf("likesCount" to (post.likesCount + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(!currentlyLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likeRef.path)
            Result.failure(e)
        }
    }

    suspend fun hasLikedPost(postId: String, uid: String): Boolean {
        return try {
            db.collection("posts").document(postId).collection("likes").document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun incrementPostShares(post: Post): Result<Unit> {
        val path = "posts/${post.id}"
        return try {
            requireUserId()
            db.collection("posts").document(post.id).update(
                mapOf("sharesCount" to (post.sharesCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeComments(postId: String, uid: String): Flow<List<Comment>> = flow {
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .whereEqualTo("status", "active")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Comment::class.java, estimate)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun addComment(
        post: Post,
        author: UserProfile,
        text: String,
        parentCommentId: String? = null,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(800)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Comment cannot be empty."))
        val commentRef = db.collection("posts").document(post.id).collection("comments").document()
        return try {
            val payload = mapOf(
                "postId" to post.id,
                "authorId" to uid,
                "authorUsername" to author.username,
                "authorName" to author.fullName.ifBlank { author.username },
                "authorAvatar" to author.avatarData.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "text" to cleanText,
                "parentCommentId" to parentCommentId?.takeIf { it.isNotBlank() },
                "likesCount" to 0L,
                "status" to "active",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                db.collection("posts").document(post.id),
                mapOf("commentsCount" to (post.commentsCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, commentRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(post: Post, commentId: String): Result<Unit> {
        val path = "posts/${post.id}/comments/$commentId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("posts").document(post.id).collection("comments").document(commentId))
            batch.update(
                db.collection("posts").document(post.id),
                mapOf("commentsCount" to maxOf(0L, post.commentsCount - 1L), "updatedAt" to FieldValue.serverTimestamp()),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun likeComment(postId: String, comment: Comment): Result<Unit> {
        val path = "posts/$postId/comments/${comment.id}"
        return try {
            requireUserId()
            db.collection("posts").document(postId).collection("comments").document(comment.id).update(
                mapOf("likesCount" to (comment.likesCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- REELS ---

    fun observeReels(uid: String): Flow<List<Reel>> = flow {
        val path = "reels"
        emitAll(
            db.collection("reels")
                .whereEqualTo("status", "published")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Reel::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun createReel(
        author: UserProfile,
        caption: String,
        mediaData: String?,
        audioTitle: String,
        accentKey: String,
        durationSec: Int,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val trimmed = caption.trim().take(1000)
        if (trimmed.isBlank() && mediaData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Add a caption or cover visual for your reel."))
        }
        val docRef = db.collection("reels").document()
        return try {
            val payload = mapOf(
                "authorId" to uid,
                "authorUsername" to author.username,
                "authorName" to author.fullName.ifBlank { author.username },
                "authorAvatar" to author.avatarData.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "caption" to trimmed,
                "hashtags" to MediaUtils.extractHashtags(trimmed),
                "mediaData" to mediaData?.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "audioTitle" to audioTitle.trim().ifBlank { "Original Audio • @${author.username}" }.take(100),
                "accentKey" to accentKey.ifBlank { "electric_cyan" },
                "durationSec" to durationSec.coerceIn(5, 180).toLong(),
                "status" to "published",
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "viewsCount" to 0L,
                "savesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReelLike(reel: Reel, currentlyLiked: Boolean): Result<Boolean> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val likeRef = db.collection("reels").document(reel.id).collection("likes").document(uid)
        val reelRef = db.collection("reels").document(reel.id)
        return try {
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(reelRef, mapOf("likesCount" to maxOf(0L, reel.likesCount - 1L), "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                batch.set(likeRef, mapOf("userId" to uid, "targetId" to reel.id, "createdAt" to FieldValue.serverTimestamp()))
                batch.update(reelRef, mapOf("likesCount" to (reel.likesCount + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(!currentlyLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likeRef.path)
            Result.failure(e)
        }
    }

    suspend fun incrementReelView(reel: Reel): Result<Unit> {
        val path = "reels/${reel.id}"
        return try {
            requireUserId()
            db.collection("reels").document(reel.id).update(
                mapOf("viewsCount" to (reel.viewsCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 24-HOUR STORIES ---

    fun observeActiveStories(uid: String): Flow<List<Story>> = flow {
        val path = "stories"
        emitAll(
            db.collection("stories")
                .whereEqualTo("status", "active")
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(Story::class.java, estimate)
                        .filter { it.expiresAtMillis > now }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun createStory(
        author: UserProfile,
        storyType: String,
        mediaData: String?,
        textContent: String,
        gradientKey: String,
        musicLabel: String,
        privacy: String,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = textContent.trim().take(400)
        if (storyType == "text" && cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter text for your story."))
        }
        if (storyType == "photo" && mediaData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Choose a photo for your story."))
        }
        val docRef = db.collection("stories").document()
        val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        return try {
            val payload = mapOf(
                "authorId" to uid,
                "authorUsername" to author.username,
                "authorName" to author.fullName.ifBlank { author.username },
                "authorAvatar" to author.avatarData.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "storyType" to storyType,
                "mediaData" to mediaData?.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "textContent" to cleanText.takeIf { it.isNotEmpty() },
                "gradientKey" to gradientKey.ifBlank { "aurora_magenta" },
                "musicLabel" to musicLabel.trim().take(100).takeIf { it.isNotEmpty() },
                "privacy" to privacy,
                "status" to "active",
                "expiresAtMillis" to expiresAt,
                "viewsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordStoryView(story: Story, viewer: UserProfile, reaction: String? = null): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val viewRef = db.collection("stories").document(story.id).collection("views").document(uid)
        return try {
            val existingSnap = viewRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "storyId" to story.id,
                    "storyAuthorId" to story.authorId,
                    "viewerId" to uid,
                    "viewerUsername" to viewer.username,
                    "viewerName" to viewer.fullName.ifBlank { viewer.username },
                    "reaction" to reaction?.take(16),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                val batch = db.batch()
                batch.set(viewRef, payload)
                batch.update(
                    db.collection("stories").document(story.id),
                    mapOf("viewsCount" to (story.viewsCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
                batch.commit().await()
            } else if (!reaction.isNullOrBlank()) {
                viewRef.update(
                    mapOf("reaction" to reaction.take(16), "updatedAt" to FieldValue.serverTimestamp()),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, viewRef.path)
            Result.failure(e)
        }
    }

    fun observeStoryViewers(storyId: String, authorUid: String): Flow<List<StoryView>> = flow {
        val path = "stories/$storyId/views"
        emitAll(
            db.collection("stories").document(storyId).collection("views")
                .whereEqualTo("storyAuthorId", authorUid)
                .snapshots()
                .map { snap -> snap.toObjects(StoryView::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, path, authorUid)
        )
    }
}
