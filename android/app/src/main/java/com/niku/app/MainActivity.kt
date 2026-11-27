package com.niku.app

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.data.storage.AndroidDiskSpaceProvider
import com.niku.app.data.storage.AndroidNetworkMonitor
import com.niku.app.model.AppearanceMode
import com.niku.app.platform.ReminderNotificationManager
import com.niku.app.search.NikuAppSearchManager
import com.niku.app.shortcuts.SystemShortcutDeepLink
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.NikuApp
import com.niku.app.ui.theme.isReducedMotionEnabled
import com.niku.app.ui.viewers.PdfDemoGenerator
import com.niku.app.ui.viewers.WebViewPool
import com.niku.app.widgets.BaseNikuWidgetProvider
import com.niku.app.widgets.NikuWidgetRemoteViewsService
import com.niku.app.widgets.WidgetSyncCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class NikuActivityViewModel(application: Application) : AndroidViewModel(application) {
    val state: NikuStateHolder = NikuStateHolder(
        dataProvider = DemoAcademicRepository(),
        persistenceStore = SharedPreferencesPersistenceStore(application),
        coroutineScope = viewModelScope,
        onViewerSessionRemoved = { sessionId -> WebViewPool.releaseSession(sessionId) },
        pdfIndexStorageFile = File(application.filesDir, "search_index/pdf_text_index.json"),
        resourceCacheRoot = File(application.cacheDir, "niku_resource_cache"),
        networkMonitor = AndroidNetworkMonitor(application),
        diskSpaceProvider = AndroidDiskSpaceProvider(application.cacheDir),
        onSpotlightSyncRequested = { snapshot, enabled ->
            viewModelScope.launch {
                NikuAppSearchManager.syncDeviceSearch(
                    context = application,
                    snapshot = snapshot,
                    enabled = enabled
                )
            }
        },
        onRemindersReconciled = { schedule ->
            ReminderNotificationManager.syncScheduledAlarms(
                context = application,
                schedule = schedule,
                settings = state.persisted.notificationSettings
            )
        },
        onAcademicUpdatesToDeliver = { deliveries ->
            deliveries.forEach { delivery ->
                ReminderNotificationManager.postAcademicUpdate(
                    context = application,
                    spec = delivery,
                    settings = state.persisted.notificationSettings
                )
            }
        },
        onWidgetSyncRequested = { snap, pers, now, tz ->
            WidgetSyncCoordinator.syncAndRefreshAll(
                context = application,
                snapshot = snap,
                persisted = pers,
                nowMillis = now,
                timeZone = tz,
                isTaskCompleted = state::isTaskFinishedInPlanner
            )
        }
    )

    init {
        ReminderNotificationManager.ensureChannels(application)
        ReminderNotificationManager.syncScheduledAlarms(
            context = application,
            schedule = state.reconcileReminders(),
            settings = state.persisted.notificationSettings
        )
        WidgetSyncCoordinator.syncAndRefreshAll(
            context = application,
            snapshot = state.snapshot,
            persisted = state.persisted,
            nowMillis = state.nowMillis(),
            timeZone = state.timeZone,
            isTaskCompleted = state::isTaskFinishedInPlanner
        )
    }

    override fun onCleared() {
        super.onCleared()
        state.flushPendingDrafts()
        WebViewPool.clearAll()
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: NikuActivityViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[NikuActivityViewModel::class.java]
        handleLaunchIntent(intent)
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.state.flushPendingDrafts()
            }
        })
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    PdfDemoGenerator.seedDemoLocalPdfsIfNeeded(
                        context = applicationContext,
                        snapshot = viewModel.state.snapshot,
                        cacheClearedAtMillis = viewModel.state.persisted.cacheClearedAtMillis,
                        pdfIndexCoordinator = viewModel.state.pdfSearchIndexCoordinator,
                        resourceCacheManager = viewModel.state.resourceCacheManager
                    )
                }
                viewModel.state.recomputeSearchResults()
            }

            LaunchedEffect(Unit) {
                NikuAppSearchManager.syncDeviceSearch(
                    context = applicationContext,
                    snapshot = viewModel.state.snapshot,
                    enabled = viewModel.state.persisted.spotlightIndexingEnabled
                )
            }

            val reducedMotion = remember { isReducedMotionEnabled(applicationContext) }
            val systemDark = isSystemInDarkTheme()
            val isDark = when (viewModel.state.persisted.appearanceMode) {
                AppearanceMode.SYSTEM -> systemDark
                AppearanceMode.LIGHT -> false
                AppearanceMode.DARK -> true
            }
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            Color.argb(0xE6, 0xFF, 0xFF, 0xFF),
                            Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                        )
                    }
                )
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
                onDispose {}
            }
            NikuApp(
                state = viewModel.state,
                reducedMotion = reducedMotion
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null || !::viewModel.isInitialized) return
        if (intent.action == NikuAppSearchManager.ACTION_OPEN_SEARCH_URI) {
            val uri = intent.getStringExtra(NikuAppSearchManager.EXTRA_SEARCH_URI)
            if (!uri.isNullOrBlank()) {
                viewModel.state.handleExternalSearchUri(uri)
            }
        }
        val notifRoute = intent.getStringExtra(ReminderNotificationManager.EXTRA_NOTIFICATION_ROUTE)
        if (!notifRoute.isNullOrBlank()) {
            viewModel.state.handleNotificationDeepLinkRoute(notifRoute)
        }
        val widgetUri = intent.getStringExtra(NikuWidgetRemoteViewsService.EXTRA_FILL_IN_URI)
            ?: intent.getStringExtra(BaseNikuWidgetProvider.EXTRA_WIDGET_ROUTE)
        if (!widgetUri.isNullOrBlank()) {
            viewModel.state.handleWidgetDeepLinkUri(widgetUri)
            return
        }
        val dataUri = intent.dataString
        if (!dataUri.isNullOrBlank()) {
            if (SystemShortcutDeepLink.parse(dataUri) != null) {
                viewModel.state.handleSystemShortcutUri(dataUri)
            } else if (dataUri.startsWith("niku://") && !dataUri.startsWith("niku://search/")) {
                viewModel.state.handleWidgetDeepLinkUri(dataUri)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (::viewModel.isInitialized) {
            viewModel.state.flushPendingDrafts()
        }
    }

    override fun onStop() {
        super.onStop()
        if (::viewModel.isInitialized) {
            viewModel.state.flushPendingDrafts()
        }
    }
}
