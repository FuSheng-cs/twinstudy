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
    partnerActive: FocusSession?,
    partnerName: String?,
    partnerAvatar: String?,
    isBusy: Boolean,
    onTogglePause: () -> Unit,
    onOpenFocusRoom: () -> Unit,
    onFinish: () -> Unit,
    dock: CameraDock?,
    previewPayload: LiveIslandPayload?,
    onStopPreview: () -> Unit
) {
    val my = activeSession?.takeIf { it.isActive }
    val partner = partnerActive?.takeIf { it.isActive }
    val session = my ?: partner
    val onlyPartner = my == null && previewPayload == null
    val payload = if (my == null && previewPayload != null) previewPayload else {
        session ?: return
        LiveIslandPayload(session.id, session.subject, session.mode, session.plannedMinutes, session.status,
            if (onlyPartner) session.elapsedSeconds else liveElapsedSeconds, partnerName, partnerAvatar, partner?.subject)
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
        it.onFinish = if (payload.isPreview) onStopPreview else onFinish
        it.onExpansion = { open -> expanded = open }
        it.configure(dock, context.resources.displayMetrics.widthPixels, safeTop - y)
        it.bind(payload, onlyPartner, isBusy)
    }
}
