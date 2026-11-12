package com.example.notifylog.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
fun ClearAllConfirmDialog(
    appName: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val message = if (appName != null) {
        "Are you sure you want to clear all notifications for $appName?"
    } else {
        "Are you sure you want to clear all notification history?"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear Notifications") },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Clear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
