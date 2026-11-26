package com.niku.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.niku.app.data.DeliveryRequest
import com.niku.app.data.DeliveryValidationResult
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.ReminderScheduler
import com.niku.app.data.ScheduledReminderKind
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.data.SnoozeEvaluation
import com.niku.app.model.AcademicTask
import com.niku.app.model.PersistedAppState
import com.niku.app.util.DateMath

class ReminderBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val appContext = context.applicationContext
        val store = SharedPreferencesPersistenceStore(appContext)
        var persisted = PersistedStateCodec.decode(store.readString(PersistedStateCodec.STORAGE_KEY))

        when (intent.action) {
            ACTION_FIRE_REMINDER -> {
                val specId = intent.getStringExtra(EXTRA_SPEC_ID) ?: return
                val now = System.currentTimeMillis()
                val tz = DateMath.defaultTimeZone()
                val snapshot = DemoAcademicRepository(timeZone = tz).loadSnapshot(now)
                val allTasks = snapshot.tasks + persisted.personalTasks
                val request = buildDeliveryRequest(intent, specId, now)

                val validation = ReminderScheduler.validateDelivery(
                    request = request,
                    tasks = allTasks,
                    settings = persisted.notificationSettings,
                    nowMillis = now,
                    isTaskCompleted = { isTaskCompleted(it, persisted) },
                    taskOverrides = persisted.taskReminderOverrides,
                    coursePreferences = persisted.courseNotificationPreferences,
                    snoozedReminders = persisted.snoozedReminders,
                    classSessions = snapshot.classSessions,
                    timeZone = tz
                )

                if (validation is DeliveryValidationResult.Deliver) {
                    ReminderNotificationManager.postNotification(
                        context = appContext,
                        spec = validation.spec,
                        settings = persisted.notificationSettings
                    )
                }

                if (request.kind == ScheduledReminderKind.SNOOZED) {
                    val remainingSnoozes = persisted.snoozedReminders.filterNot { snooze ->
                        "snooze:${snooze.id}" == specId ||
                            (snooze.taskId == request.taskIds.firstOrNull() &&
                                snooze.fireAtMillis == request.scheduledFireAtMillis)
                    }
                    val prunedSnoozes = ReminderScheduler.pruneInvalidSnoozes(
                        snoozedReminders = remainingSnoozes,
                        tasks = allTasks,
                        settings = persisted.notificationSettings,
                        nowMillis = now,
                        isTaskCompleted = { isTaskCompleted(it, persisted) },
                        taskOverrides = persisted.taskReminderOverrides,
                        coursePreferences = persisted.courseNotificationPreferences,
                        timeZone = tz
                    )
                    if (prunedSnoozes != persisted.snoozedReminders) {
                        persisted = persisted.copy(snoozedReminders = prunedSnoozes)
                        store.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(persisted))
                    }
                }

                if (request.kind == ScheduledReminderKind.MORNING_SUMMARY) {
                    val rollingNow = maxOf(now, request.scheduledFireAtMillis + 1L)
                    reconcileAndSync(appContext, store, persisted, rollingNow, tz)
                }
            }
            ACTION_SNOOZE_REMINDER -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
                val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 15)
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                NotificationManagerCompat.from(appContext).cancel(notificationId)

                val now = System.currentTimeMillis()
                val tz = DateMath.defaultTimeZone()
                val repo = DemoAcademicRepository(timeZone = tz)
                val snapshot = repo.loadSnapshot(now)
                val allTasks = snapshot.tasks + persisted.personalTasks
                val task = allTasks.firstOrNull { it.id == taskId } ?: return
                val eval = ReminderScheduler.evaluateSnooze(
                    task = task,
                    snoozeMinutes = minutes,
                    nowMillis = now,
                    settings = persisted.notificationSettings,
                    isTaskCompleted = isTaskCompleted(task, persisted),
                    timeZone = tz
                )
                if (eval is SnoozeEvaluation.Valid) {
                    val nextSnoozes = ReminderScheduler.pruneInvalidSnoozes(
                        snoozedReminders = persisted.snoozedReminders.filterNot { it.taskId == taskId } + eval.record,
                        tasks = allTasks,
                        settings = persisted.notificationSettings,
                        nowMillis = now,
                        isTaskCompleted = { isTaskCompleted(it, persisted) },
                        taskOverrides = persisted.taskReminderOverrides,
                        coursePreferences = persisted.courseNotificationPreferences,
                        timeZone = tz
                    )
                    val updated = persisted.copy(snoozedReminders = nextSnoozes)
                    store.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(updated))
                    reconcileAndSync(appContext, store, updated, now, tz)
                }
            }
            ACTION_DISMISS_REMINDER -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                NotificationManagerCompat.from(appContext).cancel(notificationId)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val now = System.currentTimeMillis()
                val tz = DateMath.defaultTimeZone()
                reconcileAndSync(appContext, store, persisted, now, tz)
            }
        }
    }

    private fun buildDeliveryRequest(intent: Intent, specId: String, nowMillis: Long): DeliveryRequest {
        val kindName = intent.getStringExtra(EXTRA_SPEC_KIND)
        val kind = ScheduledReminderKind.entries.firstOrNull { it.name == kindName }
            ?: inferKindFromSpecId(specId)
        val fireAt = intent.getLongExtra(EXTRA_FIRE_AT_MILLIS, -1L)
            .takeIf { it > 0L }
            ?: inferFireAtFromSpecId(specId, kind)
            ?: nowMillis
        val dueAt = intent.getLongExtra(EXTRA_DUE_AT_MILLIS, -1L)
            .takeIf { it > 0L }
            ?: inferDueAtFromSpecId(specId, kind)
        val taskIds = intent.getStringArrayListExtra(EXTRA_TASK_IDS)
            ?: listOfNotNull(intent.getStringExtra(EXTRA_TASK_ID))
        return DeliveryRequest(
            specId = specId,
            kind = kind,
            scheduledFireAtMillis = fireAt,
            scheduledDueAtMillis = dueAt,
            taskIds = taskIds
        )
    }

    private fun inferKindFromSpecId(specId: String): ScheduledReminderKind = when {
        specId.startsWith("summary:") -> ScheduledReminderKind.MORNING_SUMMARY
        specId.startsWith("group:") -> ScheduledReminderKind.GROUPED_DEADLINE
        specId.startsWith("snooze:") -> ScheduledReminderKind.SNOOZED
        specId.startsWith("class:") -> ScheduledReminderKind.CLASS_SESSION
        else -> ScheduledReminderKind.DEADLINE_OFFSET
    }

    private fun inferFireAtFromSpecId(specId: String, kind: ScheduledReminderKind): Long? {
        val parts = specId.split(":")
        return when (kind) {
            ScheduledReminderKind.DEADLINE_OFFSET,
            ScheduledReminderKind.GROUPED_DEADLINE,
            ScheduledReminderKind.SNOOZED -> parts.lastOrNull()?.toLongOrNull()
            else -> null
        }
    }

    private fun inferDueAtFromSpecId(specId: String, kind: ScheduledReminderKind): Long? {
        if (kind != ScheduledReminderKind.GROUPED_DEADLINE) return null
        val parts = specId.split(":")
        return parts.getOrNull(1)?.toLongOrNull()
    }

    private fun isTaskCompleted(task: AcademicTask, persisted: PersistedAppState): Boolean {
        return task.id in persisted.manualCompletedTaskIds ||
            (persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
    }

    private fun reconcileAndSync(
        context: Context,
        store: SharedPreferencesPersistenceStore,
        persisted: PersistedAppState,
        nowMillis: Long,
        tz: java.util.TimeZone
    ) {
        val snapshot = DemoAcademicRepository(timeZone = tz).loadSnapshot(nowMillis)
        val allTasks = snapshot.tasks + persisted.personalTasks
        val prunedSnoozes = ReminderScheduler.pruneInvalidSnoozes(
            snoozedReminders = persisted.snoozedReminders,
            tasks = allTasks,
            settings = persisted.notificationSettings,
            nowMillis = nowMillis,
            isTaskCompleted = { isTaskCompleted(it, persisted) },
            taskOverrides = persisted.taskReminderOverrides,
            coursePreferences = persisted.courseNotificationPreferences,
            timeZone = tz
        )
        val effectivePersisted = if (prunedSnoozes != persisted.snoozedReminders) {
            persisted.copy(snoozedReminders = prunedSnoozes).also {
                store.writeString(PersistedStateCodec.STORAGE_KEY, PersistedStateCodec.encode(it))
            }
        } else {
            persisted
        }
        val schedule = ReminderScheduler.reconcileSchedule(
            tasks = allTasks,
            settings = effectivePersisted.notificationSettings,
            nowMillis = nowMillis,
            isTaskCompleted = { isTaskCompleted(it, effectivePersisted) },
            taskOverrides = effectivePersisted.taskReminderOverrides,
            coursePreferences = effectivePersisted.courseNotificationPreferences,
            snoozedReminders = effectivePersisted.snoozedReminders,
            classSessions = snapshot.classSessions,
            timeZone = tz
        )
        ReminderNotificationManager.syncScheduledAlarms(
            context = context,
            schedule = schedule,
            settings = effectivePersisted.notificationSettings
        )
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.niku.app.ACTION_FIRE_REMINDER"
        const val ACTION_SNOOZE_REMINDER = "com.niku.app.ACTION_SNOOZE_REMINDER"
        const val ACTION_DISMISS_REMINDER = "com.niku.app.ACTION_DISMISS_REMINDER"

        const val EXTRA_SPEC_ID = "extra_spec_id"
        const val EXTRA_SPEC_KIND = "extra_spec_kind"
        const val EXTRA_FIRE_AT_MILLIS = "extra_fire_at_millis"
        const val EXTRA_TASK_IDS = "extra_task_ids"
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
