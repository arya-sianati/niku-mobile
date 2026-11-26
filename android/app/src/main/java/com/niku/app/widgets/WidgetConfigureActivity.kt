package com.niku.app.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.niku.app.R
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.ui.theme.NikuTheme
import com.niku.app.util.DateMath

class WidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val manager = AppWidgetManager.getInstance(this)
        val providerClass = manager.getAppWidgetInfo(appWidgetId)?.provider?.className
        val kind = when (providerClass) {
            DailySummaryWidgetProvider::class.java.name -> WidgetKind.DAILY_SUMMARY
            NextDeadlineWidgetProvider::class.java.name -> WidgetKind.NEXT_DEADLINE
            UpcomingDeadlinesWidgetProvider::class.java.name -> WidgetKind.UPCOMING_DEADLINES
            IndividualCourseWidgetProvider::class.java.name -> WidgetKind.INDIVIDUAL_COURSE
            UpdatesWidgetProvider::class.java.name -> WidgetKind.UPDATES
            else -> WidgetKind.UPCOMING_DEADLINES
        }

        // Ensure a fresh snapshot exists if the user adds a widget before opening MainActivity.
        val existingSnapshot = WidgetPrefsStore.readSnapshot(this) ?: run {
            val persistenceStore = SharedPreferencesPersistenceStore(this)
            val persisted = PersistedStateCodec.decode(persistenceStore.readString(PersistedStateCodec.STORAGE_KEY))
            val now = System.currentTimeMillis()
            val academicSnapshot = DemoAcademicRepository().loadSnapshot(now)
            WidgetSnapshotBuilder.build(
                snapshot = academicSnapshot,
                persisted = persisted,
                nowMillis = now,
                timeZone = DateMath.defaultTimeZone()
            ).also { WidgetPrefsStore.writeSnapshot(this, it) }
        }

        val existingConfig = WidgetPrefsStore.readConfig(this, appWidgetId, kind)

        setContent {
            NikuTheme {
                WidgetConfigureScreen(
                    kind = kind,
                    courses = existingSnapshot.courses,
                    initialConfig = existingConfig,
                    onCancel = { finish() },
                    onSave = { updated ->
                        WidgetPrefsStore.writeConfig(this, updated)
                        if (kind == WidgetKind.UPCOMING_DEADLINES ||
                            kind == WidgetKind.INDIVIDUAL_COURSE ||
                            kind == WidgetKind.UPDATES
                        ) {
                            manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list_view)
                        }
                        BaseNikuWidgetProvider.updateSingleWidget(this, manager, appWidgetId, kind)
                        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        setResult(RESULT_OK, result)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetConfigureScreen(
    kind: WidgetKind,
    courses: List<WidgetCourseItem>,
    initialConfig: WidgetConfig,
    onCancel: () -> Unit,
    onSave: (WidgetConfig) -> Unit
) {
    val requiresCourse = kind == WidgetKind.INDIVIDUAL_COURSE
    var selectedCourseId by remember {
        mutableStateOf(
            initialConfig.courseId ?: if (requiresCourse) courses.firstOrNull()?.id else null
        )
    }
    var includeCompleted by remember { mutableStateOf(initialConfig.includeCompleted) }
    var unreadOnly by remember { mutableStateOf(initialConfig.unreadOnly) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                text = "Configure ${kind.displayName}",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (kind == WidgetKind.UPCOMING_DEADLINES || kind == WidgetKind.INDIVIDUAL_COURSE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Include completed deadlines", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = includeCompleted, onCheckedChange = { includeCompleted = it })
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (kind == WidgetKind.UPDATES) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Unread updates only", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = unreadOnly, onCheckedChange = { unreadOnly = it })
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = if (requiresCourse) "Select Course (Required)" else "Course Filter",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                if (!requiresCourse) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCourseId = null }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedCourseId == null,
                                onClick = { selectedCourseId = null }
                            )
                            Text("All Courses", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                items(courses, key = { it.id }) { course ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCourseId = course.id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedCourseId == course.id,
                            onClick = { selectedCourseId = course.id }
                        )
                        Column {
                            Text(course.code, style = MaterialTheme.typography.bodyLarge)
                            Text(course.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
                Button(
                    enabled = !requiresCourse || selectedCourseId != null,
                    onClick = {
                        onSave(
                            initialConfig.copy(
                                courseId = selectedCourseId,
                                includeCompleted = includeCompleted,
                                unreadOnly = unreadOnly
                            )
                        )
                    }
                ) {
                    Text("Save Widget")
                }
            }
        }
    }
}
