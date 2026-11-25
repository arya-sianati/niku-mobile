package com.niku.app.platform

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

enum class NikuHapticEvent {
    SELECTION,
    LIGHT_INTERACTION,
    SUCCESS,
    WARNING,
    ERROR
}

interface HapticFeedbackDriver {
    fun trigger(event: NikuHapticEvent)
}

object NoOpHapticDriver : HapticFeedbackDriver {
    override fun trigger(event: NikuHapticEvent) = Unit
}

object HapticPolicy {
    fun shouldTrigger(hapticsEnabled: Boolean): Boolean = hapticsEnabled
}

class ViewHapticFeedbackDriver(
    private val view: View,
    private val isEnabled: () -> Boolean
) : HapticFeedbackDriver {
    override fun trigger(event: NikuHapticEvent) {
        if (!HapticPolicy.shouldTrigger(isEnabled())) return
        val constant = when (event) {
            NikuHapticEvent.SELECTION -> HapticFeedbackConstants.CLOCK_TICK
            NikuHapticEvent.LIGHT_INTERACTION -> HapticFeedbackConstants.CONTEXT_CLICK
            NikuHapticEvent.SUCCESS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
            }
            NikuHapticEvent.WARNING -> HapticFeedbackConstants.LONG_PRESS
            NikuHapticEvent.ERROR -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.REJECT
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
            }
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberNikuHaptics(enabled: Boolean): (NikuHapticEvent) -> Unit {
    val view = LocalView.current
    val driver = remember(view, enabled) {
        ViewHapticFeedbackDriver(view) { enabled }
    }
    return remember(driver) {
        { event -> driver.trigger(event) }
    }
}
