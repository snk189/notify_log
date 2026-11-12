package com.example.notifylog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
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

@Composable
fun AppNavigation() {
    val backStack = remember { mutableStateListOf<Screen>(HomeNavKey) }
    val currentScreen = backStack.lastOrNull() ?: HomeNavKey
    val appContext = LocalContext.current.applicationContext

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "ScreenTransition"
    ) { screen ->
        when (screen) {
            is HomeNavKey -> {
                val homeViewModel: HomeViewModel = viewModel {
                    HomeViewModel(appContext)
                }
                HomeScreen(
                    viewModel = homeViewModel,
                    onNavigateToAppSelection = {
                        backStack.add(AppSelectionNavKey)
                    },
                    onNavigateToAppDetail = { pkg, name ->
                        backStack.add(AppDetailNavKey(packageName = pkg, appName = name))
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
                        if (backStack.size > 1) backStack.removeAt(backStack.size - 1)
                    },
                    onAppClick = { pkg, name ->
                        backStack.add(AppDetailNavKey(packageName = pkg, appName = name))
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
                        if (backStack.size > 1) backStack.removeAt(backStack.size - 1)
                    }
                )
            }
        }
    }
}
