package com.example.notifylog.ui.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notifylog.data.prefs.AppPreferences
import com.example.notifylog.data.repository.NotificationRepository
import com.example.notifylog.util.MediaStorageUtils
import com.example.notifylog.util.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToAppSelection: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences.getInstance(context) }
    val repository = remember { NotificationRepository.getInstance(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifAccessGranted by remember { mutableStateOf(PermissionUtils.isNotificationAccessGranted(context)) }
    var ignoringBattery by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }
    var bgRestricted by remember { mutableStateOf(PermissionUtils.isBackgroundRestricted(context)) }
    var bgReady by remember { mutableStateOf(PermissionUtils.isBackgroundUsageReady(context)) }
    var mediaReadGranted by remember { mutableStateOf(PermissionUtils.hasMediaReadPermission(context)) }
    var allFilesAccess by remember { mutableStateOf(PermissionUtils.hasAllFilesAccess()) }
    var contactsGranted by remember { mutableStateOf(PermissionUtils.hasContactsPermission(context)) }

    var autoSaveEnabled by remember { mutableStateOf(prefs.isAutoSaveMediaEnabled) }
    var syncWhatsAppLocal by remember { mutableStateOf(prefs.isSyncWhatsAppLocalEnabled) }
    var trustedContactsOnly by remember { mutableStateOf(prefs.onlyTrustedContactsForMedia) }

    var phoneWifiIp by remember { mutableStateOf(com.example.notifylog.util.AppUpdateManager.getDeviceWifiIp(context) ?: "Unknown") }
    val installedVersion = remember { com.example.notifylog.util.AppUpdateManager.getInstalledVersion(context) }
    var serverIpInput by remember { mutableStateOf("192.168.0.102") }
    var isAutoDetecting by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<com.example.notifylog.util.AppUpdateManager.CheckResult?>(null) }
    var availableUpdate by remember { mutableStateOf<com.example.notifylog.util.AppUpdateManager.UpdateInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var duplicateCleanupSummary by remember { mutableStateOf<String?>(null) }

    fun refreshState() {
        notifAccessGranted = PermissionUtils.isNotificationAccessGranted(context)
        ignoringBattery = PermissionUtils.isIgnoringBatteryOptimizations(context)
        bgRestricted = PermissionUtils.isBackgroundRestricted(context)
        bgReady = PermissionUtils.isBackgroundUsageReady(context)
        mediaReadGranted = PermissionUtils.hasMediaReadPermission(context)
        allFilesAccess = PermissionUtils.hasAllFilesAccess()
        contactsGranted = PermissionUtils.hasContactsPermission(context)
        autoSaveEnabled = prefs.isAutoSaveMediaEnabled
        syncWhatsAppLocal = prefs.isSyncWhatsAppLocalEnabled
        trustedContactsOnly = prefs.onlyTrustedContactsForMedia
        phoneWifiIp = com.example.notifylog.util.AppUpdateManager.getDeviceWifiIp(context) ?: "Unknown"
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshState()
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionUtils.hasAllFilesAccess()) {
            PermissionUtils.openAllFilesAccessSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Column {
                        Text(
                            text = "Settings & Shield",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Permissions, auto-save, and media capture setup",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader("Service & Permissions")
            }

            item {
                PermissionStatusCard(
                    icon = Icons.Default.NotificationsActive,
                    title = "Notification Listener",
                    statusText = if (notifAccessGranted) "Active & Capturing" else "Required — Tap to enable",
                    isHealthy = notifAccessGranted,
                    onClick = { PermissionUtils.openNotificationAccessSettings(context) }
                )
            }

            item {
                val batteryStatusText = when {
                    ignoringBattery -> "Unrestricted (Always Active)"
                    bgRestricted -> "Restricted — Tap to turn on background usage"
                    bgReady -> "Allowed (Optimized) — Tap for Unrestricted"
                    else -> "Tap to Allow Unrestricted Background"
                }
                PermissionStatusCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "Background Usage",
                    statusText = batteryStatusText,
                    isHealthy = bgReady,
                    onClick = {
                        if (bgRestricted) {
                            PermissionUtils.openAppBatterySettings(context)
                        } else {
                            PermissionUtils.requestIgnoreBatteryOptimization(context)
                        }
                    }
                )
            }

            item {
                PermissionStatusCard(
                    icon = Icons.Default.Contacts,
                    title = "Contacts Permission (Verify Senders)",
                    statusText = if (contactsGranted) {
                        "Granted — Media only allowed from saved numbers/contacts"
                    } else {
                        "Tap to grant — Required to verify saved contacts vs unknown businesses"
                    },
                    isHealthy = contactsGranted,
                    onClick = {
                        contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                )
            }

            item {
                PermissionStatusCard(
                    icon = Icons.Default.FolderShared,
                    title = "Storage & WhatsApp Folder Access (Optional)",
                    statusText = when {
                        allFilesAccess -> "All Files Access Granted (Full WhatsApp linking)"
                        mediaReadGranted -> "Media Read Granted (Tap to grant All Files for Android/media)"
                        else -> "Tap to allow linking downloaded WhatsApp files"
                    },
                    isHealthy = allFilesAccess || mediaReadGranted,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            mediaPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_MEDIA_IMAGES,
                                    Manifest.permission.READ_MEDIA_VIDEO,
                                    Manifest.permission.READ_MEDIA_AUDIO
                                )
                            )
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            PermissionUtils.openAllFilesAccessSettings(context)
                        } else {
                            mediaPermLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader("Media Capture & Auto-Save")
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Save Captured Media",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Automatically save captured photos, stickers, GIFs, video frames, audio & documents to Gallery / Downloads.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = autoSaveEnabled,
                                onCheckedChange = { enabled ->
                                    prefs.isAutoSaveMediaEnabled = enabled
                                    autoSaveEnabled = enabled
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Link WhatsApp Local Media",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Allow one-tap linking of files you later download in WhatsApp for in-app preview without opening chats.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = syncWhatsAppLocal,
                                onCheckedChange = { enabled ->
                                    prefs.isSyncWhatsAppLocalEnabled = enabled
                                    syncWhatsAppLocal = enabled
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved Contacts Only for Media",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Block media/files from unknown numbers and unsaved WhatsApp Business accounts unless saved in Contacts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = trustedContactsOnly,
                                onCheckedChange = { enabled ->
                                    prefs.onlyTrustedContactsForMedia = enabled
                                    trustedContactsOnly = enabled
                                    if (enabled && !contactsGranted) {
                                        contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader("Wi-Fi App Updates")
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Wi-Fi Server Auto-Update",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Installed: v${installedVersion.second} (Build ${installedVersion.first})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Phone IP: $phoneWifiIp • Port ${com.example.notifylog.util.AppUpdateManager.DEFAULT_HTTP_PORT}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = serverIpInput,
                                onValueChange = { serverIpInput = it.trim() },
                                label = { Text("Laptop / Server IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Button(
                                onClick = {
                                    scope.launch {
                                        isAutoDetecting = true
                                        val detected = com.example.notifylog.util.AppUpdateManager.autoDetectServerIp(context)
                                        isAutoDetecting = false
                                        if (detected != null) {
                                            serverIpInput = detected
                                            Toast.makeText(context, "Found Wi-Fi Server at $detected", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Beacon not received. Verify Wi-Fi network.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !isAutoDetecting
                            ) {
                                if (isAutoDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Auto-IP")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        isCheckingUpdate = true
                                        var targetIp = serverIpInput
                                        var res = com.example.notifylog.util.AppUpdateManager.checkUpdateDetailed(context, targetIp)
                                        if (res is com.example.notifylog.util.AppUpdateManager.CheckResult.ServerUnreachable) {
                                            val detected = com.example.notifylog.util.AppUpdateManager.autoDetectServerIp(context)
                                            if (detected != null && detected != targetIp) {
                                                targetIp = detected
                                                serverIpInput = detected
                                                res = com.example.notifylog.util.AppUpdateManager.checkUpdateDetailed(context, targetIp)
                                            }
                                        }
                                        isCheckingUpdate = false
                                        checkResult = res
                                        availableUpdate = when (res) {
                                            is com.example.notifylog.util.AppUpdateManager.CheckResult.UpdateAvailable -> res.info
                                            else -> null
                                        }
                                    }
                                },
                                enabled = !isCheckingUpdate && !isDownloadingUpdate
                            ) {
                                if (isCheckingUpdate) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("Check Update")
                            }

                            availableUpdate?.let { upd ->
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isDownloadingUpdate = true
                                            val file = com.example.notifylog.util.AppUpdateManager.downloadApk(
                                                context = context,
                                                apkUrl = upd.apkUrl
                                            ) { p -> downloadProgress = p }
                                            isDownloadingUpdate = false
                                            if (file != null) {
                                                com.example.notifylog.util.AppUpdateManager.installApk(context, file)
                                            } else {
                                                Toast.makeText(context, "Download failed", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isDownloadingUpdate
                                ) {
                                    if (isDownloadingUpdate) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${(downloadProgress * 100).toInt()}%")
                                    } else {
                                        Text("Pull & Install Update")
                                    }
                                }
                            }
                        }

                        // Granular status display so user and debugging know exactly what happened
                        checkResult?.let { result ->
                            Spacer(modifier = Modifier.height(10.dp))
                            val (cardColor, textColor, textContent) = when (result) {
                                is com.example.notifylog.util.AppUpdateManager.CheckResult.UpdateAvailable -> {
                                    Triple(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.onPrimaryContainer,
                                        "NEW UPDATE AVAILABLE: v${result.info.versionName} (Build ${result.info.versionCode})\nCurrent Version: v${result.currentVersion} (Build ${installedVersion.first})\n${result.info.changeLog}"
                                    )
                                }
                                is com.example.notifylog.util.AppUpdateManager.CheckResult.UpToDate -> {
                                    Triple(
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        MaterialTheme.colorScheme.onSecondaryContainer,
                                        "UP TO DATE: Installed v${result.currentVersion} (Build ${installedVersion.first}) matches server v${result.info.versionName} (Build ${result.info.versionCode})."
                                    )
                                }
                                is com.example.notifylog.util.AppUpdateManager.CheckResult.ServerReachedNoUpdateFile -> {
                                    Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        "SERVER REACHED (HTTP ${result.httpCode}): ${result.message}"
                                    )
                                }
                                is com.example.notifylog.util.AppUpdateManager.CheckResult.ServerUnreachable -> {
                                    Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        "CANNOT REACH SERVER: ${result.reason}"
                                    )
                                }
                                is com.example.notifylog.util.AppUpdateManager.CheckResult.NetworkError -> {
                                    Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        "NETWORK ERROR: ${result.reason}"
                                    )
                                }
                            }

                            Surface(
                                color = cardColor,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = textContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader("Tracked Apps & Data")
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToAppSelection() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Manage Tracked Apps",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Choose which apps NotifyLog captures (WhatsApp, Instagram, Telegram, etc.)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                val deleted = repository.removeDuplicates()
                                val msg = if (deleted > 0) {
                                    "Deleted $deleted duplicate notification${if (deleted == 1) "" else "s"}"
                                } else {
                                    "No duplicate notifications found"
                                }
                                duplicateCleanupSummary = msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remove Duplicate Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = duplicateCleanupSummary ?: "Clean up repeated WhatsApp/bundled entries and see deleted count",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (duplicateCleanupSummary != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                val all = repository.getNotifications(limit = 1000)
                                withContext(Dispatchers.IO) {
                                    MediaStorageUtils.exportLogsToDownloads(context, all)
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Export All Logs (.txt)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Save a readable transcript to Downloads/NotifyLog",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "How Media Capture Works (Safe Mode)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "• Photos & GIFs: Captured directly from notification bitmaps and attachment URIs.\n" +
                                "• Stickers: WebP stickers from MessagingStyle URIs play natively with animation.\n" +
                                "• Videos: Video frame preview & attachment URI are captured cleanly; plays inside the safe in-app viewer.\n" +
                                "• Voice Notes & Documents: Filename, duration, and URI bytes are isolated internally; PDFs preview inside our sandboxed renderer and unknown executables (.apk/.exe/.bat/.html) are flagged before opening.\n" +
                                "• WhatsApp Auto-Download OFF: Android only exposes what WhatsApp puts in the notification tray (thumbnails/stickers/metadata). NotifyLog never silently downloads unknown sender files over WhatsApp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun PermissionStatusCard(
    icon: ImageVector,
    title: String,
    statusText: String,
    isHealthy: Boolean,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHealthy) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isHealthy) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                },
                modifier = Modifier.size(40.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isHealthy) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (isHealthy) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isHealthy) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
