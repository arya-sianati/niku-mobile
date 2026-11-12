package com.niku.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.NikuApp
import com.niku.app.ui.theme.isReducedMotionEnabled
import com.niku.app.ui.viewers.WebViewPool

class NikuActivityViewModel(application: Application) : AndroidViewModel(application) {
    val state = NikuStateHolder(
        dataProvider = DemoAcademicRepository(),
        persistenceStore = SharedPreferencesPersistenceStore(application),
        onViewerSessionRemoved = { sessionId -> WebViewPool.releaseSession(sessionId) }
    )

    override fun onCleared() {
        super.onCleared()
        WebViewPool.clearAll()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[NikuActivityViewModel::class.java]
        setContent {
            val reducedMotion = remember { isReducedMotionEnabled(applicationContext) }
            NikuApp(
                state = viewModel.state,
                reducedMotion = reducedMotion
            )
        }
    }
}
