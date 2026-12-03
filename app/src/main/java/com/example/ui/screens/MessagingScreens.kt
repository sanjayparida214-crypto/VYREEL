package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MediaUtils
import com.example.data.model.Conversation
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroEmptyState
import com.example.ui.components.VyroMediaImage
import com.example.ui.components.formatRelativeTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val profilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf("active") } // active | request
    var showNewChatDialog by remember { mutableStateOf(false) }

    val blockedIds = remember(blockedState) {
        (blockedState as? UiState.Success)?.data.orEmpty().map { it.blockedUserId }.toSet()
    }
    val allOtherProfiles = remember(profilesState, blockedIds) {
        (profilesState as? UiState.Success)?.data.orEmpty()
            .filter { it.userId != viewModel.currentUserId && it.userId !in blockedIds }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Messages") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showNewChatDialog = true },
                        modifier = Modifier.testTag("inbox_new_chat_button"),
                    ) {
                        Icon(Icons.Filled.EditNote, contentDescription = "Start new conversation")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "active", onClick = { filter = "active" }, label = { Text("Primary") })
                FilterChip(selected = filter == "request", onClick = { filter = "request" }, label = { Text("Requests") })
            }

            when (val state = conversationsState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val filtered = state.data.filter { convo ->
                        val otherUid = convo.participantIds.firstOrNull { it != viewModel.currentUserId }
                        convo.status == filter && (otherUid == null || otherUid !in blockedIds)
                    }
                    if (filtered.isEmpty()) {
                        VyroEmptyState(
                            title = if (filter == "request") "No message requests" else "Your inbox is empty",
                            subtitle = "Start a private 1:1 chat with any creator on VYREEL.",
                            actionLabel = "New Message",
                            onAction = { showNewChatDialog = true },
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filtered, key = { it.id }) { convo ->
                                val otherUid = convo.participantIds.firstOrNull { it != viewModel.currentUserId }.orEmpty()
                                val otherName = convo.participantNames[otherUid].orEmpty().ifBlank { "VYREEL User" }
                                val otherHandle = convo.participantUsernames[otherUid].orEmpty()
                                val isMuted = viewModel.currentUserId in convo.mutedBy

                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenChat(convo.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VyroAvatar(avatarData = "", name = otherName, size = 48.dp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(otherName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (isMuted) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(Icons.Filled.NotificationsOff, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            Text(
                                                text = convo.lastMessage.ifBlank { "@$otherHandle • Tap to say hi" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = formatRelativeTime(convo.updatedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatDialog) {
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Start a Chat") },
            text = {
                if (allOtherProfiles.isEmpty()) {
                    Text("No other active VYREEL accounts found yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(allOtherProfiles, key = { it.userId }) { target ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showNewChatDialog = false
                                        viewModel.startConversation(myProfile, target, onOpenChat)
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VyroAvatar(avatarData = target.avatarData, name = target.fullName, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(target.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text("@${target.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text("Close") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    conversationId: String,
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    val conversation: Conversation? = remember(conversationsState, conversationId) {
        (conversationsState as? UiState.Success)?.data.orEmpty().firstOrNull { it.id == conversationId }
    }

    val messagesFlow = remember(conversationId) { viewModel.observeMessages(conversationId) }
    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

    var messageText by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val otherUid = conversation?.participantIds?.firstOrNull { it != viewModel.currentUserId }.orEmpty()
    val otherName = conversation?.participantNames?.get(otherUid).orEmpty().ifBlank { "Chat" }
    val otherHandle = conversation?.participantUsernames?.get(otherUid).orEmpty()
    val isOtherTyping = conversation?.typingUserId?.isNotBlank() == true && conversation.typingUserId != viewModel.currentUserId

    LaunchedEffect(messagesState) {
        val list = (messagesState as? UiState.Success)?.data.orEmpty()
        if (list.isNotEmpty()) {
            viewModel.markMessagesRead(conversationId, list)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conversation != null) {
            scope.launch {
                val compressed = MediaUtils.compressUriToDataUri(context, uri, lowDataMode = prefs.lowDataMode)
                if (compressed != null) {
                    viewModel.sendMessage(conversation, myProfile, text = "", mediaData = compressed)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(otherName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isOtherTyping) "Typing..." else if (otherHandle.isNotBlank()) "@$otherHandle" else "Direct message",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOtherTyping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (conversation != null) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (viewModel.currentUserId in conversation.mutedBy) "Unmute chat" else "Mute chat") },
                                    leadingIcon = { Icon(Icons.Filled.NotificationsOff, null) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.toggleMuteConversation(conversation)
                                    },
                                )
                                if (otherUid.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Block @$otherHandle", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Filled.Block, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.blockUser(otherUid, otherHandle.ifBlank { "user" })
                                            onBack()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Report conversation", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Flag, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuExpanded = false
                                        showReportDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                text = "Private participant-only chat protected by Firebase security rules (not end-to-end encrypted). Long-press your message to delete.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            when (val state = messagesState) {
                is UiState.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(state.message) }
                is UiState.Success -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.data, key = { it.id }) { msg ->
                            val isMine = msg.senderId == viewModel.currentUserId
                            val isReadByOther = msg.readBy.size >= 2
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                            ) {
                                Surface(
                                    color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(
                                        topStart = 18.dp,
                                        topEnd = 18.dp,
                                        bottomStart = if (isMine) 18.dp else 4.dp,
                                        bottomEnd = if (isMine) 4.dp else 18.dp,
                                    ),
                                    modifier = Modifier
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = {
                                                if (isMine) viewModel.deleteMessage(conversationId, msg.id)
                                            },
                                        ),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        if (msg.mediaData.isNotBlank()) {
                                            VyroMediaImage(
                                                mediaData = msg.mediaData,
                                                contentDescription = "Photo message",
                                                modifier = Modifier
                                                    .size(190.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                            )
                                            if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                                        }
                                        if (msg.text.isNotBlank()) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = formatRelativeTime(msg.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (isMine) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = if (isReadByOther) Icons.Filled.DoneAll else Icons.Filled.Done,
                                                    contentDescription = if (isReadByOther) "Read" else "Delivered",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick emoji bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(listOf("👋", "🔥", "❤️", "😂", "🙌", "✨")) { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .clickable { messageText += emoji }
                            .padding(4.dp),
                    )
                }
            }

            // Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Send photo")
                }
                OutlinedTextField(
                    value = messageText,
                    onValueChange = {
                        messageText = it.take(1500)
                        if (conversation != null) {
                            viewModel.setTypingIndicator(conversation.id, it.isNotBlank())
                        }
                    },
                    placeholder = { Text("Message...") },
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (conversation != null && messageText.isNotBlank()) {
                            viewModel.sendMessage(conversation, myProfile, messageText)
                            messageText = ""
                        }
                    },
                    modifier = Modifier.testTag("chat_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    if (showReportDialog) {
        ReportContentDialog(
            targetLabel = "conversation",
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                viewModel.submitReport("conversation", conversationId, reason, details)
                showReportDialog = false
            },
        )
    }
}
