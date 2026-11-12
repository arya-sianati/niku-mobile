package com.niku.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Abstraction over wall-clock time so unit tests can inject deterministic timestamps. */
interface Clock {
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

class FixedClock(private var fixedMillis: Long) : Clock {
    override fun nowMillis(): Long = fixedMillis
    fun setNowMillis(millis: Long) {
        fixedMillis = millis
    }
}

/** Calendar day identifier (1-based month 1..12 and day 1..31) safe across API 24+ and JVM tests. */
data class DayKey(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<DayKey> {

    override fun compareTo(other: DayKey): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toStorageString(): String {
        val m = month.toString().padStart(2, '0')
        val d = day.toString().padStart(2, '0')
        return "$year-$m-$d"
    }

    companion object {
        fun fromStorageString(value: String): DayKey? {
            val parts = value.trim().split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            return DayKey(y, m, d)
        }
    }
}

data class TimeOfDay(
    val hour: Int,
    val minute: Int
) {
    init {
        require(hour in 0..23) { "Hour must be in 0..23, got $hour" }
        require(minute in 0..59) { "Minute must be in 0..59, got $minute" }
    }

    val minutesSinceMidnight: Int get() = hour * 60 + minute

    fun format12Hour(): String = DateMath.formatTime(hour, minute)
}

object DateMath {

    fun defaultTimeZone(): TimeZone = TimeZone.getDefault()

    fun calendarFor(millis: Long, timeZone: TimeZone = defaultTimeZone()): Calendar {
        return Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = millis
        }
    }

    fun dayKeyFor(millis: Long, timeZone: TimeZone = defaultTimeZone()): DayKey {
        val cal = calendarFor(millis, timeZone)
        return DayKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun timeOfDayFor(millis: Long, timeZone: TimeZone = defaultTimeZone()): TimeOfDay {
        val cal = calendarFor(millis, timeZone)
        return TimeOfDay(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE)
        )
    }

    fun atTimeMillis(
        dayKey: DayKey,
        hour: Int,
        minute: Int,
        second: Int = 0,
        millisecond: Int = 0,
        timeZone: TimeZone = defaultTimeZone()
    ): Long {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            clear()
            set(Calendar.YEAR, dayKey.year)
            set(Calendar.MONTH, dayKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dayKey.day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, millisecond)
        }
        return cal.timeInMillis
    }

    fun startOfDayMillis(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): Long {
        return atTimeMillis(dayKey, 0, 0, 0, 0, timeZone)
    }

    fun endOfDayMillis(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): Long {
        return atTimeMillis(dayKey, 23, 59, 59, 999, timeZone)
    }

    fun addDays(dayKey: DayKey, days: Int, timeZone: TimeZone = defaultTimeZone()): DayKey {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            clear()
            set(Calendar.YEAR, dayKey.year)
            set(Calendar.MONTH, dayKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dayKey.day)
            set(Calendar.HOUR_OF_DAY, 12) // noon avoids DST midnight boundary drift
            add(Calendar.DAY_OF_MONTH, days)
        }
        return DayKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun dayOfWeek(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): Int {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            clear()
            set(Calendar.YEAR, dayKey.year)
            set(Calendar.MONTH, dayKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dayKey.day)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        return cal.get(Calendar.DAY_OF_WEEK)
    }

    fun isWeekday(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): Boolean {
        val dow = dayOfWeek(dayKey, timeZone)
        return dow in Calendar.MONDAY..Calendar.FRIDAY
    }

    fun daysBetween(from: DayKey, to: DayKey, timeZone: TimeZone = defaultTimeZone()): Int {
        val fromNoon = atTimeMillis(from, 12, 0, 0, 0, timeZone)
        val toNoon = atTimeMillis(to, 12, 0, 0, 0, timeZone)
        val millisPerDay = 24L * 60L * 60L * 1000L
        return kotlin.math.round((toNoon - fromNoon).toDouble() / millisPerDay.toDouble()).toInt()
    }

    /** Returns the Sunday starting the 7-day calendar week containing [dayKey]. */
    fun weekStartSunday(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): DayKey {
        val dow = dayOfWeek(dayKey, timeZone) // Calendar.SUNDAY == 1 .. Calendar.SATURDAY == 7
        val offset = dow - Calendar.SUNDAY
        return addDays(dayKey, -offset, timeZone)
    }

    fun weekDaysFor(anchorWeekStart: DayKey, weekOffset: Int, timeZone: TimeZone = defaultTimeZone()): List<DayKey> {
        val start = addDays(anchorWeekStart, weekOffset * 7, timeZone)
        return (0 until 7).map { addDays(start, it, timeZone) }
    }

    fun weekOffsetBetween(anchorWeekStart: DayKey, targetDay: DayKey, timeZone: TimeZone = defaultTimeZone()): Int {
        val targetStart = weekStartSunday(targetDay, timeZone)
        return daysBetween(anchorWeekStart, targetStart, timeZone) / 7
    }

    fun shortWeekdayLetter(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): String {
        return when (dayOfWeek(dayKey, timeZone)) {
            Calendar.SUNDAY -> "S"
            Calendar.MONDAY -> "M"
            Calendar.TUESDAY -> "T"
            Calendar.WEDNESDAY -> "W"
            Calendar.THURSDAY -> "T"
            Calendar.FRIDAY -> "F"
            Calendar.SATURDAY -> "S"
            else -> ""
        }
    }

    fun shortWeekdayName(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): String {
        return when (dayOfWeek(dayKey, timeZone)) {
            Calendar.SUNDAY -> "Sun"
            Calendar.MONDAY -> "Mon"
            Calendar.TUESDAY -> "Tue"
            Calendar.WEDNESDAY -> "Wed"
            Calendar.THURSDAY -> "Thu"
            Calendar.FRIDAY -> "Fri"
            Calendar.SATURDAY -> "Sat"
            else -> ""
        }
    }

    fun formatTime(hour: Int, minute: Int): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val minStr = minute.toString().padStart(2, '0')
        return "$displayHour:$minStr $amPm"
    }

    fun formatTimeMillis(millis: Long, timeZone: TimeZone = defaultTimeZone()): String {
        val tod = timeOfDayFor(millis, timeZone)
        return formatTime(tod.hour, tod.minute)
    }

    fun formatTimeRange(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): String = "${formatTime(startHour, startMinute)} – ${formatTime(endHour, endMinute)}"

    fun formatFullHeaderDate(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): String {
        val formatter = SimpleDateFormat("EEEE, MMM d", Locale.US).apply { this.timeZone = timeZone }
        return formatter.format(Date(atTimeMillis(dayKey, 12, 0, timeZone = timeZone)))
    }

    fun formatMonthYear(dayKey: DayKey, timeZone: TimeZone = defaultTimeZone()): String {
        val formatter = SimpleDateFormat("MMMM yyyy", Locale.US).apply { this.timeZone = timeZone }
        return formatter.format(Date(atTimeMillis(dayKey, 12, 0, timeZone = timeZone)))
    }

    fun formatShortDate(millis: Long, timeZone: TimeZone = defaultTimeZone()): String {
        val formatter = SimpleDateFormat("MMM d", Locale.US).apply { this.timeZone = timeZone }
        return formatter.format(Date(millis))
    }

    fun formatShortDayLabel(dayKey: DayKey, today: DayKey, timeZone: TimeZone = defaultTimeZone()): String {
        return when (daysBetween(today, dayKey, timeZone)) {
            -1 -> "Yesterday"
            0 -> "Today"
            1 -> "Tomorrow"
            else -> {
                val formatter = SimpleDateFormat("EEE, MMM d", Locale.US).apply { this.timeZone = timeZone }
                formatter.format(Date(atTimeMillis(dayKey, 12, 0, timeZone = timeZone)))
            }
        }
    }

    fun formatDateTime(millis: Long, timeZone: TimeZone = defaultTimeZone()): String {
        val formatter = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.US).apply { this.timeZone = timeZone }
        return formatter.format(Date(millis))
    }

    fun formatRelativeDue(
        dueMillis: Long,
        nowMillis: Long,
        isCompleted: Boolean = false,
        timeZone: TimeZone = defaultTimeZone()
    ): String {
        val today = dayKeyFor(nowMillis, timeZone)
        val dueDay = dayKeyFor(dueMillis, timeZone)
        val dayDelta = daysBetween(today, dueDay, timeZone)
        val timePart = formatTimeMillis(dueMillis, timeZone)
        val prefix = when (dayDelta) {
            -1 -> "Yesterday"
            0 -> "Today"
            1 -> "Tomorrow"
            else -> {
                val formatter = SimpleDateFormat("EEE, MMM d", Locale.US).apply { this.timeZone = timeZone }
                formatter.format(Date(dueMillis))
            }
        }
        return if (!isCompleted && dueMillis < nowMillis) {
            "Overdue • $prefix, $timePart"
        } else {
            "$prefix, $timePart"
        }
    }

    fun formatRelativeTimestamp(
        timestampMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone = defaultTimeZone()
    ): String {
        val diffMillis = nowMillis - timestampMillis
        if (diffMillis < 0) return formatShortDate(timestampMillis, timeZone)
        val minutes = diffMillis / (60L * 1000L)
        val hours = diffMillis / (60L * 60L * 1000L)
        return when {
            minutes < 2 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            daysBetween(dayKeyFor(timestampMillis, timeZone), dayKeyFor(nowMillis, timeZone), timeZone) == 1 ->
                "Yesterday"
            else -> {
                val days = daysBetween(dayKeyFor(timestampMillis, timeZone), dayKeyFor(nowMillis, timeZone), timeZone)
                if (days in 2..6) "${days}d ago" else formatShortDate(timestampMillis, timeZone)
            }
        }
    }

    fun greetingForHour(hour: Int): String {
        return when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
}
