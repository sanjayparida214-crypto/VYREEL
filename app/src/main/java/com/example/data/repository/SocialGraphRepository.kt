package com.example.data.repository

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AdminLog
import com.example.data.model.Announcement
import com.example.data.model.BlockedUser
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FollowRecord
import com.example.data.model.HiddenPost
import com.example.data.model.MutedUser
import com.example.data.model.NotificationItem
import com.example.data.model.Post
import com.example.data.model.SafetyReport
import com.example.data.model.SavedCollection
import com.example.data.model.SavedPost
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

class SocialGraphRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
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

    // --- FOLLOWS & REQUESTS ---

    fun observeMyFollowing(uid: String): Flow<List<FollowRecord>> = flow {
        emitAll(
            db.collection("follows")
                .whereEqualTo("followerId", uid)
                .snapshots()
                .map { it.toObjects(FollowRecord::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, "follows", uid)
        )
    }

    fun observeMyFollowers(uid: String): Flow<List<FollowRecord>> = flow {
        emitAll(
            db.collection("follows")
                .whereEqualTo("followingId", uid)
                .snapshots()
                .map { it.toObjects(FollowRecord::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, "follows", uid)
        )
    }

    suspend fun followUser(actor: UserProfile, target: UserProfile): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid == target.userId) return Result.failure(IllegalArgumentException("Cannot follow yourself."))
        val followId = "${uid}_${target.userId}"
        val status = if (target.privateAccount) "pending" else "accepted"
        return try {
            val existing = db.collection("follows").document(followId).get().await()
            if (existing.exists()) return Result.success(existing.getString("status") ?: status)

            val batch = db.batch()
            batch.set(
                db.collection("follows").document(followId),
                mapOf(
                    "followerId" to uid,
                    "followingId" to target.userId,
                    "followerUsername" to actor.username,
                    "followerName" to actor.fullName.ifBlank { actor.username },
                    "followingUsername" to target.username,
                    "followingName" to target.fullName.ifBlank { target.username },
                    "status" to status,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            if (status == "accepted") {
                batch.update(
                    db.collection("profiles").document(uid),
                    mapOf("followingCount" to (actor.followingCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
                batch.update(
                    db.collection("profiles").document(target.userId),
                    mapOf("followersCount" to (target.followersCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
            batch.commit().await()
            sendNotification(
                recipientId = target.userId,
                actor = actor,
                type = if (status == "pending") "follow_request" else "follow",
                targetId = uid,
                message = if (status == "pending") "@${actor.username} requested to follow you" else "@${actor.username} started following you",
            )
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "follows/$followId")
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(actor: UserProfile, target: UserProfile, wasAccepted: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val followId = "${uid}_${target.userId}"
        return try {
            val batch = db.batch()
            batch.delete(db.collection("follows").document(followId))
            if (wasAccepted) {
                batch.update(
                    db.collection("profiles").document(uid),
                    mapOf("followingCount" to maxOf(0L, actor.followingCount - 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
                batch.update(
                    db.collection("profiles").document(target.userId),
                    mapOf("followersCount" to maxOf(0L, target.followersCount - 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "follows/$followId")
            Result.failure(e)
        }
    }

    suspend fun respondToFollowRequest(record: FollowRecord, me: UserProfile, accept: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "follows/${record.id}"
        return try {
            if (accept) {
                val batch = db.batch()
                batch.update(
                    db.collection("follows").document(record.id),
                    mapOf("status" to "accepted", "updatedAt" to FieldValue.serverTimestamp()),
                )
                batch.update(
                    db.collection("profiles").document(uid),
                    mapOf("followersCount" to (me.followersCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
                )
                batch.commit().await()
                sendNotification(
                    recipientId = record.followerId,
                    actor = me,
                    type = "follow_accepted",
                    targetId = uid,
                    message = "@${me.username} accepted your follow request",
                )
            } else {
                db.collection("follows").document(record.id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- DIRECT MESSAGES ---

    fun conversationIdFor(uidA: String, uidB: String): String =
        listOf(uidA, uidB).sorted().joinToString("_")

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, estimate)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, "conversations", uid)
        )
    }

    fun observeMessages(conversationId: String, uid: String): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, estimate)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun getOrCreateConversation(me: UserProfile, other: UserProfile, isRequest: Boolean = false): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val convoId = conversationIdFor(uid, other.userId)
        val convoRef = db.collection("conversations").document(convoId)
        return try {
            val snap = convoRef.get().await()
            if (!snap.exists()) {
                val participants = listOf(uid, other.userId).sorted()
                convoRef.set(
                    mapOf(
                        "participantIds" to participants,
                        "participantNames" to mapOf(uid to me.fullName.ifBlank { me.username }, other.userId to other.fullName.ifBlank { other.username }),
                        "participantUsernames" to mapOf(uid to me.username, other.userId to other.username),
                        "lastMessage" to "",
                        "lastSenderId" to uid,
                        "status" to if (isRequest) "request" else "active",
                        "mutedBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(convoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convoRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversation: Conversation,
        sender: UserProfile,
        text: String,
        mediaData: String? = null,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(1500)
        if (cleanText.isBlank() && mediaData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val msgRef = db.collection("conversations").document(conversation.id).collection("messages").document()
        val messageType = if (!mediaData.isNullOrBlank()) "photo" else "text"
        val preview = if (cleanText.isNotBlank()) cleanText.take(200) else "Sent a photo"
        return try {
            val payload = mapOf(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "participantIds" to conversation.participantIds,
                "text" to cleanText,
                "mediaData" to mediaData?.takeIf { it.isNotBlank() && it.length <= 175_000 },
                "messageType" to messageType,
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                db.collection("conversations").document(conversation.id),
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "status" to "active",
                    "typingUserId" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            val otherUid = conversation.participantIds.firstOrNull { it != uid }
            if (otherUid != null) {
                sendNotification(
                    recipientId = otherUid,
                    actor = sender,
                    type = "message",
                    targetId = conversation.id,
                    message = "@${sender.username}: ${preview.take(80)}",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun setTypingIndicator(conversationId: String, typingUid: String): Result<Unit> {
        val path = "conversations/$conversationId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId).update(
                mapOf("typingUserId" to typingUid, "updatedAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMuteConversation(conversation: Conversation): Result<Boolean> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val currentlyMuted = uid in conversation.mutedBy
        val nextMuted = if (currentlyMuted) conversation.mutedBy.filter { it != uid } else (conversation.mutedBy + uid).distinct().take(2)
        return try {
            db.collection("conversations").document(conversation.id).update(
                mapOf("mutedBy" to nextMuted, "updatedAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(!currentlyMuted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
            Result.failure(e)
        }
    }

    suspend fun markMessagesRead(conversationId: String, messages: List<ChatMessage>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val unread = messages.filter { it.senderId != uid && uid !in it.readBy }
        if (unread.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unread.take(20).forEach { msg ->
                batch.update(
                    db.collection("conversations").document(conversationId).collection("messages").document(msg.id),
                    mapOf("readBy" to (msg.readBy + uid).distinct().take(2)),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages")
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun sendNotification(
        recipientId: String,
        actor: UserProfile,
        type: String,
        targetId: String?,
        message: String,
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (recipientId == uid || recipientId.isBlank()) return
        val docRef = db.collection("users").document(recipientId).collection("notifications").document()
        try {
            val payload = mapOf(
                "recipientId" to recipientId,
                "actorId" to uid,
                "actorUsername" to actor.username.ifBlank { "vyreel_user" },
                "actorName" to actor.fullName.ifBlank { actor.username.ifBlank { "VYREEL User" } },
                "type" to type,
                "targetId" to targetId?.takeIf { it.isNotBlank() },
                "message" to message.take(300),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    suspend fun markAllNotificationsRead(items: List<NotificationItem>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val unread = items.filter { !it.read }
        if (unread.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unread.take(50).forEach { n ->
                batch.update(
                    db.collection("users").document(uid).collection("notifications").document(n.id),
                    mapOf("read" to true),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications")
            Result.failure(e)
        }
    }

    // --- SAVED POSTS & PRIVATE COLLECTIONS ---

    fun observeSavedPosts(uid: String): Flow<List<SavedPost>> = flow {
        val path = "users/$uid/savedPosts"
        emitAll(
            db.collection("users").document(uid).collection("savedPosts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedPost::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeCollections(uid: String): Flow<List<SavedCollection>> = flow {
        val path = "users/$uid/collections"
        emitAll(
            db.collection("users").document(uid).collection("collections")
                .snapshots()
                .map { snap -> snap.toObjects(SavedCollection::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun savePost(post: Post, collectionId: String = "all"): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val savedRef = db.collection("users").document(uid).collection("savedPosts").document(post.id)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "postId" to post.id,
                "collectionId" to collectionId.ifBlank { "all" },
                "postCaption" to post.caption.take(300),
                "postAuthorUsername" to post.authorUsername,
                "postMediaPreview" to post.mediaItems.firstOrNull()?.takeIf { it.length <= 175_000 },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            val batch = db.batch()
            batch.set(savedRef, payload)
            batch.update(
                db.collection("posts").document(post.id),
                mapOf("savesCount" to (post.savesCount + 1L), "updatedAt" to FieldValue.serverTimestamp()),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, savedRef.path)
            Result.failure(e)
        }
    }

    suspend fun unsavePost(postId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/savedPosts/$postId"
        return try {
            db.collection("users").document(uid).collection("savedPosts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createCollection(name: String): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val clean = name.trim().take(60)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Collection name is required."))
        val docRef = db.collection("users").document(uid).collection("collections").document()
        return try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to clean,
                    "itemCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- SAFETY, BLOCKING, MUTING, HIDING, REPORTS ---

    fun observeBlockedUsers(uid: String): Flow<List<BlockedUser>> = flow {
        emitAll(
            db.collection("users").document(uid).collection("blockedUsers")
                .snapshots()
                .map { it.toObjects(BlockedUser::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, "users/$uid/blockedUsers", uid)
        )
    }

    fun observeMutedUsers(uid: String): Flow<List<MutedUser>> = flow {
        emitAll(
            db.collection("users").document(uid).collection("mutedUsers")
                .snapshots()
                .map { it.toObjects(MutedUser::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, "users/$uid/mutedUsers", uid)
        )
    }

    fun observeHiddenPosts(uid: String): Flow<List<HiddenPost>> = flow {
        emitAll(
            db.collection("users").document(uid).collection("hiddenPosts")
                .snapshots()
                .map { it.toObjects(HiddenPost::class.java, estimate) }
                .logAndRethrow(OperationType.LIST, "users/$uid/hiddenPosts", uid)
        )
    }

    suspend fun blockUser(targetUid: String, targetUsername: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/blockedUsers/$targetUid"
        return try {
            db.collection("users").document(uid).collection("blockedUsers").document(targetUid).set(
                mapOf(
                    "userId" to uid,
                    "blockedUserId" to targetUid,
                    "blockedUsername" to targetUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("blockedUsers").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/blockedUsers/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun muteUser(targetUid: String, targetUsername: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("mutedUsers").document(targetUid).set(
                mapOf(
                    "userId" to uid,
                    "mutedUserId" to targetUid,
                    "mutedUsername" to targetUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/mutedUsers/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun unmuteUser(targetUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("mutedUsers").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/mutedUsers/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun hidePost(postId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("hiddenPosts").document(postId).set(
                mapOf("userId" to uid, "postId" to postId, "createdAt" to FieldValue.serverTimestamp()),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/hiddenPosts/$postId")
            Result.failure(e)
        }
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("reports").document()
        return try {
            val payload = mapOf(
                "reporterId" to uid,
                "targetType" to targetType,
                "targetId" to targetId,
                "reason" to reason,
                "details" to details.trim().take(600).takeIf { it.isNotEmpty() },
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- ANNOUNCEMENTS & ADMIN MODERATION ---

    fun observeAnnouncements(uid: String): Flow<List<Announcement>> = flow {
        emitAll(
            db.collection("announcements")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Announcement::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, "announcements", uid)
        )
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.email == "sanjayparida214@gmail.com" && user.isEmailVerified) return true
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    fun observeAllReportsForAdmin(uid: String): Flow<List<SafetyReport>> = flow {
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SafetyReport::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, "reports", uid)
        )
    }

    fun observeAdminLogs(uid: String): Flow<List<AdminLog>> = flow {
        emitAll(
            db.collection("adminLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminLog::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, "adminLogs", uid)
        )
    }

    suspend fun adminSetUserStatus(targetUid: String, status: String, note: String): Result<Unit> {
        val adminUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("profiles").document(targetUid),
                mapOf("accountStatus" to status, "updatedAt" to FieldValue.serverTimestamp()),
            )
            batch.set(
                db.collection("adminLogs").document(),
                mapOf(
                    "adminId" to adminUid,
                    "action" to "set_user_$status",
                    "targetType" to "user",
                    "targetId" to targetUid,
                    "note" to note.take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "profiles/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun adminResolveReport(report: SafetyReport, newStatus: String, removeContent: Boolean): Result<Unit> {
        val adminUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("reports").document(report.id),
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp()),
            )
            if (removeContent) {
                when (report.targetType) {
                    "post" -> batch.update(
                        db.collection("posts").document(report.targetId),
                        mapOf("status" to "removed", "updatedAt" to FieldValue.serverTimestamp()),
                    )
                    "reel" -> batch.update(
                        db.collection("reels").document(report.targetId),
                        mapOf("status" to "removed", "updatedAt" to FieldValue.serverTimestamp()),
                    )
                    "user" -> batch.update(
                        db.collection("profiles").document(report.targetId),
                        mapOf("accountStatus" to "suspended", "updatedAt" to FieldValue.serverTimestamp()),
                    )
                }
            }
            batch.set(
                db.collection("adminLogs").document(),
                mapOf(
                    "adminId" to adminUid,
                    "action" to if (removeContent) "remove_${report.targetType}" else "report_$newStatus",
                    "targetType" to report.targetType,
                    "targetId" to report.targetId,
                    "note" to "Report ${report.id} (${report.reason})",
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/${report.id}")
            Result.failure(e)
        }
    }

    suspend fun adminPublishAnnouncement(title: String, body: String): Result<Unit> {
        val adminUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(1000)
        if (cleanTitle.isBlank() || cleanBody.isBlank()) {
            return Result.failure(IllegalArgumentException("Title and message are required."))
        }
        val docRef = db.collection("announcements").document()
        return try {
            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "authorId" to adminUid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                db.collection("adminLogs").document(),
                mapOf(
                    "adminId" to adminUid,
                    "action" to "publish_announcement",
                    "targetType" to "announcement",
                    "targetId" to docRef.id,
                    "note" to cleanTitle,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountData(profile: UserProfile?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val batch = db.batch()
            batch.delete(db.collection("profiles").document(uid))
            batch.delete(db.collection("users").document(uid).collection("private").document("account"))
            if (profile != null && profile.usernameLower.isNotBlank()) {
                batch.delete(db.collection("usernames").document(profile.usernameLower))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "profiles/$uid")
            Result.failure(e)
        }
    }
}
