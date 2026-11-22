package com.niku.app

import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.model.AppearanceMode
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.NikuApp
import com.niku.app.ui.theme.isReducedMotionEnabled
import com.niku.app.ui.viewers.WebViewPool

class NikuActivityViewModel(application: Application) : AndroidViewModel(application) {
    val state = NikuStateHolder(
        dataProvider = DemoAcademicRepository(),
        persistenceStore = SharedPreferencesPersistenceStore(application),
        coroutineScope = viewModelScope,
        onViewerSessionRemoved = { sessionId -> WebViewPool.releaseSession(sessionId) }
    )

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
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.state.flushPendingDrafts()
            }
        })
        enableEdgeToEdge()
        setContent {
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
