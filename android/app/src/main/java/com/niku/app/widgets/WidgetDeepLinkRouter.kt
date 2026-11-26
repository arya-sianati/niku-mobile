package com.niku.app.widgets

import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.PersistedAppState

sealed class WidgetDeepLinkTarget {
    data object Planner : WidgetDeepLinkTarget()
    data object Updates : WidgetDeepLinkTarget()
    data class TaskDetail(val taskId: String) : WidgetDeepLinkTarget()
    data class CourseOverview(val courseId: String) : WidgetDeepLinkTarget()
}

sealed class WidgetRouteValidationResult {
    data class Valid(val target: WidgetDeepLinkTarget) : WidgetRouteValidationResult()
    data class Unavailable(val reason: String) : WidgetRouteValidationResult()
}

object WidgetDeepLinkRouter {

    private const val SCHEME = "niku://"

    fun resolve(
        uri: String?,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): WidgetRouteValidationResult {
        if (uri.isNullOrBlank() || !uri.startsWith(SCHEME)) {
            return WidgetRouteValidationResult.Unavailable("This widget link is invalid.")
        }
        val path = uri.removePrefix(SCHEME).trim('/')
        if (path.isEmpty()) {
            return WidgetRouteValidationResult.Unavailable("This widget link is invalid.")
        }
        val parts = path.split('/')
        return when (parts[0]) {
            "planner" -> WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.Planner)
            "updates" -> WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.Updates)
            "task" -> {
                val taskId = parts.getOrNull(1)
                if (taskId.isNullOrBlank()) {
                    WidgetRouteValidationResult.Unavailable("This activity is no longer available.")
                } else {
                    val exists = snapshot.tasks.any { it.id == taskId }
                    if (exists) {
                        WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.TaskDetail(taskId))
                    } else {
                        WidgetRouteValidationResult.Unavailable("This activity is no longer available.")
                    }
                }
            }
            "personal" -> {
                val taskId = parts.getOrNull(1)
                if (taskId.isNullOrBlank()) {
                    WidgetRouteValidationResult.Unavailable("This personal task is no longer available.")
                } else {
                    val exists = persisted.personalTasks.any { it.id == taskId }
                    if (exists) {
                        WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.TaskDetail(taskId))
                    } else {
                        WidgetRouteValidationResult.Unavailable("This personal task was deleted.")
                    }
                }
            }
            "course" -> {
                val courseId = parts.getOrNull(1)
                if (courseId.isNullOrBlank()) {
                    WidgetRouteValidationResult.Unavailable("This course is no longer available.")
                } else {
                    val exists = snapshot.courses.any { it.id == courseId }
                    if (exists) {
                        WidgetRouteValidationResult.Valid(WidgetDeepLinkTarget.CourseOverview(courseId))
                    } else {
                        WidgetRouteValidationResult.Unavailable("This course is no longer available.")
                    }
                }
            }
            else -> WidgetRouteValidationResult.Unavailable("This widget destination is unavailable.")
        }
    }
}
