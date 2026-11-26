package com.niku.app.shortcuts

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Canonical `niku://` deep-link routes for v0.2.4 System Shortcuts & Quick Actions.
 * Pure Kotlin (no `android.net.Uri` dependency) so JVM unit tests can exercise all parsing/building.
 */
sealed interface SystemShortcutRoute {
    data class Search(val query: String? = null) : SystemShortcutRoute
    data object Planner : SystemShortcutRoute
    data object Updates : SystemShortcutRoute
    data object NewTask : SystemShortcutRoute
    data class Course(val courseId: String) : SystemShortcutRoute
}

object SystemShortcutDeepLink {

    private const val SCHEME_PREFIX = "niku://"

    fun buildSearchUri(query: String? = null): String {
        val trimmed = query?.trim().orEmpty()
        return if (trimmed.isEmpty()) {
            "niku://search"
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
            "niku://search?q=$encoded"
        }
    }

    fun buildCourseUri(courseId: String): String = "niku://course/$courseId"

    fun parse(uri: String?): SystemShortcutRoute? {
        val raw = uri?.trim()?.takeIf { it.startsWith(SCHEME_PREFIX) } ?: return null
        val withoutScheme = raw.removePrefix(SCHEME_PREFIX)
        val qIdx = withoutScheme.indexOf('?')
        val pathPart = if (qIdx >= 0) withoutScheme.substring(0, qIdx) else withoutScheme
        val queryPart = if (qIdx >= 0) withoutScheme.substring(qIdx + 1) else null

        val normalizedPath = pathPart.trimEnd('/')
        return when {
            normalizedPath == "search" -> {
                val query = parseQueryParam(queryPart, "q")?.trim()?.takeIf { it.isNotEmpty() }
                SystemShortcutRoute.Search(query = query)
            }
            normalizedPath == "planner" -> SystemShortcutRoute.Planner
            normalizedPath == "updates" -> SystemShortcutRoute.Updates
            normalizedPath == "new-task" -> SystemShortcutRoute.NewTask
            normalizedPath.startsWith("course/") -> {
                val id = normalizedPath.removePrefix("course/").trim()
                if (id.isEmpty() || id.contains('/')) null else SystemShortcutRoute.Course(id)
            }
            else -> null
        }
    }

    private fun parseQueryParam(queryPart: String?, key: String): String? {
        if (queryPart.isNullOrBlank()) return null
        for (pair in queryPart.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val k = pair.substring(0, eqIdx)
            if (k == key) {
                val v = pair.substring(eqIdx + 1)
                return runCatching { URLDecoder.decode(v, "UTF-8") }.getOrNull()
            }
        }
        return null
    }
}
