package com.niku.app.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.niku.app.R
import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.AcademicTask
import com.niku.app.model.PersistedAppState
import java.util.TimeZone

object WidgetSyncCoordinator {

    fun syncAndRefreshAll(
        context: Context,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        nowMillis: Long,
        timeZone: TimeZone,
        isTaskCompleted: (AcademicTask) -> Boolean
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
