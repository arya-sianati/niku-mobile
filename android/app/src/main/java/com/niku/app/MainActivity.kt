package com.niku.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.NikuApp
import com.niku.app.ui.theme.isReducedMotionEnabled

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state = remember {
                NikuStateHolder(
                    dataProvider = DemoAcademicRepository(),
                    persistenceStore = SharedPreferencesPersistenceStore(applicationContext)
                )
            }
            val reducedMotion = remember { isReducedMotionEnabled(applicationContext) }
            NikuApp(
                state = state,
                reducedMotion = reducedMotion
            )
        }
    }
}
