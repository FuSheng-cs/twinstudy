package top.tiantaishiju.twinstudy.island

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Pixel geometry in current, portrait display coordinates. The centre lane is always blank. */
data class CameraDock(val xOffset: Int, val top: Int, val height: Int, val gap: Int,
                      val clockLane: Int, val dotLane: Int) {
    val width: Int get() = gap + clockLane + dotLane

    companion object {
        fun calculate(screenWidth: Int, density: Float, left: Int, top: Int, right: Int, bottom: Int,
                      wide: Boolean = false): CameraDock? {
            val holeWidth = right - left
            val holeHeight = bottom - top
            if (holeWidth <= 0 || holeHeight <= 0 || screenWidth <= 0 || density <= 0f) return null
            if (holeWidth > screenWidth / 3 || top > 24 * density || holeHeight > 64 * density) return null
            val centre = (left + right) / 2
            if (abs(centre - screenWidth / 2) > screenWidth / 5) return null
            fun dp(value: Int) = (density * value).roundToInt()
            // Some ROMs extend the exclusion rectangle to y=0 above a circular camera.
            val physicalHeight = min(holeHeight, holeWidth)
            val centreY = bottom - physicalHeight / 2
            val height = maxOf(dp(25), (physicalHeight * 0.92f).roundToInt())
            val gap = holeWidth
            val clockLane = dp(if (wide) 35 else 32)
            val dotLane = dp(7)
            val offset = centre - screenWidth / 2 + (dotLane - clockLane) / 2
            if (centre - gap / 2 - clockLane < 0 || centre + gap / 2 + dotLane > screenWidth) return null
            return CameraDock(offset, maxOf(0, centreY - height / 2), height, gap, clockLane, dotLane)
        }

        fun read(context: Context, view: View?, preset: CutoutPreset = CutoutPreset.AUTO): CameraDock? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                context.resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_PORTRAIT) return null
            val wm = context.getSystemService(WindowManager::class.java)
            val metrics = if (Build.VERSION.SDK_INT >= 30) runCatching { wm.currentWindowMetrics }.getOrNull() else null
            val rootInsets: WindowInsets? = view?.rootWindowInsets
            // An inset for the app window is authoritative in split-screen and letterboxed activities.
            val cutout = if (context is android.app.Activity && view?.isAttachedToWindow == true) {
                rootInsets?.displayCutout
            } else metrics?.windowInsets?.displayCutout ?: rootInsets?.displayCutout
            val bounds: Rect = cutout
                ?.boundingRects?.filter { it.top < context.resources.displayMetrics.heightPixels / 8 }
                ?.minByOrNull { it.top } ?: return null
            val dm = context.resources.displayMetrics
            return calculate(metrics?.bounds?.width() ?: dm.widthPixels, dm.density, bounds.left, bounds.top,
                bounds.right, bounds.bottom, preset == CutoutPreset.HONOR_PILL)
        }
    }
}

internal object IslandLayoutMath {
    const val STATUS_BAR_LIP_DP = 8f
    const val PANEL_GAP_DP = 8f

    /**
     * Compact touch height for the collapsed Dynamic Island.
     * - When the pill sits inside the status bar (safeBelowPx > 0), SystemUI's StatusBar window
     *   sits above TYPE_APPLICATION_OVERLAY and consumes touches in [0..statusBarBottom]. Keep
     *   only a minimal lower lip below the status bar so the capsule remains tappable without
     *   blocking top-bar controls in underlying apps.
     * - When the pill already sits below the status bar (safeBelowPx <= 0, e.g. no cutout),
     *   match the visual pill height directly with zero invisible overhang below it.
     */
    fun computeCompactTouchHeightPx(
        compactHeightPx: Int,
        safeBelowPx: Int,
        density: Float
    ): Int {
        val safeCompact = compactHeightPx.coerceAtLeast(1)
        if (safeBelowPx <= 0) return safeCompact
        val lipPx = (STATUS_BAR_LIP_DP * density.coerceAtLeast(1f)).roundToInt()
        return maxOf(safeCompact, safeBelowPx + lipPx)
    }

    fun computePanelTopPx(
        compactHeightPx: Int,
        safeBelowPx: Int,
        density: Float
    ): Int {
        val gapPx = (PANEL_GAP_DP * density.coerceAtLeast(1f)).roundToInt()
        return maxOf(compactHeightPx.coerceAtLeast(0), safeBelowPx.coerceAtLeast(0)) + gapPx
    }

    /**
     * Returns true once a collapsing island spring has settled at compact phase and the wide
     * window envelope must shrink back, regardless of whether the running-status dot is pulsing.
     */
    fun shouldCloseEnvelope(
        expanded: Boolean,
        motionDone: Boolean,
        phase: Float
    ): Boolean = !expanded && motionDone && phase <= 0.001f
}
