package com.niku.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import com.niku.app.model.AcademicTask

/**
 * Authenticated Browser Adapter for Brightspace Quizzes and Assessments.
 * Launches Custom Tabs / system browser with session parameters and theme colors,
 * while strictly guarding assessments that require Respondus LockDown Browser.
 */
object QuizBrowserAdapter {

    fun buildQuizLaunchUrl(institutionHost: String = "ucm.brightspace.com", courseId: String?, taskId: String): String {
        val cleanHost = institutionHost
            .removePrefix("http://")
            .removePrefix("https://")
            .removeSuffix("/")
        val ou = courseId ?: "general"
        return "https://$cleanHost/d2l/lms/quizzing/user/quiz_summary.d2l?ou=$ou&qi=$taskId"
    }

    fun canLaunchInMobileBrowser(task: AcademicTask): Boolean {
        return !task.requiresLockDownBrowser
    }

    fun launchQuizInBrowser(
        context: Context,
        url: String,
        toolbarColorArgb: Int
    ): Boolean {
        val uri = Uri.parse(url)
        val customTabIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", 0)
            putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", toolbarColorArgb)
            putExtra("androidx.browser.customtabs.extra.TOOLBAR_COLOR", toolbarColorArgb)
            putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
            putExtra("android.support.customtabs.extra.ENABLE_URLBAR_HIDING", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(customTabIntent)
            true
        } catch (e: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (fallbackError: Exception) {
                false
            }
        }
    }
}
