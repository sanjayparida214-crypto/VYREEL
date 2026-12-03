package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.auth.LinkPhoneNumberDialog
import com.example.ui.components.ShareHelper
import com.example.ui.theme.VyroSuccess
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPrivacyScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val privateState by viewModel.privateAccountState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val mutedState by viewModel.mutedUsersState.collectAsStateWithLifecycle()
    val myPostsState by viewModel.myPostsState.collectAsStateWithLifecycle()
    val liveEmail by viewModel.liveEmail.collectAsStateWithLifecycle()
    val livePhone by viewModel.livePhoneNumber.collectAsStateWithLifecycle()
    val linkedProviders by viewModel.linkedProviders.collectAsStateWithLifecycle()

    val privateInfo = (privateState as? UiState.Success)?.data
    val blockedUsers = (blockedState as? UiState.Success)?.data.orEmpty()
    val mutedUsers = (mutedState as? UiState.Success)?.data.orEmpty()

    val isGoogleLinked = "google.com" in linkedProviders
    val isPhoneLinked = "phone" in linkedProviders || (!livePhone.isNullOrBlank())
    val verifiedPhoneDisplay = livePhone?.takeIf { it.isNotBlank() } ?: privateInfo?.phoneNumber?.takeIf { it.isNotBlank() }
    val verifiedEmailDisplay = liveEmail?.takeIf { it.isNotBlank() } ?: privateInfo?.email?.takeIf { it.isNotBlank() }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showGuidelinesDialog by remember { mutableStateOf(false) }
    var showLinkPhoneDialog by remember { mutableStateOf(false) }
    var isLinkingGoogle by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Privacy") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Appearance & Data Usage
            item {
                SettingsSectionCard(title = "Appearance & Mobile Data") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (key, label) ->
                            FilterChip(
                                selected = prefs.themeMode == key,
                                onClick = { viewModel.setThemeMode(key) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_chip_$key"),
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    SettingsToggleRow(
                        title = "Low-data mode",
                        subtitle = "Higher media compression for slower mobile connections",
                        checked = prefs.lowDataMode,
                        onCheckedChange = { viewModel.setLowDataMode(it) },
                    )

                    Text("Language", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("English", "हिन्दी", "Español").forEach { lang ->
                            FilterChip(
                                selected = prefs.language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang) },
                            )
                        }
                    }
                }
            }

            // Sign-In Methods & Account Linking (Google + Mobile OTP)
            item {
                SettingsSectionCard(title = "Sign-In Methods & Verification") {
                    Text(
                        text = "Link both Google and your mobile number to your single VYREEL account so you can log in either way without duplicate accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Google Sign-In status / link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_google_logo),
                            contentDescription = stringResource(R.string.cd_google_logo),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Account", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isGoogleLinked) {
                                    verifiedEmailDisplay ?: "Linked & verified"
                                } else {
                                    "Not linked yet"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isGoogleLinked) {
                            VerifiedPillBadge(label = "Linked")
                        } else {
                            OutlinedButton(
                                onClick = {
                                    isLinkingGoogle = true
                                    val credentialManager = CredentialManager.create(context)
                                    GoogleAuthHelper.linkGoogleAccount(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onSuccess = {
                                            isLinkingGoogle = false
                                            viewModel.refreshAndSyncAuthIdentity()
                                            viewModel.emitMessage("Google account linked to VYREEL!")
                                        },
                                        onError = { msg ->
                                            isLinkingGoogle = false
                                            viewModel.emitMessage(msg)
                                        },
                                        scope = scope,
                                        onCancelled = { isLinkingGoogle = false },
                                    )
                                },
                                enabled = !isLinkingGoogle,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("settings_link_google_button"),
                            ) {
                                if (isLinkingGoogle) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Link Google")
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    // Mobile Number OTP status / link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mobile Number (SMS OTP)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isPhoneLinked && verifiedPhoneDisplay != null) {
                                    verifiedPhoneDisplay
                                } else {
                                    "Not verified yet"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isPhoneLinked) {
                            VerifiedPillBadge(label = "Verified")
                        } else {
                            OutlinedButton(
                                onClick = { showLinkPhoneDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("settings_link_phone_button"),
                            ) {
                                Text("Link Mobile")
                            }
                        }
                    }
                }
            }

            // Privacy Controls (Synced to Firestore)
            item {
                SettingsSectionCard(title = "Account Privacy") {
                    SettingsToggleRow(
                        title = "Private account",
                        subtitle = "Require approval for new followers",
                        checked = myProfile.privateAccount,
                        onCheckedChange = { enabled ->
                            viewModel.updatePrivacySettings(
                                privateAccount = enabled,
                                showActivityStatus = myProfile.showActivityStatus,
                                allowMessagesFrom = myProfile.allowMessagesFrom,
                                allowCommentsFrom = myProfile.allowCommentsFrom,
                                storyPrivacy = myProfile.storyPrivacy,
                            )
                        },
                    )
                    SettingsToggleRow(
                        title = "Show activity status",
                        subtitle = "Allow people to see when you are active",
                        checked = myProfile.showActivityStatus,
                        onCheckedChange = { enabled ->
                            viewModel.updatePrivacySettings(
                                privateAccount = myProfile.privateAccount,
                                showActivityStatus = enabled,
                                allowMessagesFrom = myProfile.allowMessagesFrom,
                                allowCommentsFrom = myProfile.allowCommentsFrom,
                                storyPrivacy = myProfile.storyPrivacy,
                            )
                        },
                    )

                    Text("Who can message you", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("everyone" to "Everyone", "followers" to "Followers", "nobody" to "Nobody").forEach { (k, label) ->
                            FilterChip(
                                selected = myProfile.allowMessagesFrom == k,
                                onClick = {
                                    viewModel.updatePrivacySettings(
                                        myProfile.privateAccount,
                                        myProfile.showActivityStatus,
                                        allowMessagesFrom = k,
                                        allowCommentsFrom = myProfile.allowCommentsFrom,
                                        storyPrivacy = myProfile.storyPrivacy,
                                    )
                                },
                                label = { Text(label) },
                            )
                        }
                    }

                    Text("Default story audience", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to "Public", "followers" to "Followers").forEach { (k, label) ->
                            FilterChip(
                                selected = myProfile.storyPrivacy == k,
                                onClick = {
                                    viewModel.updatePrivacySettings(
                                        myProfile.privateAccount,
                                        myProfile.showActivityStatus,
                                        myProfile.allowMessagesFrom,
                                        myProfile.allowCommentsFrom,
                                        storyPrivacy = k,
                                    )
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            // Notification Preferences (Synced to owner-only /users/{uid}/private/account)
            if (privateInfo != null) {
                item {
                    SettingsSectionCard(title = "Notification Preferences") {
                        SettingsToggleRow(
                            title = "Likes",
                            subtitle = "When someone likes your posts or reels",
                            checked = privateInfo.notifyLikes,
                            onCheckedChange = {
                                viewModel.updateNotificationPrefs(it, privateInfo.notifyComments, privateInfo.notifyFollows, privateInfo.notifyMessages, privateInfo.notifyAnnouncements)
                            },
                        )
                        SettingsToggleRow(
                            title = "Comments & Replies",
                            subtitle = "New comments, replies, and mentions",
                            checked = privateInfo.notifyComments,
                            onCheckedChange = {
                                viewModel.updateNotificationPrefs(privateInfo.notifyLikes, it, privateInfo.notifyFollows, privateInfo.notifyMessages, privateInfo.notifyAnnouncements)
                            },
                        )
                        SettingsToggleRow(
                            title = "Follows & Requests",
                            subtitle = "New followers and follow request updates",
                            checked = privateInfo.notifyFollows,
                            onCheckedChange = {
                                viewModel.updateNotificationPrefs(privateInfo.notifyLikes, privateInfo.notifyComments, it, privateInfo.notifyMessages, privateInfo.notifyAnnouncements)
                            },
                        )
                        SettingsToggleRow(
                            title = "Direct Messages",
                            subtitle = "New private chats and story replies",
                            checked = privateInfo.notifyMessages,
                            onCheckedChange = {
                                viewModel.updateNotificationPrefs(privateInfo.notifyLikes, privateInfo.notifyComments, privateInfo.notifyFollows, it, privateInfo.notifyAnnouncements)
                            },
                        )
                    }
                }
            }

            // Blocked & Muted Users
            item {
                SettingsSectionCard(title = "Blocked & Muted Accounts") {
                    Text("Blocked users (${blockedUsers.size})", style = MaterialTheme.typography.labelLarge)
                    if (blockedUsers.isEmpty()) {
                        Text("No blocked accounts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        blockedUsers.forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("@${b.blockedUsername}", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { viewModel.unblockUser(b.blockedUserId) }) { Text("Unblock") }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text("Muted users (${mutedUsers.size})", style = MaterialTheme.typography.labelLarge)
                    if (mutedUsers.isEmpty()) {
                        Text("No muted accounts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        mutedUsers.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("@${m.mutedUsername}", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { viewModel.unmuteUser(m.mutedUserId) }) { Text("Unmute") }
                            }
                        }
                    }
                }
            }

            // Data Export, Help & Account Management
            item {
                SettingsSectionCard(title = "Data, Safety & Account") {
                    val activeMethodsSummary = buildString {
                        val parts = mutableListOf<String>()
                        if (isGoogleLinked) parts.add("Google (${verifiedEmailDisplay ?: "linked"})")
                        if (isPhoneLinked) parts.add("Mobile (${verifiedPhoneDisplay ?: "verified"})")
                        if (parts.isEmpty()) {
                            append("Signed in via Firebase Authentication")
                        } else {
                            append("Signed in via ")
                            append(parts.joinToString(" • "))
                        }
                    }
                    Text(
                        text = activeMethodsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedButton(
                        onClick = { showGuidelinesDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Shield, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Community Guidelines & Help")
                    }

                    OutlinedButton(
                        onClick = {
                            val posts = (myPostsState as? UiState.Success)?.data.orEmpty()
                            val exportJson = JSONObject().apply {
                                put("platform", "VYREEL")
                                put("userId", myProfile.userId)
                                put("username", myProfile.username)
                                put("fullName", myProfile.fullName)
                                put("bio", myProfile.bio)
                                put("email", verifiedEmailDisplay)
                                put("phoneNumber", verifiedPhoneDisplay)
                                put("phoneVerified", isPhoneLinked)
                                put("followersCount", myProfile.followersCount)
                                put("followingCount", myProfile.followingCount)
                                put("postsExported", posts.size)
                            }.toString(2)
                            ShareHelper.shareText(context, "VYREEL Account Data Export", exportJson)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("settings_download_data_button"),
                    ) {
                        Icon(Icons.Filled.Download, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Download My Data")
                    }

                    Button(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("settings_logout_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Log Out")
                    }

                    Button(
                        onClick = { showDeleteConfirm = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("settings_delete_account_button"),
                    ) {
                        Icon(Icons.Filled.DeleteForever, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Account")
                    }
                }
            }
        }
    }

    if (showGuidelinesDialog) {
        AlertDialog(
            onDismissRequest = { showGuidelinesDialog = false },
            title = { Text("VYREEL Community Guidelines") },
            text = {
                Text(
                    "VYREEL is built for authentic creative expression. Be respectful, never post harassment, hate speech, spam, violent or non-consensual content, or copyrighted material without permission. Use Report on any post, reel, comment, user, or chat to notify moderators immediately.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { showGuidelinesDialog = false }) { Text("Got it") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete your VYREEL account?") },
            text = {
                Text("This permanently deletes your public profile, username reservation, and private account record, then signs you out.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteAccountData(myProfile) {
                            onSignOut()
                        }
                    },
                ) { Text("Delete Account") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showLinkPhoneDialog) {
        LinkPhoneNumberDialog(
            onLinked = {
                showLinkPhoneDialog = false
                viewModel.refreshAndSyncAuthIdentity()
                viewModel.emitMessage("Mobile number verified and linked to your VYREEL account!")
            },
            onDismiss = { showLinkPhoneDialog = false },
        )
    }
}

@Composable
private fun VerifiedPillBadge(label: String) {
    Surface(
        color = VyroSuccess.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = label,
                tint = VyroSuccess,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = VyroSuccess,
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
