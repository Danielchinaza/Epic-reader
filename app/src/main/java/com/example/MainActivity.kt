package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.MenuBook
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.EpicReaderViewModel
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.ReaderRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EpicReaderTheme

private data class NavTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as EpicReaderApp
        val factory = EpicReaderViewModel.Factory(
            repository = app.repository,
            preferences = app.preferences,
            playbackController = app.playbackController
        )

        setContent {
            val viewModel: EpicReaderViewModel = viewModel(factory = factory)
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            EpicReaderTheme(darkTheme = settings.isDarkTheme) {
                EpicReaderRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun EpicReaderRoot(viewModel: EpicReaderViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val books by viewModel.books.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val ttsAvailability by viewModel.ttsAvailability.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()

    // Request POST_NOTIFICATIONS once on API 33+ so lock-screen media controls appear
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val tabs = listOf(
        NavTab(
            label = "Library",
            route = LibraryRoute,
            selectedIcon = Icons.Filled.CollectionsBookmark,
            unselectedIcon = Icons.Outlined.CollectionsBookmark,
            tag = "nav_library"
        ),
        NavTab(
            label = "Reader",
            route = ReaderRoute,
            selectedIcon = Icons.Filled.MenuBook,
            unselectedIcon = Icons.Outlined.MenuBook,
            tag = "nav_reader"
        ),
        NavTab(
            label = "Settings",
            route = SettingsRoute,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            tag = "nav_settings"
        )
    )

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                is ReaderRoute -> currentDestination?.hasRoute<ReaderRoute>() == true
                                is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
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
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                is ReaderRoute -> currentDestination?.hasRoute<ReaderRoute>() == true
                                is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LibraryRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<LibraryRoute> {
                        LibraryScreen(
                            books = books,
                            activeBookId = playbackState.activeBook?.id,
                            importState = importState,
                            onImportUri = { uri ->
                                viewModel.importBookUri(uri) {
                                    navigateToTab(ReaderRoute)
                                }
                            },
                            onLoadSampleBook = {
                                viewModel.importSampleBook {
                                    navigateToTab(ReaderRoute)
                                }
                            },
                            onOpenBook = { book, autoPlay ->
                                viewModel.openBook(book.id, autoPlay = autoPlay)
                                navigateToTab(ReaderRoute)
                            },
                            onDeleteBook = viewModel::deleteBook,
                            onDismissError = viewModel::dismissImportError
                        )
                    }

                    composable<ReaderRoute> {
                        ReaderScreen(
                            playbackState = playbackState,
                            settings = settings,
                            ttsAvailability = ttsAvailability,
                            onGoToLibrary = { navigateToTab(LibraryRoute) },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onTapSentence = viewModel::tapSentence,
                            onNextSentence = viewModel::nextSentence,
                            onPrevSentence = viewModel::previousSentence,
                            onNextParagraph = viewModel::nextParagraph,
                            onPrevParagraph = viewModel::previousParagraph,
                            onNextChapter = viewModel::nextChapter,
                            onPrevChapter = viewModel::previousChapter,
                            onJumpToChapter = viewModel::jumpToChapter,
                            onSetReadingMode = viewModel::setReadingMode,
                            onSetSpeed = viewModel::setSpeechSpeed,
                            onSetPitch = viewModel::setSpeechPitch,
                            onSetAmbientVolume = viewModel::setAmbientVolume,
                            onSetFontSizeSp = viewModel::setFontSizeSp,
                            onSetDarkTheme = viewModel::setDarkTheme,
                            onSetSleepTimer = viewModel::setSleepTimer,
                            onClearError = viewModel::clearPlaybackError
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            settings = settings,
                            voices = voices,
                            ttsAvailability = ttsAvailability,
                            sleepTimerOption = playbackState.sleepTimerOption,
                            sleepRemainingSeconds = playbackState.sleepRemainingSeconds,
                            onSetDarkTheme = viewModel::setDarkTheme,
                            onSetFontSizeSp = viewModel::setFontSizeSp,
                            onSetReadingMode = viewModel::setReadingMode,
                            onSetSpeed = viewModel::setSpeechSpeed,
                            onSetPitch = viewModel::setSpeechPitch,
                            onSetAmbientVolume = viewModel::setAmbientVolume,
                            onSelectVoice = viewModel::setSelectedVoiceName,
                            onRefreshVoices = viewModel::refreshVoices,
                            onSetSleepTimer = viewModel::setSleepTimer
                        )
                    }
                }
            }
        }
    }
}
