package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LocalAppPreferences
import com.example.data.PreferencesRepository
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.SocialFeedRepository
import com.example.data.repository.SocialGraphRepository
import com.example.ui.VyroViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.auth.ProfileSetupScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CreateStudioScreen
import com.example.ui.screens.ExploreSearchScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReelsScreen
import com.example.ui.screens.SavedCollectionsScreen
import com.example.ui.screens.SettingsPrivacyScreen
import com.example.ui.screens.SocialGraphScreen
import com.example.ui.screens.StoriesViewerScreen
import com.example.ui.theme.VyroBrushes
import com.example.ui.theme.VyroTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val rootPrefsRepo = PreferencesRepository(applicationContext)
        setContent {
            val localPrefs by rootPrefsRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = LocalAppPreferences(),
            )
            VyroTheme(themeMode = localPrefs.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    VyroRoot()
                }
            }
        }
    }
}

private enum class VyroTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
    EXPLORE(R.string.nav_explore, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_tab_explore"),
    CREATE(R.string.nav_create, Icons.Filled.AddBox, Icons.Outlined.AddBox, "nav_tab_create"),
    REELS(R.string.nav_reels, Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle, "nav_tab_reels"),
    PROFILE(R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_tab_profile"),
}

private sealed interface VyroOverlay {
    data class StoryViewer(val stories: List<Story>, val startIndex: Int) : VyroOverlay
    data class OtherProfile(val userId: String) : VyroOverlay
    data class SocialGraph(val initialTab: Int) : VyroOverlay
    data object Inbox : VyroOverlay
    data class Chat(val conversationId: String) : VyroOverlay
    data object Notifications : VyroOverlay
    data object SavedCollections : VyroOverlay
    data object SettingsPrivacy : VyroOverlay
    data object AdminDashboard : VyroOverlay
}

@Composable
private fun VyroRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            },
        )
        return
    }

    val uid = user.uid
    val handleSignOut: () -> Unit = {
        val credentialManager = CredentialManager.create(context)
        GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {
                currentUser = null
            },
        )
    }

    key(uid) {
        val firestoreDb by produceState<FirebaseFirestore?>(initialValue = null, key1 = uid) {
            value = withContext(Dispatchers.IO) {
                FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
            }
        }
        val db = firestoreDb
        if (db == null) {
            VyroSessionLoadingScreen()
        } else {
            val viewModel: VyroViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                        VyroViewModel(
                            feedRepo = SocialFeedRepository(db),
                            graphRepo = SocialGraphRepository(db),
                            prefsRepo = PreferencesRepository(app),
                            currentUserId = uid,
                            currentUserEmail = user.email,
                            currentUserDisplayName = user.displayName,
                            currentUserPhone = user.phoneNumber,
                        )
                    }
                },
            )

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(viewModel) {
                viewModel.snackbar.collect { message ->
                    snackbarHostState.showSnackbar(message)
                }
            }

            val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()

            when (val state = myProfileState) {
                is UiState.Loading -> {
                    VyroSessionLoadingScreen()
                }

                is UiState.Error -> {
                    VyroSessionErrorScreen(
                        message = state.message,
                        onSignOut = handleSignOut,
                    )
                }

                is UiState.Success -> {
                    val profile = state.data
                    if (profile == null) {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                            ) {
                                ProfileSetupScreen(
                                    viewModel = viewModel,
                                    onSignOut = handleSignOut,
                                )
                            }
                        }
                    } else {
                        VyroAuthenticatedShell(
                            viewModel = viewModel,
                            myProfile = profile,
                            snackbarHostState = snackbarHostState,
                            onSignOut = handleSignOut,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VyroAuthenticatedShell(
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(VyroTab.HOME) }
    var createInitialMode by remember { mutableIntStateOf(0) }
    var exploreInitialQuery by remember { mutableStateOf("") }
    var overlayStack by remember { mutableStateOf<List<VyroOverlay>>(emptyList()) }

    LaunchedEffect(myProfile.id) {
        viewModel.refreshAndSyncAuthIdentity()
    }

    val pushOverlay: (VyroOverlay) -> Unit = { overlay ->
        overlayStack = overlayStack + overlay
    }
    val popOverlay: () -> Unit = {
        if (overlayStack.isNotEmpty()) {
            overlayStack = overlayStack.dropLast(1)
        }
    }
    val openProfileRoute: (String) -> Unit = { targetUid ->
        if (targetUid == myProfile.id) {
            overlayStack = emptyList()
            selectedTab = VyroTab.PROFILE
        } else {
            pushOverlay(VyroOverlay.OtherProfile(targetUid))
        }
    }

    if (overlayStack.isEmpty() && selectedTab != VyroTab.HOME) {
        BackHandler {
            selectedTab = VyroTab.HOME
        }
    }

    val activeOverlay = overlayStack.lastOrNull()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        if (activeOverlay != null) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (activeOverlay) {
                        is VyroOverlay.StoryViewer -> StoriesViewerScreen(
                            stories = activeOverlay.stories,
                            startIndex = activeOverlay.startIndex,
                            myProfile = myProfile,
                            viewModel = viewModel,
                            onClose = popOverlay,
                        )

                        is VyroOverlay.OtherProfile -> ProfileScreen(
                            viewModel = viewModel,
                            myProfile = myProfile,
                            targetUserId = activeOverlay.userId,
                            isSubScreen = true,
                            onBack = popOverlay,
                            onOpenSettings = { pushOverlay(VyroOverlay.SettingsPrivacy) },
                            onOpenSaved = { pushOverlay(VyroOverlay.SavedCollections) },
                            onOpenSocialGraph = { tab -> pushOverlay(VyroOverlay.SocialGraph(tab)) },
                            onOpenChat = { convId -> pushOverlay(VyroOverlay.Chat(convId)) },
                            onOpenAdmin = { pushOverlay(VyroOverlay.AdminDashboard) },
                        )

                        is VyroOverlay.SocialGraph -> SocialGraphScreen(
                            viewModel = viewModel,
                            myProfile = myProfile,
                            initialTab = activeOverlay.initialTab,
                            onBack = popOverlay,
                            onOpenProfile = openProfileRoute,
                        )

                        VyroOverlay.Inbox -> InboxScreen(
                            viewModel = viewModel,
                            myProfile = myProfile,
                            onBack = popOverlay,
                            onOpenChat = { convId -> pushOverlay(VyroOverlay.Chat(convId)) },
                        )

                        is VyroOverlay.Chat -> ChatScreen(
                            conversationId = activeOverlay.conversationId,
                            viewModel = viewModel,
                            myProfile = myProfile,
                            onBack = popOverlay,
                        )

                        VyroOverlay.Notifications -> NotificationsScreen(
                            viewModel = viewModel,
                            onBack = popOverlay,
                            onOpenProfile = openProfileRoute,
                        )

                        VyroOverlay.SavedCollections -> SavedCollectionsScreen(
                            viewModel = viewModel,
                            onBack = popOverlay,
                        )

                        VyroOverlay.SettingsPrivacy -> SettingsPrivacyScreen(
                            viewModel = viewModel,
                            myProfile = myProfile,
                            onBack = popOverlay,
                            onSignOut = onSignOut,
                        )

                        VyroOverlay.AdminDashboard -> AdminDashboardScreen(
                            viewModel = viewModel,
                            onBack = popOverlay,
                        )
                    }
                }
            }
        } else if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Box(
                            modifier = Modifier
                                .padding(top = 12.dp, bottom = 8.dp)
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(VyroBrushes.primaryGradient),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.img_vyreel_icon),
                                contentDescription = stringResource(R.string.cd_vyro_logo),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    },
                ) {
                    VyroTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (tab == VyroTab.CREATE) createInitialMode = 0
                                selectedTab = tab
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes),
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        VyroPrimaryTabContent(
                            selectedTab = selectedTab,
                            viewModel = viewModel,
                            myProfile = myProfile,
                            createInitialMode = createInitialMode,
                            exploreInitialQuery = exploreInitialQuery,
                            onClearExploreInitialQuery = { exploreInitialQuery = "" },
                            onSelectTab = { selectedTab = it },
                            onOpenCreateMode = { mode ->
                                createInitialMode = mode
                                selectedTab = VyroTab.CREATE
                            },
                            onSearchHashtag = { tag ->
                                exploreInitialQuery = tag
                                selectedTab = VyroTab.EXPLORE
                            },
                            onPushOverlay = pushOverlay,
                            onOpenProfile = openProfileRoute,
                        )
                    }
                }
            }
        } else {
            val isDarkReels = selectedTab == VyroTab.REELS
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = if (isDarkReels) Color(0xFF0A0814) else MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        VyroTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == VyroTab.CREATE) createInitialMode = 0
                                    selectedTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                alwaysShowLabel = true,
                                modifier = Modifier.testTag(tab.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = if (isDarkReels) Color.White else MaterialTheme.colorScheme.primary,
                                    selectedTextColor = if (isDarkReels) Color.White else MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = if (isDarkReels) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = if (isDarkReels) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = if (isDarkReels) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    VyroPrimaryTabContent(
                        selectedTab = selectedTab,
                        viewModel = viewModel,
                        myProfile = myProfile,
                        createInitialMode = createInitialMode,
                        exploreInitialQuery = exploreInitialQuery,
                        onClearExploreInitialQuery = { exploreInitialQuery = "" },
                        onSelectTab = { selectedTab = it },
                        onOpenCreateMode = { mode ->
                            createInitialMode = mode
                            selectedTab = VyroTab.CREATE
                        },
                        onSearchHashtag = { tag ->
                            exploreInitialQuery = tag
                            selectedTab = VyroTab.EXPLORE
                        },
                        onPushOverlay = pushOverlay,
                        onOpenProfile = openProfileRoute,
                    )
                }
            }
        }
    }
}

@Composable
private fun VyroPrimaryTabContent(
    selectedTab: VyroTab,
    viewModel: VyroViewModel,
    myProfile: UserProfile,
    createInitialMode: Int,
    exploreInitialQuery: String,
    onClearExploreInitialQuery: () -> Unit,
    onSelectTab: (VyroTab) -> Unit,
    onOpenCreateMode: (Int) -> Unit,
    onSearchHashtag: (String) -> Unit,
    onPushOverlay: (VyroOverlay) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    when (selectedTab) {
        VyroTab.HOME -> HomeFeedScreen(
            viewModel = viewModel,
            myProfile = myProfile,
            onOpenNotifications = { onPushOverlay(VyroOverlay.Notifications) },
            onOpenMessages = { onPushOverlay(VyroOverlay.Inbox) },
            onOpenCreateStory = { onOpenCreateMode(2) },
            onOpenCreatePost = { onOpenCreateMode(0) },
            onOpenStoryViewer = { stories, index ->
                onPushOverlay(VyroOverlay.StoryViewer(stories, index))
            },
            onOpenProfile = onOpenProfile,
            onSearchHashtag = onSearchHashtag,
        )

        VyroTab.EXPLORE -> ExploreSearchScreen(
            viewModel = viewModel,
            myProfile = myProfile,
            initialQuery = exploreInitialQuery,
            onClearInitialQuery = onClearExploreInitialQuery,
            onOpenProfile = onOpenProfile,
            onOpenReels = { onSelectTab(VyroTab.REELS) },
        )

        VyroTab.CREATE -> CreateStudioScreen(
            viewModel = viewModel,
            myProfile = myProfile,
            initialMode = createInitialMode,
            onPublished = { publishedMode ->
                when (publishedMode) {
                    1 -> onSelectTab(VyroTab.REELS)
                    else -> onSelectTab(VyroTab.HOME)
                }
            },
        )

        VyroTab.REELS -> ReelsScreen(
            viewModel = viewModel,
            myProfile = myProfile,
            onCreateReel = { onOpenCreateMode(1) },
            onOpenProfile = onOpenProfile,
        )

        VyroTab.PROFILE -> ProfileScreen(
            viewModel = viewModel,
            myProfile = myProfile,
            targetUserId = myProfile.id,
            isSubScreen = false,
            onBack = {},
            onOpenSettings = { onPushOverlay(VyroOverlay.SettingsPrivacy) },
            onOpenSaved = { onPushOverlay(VyroOverlay.SavedCollections) },
            onOpenSocialGraph = { tab -> onPushOverlay(VyroOverlay.SocialGraph(tab)) },
            onOpenChat = { convId -> onPushOverlay(VyroOverlay.Chat(convId)) },
            onOpenAdmin = { onPushOverlay(VyroOverlay.AdminDashboard) },
        )
    }
}

@Composable
private fun VyroSessionLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(VyroBrushes.primaryGradient),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.img_vyreel_icon),
                    contentDescription = stringResource(R.string.cd_vyro_logo),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                text = "VYREEL",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
            )
        }
    }
}

@Composable
private fun VyroSessionErrorScreen(
    message: String,
    onSignOut: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "!",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Unable to connect to VYREEL",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("error_sign_out_button"),
                ) {
                    Text("Sign Out & Try Again")
                }
            }
        }
    }
}
