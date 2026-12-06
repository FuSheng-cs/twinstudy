package top.tiantaishiju.twinstudy.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.PomodoroBreakState
import top.tiantaishiju.twinstudy.island.CameraDock
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.FocusIslandView
import top.tiantaishiju.twinstudy.island.IslandFormatter
import top.tiantaishiju.twinstudy.island.LiveIslandPayload

@Composable
internal fun rememberCameraDock(preset: CutoutPreset): CameraDock? {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val insets = WindowInsets.displayCutout
    return remember(LocalConfiguration.current, density, insets.getTop(density), preset) {
        CameraDock.read(context, view, preset)
    }
}

@Composable
fun InAppTwinIsland(
    activeSession: FocusSession?,
    liveElapsedSeconds: Int,
    activeBreak: PomodoroBreakState? = null,
    breakRemainingSeconds: Int = 0,
    partnerActive: FocusSession?,
    partnerName: String?,
    partnerAvatar: String?,
    isBusy: Boolean,
    onTogglePause: () -> Unit,
    onOpenFocusRoom: () -> Unit,
    onFinish: () -> Unit,
    onSkipBreak: () -> Unit = {},
    dock: CameraDock?,
    previewPayload: LiveIslandPayload?,
    onStopPreview: () -> Unit
) {
    val my = activeSession?.takeIf { it.isActive }
    val partner = partnerActive?.takeIf { it.isActive }
    val onlyPartner = my == null && activeBreak == null && previewPayload == null
    val payload = when {
        my == null && activeBreak == null && previewPayload != null -> previewPayload
        my != null -> LiveIslandPayload(
            my.id, my.subject, my.mode, my.plannedMinutes, my.status,
            liveElapsedSeconds, partnerName, partnerAvatar, partner?.subject
        )
        activeBreak != null -> LiveIslandPayload(
            sessionId = activeBreak.id,
            subject = if (activeBreak.isLongBreak) "深度长休" else "课间休息",
            mode = "break",
            plannedMinutes = activeBreak.plannedMinutes,
            status = "running",
            liveElapsedSeconds = (activeBreak.totalSeconds - breakRemainingSeconds).coerceIn(0, activeBreak.totalSeconds),
            isLongBreak = activeBreak.isLongBreak,
            breakRoundInCycle = activeBreak.completedRoundInCycle
        )
        partner != null -> LiveIslandPayload(
            partner.id, partner.subject, partner.mode, partner.plannedMinutes, partner.status,
            partner.elapsedSeconds, partnerName, partnerAvatar, partner.subject
        )
        else -> return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val safeTop = maxOf(WindowInsets.statusBars.getTop(density), WindowInsets.displayCutout.getTop(density))
    val y = dock?.top ?: safeTop
    var expanded by remember { mutableStateOf(false) }
    val island = remember(context, configuration, density) { FocusIslandView(context) }
    BackHandler(expanded) { island.expand(false) }
    AndroidView(factory = { island }, modifier = Modifier.fillMaxWidth().offset(y = with(density) { y.toDp() })) {
        it.onToggle = onTogglePause
        it.onOpenRoom = onOpenFocusRoom
        it.onFinish = when {
            payload.isPreview -> onStopPreview
            payload.isBreak -> onSkipBreak
            else -> onFinish
        }
        it.onExpansion = { open -> expanded = open }
        it.configure(dock, context.resources.displayMetrics.widthPixels, safeTop - y)
        it.bind(payload, onlyPartner, isBusy)
    }
}
