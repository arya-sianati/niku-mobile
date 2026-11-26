package com.niku.app.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.niku.app.MainActivity
import com.niku.app.data.AcademicUpdateDeliverySpec
import com.niku.app.data.ReconciledReminderSchedule
import com.niku.app.data.ReminderScheduler
import com.niku.app.data.ScheduledNotificationSpec
import com.niku.app.data.ScheduledReminderKind
import com.niku.app.model.NotificationSettings
import com.niku.app.util.DateMath

object ReminderNotificationManager {

    const val CHANNEL_MORNING_SUMMARY = "niku_morning_summary"
    const val CHANNEL_DEADLINES_IMPORTANT = "niku_deadlines_important"
    const val CHANNEL_DEADLINES = "niku_deadlines"
    const val CHANNEL_UPDATES = "niku_academic_updates"
    const val CHANNEL_CLASSES = "niku_classes"

    const val EXTRA_NOTIFICATION_ROUTE = "com.niku.app.EXTRA_NOTIFICATION_ROUTE"

    private const val PREFS_ALARMS = "niku_scheduled_alarms"
    private const val KEY_ALARM_IDS = "scheduled_ids"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_MORNING_SUMMARY,
                "Morning Academic Summary",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily morning overview of overdue and upcoming academic work"
            },
            NotificationChannel(
                CHANNEL_DEADLINES_IMPORTANT,
                "Important Exams & Projects",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority reminders for exams and major projects"
            },
            NotificationChannel(
                CHANNEL_DEADLINES,
                "Deadline & Task Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reminders before assignments, quizzes, discussions, and personal tasks"
            },
            NotificationChannel(
                CHANNEL_UPDATES,
                "Academic Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Grades, announcements, and new course content"
            },
            NotificationChannel(
                CHANNEL_CLASSES,
                "Class Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Optional reminders before scheduled class sessions"
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!notificationsEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openSystemNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun syncScheduledAlarms(
        context: Context,
        schedule: ReconciledReminderSchedule,
        settings: NotificationSettings
    ) {
        ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = context.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_ALARM_IDS, emptySet()) ?: emptySet()
        val nextIds = schedule.specs.map { it.id }.toSet()

        // Cancel alarms that are no longer scheduled
        for (staleId in previousIds - nextIds) {
            val pending = buildAlarmPendingIntent(
                context = context,
                specId = staleId,
                spec = null,
                hideSensitive = settings.hideSensitiveLockScreenDetails,
                flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }

        // Schedule current alarms using battery-friendly setAndAllowWhileIdle (no exact-alarm permission required)
        for (spec in schedule.specs) {
            val pending = buildAlarmPendingIntent(
                context = context,
                specId = spec.id,
                spec = spec,
                hideSensitive = settings.hideSensitiveLockScreenDetails,
                flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ) ?: continue
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                spec.fireAtMillis,
                pending
            )
        }

        prefs.edit().putStringSet(KEY_ALARM_IDS, nextIds).apply()
    }

    fun postNotification(
        context: Context,
        spec: ScheduledNotificationSpec,
        settings: NotificationSettings
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val specId = spec.id
        val title = spec.title
        val body = spec.body
        val publicTitle = spec.publicTitle
        val publicBody = spec.publicBody
        val route = spec.deepLinkRoute
        val channelId = channelForSpec(spec)
        val isImportant = spec.isImportant
        val supportsSnooze = spec.supportsSnooze
        val taskId = spec.taskIds.firstOrNull()
        val dueAtMillis = spec.dueAtMillis ?: -1L
        val hideSensitive = settings.hideSensitiveLockScreenDetails

        val notificationId = specId.hashCode()
        val viewIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ROUTE, route)
        }
        val viewPending = PendingIntent.getActivity(
            context,
            notificationId,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(publicTitle)
            .setContentText(publicBody)
            .setAutoCancel(true)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(if (hideSensitive) publicTitle else title)
            .setContentText(if (hideSensitive) publicBody else body)
            .setPriority(if (isImportant) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(
                if (hideSensitive) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setPublicVersion(publicNotification)
            .setContentIntent(viewPending)
            .setAutoCancel(true)
            .addAction(0, "View activity", viewPending)

        val now = System.currentTimeMillis()
        val tz = DateMath.defaultTimeZone()
        if (supportsSnooze && taskId != null && dueAtMillis > now) {
            for (minutes in listOf(15, 30, 60)) {
                val snoozeAt = now + minutes * 60_000L
                if (snoozeAt < dueAtMillis && !ReminderScheduler.isInQuietHours(snoozeAt, settings, tz)) {
                    val snoozeIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
                        action = ReminderBroadcastReceiver.ACTION_SNOOZE_REMINDER
                        putExtra(ReminderBroadcastReceiver.EXTRA_TASK_ID, taskId)
                        putExtra(ReminderBroadcastReceiver.EXTRA_SNOOZE_MINUTES, minutes)
                        putExtra(ReminderBroadcastReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                    }
                    val snoozePending = PendingIntent.getBroadcast(
                        context,
                        ("$specId:snooze:$minutes").hashCode(),
                        snoozeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val label = if (minutes == 60) "Snooze 1h" else "Snooze ${minutes}m"
                    builder.addAction(0, label, snoozePending)
                }
            }
        }

        val dismissIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ReminderBroadcastReceiver.ACTION_DISMISS_REMINDER
            putExtra(ReminderBroadcastReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            ("$specId:dismiss").hashCode(),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Dismiss", dismissPending)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postAcademicUpdate(
        context: Context,
        spec: AcademicUpdateDeliverySpec,
        settings: NotificationSettings
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val hideSensitive = settings.hideSensitiveLockScreenDetails || spec.hideSensitiveLockScreenDetails
        val notificationId = ("update:${spec.notificationId}").hashCode()
        val viewIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ROUTE, spec.deepLinkRoute)
        }
        val viewPending = PendingIntent.getActivity(
            context,
            notificationId,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(spec.publicTitle)
            .setContentText(spec.publicBody)
            .setAutoCancel(true)
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(if (hideSensitive) spec.publicTitle else spec.title)
            .setContentText(if (hideSensitive) spec.publicBody else spec.body)
            .setPriority(if (spec.isImportant) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(
                if (hideSensitive) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setPublicVersion(publicNotification)
            .setContentIntent(viewPending)
            .setAutoCancel(true)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        specId: String,
        spec: ScheduledNotificationSpec?,
        hideSensitive: Boolean,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ReminderBroadcastReceiver.ACTION_FIRE_REMINDER
            putExtra(ReminderBroadcastReceiver.EXTRA_SPEC_ID, specId)
            if (spec != null) {
                putExtra(ReminderBroadcastReceiver.EXTRA_SPEC_KIND, spec.kind.name)
                putExtra(ReminderBroadcastReceiver.EXTRA_FIRE_AT_MILLIS, spec.fireAtMillis)
                putStringArrayListExtra(ReminderBroadcastReceiver.EXTRA_TASK_IDS, ArrayList(spec.taskIds))
                putExtra(ReminderBroadcastReceiver.EXTRA_TITLE, spec.title)
                putExtra(ReminderBroadcastReceiver.EXTRA_BODY, spec.body)
                putExtra(ReminderBroadcastReceiver.EXTRA_PUBLIC_TITLE, spec.publicTitle)
                putExtra(ReminderBroadcastReceiver.EXTRA_PUBLIC_BODY, spec.publicBody)
                putExtra(ReminderBroadcastReceiver.EXTRA_DEEP_LINK_ROUTE, spec.deepLinkRoute)
                putExtra(ReminderBroadcastReceiver.EXTRA_CHANNEL_ID, channelForSpec(spec))
                putExtra(ReminderBroadcastReceiver.EXTRA_IS_IMPORTANT, spec.isImportant)
                putExtra(ReminderBroadcastReceiver.EXTRA_SUPPORTS_SNOOZE, spec.supportsSnooze)
                putExtra(ReminderBroadcastReceiver.EXTRA_TASK_ID, spec.taskIds.firstOrNull())
                putExtra(ReminderBroadcastReceiver.EXTRA_DUE_AT_MILLIS, spec.dueAtMillis ?: -1L)
                putExtra(ReminderBroadcastReceiver.EXTRA_HIDE_SENSITIVE, hideSensitive)
            }
        }
        return PendingIntent.getBroadcast(context, specId.hashCode(), intent, flags)
    }

    private fun channelForSpec(spec: ScheduledNotificationSpec): String = when (spec.kind) {
        ScheduledReminderKind.MORNING_SUMMARY -> CHANNEL_MORNING_SUMMARY
        ScheduledReminderKind.CLASS_SESSION -> CHANNEL_CLASSES
        ScheduledReminderKind.DEADLINE_OFFSET,
        ScheduledReminderKind.GROUPED_DEADLINE,
        ScheduledReminderKind.SNOOZED -> {
            if (spec.isImportant) CHANNEL_DEADLINES_IMPORTANT else CHANNEL_DEADLINES
        }
    }
}
