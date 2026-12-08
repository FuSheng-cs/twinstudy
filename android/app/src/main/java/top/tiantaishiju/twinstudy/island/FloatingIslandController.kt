package top.tiantaishiju.twinstudy.island

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import top.tiantaishiju.twinstudy.MainActivity

object AppForegroundTracker {
    @Volatile
    var isForeground: Boolean = false
        private set

    private val listeners = mutableSetOf<(Boolean) -> Unit>()

    @Synchronized
    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        listeners.toList().forEach { listener ->
            runCatching { listener(foreground) }
        }
    }

    @Synchronized
    fun addListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
    }

    @Synchronized
    fun removeListener(listener: (Boolean) -> Unit) {
        listeners.remove(listener)
    }
}

class FloatingIslandController(
    context: Context,
    private val onTogglePause: () -> Unit,
    private val onFinishOrStop: () -> Unit
) {
    private val app = context.applicationContext
    private val windowContext = if (Build.VERSION.SDK_INT >= 30) {
        val display = app.getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY)
        app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    } else app
    private val wm = windowContext.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val vendor by lazy { DeviceRomDetector.detect().vendor }
    private var island: FocusIslandView? = null
    private var params: WindowManager.LayoutParams? = null
    private var last: LiveIslandPayload? = null
    private var preset = CutoutPreset.AUTO

    fun update(payload: LiveIslandPayload, enabled: Boolean, preset: CutoutPreset) {
        handler.post {
            last = payload
            this.preset = preset
            val portrait = windowContext.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            if (!enabled || !portrait || AppForegroundTracker.isForeground || !IslandSettingsNavigator.canDrawOverlay(app)) {
                remove()
                return@post
            }
            val view = island ?: attach() ?: return@post
            place(view)
            view.bind(payload)
        }
    }

    fun refreshVisibility(enabled: Boolean, preset: CutoutPreset) {
        last?.let { update(it, enabled, preset) }
    }

    fun dismiss() {
        handler.post { last = null; remove() }
    }

    private fun attach(): FocusIslandView? {
        val view = FocusIslandView(windowContext).apply {
            overlay = true
            onToggle = onTogglePause
            onFinish = onFinishOrStop
            onOpenRoom = {
                val intent = Intent(app, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TAB, "focus")
                }
                app.startActivity(intent)
            }
        }
        val lp = WindowManager.LayoutParams(
            view.compactWidth, view.compactSpace,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            title = "Deskmate Focus Capsule"
            if (Build.VERSION.SDK_INT >= 30) {
                setFitInsetsTypes(0)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        params = lp
        island = view
        place(view)
        try {
            wm.addView(view, lp)
        } catch (_: RuntimeException) {
            island = null
            params = null
            return null
        }
        view.onEnvelope = { place(view) }
        view.setOnApplyWindowInsetsListener { _, insets -> view.post { if (island === view) place(view) }; insets }
        return view
    }

    private fun place(view: FocusIslandView) {
        val lp = params ?: return
        val dm = windowContext.resources.displayMetrics
        val metrics = if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics else null
        val width = metrics?.bounds?.width() ?: dm.widthPixels
        val bar = if (Build.VERSION.SDK_INT >= 30) {
            maxOf(
                metrics!!.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top,
                metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout()).top
            )
        } else {
            @Suppress("DEPRECATION")
            view.rootWindowInsets?.stableInsetTop ?: (24 * dm.density).toInt()
        }
        val dock = CameraDock.read(windowContext, view, preset)
        val y = dock?.top ?: IslandFormatter.computeFloatingTopY(preset, bar, dm.density, vendor)
        view.configure(dock, width, bar - y)
        val w = if (view.needsWideWindow) view.panelWidth else view.compactWidth
        val h = if (view.needsWideWindow) WindowManager.LayoutParams.WRAP_CONTENT else view.compactSpace
        val x = if (view.needsWideWindow) 0 else dock?.xOffset ?: 0
        if (lp.width == w && lp.height == h && lp.x == x && lp.y == y) return
        lp.width = w
        lp.height = h
        lp.x = x
        lp.y = y
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
    }

    private fun remove() {
        val view = island ?: return
        island = null
        params = null
        view.onEnvelope = {}
        if (view.isAttachedToWindow) wm.removeViewImmediate(view)
    }
}
