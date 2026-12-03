package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.VyroViewModel
import com.example.ui.components.VyroAvatar
import com.example.ui.components.VyroEmptyState
import com.example.ui.components.VyroMediaImage
import com.example.ui.theme.VyroBrushes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreSearchScreen(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    initialQuery: String,
    onClearInitialQuery: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenReels: () -> Unit,
) {
    val profilesState by viewModel.activeProfilesState.collectAsStateWithLifecycle()
    val postsState by viewModel.publicPostsState.collectAsStateWithLifecycle()
    val reelsState by viewModel.reelsState.collectAsStateWithLifecycle()
    val followingState by viewModel.myFollowingState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf(initialQuery) }
    var activeFilter by remember { mutableStateOf("all") } // all, creators, posts, hashtags, reels

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            query = initialQuery
            activeFilter = "hashtags"
            viewModel.addRecentSearch(initialQuery)
            onClearInitialQuery()
        }
    }

    val blockedIds = remember(blockedState) {
        (blockedState as? UiState.Success)?.data.orEmpty().map { it.blockedUserId }.toSet()
    }
    val allProfiles = remember(profilesState, blockedIds) {
        (profilesState as? UiState.Success)?.data.orEmpty()
            .filter { it.userId != viewModel.currentUserId && it.userId !in blockedIds }
    }
    val allPosts = remember(postsState, blockedIds) {
        (postsState as? UiState.Success)?.data.orEmpty()
            .filter { it.authorId !in blockedIds }
    }
    val allReels = remember(reelsState, blockedIds) {
        (reelsState as? UiState.Success)?.data.orEmpty()
            .filter { it.authorId !in blockedIds }
    }
    val followingByTarget = remember(followingState) {
        (followingState as? UiState.Success)?.data.orEmpty().associateBy { it.followingId }
    }

    val trendingHashtags = remember(allPosts, allReels) {
        (allPosts.flatMap { it.hashtags } + allReels.flatMap { it.hashtags })
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(12)
            .map { it.key to it.value }
    }

    val q = query.trim().removePrefix("#").removePrefix("@").lowercase()
    val matchingProfiles = remember(allProfiles, q) {
        if (q.isBlank()) allProfiles.take(10)
        else allProfiles.filter {
            it.username.contains(q, ignoreCase = true) ||
                it.fullName.contains(q, ignoreCase = true) ||
                it.bio.contains(q, ignoreCase = true)
        }
    }
    val matchingPosts = remember(allPosts, q) {
        if (q.isBlank()) allPosts.sortedByDescending { it.likesCount + it.commentsCount }
        else allPosts.filter { post ->
            post.caption.contains(q, ignoreCase = true) ||
                post.authorUsername.contains(q, ignoreCase = true) ||
                post.hashtags.any { it.contains(q, ignoreCase = true) }
        }
    }
    val matchingReels = remember(allReels, q) {
        if (q.isBlank()) allReels.sortedByDescending { it.viewsCount + it.likesCount }
        else allReels.filter { reel ->
            reel.caption.contains(q, ignoreCase = true) ||
                reel.authorUsername.contains(q, ignoreCase = true) ||
                reel.hashtags.any { it.contains(q, ignoreCase = true) }
        }
    }

    val categories = listOf("Photography", "Design", "Travel", "Music", "Tech", "Fitness", "Art")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "explore_header") {
                Column {
                    Text("Explore", style = MaterialTheme.typography.headlineMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(80) },
                        placeholder = { Text("Search creators, @handles, #hashtags, posts...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotBlank()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explore_search_input"),
                    )
                }
            }

            // Recent Searches
            if (query.isBlank() && prefs.recentSearches.isNotEmpty()) {
                item(key = "recent_searches") {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recent Searches", style = MaterialTheme.typography.titleMedium)
                            TextButton(
                                onClick = { viewModel.clearRecentSearches() },
                                modifier = Modifier.testTag("clear_search_history_button"),
                            ) {
                                Text("Clear")
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(prefs.recentSearches) { item ->
                                AssistChip(
                                    onClick = { query = item },
                                    leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) },
                                    label = { Text(item) },
                                )
                            }
                        }
                    }
                }
            }

            // Filter chips
            item(key = "filter_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        "all" to "All",
                        "creators" to "Creators",
                        "posts" to "Posts",
                        "hashtags" to "Hashtags",
                        "reels" to "Reels",
                    )
                    items(tabs) { (key, label) ->
                        FilterChip(
                            selected = activeFilter == key,
                            onClick = {
                                activeFilter = key
                                if (query.isNotBlank()) viewModel.addRecentSearch(query)
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }

            // Categories
            if (query.isBlank() && activeFilter == "all") {
                item(key = "categories") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.clickable {
                                    query = cat
                                    viewModel.addRecentSearch(cat)
                                },
                            ) {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Trending Hashtags
            if ((activeFilter == "all" || activeFilter == "hashtags") && trendingHashtags.isNotEmpty()) {
                item(key = "trending_hashtags") {
                    Column {
                        Text("Trending Hashtags", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            trendingHashtags
                                .filter { q.isBlank() || it.first.contains(q, ignoreCase = true) }
                                .forEach { (tag, count) ->
                                    AssistChip(
                                        onClick = {
                                            query = "#$tag"
                                            viewModel.addRecentSearch("#$tag")
                                        },
                                        leadingIcon = { Icon(Icons.Filled.Tag, null, Modifier.size(15.dp)) },
                                        label = { Text("$tag • $count") },
                                    )
                                }
                        }
                    }
                }
            }

            // Suggested / Matching Creators
            if (activeFilter == "all" || activeFilter == "creators") {
                item(key = "creators_section_title") {
                    Text(
                        text = if (q.isBlank()) "Suggested Creators" else "Creators (${matchingProfiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (matchingProfiles.isEmpty()) {
                    item(key = "creators_empty") {
                        Text(
                            text = "No matching creators yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(matchingProfiles.take(12), key = { "creator_${it.userId}" }) { profile ->
                        val followRecord = followingByTarget[profile.userId]
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (query.isNotBlank()) viewModel.addRecentSearch(query)
                                    onOpenProfile(profile.userId)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VyroAvatar(
                                    avatarData = profile.avatarData,
                                    name = profile.fullName.ifBlank { profile.username },
                                    size = 46.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.fullName.ifBlank { profile.username },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "@${profile.username} • ${profile.followersCount} followers",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (followRecord != null) {
                                    OutlinedButton(
                                        onClick = { viewModel.followOrUnfollow(myProfile, profile, followRecord) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(if (followRecord.status == "pending") "Requested" else "Following")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.followOrUnfollow(myProfile, profile, null) },
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    ) {
                                        Text("Follow")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Popular Reels Strip
            if ((activeFilter == "all" || activeFilter == "reels") && matchingReels.isNotEmpty()) {
                item(key = "popular_reels") {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Popular Reels", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onOpenReels) { Text("Watch all") }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(matchingReels.take(8), key = { "reel_card_${it.id}" }) { reel ->
                                Box(
                                    modifier = Modifier
                                        .width(126.dp)
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(VyroBrushes.accentGradient(reel.accentKey))
                                        .clickable(onClick = onOpenReels),
                                ) {
                                    if (reel.mediaData.isNotBlank()) {
                                        VyroMediaImage(
                                            mediaData = reel.mediaData,
                                            contentDescription = reel.caption,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0x55000000))
                                            .padding(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.align(Alignment.BottomStart),
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "${reel.viewsCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                            )
                                        }
                                        Text(
                                            text = "@${reel.authorUsername}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.TopStart),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Trending Posts 3-Column Grid
            if (activeFilter == "all" || activeFilter == "posts" || activeFilter == "hashtags") {
                item(key = "trending_posts_header") {
                    Text(
                        text = if (q.isBlank()) "Trending Posts" else "Matching Posts (${matchingPosts.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (matchingPosts.isEmpty()) {
                    item(key = "explore_posts_empty") {
                        VyroEmptyState(
                            title = "Nothing discovered here yet",
                            subtitle = "Try another keyword or publish a post with trending #hashtags.",
                        )
                    }
                } else {
                    val rows = matchingPosts.chunked(3)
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
                                        .clickable { onOpenProfile(post.authorId) },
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
                                            text = post.caption.take(48),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowPosts.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
