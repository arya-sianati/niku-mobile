package com.niku.app.widgets

import com.niku.app.util.DateMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object WidgetFormatting {

    private const val ONE_MINUTE_MILLIS = 60_000L
    private const val ONE_HOUR_MILLIS = 60L * ONE_MINUTE_MILLIS
    private const val TWENTY_FOUR_HOURS_MILLIS = 24L * ONE_HOUR_MILLIS

    /**
     * Overdue or due within 24h -> relative countdown ("Overdue 1h", "In 2h 15m").
     * More than 24h away -> normal date/time ("Nov 28, 11:59 PM").
     */
    fun formatDueLabel(
        dueAtMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): String {
        val diff = dueAtMillis - nowMillis
        if (diff < 0L) {
            val absMillis = -diff
            val totalMinutes = (absMillis / ONE_MINUTE_MILLIS).coerceAtLeast(1L)
            val days = totalMinutes / (24L * 60L)
            val hours = (totalMinutes % (24L * 60L)) / 60L
            val minutes = totalMinutes % 60L
            return when {
                days >= 1L -> "Overdue ${days}d"
                hours >= 1L && minutes > 0L -> "Overdue ${hours}h ${minutes}m"
                hours >= 1L -> "Overdue ${hours}h"
                else -> "Overdue ${totalMinutes}m"
            }
        }
        if (diff <= TWENTY_FOUR_HOURS_MILLIS) {
            val totalMinutes = (diff / ONE_MINUTE_MILLIS).coerceAtLeast(1L)
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return when {
                hours >= 1L && minutes > 0L -> "In ${hours}h ${minutes}m"
                hours >= 1L -> "In ${hours}h"
                else -> "In ${totalMinutes}m"
            }
        }
        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(dueAtMillis))
    }

    fun formatGrade(percent: Double?, letterGrade: String?): String {
        if (percent == null) return "--"
        val pctText = String.format(Locale.US, "%.1f%%", percent)
        return if (!letterGrade.isNullOrBlank()) "$pctText ($letterGrade)" else pctText
    }
}
