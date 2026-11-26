package com.niku.app.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.niku.app.R
import com.niku.app.data.AcademicSnapshot
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.model.AcademicTask
import com.niku.app.model.PersistedAppState
import com.niku.app.util.DateMath
import java.util.TimeZone

object WidgetSyncCoordinator {

    const val ACTION_BOUNDARY_REFRESH = "com.niku.app.widgets.ACTION_BOUNDARY_REFRESH"
    private const val BOUNDARY_ALARM_REQUEST_CODE = 42023

    fun syncAndRefreshAll(
        context: Context,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone,
        isTaskCompleted: (AcademicTask) -> Boolean = { task ->
            persisted.manualCompletedTaskIds.contains(task.id) ||
                (persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded
        }
    ) {
        val widgetSnapshot = WidgetSnapshotBuilder.build(
            snapshot = snapshot,
            persisted = persisted,
            nowMillis = nowMillis,
            timeZone = timeZone,
            isTaskCompleted = isTaskCompleted
        )
        WidgetPrefsStore.writeSnapshot(context, widgetSnapshot)
        refreshAllWidgets(context)
        scheduleBoundaryRefresh(context, widgetSnapshot, nowMillis, timeZone)
    }

    fun rebuildFromPersistedAndRefresh(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ) {
        val appContext = context.applicationContext
        val store = SharedPreferencesPersistenceStore(appContext)
        val persisted = PersistedStateCodec.decode(store.readString(PersistedStateCodec.STORAGE_KEY))
        val snapshot = DemoAcademicRepository(timeZone = timeZone).loadSnapshot(nowMillis)
        syncAndRefreshAll(
            context = appContext,
            snapshot = snapshot,
            persisted = persisted,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    fun computeNextBoundaryRefreshAtMillis(
        snapshot: WidgetSnapshot?,
        nowMillis: Long,
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ): Long {
        val today = DateMath.dayKeyFor(nowMillis, timeZone)
        val tomorrow = DateMath.addDays(today, 1, timeZone)
        val nextMidnight = DateMath.startOfDayMillis(tomorrow, timeZone)
        val candidates = mutableListOf(nextMidnight)
        val futureDeadline = snapshot?.upcomingDeadlines
            ?.filter { !it.isCompleted && it.dueAtMillis > nowMillis }
            ?.minByOrNull { it.dueAtMillis }
        if (futureDeadline != null) {
            candidates += futureDeadline.dueAtMillis
            val twentyFourHoursBefore = futureDeadline.dueAtMillis - 24L * 60L * 60L * 1000L
            if (twentyFourHoursBefore > nowMillis) {
                candidates += twentyFourHoursBefore
            }
        }
        return candidates.minOrNull() ?: nextMidnight
    }

    fun scheduleBoundaryRefresh(
        context: Context,
        snapshot: WidgetSnapshot?,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = DateMath.defaultTimeZone()
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, NikuWidgetRefreshReceiver::class.java).apply {
            action = ACTION_BOUNDARY_REFRESH
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            BOUNDARY_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!hasAnyActiveWidgets(appContext)) {
            alarmManager.cancel(pending)
            return
        }
        val fireAtMillis = computeNextBoundaryRefreshAtMillis(snapshot, nowMillis, timeZone)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            fireAtMillis,
            pending
        )
    }

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val providers = listOf(
            DailySummaryWidgetProvider::class.java,
            NextDeadlineWidgetProvider::class.java,
            UpcomingDeadlinesWidgetProvider::class.java,
            IndividualCourseWidgetProvider::class.java,
            UpdatesWidgetProvider::class.java
        )
        return providers.any { clazz ->
            manager.getAppWidgetIds(ComponentName(appContext, clazz)).isNotEmpty()
        }
    }

    fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val providers = listOf(
            DailySummaryWidgetProvider::class.java to WidgetKind.DAILY_SUMMARY,
            NextDeadlineWidgetProvider::class.java to WidgetKind.NEXT_DEADLINE,
            UpcomingDeadlinesWidgetProvider::class.java to WidgetKind.UPCOMING_DEADLINES,
            IndividualCourseWidgetProvider::class.java to WidgetKind.INDIVIDUAL_COURSE,
            UpdatesWidgetProvider::class.java to WidgetKind.UPDATES
        )
        for ((clazz, kind) in providers) {
            val ids = manager.getAppWidgetIds(ComponentName(appContext, clazz))
            if (ids.isNotEmpty()) {
                if (kind == WidgetKind.UPCOMING_DEADLINES ||
                    kind == WidgetKind.INDIVIDUAL_COURSE ||
                    kind == WidgetKind.UPDATES
                ) {
                    manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
                }
                for (id in ids) {
                    BaseNikuWidgetProvider.updateSingleWidget(appContext, manager, id, kind)
                }
            }
        }
    }
}
