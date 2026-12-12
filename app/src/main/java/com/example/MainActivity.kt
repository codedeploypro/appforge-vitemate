package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.DownloadStatus
import com.example.ui.components.PasteMediaUrlSheet
import com.example.ui.navigation.BrowserRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.QueueRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.MediaVaultTheme
import com.example.ui.viewmodel.MediaVaultViewModel

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.theme.BrightAzure
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.VividPurple
import com.example.util.LocalUiStrings
import com.example.util.stringsForLanguage

private data class NavDestinationItem(
    val route: Any,
    val labelSelector: (com.example.util.UiStrings) -> String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var sharedUrlState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        handleIncomingIntent(intent)

        val appContainer = (application as MediaVaultApp).container

        setContent {
            val viewModel: MediaVaultViewModel = viewModel(
                factory = MediaVaultViewModel.provideFactory(appContainer)
            )
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            DisposableEffect(prefs.darkThemeEnabled) {
                enableEdgeToEdge(
                    statusBarStyle = if (prefs.darkThemeEnabled) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (prefs.darkThemeEnabled) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            CompositionLocalProvider(LocalUiStrings provides stringsForLanguage(prefs.appLanguage)) {
                MediaVaultTheme(darkTheme = prefs.darkThemeEnabled) {
                    MediaVaultRootApp(
                        viewModel = viewModel,
                        sharedUrl = sharedUrlState,
                        onConsumeSharedUrl = { sharedUrlState = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!sharedText.isNullOrBlank()) {
                val urlMatch = Regex("https?://\\S+").find(sharedText)?.value ?: sharedText
                sharedUrlState = urlMatch
            }
        }
    }
}

@Composable
private fun MediaVaultRootApp(
    viewModel: MediaVaultViewModel,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val queueDownloads by viewModel.queueDownloads.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val isProbing by viewModel.isProbingUrl.collectAsStateWithLifecycle()
    val resolvedPageMedia by viewModel.resolvedPageMedia.collectAsStateWithLifecycle()
    val probeError by viewModel.probeError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiStrings = LocalUiStrings.current

    var askedNotificationPermission by remember { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val activeQueueCount = remember(queueDownloads) {
        queueDownloads.count {
            it.parsedStatus == DownloadStatus.DOWNLOADING || it.parsedStatus == DownloadStatus.QUEUED
        }
    }

    LaunchedEffect(activeQueueCount) {
        if (activeQueueCount > 0 && !askedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val isPlayerScreen = currentDestination?.hasRoute(PlayerRoute::class) == true

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = BrowserRoute,
                labelSelector = { it.navHome },
                selectedIcon = Icons.Rounded.Language,
                unselectedIcon = Icons.Outlined.Language,
                testTag = "nav_browser"
            ),
            NavDestinationItem(
                route = QueueRoute,
                labelSelector = { it.navDownloads },
                selectedIcon = Icons.Rounded.DownloadForOffline,
                unselectedIcon = Icons.Outlined.DownloadForOffline,
                testTag = "nav_queue"
            ),
            NavDestinationItem(
                route = LibraryRoute,
                labelSelector = { it.navFiles },
                selectedIcon = Icons.Rounded.Folder,
                unselectedIcon = Icons.Outlined.Folder,
                testTag = "nav_library"
            ),
            NavDestinationItem(
                route = SettingsRoute,
                labelSelector = { it.navMe },
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp && !isPlayerScreen

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = if (isPlayerScreen) WindowInsets(0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isPlayerScreen) {
                    Column {
                        if (audioState.currentItem != null) {
                            MiniAudioPlayerBar(
                                audioState = audioState,
                                onOpenPlayer = { id -> navController.navigate(PlayerRoute(id)) },
                                onTogglePlayPause = { viewModel.audioController.togglePlayPause() },
                                onClose = { viewModel.audioController.stopAndClear() }
                            )
                        }
                        if (!useNavigationRail) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        VividPurple.copy(alpha = 0.45f),
                                                        BrightAzure.copy(alpha = 0.45f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .windowInsetsPadding(WindowInsets.navigationBars)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        navItems.forEach { item ->
                                            val selected = currentDestination?.hasRoute(item.route::class) == true
                                            val labelText = item.labelSelector(uiStrings)
                                            val badgeCount = if (item.route == QueueRoute) activeQueueCount else 0
                                            val pillScale by animateFloatAsState(
                                                targetValue = if (selected) 1.03f else 1f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                                label = "nav_pill_scale"
                                            )
                                            val contentColor by animateColorAsState(
                                                targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                label = "nav_content_color"
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .scale(pillScale)
                                                    .minimumInteractiveComponentSize()
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .then(
                                                        if (selected) {
                                                            Modifier
                                                                .background(
                                                                    Brush.verticalGradient(
                                                                        colors = listOf(
                                                                            VividPurple.copy(alpha = 0.36f),
                                                                            ElectricBlue.copy(alpha = 0.24f)
                                                                        )
                                                                    )
                                                                )
                                                                .border(
                                                                    width = 1.dp,
                                                                    brush = Brush.verticalGradient(
                                                                        colors = listOf(
                                                                            BrightAzure.copy(alpha = 0.55f),
                                                                            NeonViolet.copy(alpha = 0.20f)
                                                                        )
                                                                    ),
                                                                    shape = RoundedCornerShape(18.dp)
                                                                )
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .clickable { navigateTopLevel(item.route) }
                                                    .testTag(item.testTag),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    NavIconWithBadge(
                                                        icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                                        label = labelText,
                                                        badgeCount = badgeCount,
                                                        tint = if (selected) BrightAzure else contentColor
                                                    )
                                                    Text(
                                                        text = labelText,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = contentColor,
                                                        maxLines = 1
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
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            val labelText = item.labelSelector(uiStrings)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    val badgeCount = if (item.route == QueueRoute) activeQueueCount else 0
                                    NavIconWithBadge(
                                        icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                        label = labelText,
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(labelText) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CrimsonPink,
                                    selectedTextColor = CrimsonPink,
                                    indicatorColor = CrimsonPink.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = BrowserRoute,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    composable<BrowserRoute> {
                        BrowserScreen(
                            viewModel = viewModel,
                            onNavigateToQueue = { navigateTopLevel(QueueRoute) },
                            onNavigateToLibrary = { navigateTopLevel(LibraryRoute) },
                            onPlayItem = { id -> navController.navigate(PlayerRoute(id)) }
                        )
                    }
                    composable<QueueRoute> {
                        QueueScreen(
                            viewModel = viewModel,
                            onPlayItem = { id -> navController.navigate(PlayerRoute(id)) },
                            onNavigateToBrowser = { navigateTopLevel(BrowserRoute) }
                        )
                    }
                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = viewModel,
                            onPlayItem = { id -> navController.navigate(PlayerRoute(id)) },
                            onNavigateToBrowser = { navigateTopLevel(BrowserRoute) }
                        )
                    }
                    composable<SettingsRoute> {
                        SettingsScreen(viewModel = viewModel)
                    }
                    composable<PlayerRoute> { entry ->
                        val route = entry.toRoute<PlayerRoute>()
                        PlayerScreen(
                            itemId = route.itemId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onSwitchItem = { nextId ->
                                navController.navigate(PlayerRoute(nextId)) {
                                    popUpTo(PlayerRoute(route.itemId)) { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (!sharedUrl.isNullOrBlank()) {
        PasteMediaUrlSheet(
            initialUrl = sharedUrl,
            isProbing = isProbing,
            resolvedItems = resolvedPageMedia,
            errorMessage = probeError,
            onDismiss = {
                viewModel.clearResolvedPageMedia()
                onConsumeSharedUrl()
            },
            onStartDownload = { url, title, type ->
                viewModel.downloadDirectUrl(
                    rawUrl = url,
                    customTitle = title,
                    preferredType = type
                ) {
                    viewModel.clearResolvedPageMedia()
                    onConsumeSharedUrl()
                    navigateTopLevel(QueueRoute)
                }
            },
            onDownloadResolvedItem = { media, title ->
                viewModel.downloadDetected(media, title)
                viewModel.clearResolvedPageMedia()
                onConsumeSharedUrl()
                navigateTopLevel(QueueRoute)
            },
            onOpenInBrowser = { url ->
                viewModel.clearResolvedPageMedia()
                onConsumeSharedUrl()
                viewModel.openUrlInBrowser(url)
                navigateTopLevel(BrowserRoute)
            }
        )
    }
}

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    tint: Color = Color.Unspecified
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = CrimsonPink) {
                    Text(badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label, tint = tint)
    }
}
