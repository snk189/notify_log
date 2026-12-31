package com.example.notifylog.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("HH:mm", Locale.getDefault())
    }
    private val fullDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
    }
    private val shortDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM", Locale.getDefault())
    }

    fun formatTime(timestamp: Long): String {
        return timeFormat.get()?.format(Date(timestamp)) ?: ""
    }

    fun formatFullDateTime(timestamp: Long): String {
        return fullDateFormat.get()?.format(Date(timestamp)) ?: ""
    }

    fun formatRelativeTime(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timestamp

        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        return when {
            diff < 60_000 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday ${formatTime(timestamp)}"
            days < 7 -> "${days}d ago"
            else -> shortDateFormat.get()?.format(Date(timestamp)) ?: ""
        }
    }
}
