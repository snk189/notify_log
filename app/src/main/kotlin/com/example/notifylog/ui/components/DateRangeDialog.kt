package com.example.notifylog.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.notifylog.data.model.TrackedApp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(
    title: String,
    isDeleteMode: Boolean,
    apps: List<TrackedApp> = emptyList(),
    initialStartMs: Long? = null,
    initialEndMs: Long? = null,
    onCountMatches: (suspend (Long, Long, String?) -> Int)? = null,
    onClearFilter: (() -> Unit)? = null,
    onConfirm: (startMs: Long, endMs: Long, label: String, selectedPkg: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var startMs by remember { mutableLongStateOf(initialStartMs ?: (now - 7L * 86_400_000L)) }
    var endMs by remember { mutableLongStateOf(initialEndMs ?: now) }
    var isTillNow by remember { mutableStateOf(initialEndMs == null) }
    var customLabel by remember { mutableStateOf("Last 7 Days") }
    var selectedPkg by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var matchCount by remember { mutableStateOf<Int?>(null) }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    LaunchedEffect(startMs, endMs, isTillNow, selectedPkg) {
        if (onCountMatches != null) {
            val effectiveEnd = if (isTillNow) System.currentTimeMillis() else endMs
            matchCount = onCountMatches(startMs, effectiveEnd, selectedPkg)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isDeleteMode) Icons.Default.DeleteSweep else Icons.Default.DateRange,
                contentDescription = null,
                tint = if (isDeleteMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!isDeleteMode) {
                    Text(
                        text = "Quick Presets",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = customLabel == "Today",
                            onClick = {
                                startMs = todayStart
                                isTillNow = true
                                endMs = System.currentTimeMillis()
                                customLabel = "Today"
                            },
                            label = { Text("Today") }
                        )
                        FilterChip(
                            selected = customLabel == "Last 24h",
                            onClick = {
                                val t = System.currentTimeMillis()
                                startMs = t - 86_400_000L
                                isTillNow = true
                                endMs = t
                                customLabel = "Last 24h"
                            },
                            label = { Text("Last 24h") }
                        )
                        FilterChip(
                            selected = customLabel == "Last 7 Days",
                            onClick = {
                                val t = System.currentTimeMillis()
                                startMs = t - 7L * 86_400_000L
                                isTillNow = true
                                endMs = t
                                customLabel = "Last 7 Days"
                            },
                            label = { Text("Last 7d") }
                        )
                        FilterChip(
                            selected = customLabel == "Last 30 Days",
                            onClick = {
                                val t = System.currentTimeMillis()
                                startMs = t - 30L * 86_400_000L
                                isTillNow = true
                                endMs = t
                                customLabel = "Last 30d"
                            },
                            label = { Text("Last 30d") }
                        )
                        FilterChip(
                            selected = customLabel == "All Till Now",
                            onClick = {
                                startMs = 0L
                                isTillNow = true
                                endMs = System.currentTimeMillis()
                                customLabel = "All Till Now"
                            },
                            label = { Text("Till Now") }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                Text(
                    text = "Custom Date Range",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (startMs <= 0L) "Beginning" else dateFormatter.format(Date(startMs)),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    OutlinedButton(
                        onClick = { showEndPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTillNow) "Till Now" else dateFormatter.format(Date(endMs)),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                FilterChip(
                    selected = isTillNow,
                    onClick = {
                        isTillNow = !isTillNow
                        if (isTillNow) {
                            endMs = System.currentTimeMillis()
                            customLabel = if (startMs <= 0L) "All Till Now" else "${dateFormatter.format(Date(startMs))} - Now"
                        }
                    },
                    label = { Text("End Date: Till Now (Up to Date)") }
                )

                if (isDeleteMode && apps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "App Scope",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedPkg == null,
                            onClick = { selectedPkg = null },
                            label = { Text("All Apps") }
                        )
                        apps.filter { it.notificationCount > 0 }.forEach { app ->
                            FilterChip(
                                selected = selectedPkg == app.packageName,
                                onClick = { selectedPkg = app.packageName },
                                label = { Text("${app.appName} (${app.notificationCount})") }
                            )
                        }
                    }
                }

                matchCount?.let { count ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = if (isDeleteMode) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isDeleteMode) {
                                "$count notification${if (count == 1) "" else "s"} will be deleted in this range."
                            } else {
                                "$count notification${if (count == 1) "" else "s"} match this range."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveEnd = if (isTillNow) System.currentTimeMillis() else endMs
                    onConfirm(startMs, effectiveEnd, customLabel, selectedPkg)
                },
                colors = if (isDeleteMode) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(if (isDeleteMode) "Delete" else "Apply Filter")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onClearFilter != null && !isDeleteMode) {
                    TextButton(onClick = onClearFilter) {
                        Text("Reset")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )

    if (showStartPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = if (startMs > 0L) startMs else System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = picked
                                set(Calendar.HOUR_OF_DAY, 0)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            startMs = cal.timeInMillis
                            customLabel = if (isTillNow) {
                                "${dateFormatter.format(Date(startMs))} - Now"
                            } else {
                                "${dateFormatter.format(Date(startMs))} - ${dateFormatter.format(Date(endMs))}"
                            }
                        }
                        showStartPicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = endMs)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = picked
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                                set(Calendar.MILLISECOND, 999)
                            }
                            endMs = cal.timeInMillis
                            isTillNow = false
                            val startLabel = if (startMs <= 0L) "Start" else dateFormatter.format(Date(startMs))
                            customLabel = "$startLabel - ${dateFormatter.format(Date(endMs))}"
                        }
                        showEndPicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            isTillNow = true
                            endMs = System.currentTimeMillis()
                            customLabel = if (startMs <= 0L) "All Till Now" else "${dateFormatter.format(Date(startMs))} - Now"
                            showEndPicker = false
                        }
                    ) { Text("Till Now") }
                    TextButton(onClick = { showEndPicker = false }) { Text("Cancel") }
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
