package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.VyroAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialGraphScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    initialTab: Int = 0, // 0 = Followers, 1 = Following, 2 = Requests
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    BackHandler(onBack = onBack)

    val followersState by viewModel.myFollowersState.collectAsStateWithLifecycle()
    val followingState by viewModel.myFollowingState.collectAsStateWithLifecycle()

    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }

    val followers = remember(followersState) {
        (followersState as? UiState.Success)?.data.orEmpty().filter { it.status == "accepted" }
    }
    val requests = remember(followersState) {
        (followersState as? UiState.Success)?.data.orEmpty().filter { it.status == "pending" }
    }
    val following = remember(followingState) {
        (followingState as? UiState.Success)?.data.orEmpty()
    }
    val followingIds = remember(following) { following.filter { it.status == "accepted" }.map { it.followingId }.toSet() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Connections") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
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
            val labels = listOf("Followers (${followers.size})", "Following (${following.size})", "Requests (${requests.size})")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                labels.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                    ) {
                        Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tab) {
                    0 -> {
                        if (followers.isEmpty()) {
                            item {
                                Text("No followers yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(followers, key = { it.id }) { rec ->
                                val isMutual = rec.followerId in followingIds
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenProfile(rec.followerId) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VyroAvatar(avatarData = "", name = rec.followerName, size = 42.dp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rec.followerName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "@${rec.followerUsername}" + if (isMutual) " • Mutual" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (following.isEmpty()) {
                            item {
                                Text("You aren't following anyone yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(following, key = { it.id }) { rec ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenProfile(rec.followingId) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VyroAvatar(avatarData = "", name = rec.followingName, size = 42.dp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rec.followingName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "@${rec.followingUsername}" + if (rec.status == "pending") " • Requested" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (requests.isEmpty()) {
                            item {
                                Text("No pending follow requests.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(requests, key = { it.id }) { req ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VyroAvatar(avatarData = "", name = req.followerName, size = 42.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(req.followerName, style = MaterialTheme.typography.titleMedium)
                                            Text("@${req.followerUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.respondToFollowRequest(req, myProfile, accept = false) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) { Text("Reject") }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Button(
                                            onClick = { viewModel.respondToFollowRequest(req, myProfile, accept = true) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        ) { Text("Accept") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
