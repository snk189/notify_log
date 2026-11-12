package com.example.notifylog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifylog.theme.NotifyLogTheme
import com.example.notifylog.ui.apps.AppSelectionScreen
import com.example.notifylog.ui.apps.AppSelectionViewModel
import com.example.notifylog.ui.detail.AppDetailScreen
import com.example.notifylog.ui.detail.AppDetailViewModel
import com.example.notifylog.ui.home.HomeScreen
import com.example.notifylog.ui.home.HomeViewModel
import com.example.notifylog.ui.settings.SettingsScreen
import com.example.notifylog.ui.vault.MediaVaultScreen
import com.example.notifylog.ui.vault.MediaVaultViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NotifyLogTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                }
            }
        }
    }
}

private enum class RootTab(val label: String) {
    FEED("Feed"),
    VAULT("Media Vault"),
    SETTINGS("Settings")
}

@Composable
fun AppNavigation() {
    var selectedTab by remember { mutableStateOf(RootTab.FEED) }
    val detailStack = remember { mutableStateListOf<Screen>() }
    val currentOverlay = detailStack.lastOrNull()
    val appContext = LocalContext.current.applicationContext

    BackHandler(enabled = currentOverlay != null || selectedTab != RootTab.FEED) {
        if (detailStack.isNotEmpty()) {
            detailStack.removeAt(detailStack.size - 1)
        } else if (selectedTab != RootTab.FEED) {
            selectedTab = RootTab.FEED
        }
    }

    val homeViewModel: HomeViewModel = viewModel { HomeViewModel(appContext) }
    val vaultViewModel: MediaVaultViewModel = viewModel { MediaVaultViewModel(appContext) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentOverlay == null) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    NavigationBarItem(
                        selected = selectedTab == RootTab.FEED,
                        onClick = { selectedTab = RootTab.FEED },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = "Feed") },
                        label = { Text("Feed") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == RootTab.VAULT,
                        onClick = { selectedTab = RootTab.VAULT },
                        icon = { Icon(Icons.Default.PhotoLibrary, contentDescription = "Media Vault") },
                        label = { Text("Media Vault") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == RootTab.SETTINGS,
                        onClick = { selectedTab = RootTab.SETTINGS },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val activeScreen: Any = currentOverlay ?: selectedTab
            AnimatedContent(
                targetState = activeScreen,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "ScreenTransition"
            ) { screen ->
                when (screen) {
                    RootTab.FEED -> {
                        HomeScreen(
                            viewModel = homeViewModel,
                            onNavigateToAppSelection = {
                                detailStack.add(AppSelectionNavKey)
                            },
                            onNavigateToAppDetail = { pkg, name ->
                                detailStack.add(AppDetailNavKey(packageName = pkg, appName = name))
                            }
                        )
                    }
                    RootTab.VAULT -> {
                        MediaVaultScreen(
                            viewModel = vaultViewModel,
                            onOpenSettings = { selectedTab = RootTab.SETTINGS }
                        )
                    }
                    RootTab.SETTINGS -> {
                        SettingsScreen(
                            onNavigateToAppSelection = {
                                detailStack.add(AppSelectionNavKey)
                            }
                        )
                    }
                    is AppSelectionNavKey -> {
                        val appSelectionViewModel: AppSelectionViewModel = viewModel {
                            AppSelectionViewModel(appContext)
                        }
                        AppSelectionScreen(
                            viewModel = appSelectionViewModel,
                            onNavigateBack = {
                                if (detailStack.isNotEmpty()) detailStack.removeAt(detailStack.size - 1)
                            },
                            onAppClick = { pkg, name ->
                                detailStack.add(AppDetailNavKey(packageName = pkg, appName = name))
                            }
                        )
                    }
                    is AppDetailNavKey -> {
                        val appDetailViewModel: AppDetailViewModel = viewModel(
                            key = screen.packageName
                        ) {
                            AppDetailViewModel(
                                context = appContext,
                                packageName = screen.packageName,
                                appName = screen.appName
                            )
                        }
                        AppDetailScreen(
                            viewModel = appDetailViewModel,
                            onNavigateBack = {
                                if (detailStack.isNotEmpty()) detailStack.removeAt(detailStack.size - 1)
                            }
                        )
                    }
                }
            }
        }
    }
}
