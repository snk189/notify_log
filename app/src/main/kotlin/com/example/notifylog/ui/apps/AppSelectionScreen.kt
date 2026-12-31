package com.example.notifylog.ui.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.notifylog.data.model.TrackedApp
import com.example.notifylog.ui.components.AppIconBadge
import com.example.notifylog.util.BiometricAuthUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSelectionScreen(
    viewModel: AppSelectionViewModel,
    onNavigateBack: () -> Unit,
    onAppClick: (String, String) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var showMenu by remember { mutableStateOf(false) }

    // Re-sort tracked apps to top whenever this screen is opened/reopened
    LaunchedEffect(Unit) {
        viewModel.loadApps()
    }

    val filteredApps = remember(uiState.apps, uiState.searchQuery, uiState.showSystemApps) {
        uiState.apps.filter { app ->
            (uiState.showSystemApps || !app.isSystemApp) &&
                    (uiState.searchQuery.isBlank() ||
                            app.appName.contains(uiState.searchQuery, ignoreCase = true) ||
                            app.packageName.contains(uiState.searchQuery, ignoreCase = true))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Tracked Apps") },
                actions = {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(imageVector = Icons.Default.MoreVert, contentDescription = "Options")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Enable Recommended Only") },
                            onClick = {
                                viewModel.enableRecommendedOnly()
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Enable All") },
                            onClick = {
                                viewModel.setAllAppsTracked(true)
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Disable All") },
                            onClick = {
                                viewModel.setAllAppsTracked(false)
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (uiState.showSystemApps) "Hide System Apps" else "Show System Apps") },
                            onClick = {
                                viewModel.toggleShowSystemApps()
                                showMenu = false
                            }
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (filteredApps.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No apps found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = filteredApps,
                        key = { it.packageName },
                        contentType = { "app_row" }
                    ) { app ->
                        AppTrackedRow(
                            app = app,
                            onToggle = { viewModel.toggleAppTracked(app) },
                            onDeleteLogs = { viewModel.requestDeleteAppLogs(app) },
                            onClick = { onAppClick(app.packageName, app.appName) }
                        )
                    }
                }
            }
        }
    }

    uiState.appToDelete?.let { app ->
        AlertDialog(
            onDismissRequest = { viewModel.requestDeleteAppLogs(null) },
            title = { Text("Delete ${app.appName} Logs?") },
            text = {
                Text("This will permanently delete all ${app.notificationCount} captured notifications from ${app.appName}.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        BiometricAuthUtils.authenticateForDeletion(
                            context = context,
                            title = "Delete ${app.appName} Logs",
                            subtitle = "Verify fingerprint to delete ${app.notificationCount} logs"
                        ) {
                            viewModel.confirmDeleteAppLogs()
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.requestDeleteAppLogs(null) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AppTrackedRow(
    app: TrackedApp,
    onToggle: () -> Unit,
    onDeleteLogs: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconBadge(
            packageName = app.packageName,
            appName = app.appName,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = if (app.notificationCount > 0) "${app.notificationCount} logged • ${app.packageName}" else app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (app.notificationCount > 0) {
            IconButton(onClick = onDeleteLogs) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete ${app.appName} logs",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
        Switch(
            checked = app.isTracked,
            onCheckedChange = { onToggle() }
        )
    }
}
