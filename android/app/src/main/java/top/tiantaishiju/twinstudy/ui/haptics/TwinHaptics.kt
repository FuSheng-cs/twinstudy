package top.tiantaishiju.twinstudy.ui.haptics

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import top.tiantaishiju.twinstudy.data.TwinHapticEvent

interface TwinHapticPerformer {
    fun perform(event: TwinHapticEvent)
}

object NoOpTwinHapticPerformer : TwinHapticPerformer {
    override fun perform(event: TwinHapticEvent) = Unit
}

class ViewTwinHapticPerformer(
    private val view: View
) : TwinHapticPerformer {
    override fun perform(event: TwinHapticEvent) {
        val constant = when (event) {
            TwinHapticEvent.TAP_LIGHT -> HapticFeedbackConstants.CLOCK_TICK
            TwinHapticEvent.TASK_CHECK,
            TwinHapticEvent.FOCUS_PAUSE_RESUME -> HapticFeedbackConstants.CONTEXT_CLICK
            TwinHapticEvent.FOCUS_START,
            TwinHapticEvent.FOCUS_SETTLE,
            TwinHapticEvent.TREE_LEVEL_UP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
            }
            TwinHapticEvent.WARNING_REJECT -> {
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
fun rememberTwinHaptics(): TwinHapticPerformer {
    if (LocalInspectionMode.current) {
        return NoOpTwinHapticPerformer
    }
    val view = LocalView.current
    return remember(view) { ViewTwinHapticPerformer(view) }
}
