package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.firestore.TaraqqubRepository
import com.example.data.live.DefaultTikTokLiveGateway
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.security.SecurePrefs
import com.example.domain.ArabicNormalizer
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveBoardScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.LiveSessionViewModel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TaraqqubTheme
import com.example.ui.theme.TextMuted
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class TaraqqubDestination(
    val routeTag: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LIVE("nav_live", "البث", Icons.Filled.Bolt, Icons.Outlined.Bolt),
    QUEUE("nav_queue", "الطابور", Icons.Filled.Queue, Icons.Outlined.Queue),
    HISTORY("nav_history", "السجل", Icons.Filled.History, Icons.Outlined.History),
    SETTINGS("nav_settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TaraqqubTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TaraqqubAppRoot()
                }
            }
        }
    }
}

@Composable
private fun TaraqqubAppRoot() {
    val context = LocalContext.current
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingTiktokHandle by rememberSaveable { mutableStateOf("") }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val openSafeHttpsUrl: (String) -> Unit = { rawUrl ->
        val safeUrl = rawUrl.trim().ifBlank { UserProfile.DEFAULT_DEV_TIKTOK_URL }
        if (ArabicNormalizer.isValidHttpsUrl(safeUrl) && safeUrl.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
            }.onFailure {
                Toast.makeText(context, "تعذّر فتح الرابط", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "الرابط غير آمن (يجب أن يبدأ بـ https://)", Toast.LENGTH_SHORT).show()
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { handle ->
                pendingTiktokHandle = handle
                currentUser = Firebase.auth.currentUser
            },
            onOpenDeveloperTikTok = { openSafeHttpsUrl(UserProfile.DEFAULT_DEV_TIKTOK_URL) }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: LiveSessionViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        LiveSessionViewModel(
                            userId = uid,
                            displayName = user.displayName ?: "مضيف ترقب",
                            email = user.email ?: "",
                            initialTiktokUsername = pendingTiktokHandle,
                            repository = TaraqqubRepository(context.applicationContext),
                            liveGateway = DefaultTikTokLiveGateway(),
                            securePrefs = SecurePrefs(context.applicationContext)
                        )
                    }
                }
            )
            TaraqqubAuthenticatedShell(
                viewModel = viewModel,
                onOpenSafeHttpsUrl = openSafeHttpsUrl
            )
        }
    }
}

@Composable
private fun TaraqqubAuthenticatedShell(
    viewModel: LiveSessionViewModel,
    onOpenSafeHttpsUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentDest by rememberSaveable { mutableStateOf(TaraqqubDestination.LIVE) }

    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val profileUiState by viewModel.profileState.collectAsStateWithLifecycle()
    val queueUiState by viewModel.queueState.collectAsStateWithLifecycle()
    val roundsUiState by viewModel.roundsState.collectAsStateWithLifecycle()

    val profile = (profileUiState as? UiState.Success)?.data ?: UserProfile()
    val queueItems = (queueUiState as? UiState.Success)?.data.orEmpty()
    val rounds = (roundsUiState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back from secondary tabs returns to Live Board
    BackHandler(enabled = currentDest != TaraqqubDestination.LIVE) {
        currentDest = TaraqqubDestination.LIVE
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = SurfaceDark,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TaraqqubDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = SurfaceElevated,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.routeTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = SurfaceDark,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TaraqqubDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = SurfaceElevated,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.routeTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentDest) {
                        TaraqqubDestination.LIVE -> LiveBoardScreen(
                            liveState = liveState,
                            profile = profile,
                            queueItems = queueItems,
                            onConnectLive = viewModel::connectLiveStream,
                            onStartSimulation = viewModel::startSimulationStream,
                            onDisconnect = viewModel::disconnectStream,
                            onStartOrResumeRound = viewModel::startOrResumeRound,
                            onPauseRound = viewModel::pauseRound,
                            onResetRound = viewModel::resetCurrentRound,
                            onToggleReveal = viewModel::toggleRevealAnswer,
                            onPeekingChanged = viewModel::setPeeking,
                            onCompleteAndAdvance = viewModel::completeRoundAndAdvance,
                            onToggleAvatars = { show -> viewModel.updateToggleSetting("showAvatars", show) },
                            onNavigateToQueue = { currentDest = TaraqqubDestination.QUEUE }
                        )

                        TaraqqubDestination.QUEUE -> QueueScreen(
                            queueItems = queueItems,
                            activeIndex = liveState.activeQueueIndex,
                            privacyMaskEnabled = profile.privacyMaskInQueue,
                            onTogglePrivacyMask = { viewModel.updateToggleSetting("privacyMaskInQueue", it) },
                            onAddAnswer = viewModel::addQueueAnswer,
                            onUpdateAnswer = viewModel::updateQueueAnswer,
                            onMoveItem = viewModel::moveQueueItem,
                            onDeleteItem = viewModel::deleteQueueItem,
                            onActivateItem = { idx ->
                                viewModel.selectQueueIndex(idx)
                                currentDest = TaraqqubDestination.LIVE
                            }
                        )

                        TaraqqubDestination.HISTORY -> HistoryScreen(
                            rounds = rounds,
                            onDeleteRound = viewModel::deleteRoundHistory
                        )

                        TaraqqubDestination.SETTINGS -> SettingsScreen(
                            profile = profile,
                            initialApiKey = remember { viewModel.loadBridgeApiKey() },
                            onToggleSetting = viewModel::updateToggleSetting,
                            onSaveConnectionSettings = viewModel::saveConnectionSettings,
                            onOpenDeveloperTikTok = { onOpenSafeHttpsUrl(profile.developerTiktokUrl) },
                            onSignOut = {
                                viewModel.teardownBeforeSignOut()
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }
}
