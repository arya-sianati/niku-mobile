package com.niku.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.ReminderScheduler
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.data.SnoozeEvaluation
import com.niku.app.util.DateMath

class ReminderBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val store = SharedPreferencesPersistenceStore(context.applicationContext)
        val persisted = PersistedStateCodec.decode(store.readString(PersistedStateCodec.STORAGE_KEY))

        when (intent.action) {
            ACTION_FIRE_REMINDER -> {
                if (persisted.notificationSettings.enabled) {
                    ReminderNotificationManager.postNotificationFromIntent(
                        context = context.applicationContext,
                        intent = intent,
                        settings = persisted.notificationSettings
                    )
                }
            }
            ACTION_SNOOZE_REMINDER -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
                val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 15)
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                NotificationManagerCompat.from(context.applicationContext).cancel(notificationId)

                val now = System.currentTimeMillis()
                val tz = DateMath.defaultTimeZone()
                val repo = DemoAcademicRepository(timeZone = tz)
                val snapshot = repo.loadSnapshot(now)
                val task = (snapshot.tasks + persisted.personalTasks).firstOrNull { it.id == taskId } ?: return
                val isCompleted = taskId in persisted.manualCompletedTaskIds ||
                    (persisted.taskSubmissions[taskId]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
                val eval = ReminderScheduler.evaluateSnooze(
                    task = task,
                    snoozeMinutes = minutes,
                    nowMillis = now,
                    settings = persisted.notificationSettings,
                    isTaskCompleted = isCompleted,
                    timeZone = tz
                )
                if (eval is SnoozeEvaluation.Valid) {
                    val updated = persisted.copy(
                        snoozedReminders = persisted.snoozedReminders.filterNot { it.taskId == taskId } + eval.record
                    )
                    store.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(updated))
                    reconcileAndSync(context.applicationContext, updated, now, tz)
                }
            }
            ACTION_DISMISS_REMINDER -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                NotificationManagerCompat.from(context.applicationContext).cancel(notificationId)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val now = System.currentTimeMillis()
                val tz = DateMath.defaultTimeZone()
                reconcileAndSync(context.applicationContext, persisted, now, tz)
            }
        }
    }

    private fun reconcileAndSync(
        context: Context,
        persisted: com.niku.app.model.PersistedAppState,
        nowMillis: Long,
        tz: java.util.TimeZone
    ) {
        val snapshot = DemoAcademicRepository(timeZone = tz).loadSnapshot(nowMillis)
        val allTasks = snapshot.tasks + persisted.personalTasks
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = allTasks,
            settings = persisted.notificationSettings,
            nowMillis = nowMillis,
            isTaskCompleted = { task ->
                task.id in persisted.manualCompletedTaskIds ||
                    (persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
            },
            taskOverrides = persisted.taskReminderOverrides,
            coursePreferences = persisted.courseNotificationPreferences,
            snoozedReminders = persisted.snoozedReminders,
            classSessions = snapshot.classSessions,
            timeZone = tz
        )
        ReminderNotificationManager.syncScheduledAlarms(
            context = context,
            schedule = schedule,
            settings = persisted.notificationSettings
        )
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.niku.app.ACTION_FIRE_REMINDER"
        const val ACTION_SNOOZE_REMINDER = "com.niku.app.ACTION_SNOOZE_REMINDER"
        const val ACTION_DISMISS_REMINDER = "com.niku.app.ACTION_DISMISS_REMINDER"

        const val EXTRA_SPEC_ID = "extra_spec_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_PUBLIC_TITLE = "extra_public_title"
        const val EXTRA_PUBLIC_BODY = "extra_public_body"
        const val EXTRA_DEEP_LINK_ROUTE = "extra_deep_link_route"
        const val EXTRA_CHANNEL_ID = "extra_channel_id"
        const val EXTRA_IS_IMPORTANT = "extra_is_important"
        const val EXTRA_SUPPORTS_SNOOZE = "extra_supports_snooze"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_DUE_AT_MILLIS = "extra_due_at_millis"
        const val EXTRA_HIDE_SENSITIVE = "extra_hide_sensitive"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
