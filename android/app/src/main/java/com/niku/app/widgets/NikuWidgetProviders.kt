package com.niku.app.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.niku.app.MainActivity
import com.niku.app.R
import com.niku.app.util.DateMath

abstract class BaseNikuWidgetProvider(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, kind)
        }
        WidgetSyncCoordinator.scheduleBoundaryRefresh(
            context = context,
            snapshot = WidgetPrefsStore.readSnapshot(context)
        )
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateSingleWidget(context, appWidgetManager, appWidgetId, kind)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            WidgetPrefsStore.deleteConfig(context, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ROUTE = "com.niku.app.widgets.EXTRA_WIDGET_ROUTE"

        fun resolveSizeClass(appWidgetManager: AppWidgetManager, appWidgetId: Int): WidgetSizeClass {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            return when {
                minWidth >= 250 && minHeight >= 180 -> WidgetSizeClass.LARGE
                minWidth >= 180 || minHeight >= 110 -> WidgetSizeClass.MEDIUM
                else -> WidgetSizeClass.SMALL
            }
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            kind: WidgetKind
        ) {
            val now = System.currentTimeMillis()
            val timeZone = DateMath.defaultTimeZone()
            val snapshot = WidgetPrefsStore.readOrBootstrapSnapshot(context, now)
            val config = WidgetPrefsStore.readConfig(context, appWidgetId, kind)
            val sizeClass = resolveSizeClass(appWidgetManager, appWidgetId)

            val views = when (kind) {
                WidgetKind.DAILY_SUMMARY -> buildDailySummaryViews(context, appWidgetId, snapshot, config, sizeClass, now, timeZone)
                WidgetKind.NEXT_DEADLINE -> buildNextDeadlineViews(context, appWidgetId, snapshot, config, sizeClass, now, timeZone)
                WidgetKind.UPCOMING_DEADLINES -> buildUpcomingDeadlinesViews(context, appWidgetId, snapshot, config, sizeClass, now, timeZone)
                WidgetKind.INDIVIDUAL_COURSE -> buildIndividualCourseViews(context, appWidgetId, snapshot, config, sizeClass, now)
                WidgetKind.UPDATES -> buildUpdatesViews(context, appWidgetId, snapshot, config, sizeClass, now)
            }
            views.setOnClickPendingIntent(R.id.widget_config_btn, buildConfigurePendingIntent(context, appWidgetId))

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun templatePendingIntentFlags(sdkInt: Int = Build.VERSION.SDK_INT): Int {
            val mutabilityFlag = if (sdkInt >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            return PendingIntent.FLAG_UPDATE_CURRENT or mutabilityFlag
        }

        fun formatExactSameDueLabel(exactSameDueCount: Int): String? {
            return if (exactSameDueCount > 0) "+$exactSameDueCount more" else null
        }

        private fun buildLaunchPendingIntent(
            context: Context,
            requestCode: Int,
            routeUri: String
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                setPackage(context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WIDGET_ROUTE, routeUri)
                data = Uri.parse(routeUri)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildConfigurePendingIntent(
            context: Context,
            appWidgetId: Int
        ): PendingIntent {
            val intent = Intent(context, WidgetConfigureActivity::class.java).apply {
                setPackage(context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse("niku://widget_configure/$appWidgetId")
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 9,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildTemplatePendingIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                setPackage(context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                templatePendingIntentFlags()
            )
        }

        private fun attachRemoteAdapter(
            context: Context,
            views: RemoteViews,
            appWidgetId: Int,
            kind: WidgetKind
        ) {
            val serviceIntent = Intent(context, NikuWidgetRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(NikuWidgetRemoteViewsService.EXTRA_WIDGET_KIND, kind.id)
                data = Uri.parse("niku://widget_adapter/${kind.id}/$appWidgetId")
            }
            views.setRemoteAdapter(R.id.widget_list_view, serviceIntent)
            views.setEmptyView(R.id.widget_list_view, R.id.widget_empty_container)
            views.setPendingIntentTemplate(
                R.id.widget_list_view,
                buildTemplatePendingIntent(context, appWidgetId * 10 + 2)
            )
        }

        private fun buildDailySummaryViews(
            context: Context,
            appWidgetId: Int,
            snapshot: WidgetSnapshot?,
            config: WidgetConfig,
            sizeClass: WidgetSizeClass,
            now: Long,
            timeZone: java.util.TimeZone
        ): RemoteViews {
            val state = WidgetViewStateProjector.projectDailySummary(snapshot, config, now, timeZone)
            val rv = RemoteViews(context.packageName, R.layout.widget_daily_summary)
            val title = if (state.filterCourseCode != null) "${state.filterCourseCode} Today" else "Daily Summary"
            rv.setTextViewText(R.id.widget_header_title, title)
            rv.setOnClickPendingIntent(
                R.id.widget_root,
                buildLaunchPendingIntent(context, appWidgetId * 10 + 1, state.headerDeepLinkUri)
            )

            if (state.emptyState == WidgetEmptyState.MISSING_OR_OUTDATED_SNAPSHOT) {
                rv.setViewVisibility(R.id.widget_summary_metrics, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, state.emptyState.title)
                rv.setTextViewText(R.id.widget_empty_subtitle, state.emptyState.subtitle)
                return rv
            }

            if (state.emptyState == WidgetEmptyState.ALL_CAUGHT_UP) {
                rv.setViewVisibility(R.id.widget_summary_metrics, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, state.emptyState.title)
                rv.setTextViewText(
                    R.id.widget_empty_subtitle,
                    "Completed today: ${state.completedTodayCount}"
                )
                return rv
            }

            rv.setViewVisibility(R.id.widget_summary_metrics, View.VISIBLE)
            rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
            rv.setTextViewText(R.id.widget_metric_overdue, state.overdueCount.toString())
            rv.setTextViewText(R.id.widget_metric_today, state.dueTodayCount.toString())
            rv.setTextViewText(R.id.widget_metric_week, state.dueThisWeekCount.toString())
            rv.setTextViewText(R.id.widget_completed_today, "Done today: ${state.completedTodayCount}")
            rv.setViewVisibility(
                R.id.widget_metric_week_group,
                if (sizeClass == WidgetSizeClass.SMALL) View.GONE else View.VISIBLE
            )
            return rv
        }

        private fun buildNextDeadlineViews(
            context: Context,
            appWidgetId: Int,
            snapshot: WidgetSnapshot?,
            config: WidgetConfig,
            sizeClass: WidgetSizeClass,
            now: Long,
            timeZone: java.util.TimeZone
        ): RemoteViews {
            val state = WidgetViewStateProjector.projectNextDeadline(snapshot, config, now, timeZone)
            val rv = RemoteViews(context.packageName, R.layout.widget_next_deadline)
            rv.setTextViewText(R.id.widget_header_title, "Next Deadline")
            rv.setOnClickPendingIntent(
                R.id.widget_root,
                buildLaunchPendingIntent(context, appWidgetId * 10 + 1, state.deepLinkUri)
            )

            val deadline = state.deadline
            if (state.emptyState != null || deadline == null) {
                val empty = state.emptyState ?: WidgetEmptyState.NO_UPCOMING_DEADLINES
                rv.setViewVisibility(R.id.widget_deadline_content, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, empty.title)
                rv.setTextViewText(R.id.widget_empty_subtitle, empty.subtitle)
                return rv
            }

            rv.setViewVisibility(R.id.widget_deadline_content, View.VISIBLE)
            rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
            rv.setTextViewText(R.id.widget_deadline_course, deadline.courseCode)
            rv.setTextViewText(R.id.widget_deadline_title, deadline.title)
            rv.setTextViewText(R.id.widget_deadline_due, state.formattedDueLabel ?: "")
            val moreLabel = formatExactSameDueLabel(state.exactSameDueCount)
            if (moreLabel != null) {
                rv.setViewVisibility(R.id.widget_deadline_more, View.VISIBLE)
                rv.setTextViewText(R.id.widget_deadline_more, moreLabel)
            } else {
                rv.setViewVisibility(R.id.widget_deadline_more, View.GONE)
            }
            return rv
        }

        private fun buildUpcomingDeadlinesViews(
            context: Context,
            appWidgetId: Int,
            snapshot: WidgetSnapshot?,
            config: WidgetConfig,
            sizeClass: WidgetSizeClass,
            now: Long,
            timeZone: java.util.TimeZone
        ): RemoteViews {
            val state = WidgetViewStateProjector.projectUpcomingDeadlines(snapshot, config, now)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_container)
            val title = if (state.filterCourseCode != null) {
                "${state.filterCourseCode} Deadlines"
            } else {
                "Upcoming Deadlines"
            }
            rv.setTextViewText(R.id.widget_header_title, title)
            rv.setViewVisibility(R.id.widget_badge, View.GONE)
            rv.setOnClickPendingIntent(
                R.id.widget_header,
                buildLaunchPendingIntent(context, appWidgetId * 10 + 1, state.headerDeepLinkUri)
            )

            if (state.emptyState != null) {
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_compact_summary, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, state.emptyState.title)
                rv.setTextViewText(R.id.widget_empty_subtitle, state.emptyState.subtitle)
                return rv
            }

            if (sizeClass == WidgetSizeClass.SMALL) {
                val first = state.items.first()
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
                rv.setViewVisibility(R.id.widget_compact_summary, View.VISIBLE)
                rv.setTextViewText(R.id.widget_compact_title, first.title)
                rv.setTextViewText(
                    R.id.widget_compact_subtitle,
                    "${first.courseCode} · ${WidgetFormatting.formatDueLabel(first.dueAtMillis, now, timeZone)}"
                )
                rv.setOnClickPendingIntent(
                    R.id.widget_compact_summary,
                    buildLaunchPendingIntent(context, appWidgetId * 10 + 3, first.deepLinkUri)
                )
            } else {
                rv.setViewVisibility(R.id.widget_compact_summary, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
                rv.setViewVisibility(R.id.widget_list_view, View.VISIBLE)
                attachRemoteAdapter(context, rv, appWidgetId, WidgetKind.UPCOMING_DEADLINES)
            }
            return rv
        }

        private fun buildIndividualCourseViews(
            context: Context,
            appWidgetId: Int,
            snapshot: WidgetSnapshot?,
            config: WidgetConfig,
            sizeClass: WidgetSizeClass,
            now: Long
        ): RemoteViews {
            val state = WidgetViewStateProjector.projectIndividualCourse(snapshot, config, now)
            val rv = RemoteViews(context.packageName, R.layout.widget_individual_course)
            rv.setOnClickPendingIntent(
                R.id.widget_header,
                buildLaunchPendingIntent(context, appWidgetId * 10 + 1, state.headerDeepLinkUri)
            )

            val course = state.course
            if (state.emptyState != null || course == null) {
                val empty = state.emptyState ?: WidgetEmptyState.UNAVAILABLE_SELECTED_COURSE
                val configurePending = buildConfigurePendingIntent(context, appWidgetId)
                rv.setOnClickPendingIntent(R.id.widget_root, configurePending)
                rv.setOnClickPendingIntent(R.id.widget_header, configurePending)
                rv.setOnClickPendingIntent(R.id.widget_empty_container, configurePending)
                rv.setTextViewText(R.id.widget_header_title, "Niku Course")
                rv.setViewVisibility(R.id.widget_course_grade, View.GONE)
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, empty.title)
                rv.setTextViewText(
                    R.id.widget_empty_subtitle,
                    if (empty == WidgetEmptyState.UNAVAILABLE_SELECTED_COURSE) "Tap to choose a course" else empty.subtitle
                )
                return rv
            }

            rv.setTextViewText(R.id.widget_header_title, "${course.code} · ${course.name}")
            rv.setViewVisibility(R.id.widget_course_grade, View.VISIBLE)
            rv.setTextViewText(
                R.id.widget_course_grade,
                state.gradeDisplayText ?: (state.gradeEmptyState?.title ?: "Grade Unavailable")
            )

            if (sizeClass == WidgetSizeClass.SMALL) {
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                if (state.deadlines.isEmpty()) {
                    rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_empty_title, WidgetEmptyState.NO_UPCOMING_DEADLINES.title)
                    rv.setTextViewText(R.id.widget_empty_subtitle, "")
                } else {
                    rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_empty_title, state.deadlines.first().title)
                    rv.setTextViewText(R.id.widget_empty_subtitle, "${state.deadlines.size} upcoming")
                }
            } else if (state.deadlines.isEmpty()) {
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, WidgetEmptyState.NO_UPCOMING_DEADLINES.title)
                rv.setTextViewText(R.id.widget_empty_subtitle, WidgetEmptyState.NO_UPCOMING_DEADLINES.subtitle)
            } else {
                rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
                rv.setViewVisibility(R.id.widget_list_view, View.VISIBLE)
                attachRemoteAdapter(context, rv, appWidgetId, WidgetKind.INDIVIDUAL_COURSE)
            }
            return rv
        }

        private fun buildUpdatesViews(
            context: Context,
            appWidgetId: Int,
            snapshot: WidgetSnapshot?,
            config: WidgetConfig,
            sizeClass: WidgetSizeClass,
            now: Long
        ): RemoteViews {
            val state = WidgetViewStateProjector.projectUpdates(snapshot, config, now)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_container)
            rv.setTextViewText(R.id.widget_header_title, "Updates")
            if (state.unreadCount > 0) {
                rv.setViewVisibility(R.id.widget_badge, View.VISIBLE)
                rv.setTextViewText(R.id.widget_badge, "${state.unreadCount} unread")
            } else {
                rv.setViewVisibility(R.id.widget_badge, View.GONE)
            }
            rv.setOnClickPendingIntent(
                R.id.widget_header,
                buildLaunchPendingIntent(context, appWidgetId * 10 + 1, state.headerDeepLinkUri)
            )

            if (state.emptyState != null) {
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_compact_summary, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                rv.setTextViewText(R.id.widget_empty_title, state.emptyState.title)
                rv.setTextViewText(R.id.widget_empty_subtitle, state.emptyState.subtitle)
                return rv
            }

            if (sizeClass == WidgetSizeClass.SMALL) {
                val first = state.items.first()
                rv.setViewVisibility(R.id.widget_list_view, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
                rv.setViewVisibility(R.id.widget_compact_summary, View.VISIBLE)
                rv.setTextViewText(R.id.widget_compact_title, first.title)
                rv.setTextViewText(R.id.widget_compact_subtitle, first.courseCode)
                rv.setOnClickPendingIntent(
                    R.id.widget_compact_summary,
                    buildLaunchPendingIntent(context, appWidgetId * 10 + 3, first.deepLinkUri)
                )
            } else {
                rv.setViewVisibility(R.id.widget_compact_summary, View.GONE)
                rv.setViewVisibility(R.id.widget_empty_container, View.GONE)
                rv.setViewVisibility(R.id.widget_list_view, View.VISIBLE)
                attachRemoteAdapter(context, rv, appWidgetId, WidgetKind.UPDATES)
            }
            return rv
        }
    }
}

class DailySummaryWidgetProvider : BaseNikuWidgetProvider(WidgetKind.DAILY_SUMMARY)
class NextDeadlineWidgetProvider : BaseNikuWidgetProvider(WidgetKind.NEXT_DEADLINE)
class UpcomingDeadlinesWidgetProvider : BaseNikuWidgetProvider(WidgetKind.UPCOMING_DEADLINES)
class IndividualCourseWidgetProvider : BaseNikuWidgetProvider(WidgetKind.INDIVIDUAL_COURSE)
class UpdatesWidgetProvider : BaseNikuWidgetProvider(WidgetKind.UPDATES)

class NikuWidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (!isHandledAction(action)) return
        WidgetSyncCoordinator.rebuildFromPersistedAndRefresh(context.applicationContext)
    }

    companion object {
        val HANDLED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            WidgetSyncCoordinator.ACTION_BOUNDARY_REFRESH
        )

        fun isHandledAction(action: String?): Boolean = action != null && action in HANDLED_ACTIONS
    }
}
