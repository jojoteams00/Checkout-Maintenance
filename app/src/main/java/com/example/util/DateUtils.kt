package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {
    private val isoFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val displayFormat: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    fun todayIso(): String = isoFormat.format(Date())

    fun formatMillisToIso(millis: Long): String = isoFormat.format(Date(millis))

    fun formatIsoForDisplay(iso: String): String {
        if (iso.isBlank()) return ""
        return try {
            val parsed = isoFormat.parse(iso) ?: return iso
            displayFormat.format(parsed)
        } catch (_: Exception) {
            iso
        }
    }

    fun formatDateTimeForReport(): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
}
