package com.niku.app.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.niku.app.R
import com.niku.app.util.DateMath

class NikuWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val kind = WidgetKind.fromId(intent.getStringExtra(EXTRA_WIDGET_KIND)) ?: WidgetKind.UPCOMING_DEADLINES
        return NikuWidgetRemoteViewsFactory(applicationContext, appWidgetId, kind)
    }

    companion object {
        const val EXTRA_WIDGET_KIND = "com.niku.app.widgets.EXTRA_WIDGET_KIND"
        const val EXTRA_FILL_IN_URI = "com.niku.app.widgets.EXTRA_FILL_IN_URI"

        fun buildRowFillInIntent(deepLinkUri: String): Intent {
            return Intent().apply {
                data = Uri.parse(deepLinkUri)
                putExtras(Bundle().apply {
                    putString(EXTRA_FILL_IN_URI, deepLinkUri)
                })
            }
        }
    }
}

private data class WidgetListRow(
    val title: String,
    val subtitle: String,
    val trailing: String,
    val deepLinkUri: String,
    val accentArgb: Int?,
    val isUnreadOrUrgent: Boolean
)

private class NikuWidgetRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int,
    private val kind: WidgetKind
) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<WidgetListRow> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val now = System.currentTimeMillis()
        val timeZone = DateMath.defaultTimeZone()
        val snapshot = WidgetPrefsStore.readOrBootstrapSnapshot(context, now)
        val config = WidgetPrefsStore.readConfig(context, appWidgetId, kind)

        rows = when (kind) {
            WidgetKind.UPCOMING_DEADLINES -> {
                val viewState = WidgetViewStateProjector.projectUpcomingDeadlines(snapshot, config, now)
                viewState.items.take(12).map { item ->
                    WidgetListRow(
                        title = item.title,
                        subtitle = item.courseCode,
                        trailing = WidgetFormatting.formatDueLabel(item.dueAtMillis, now, timeZone),
                        deepLinkUri = item.deepLinkUri,
                        accentArgb = item.courseColor.argb.toInt(),
                        isUnreadOrUrgent = !item.isCompleted && (item.dueAtMillis - now <= 24L * 60L * 60L * 1000L)
                    )
                }
            }
            WidgetKind.INDIVIDUAL_COURSE -> {
                val viewState = WidgetViewStateProjector.projectIndividualCourse(snapshot, config, now)
                viewState.deadlines.take(10).map { item ->
                    WidgetListRow(
                        title = item.title,
                        subtitle = if (item.isCompleted) "Completed" else item.courseCode,
                        trailing = WidgetFormatting.formatDueLabel(item.dueAtMillis, now, timeZone),
                        deepLinkUri = item.deepLinkUri,
                        accentArgb = item.courseColor.argb.toInt(),
                        isUnreadOrUrgent = !item.isCompleted && (item.dueAtMillis - now <= 24L * 60L * 60L * 1000L)
                    )
                }
            }
            WidgetKind.UPDATES -> {
                val viewState = WidgetViewStateProjector.projectUpdates(snapshot, config, now)
                viewState.items.take(10).map { item ->
                    WidgetListRow(
                        title = item.title,
                        subtitle = "${item.courseCode} · ${item.category.displayLabel}",
                        trailing = if (item.isUnread) "New" else "",
                        deepLinkUri = item.deepLinkUri,
                        accentArgb = null,
                        isUnreadOrUrgent = item.isUnread
                    )
                }
            }
            else -> emptyList()
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val row = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_list_row)
        val rv = RemoteViews(context.packageName, R.layout.widget_list_row)
        rv.setTextViewText(R.id.widget_row_title, row.title)
        rv.setTextViewText(R.id.widget_row_subtitle, row.subtitle)
        rv.setTextViewText(R.id.widget_row_trailing, row.trailing)
        rv.setViewVisibility(R.id.widget_row_trailing, if (row.trailing.isBlank()) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.widget_row_dot, if (row.isUnreadOrUrgent) View.VISIBLE else View.GONE)

        val fillInIntent = NikuWidgetRemoteViewsService.buildRowFillInIntent(row.deepLinkUri)
        rv.setOnClickFillInIntent(R.id.widget_row_root, fillInIntent)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
