package com.niku.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind

/**
 * Pure-Kotlin viewer pool & Telegram-style minimized bar session manager.
 * Unlimited sessions permitted without silent eviction, state
 * preservation across minimize/restore, active quiz/form close warnings,
 * and native discussion reply draft sessions.
 */
class ViewerSessionManager(
    val maxSessions: Int = Int.MAX_VALUE,
    private val onSessionRemoved: (String) -> Unit = {}
) {
    var sessions by mutableStateOf<List<ViewerItem>>(emptyList())
        private set

    var activeViewerId by mutableStateOf<String?>(null)
        private set

    var activeDiscussionDraftId by mutableStateOf<String?>(null)

    var pendingCloseConfirmationSession by mutableStateOf<ViewerItem?>(null)
        private set

    val activeViewer: ViewerItem?
        get() = activeViewerId?.let { id -> sessions.firstOrNull { it.id == id } }

    val minimizedSessions: List<ViewerItem>
        get() = sessions.filterNot { session ->
            session.id == activeViewerId || (session.kind == ViewerKind.DISCUSSION_DRAFT && session.id == activeDiscussionDraftId)
        }

    val topMinimizedSession: ViewerItem?
        get() = minimizedSessions.firstOrNull()

    fun open(item: ViewerItem) {
        val existing = sessions.firstOrNull { it.id == item.id }
        if (existing != null) {
            val isSearchTargeted = item.kind == ViewerKind.PDF &&
                (item.pdfSearchQuery != null || item.pdfSearchJumpTrigger > 0)
            val updatedExisting = if (isSearchTargeted) {
                existing.copy(
                    pdfPageIndex = item.pdfPageIndex,
                    pdfSearchQuery = item.pdfSearchQuery,
                    pdfSearchJumpTrigger = existing.pdfSearchJumpTrigger + 1
                )
            } else {
                existing
            }
            // Promote existing session to front without discarding saved scroll/page/video/web state
            sessions = listOf(updatedExisting) + sessions.filterNot { it.id == updatedExisting.id }
            activeViewerId = updatedExisting.id
            return
        }

        var current = sessions
        if (maxSessions < Int.MAX_VALUE && current.size >= maxSessions) {
            val evictCandidate = current.lastOrNull { it.id != activeViewerId && !it.hasActiveQuizOrForm }
            if (evictCandidate != null) {
                current = current.filterNot { it.id == evictCandidate.id }
                onSessionRemoved(evictCandidate.id)
            }
        }
        sessions = listOf(item) + current
        activeViewerId = item.id
    }

    fun registerDiscussionDraft(item: ViewerItem) {
        val existing = sessions.firstOrNull { it.id == item.id }
        sessions = if (existing != null) {
            listOf(item) + sessions.filterNot { it.id == item.id }
        } else {
            listOf(item) + sessions
        }
    }

    fun removeDiscussionDraft(sessionId: String) {
        forceClose(sessionId)
        if (activeDiscussionDraftId == sessionId) {
            activeDiscussionDraftId = null
        }
    }

    fun promoteSession(sessionId: String) {
        val target = sessions.firstOrNull { it.id == sessionId } ?: return
        sessions = listOf(target) + sessions.filterNot { it.id == sessionId }
    }

    fun minimizeActive() {
        val active = activeViewer ?: return
        if (active.requiresLockDownBrowser) return
        // Ensure most recently minimized sits at index 0
        sessions = listOf(active) + sessions.filterNot { it.id == active.id }
        activeViewerId = null
    }

    fun restore(sessionId: String) {
        val target = sessions.firstOrNull { it.id == sessionId } ?: return
        sessions = listOf(target) + sessions.filterNot { it.id == sessionId }
        activeViewerId = target.id
    }

    fun updateSession(sessionId: String, transform: (ViewerItem) -> ViewerItem) {
        sessions = sessions.map { existing ->
            if (existing.id == sessionId) transform(existing) else existing
        }
        if (pendingCloseConfirmationSession?.id == sessionId) {
            pendingCloseConfirmationSession = sessions.firstOrNull { it.id == sessionId }
        }
    }

    /**
     * Returns true if closed immediately, or false when an active quiz/form warning or unsent draft confirmation is required.
     */
    fun requestClose(sessionId: String): Boolean {
        val target = sessions.firstOrNull { it.id == sessionId } ?: return true
        if (target.hasActiveQuizOrForm || (target.kind == ViewerKind.DISCUSSION_DRAFT && target.draftText.isNotBlank())) {
            pendingCloseConfirmationSession = target
            return false
        }
        forceClose(sessionId)
        return true
    }

    fun confirmClosePending() {
        val target = pendingCloseConfirmationSession ?: return
        pendingCloseConfirmationSession = null
        forceClose(target.id)
    }

    fun dismissClosePending() {
        pendingCloseConfirmationSession = null
    }

    fun forceClose(sessionId: String) {
        val existed = sessions.any { it.id == sessionId }
        sessions = sessions.filterNot { it.id == sessionId }
        if (activeViewerId == sessionId) {
            activeViewerId = null
        }
        if (activeDiscussionDraftId == sessionId) {
            activeDiscussionDraftId = null
        }
        if (pendingCloseConfirmationSession?.id == sessionId) {
            pendingCloseConfirmationSession = null
        }
        if (existed) {
            onSessionRemoved(sessionId)
        }
    }

    fun clearAll() {
        val ids = sessions.map { it.id }
        sessions = emptyList()
        activeViewerId = null
        activeDiscussionDraftId = null
        pendingCloseConfirmationSession = null
        ids.forEach(onSessionRemoved)
    }
}
