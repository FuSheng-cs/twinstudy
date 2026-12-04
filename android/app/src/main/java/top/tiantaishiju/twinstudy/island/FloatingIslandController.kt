package top.tiantaishiju.twinstudy.island

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import top.tiantaishiju.twinstudy.MainActivity
import kotlin.math.max
import kotlin.math.min

/**
 * Tracks whether MainActivity is currently visible in the foreground so the global
 * floating capsule only appears when the user leaves the app (or during explicit preview).
 */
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

/** Black, two-sided live capsule anchored to a measured top camera exclusion. */
class FloatingIslandController(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onFinishOrStop: () -> Unit
) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootFrame: FrameLayout? = null
    private var collapsedRow: LinearLayout? = null
    private var expandedBox: LinearLayout? = null

    private var statusDotView: View? = null
    private var compactClockView: TextView? = null
    private var statusLane: FrameLayout? = null

    private var expandedTitleView: TextView? = null
    private var expandedClockView: TextView? = null
    private var expandedPartnerPill: TextView? = null
    private var expandedProgressFill: View? = null
    private var expandedProgressTrack: FrameLayout? = null
    private var cameraGap: View? = null
    private var toggleButtonView: TextView? = null
    private var finishButtonView: TextView? = null

    private var layoutParams: WindowManager.LayoutParams? = null
    private var isExpanded: Boolean = false
    private var lastPayload: LiveIslandPayload? = null
    private var lastPreset: CutoutPreset = CutoutPreset.AUTO

    fun update(payload: LiveIslandPayload, enabled: Boolean, preset: CutoutPreset) {
        mainHandler.post {
            lastPayload = payload
            lastPreset = preset
            val isLandscape = appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val shouldDisplay = enabled &&
                IslandSettingsNavigator.canDrawOverlay(appContext) &&
                !isLandscape &&
                !AppForegroundTracker.isForeground

            if (!shouldDisplay) {
                detachInternal()
                return@post
            }

            if (rootFrame == null) {
                attachInternal(preset)
            }
            bindPayload(payload, preset)
        }
    }

    fun refreshVisibility(enabled: Boolean, preset: CutoutPreset) {
        val payload = lastPayload ?: return
        update(payload, enabled, preset)
    }

    fun dismiss() {
        mainHandler.post {
            lastPayload = null
            isExpanded = false
            detachInternal()
        }
    }

    private fun attachInternal(preset: CutoutPreset) {
        val density = appContext.resources.displayMetrics.density
        val rom = DeviceRomDetector.detect()
        val (safeTopPx, cutoutWidthPx) = measureTopSafeInsets()

        val root = object : FrameLayout(appContext) {
            override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
                if (isExpanded && ev?.action == MotionEvent.ACTION_OUTSIDE) {
                    setExpanded(false)
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            clipChildren = false
            clipToPadding = false
            setOnClickListener { setExpanded(!isExpanded) }
            contentDescription = "专注胶囊"
        }

        val container = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = null
            elevation = 0f
        }

        val dock = CameraDock.read(appContext, root, preset)
        val collapsed = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            background = createPillDrawable(Color.BLACK, dp(999, density))
            contentDescription = "展开专注胶囊"
            setOnClickListener { setExpanded(true) }
        }

        val dot = View(appContext).apply {
            background = createCircleDrawable(COLOR_SAGE_BRIGHT)
        }
        val compactClock = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9.5f)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(2, density), 0)
            typeface = Typeface.MONOSPACE
            paint.isFakeBoldText = true
            maxLines = 1
        }

        val gap = View(appContext)
        val statusWing = FrameLayout(appContext).apply {
            addView(dot, FrameLayout.LayoutParams(dp(3, density), dp(3, density), Gravity.CENTER))
        }
        collapsed.addView(compactClock, LinearLayout.LayoutParams(dock?.clockLane ?: dp(48, density), ViewGroup.LayoutParams.MATCH_PARENT))
        collapsed.addView(gap, LinearLayout.LayoutParams(dock?.gap ?: dp(4, density), 1))
        collapsed.addView(statusWing, LinearLayout.LayoutParams(dock?.dotLane ?: dp(12, density), ViewGroup.LayoutParams.MATCH_PARENT))

        // --- Expanded Dynamic Island Card ---
        val expanded = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = createPillDrawable(Color.BLACK, dp(24, density))
            setPadding(dp(16, density), dp(14, density), dp(16, density), dp(14, density))
        }

        val headerRow = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(appContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val bigClock = TextView(appContext).apply {
            setTextColor(COLOR_SAGE_BRIGHT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.MONOSPACE
            paint.isFakeBoldText = true
            maxLines = 1
        }
        val collapseChip = TextView(appContext).apply {
            text = "收起"
            setTextColor(Color.parseColor("#C7D4D0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(10, density), dp(4, density), dp(10, density), dp(4, density))
            minimumHeight = dp(48, density)
            gravity = Gravity.CENTER
            background = createPillDrawable(Color.parseColor("#26FFFFFF"), dp(12, density))
            setOnClickListener { setExpanded(false) }
        }
        headerRow.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8, density)
        })
        headerRow.addView(bigClock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(8, density)
        })
        headerRow.addView(collapseChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        expanded.addView(headerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val partnerPill = TextView(appContext).apply {
            setTextColor(Color.parseColor("#FFF0EB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10, density), dp(5, density), dp(10, density), dp(5, density))
            background = createPillDrawable(Color.parseColor("#38D96B52"), dp(10, density))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        expanded.addView(partnerPill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8, density)
        })

        // Progress bar track
        val progressTrack = FrameLayout(appContext).apply {
            background = createPillDrawable(Color.parseColor("#2AFFFFFF"), dp(4, density))
        }
        val progressFill = View(appContext).apply {
            background = createPillDrawable(COLOR_SAGE_BRIGHT, dp(4, density))
        }
        progressTrack.addView(progressFill, FrameLayout.LayoutParams(dp(12, density), ViewGroup.LayoutParams.MATCH_PARENT))
        expanded.addView(progressTrack, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6, density)).apply {
            topMargin = dp(10, density)
        })

        // Action Buttons row
        val actionsRow = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val toggleBtn = createActionChip(
            label = "暂停",
            bgColor = Color.parseColor("#3B2F6F5E"),
            textColor = Color.parseColor("#D8F5EA"),
            density = density
        ) {
            onTogglePause()
        }
        val finishBtn = createActionChip(
            label = "完成结算",
            bgColor = Color.parseColor("#47D96B52"),
            textColor = Color.parseColor("#FFE4DC"),
            density = density
        ) {
            setExpanded(false)
            onFinishOrStop()
        }
        val openBtn = createActionChip(
            label = "进入自习室",
            bgColor = Color.parseColor("#24FFFFFF"),
            textColor = Color.WHITE,
            density = density
        ) {
            setExpanded(false)
            openFocusRoom()
        }

        actionsRow.addView(toggleBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6, density)
        })
        actionsRow.addView(finishBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6, density)
        })
        actionsRow.addView(openBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        expanded.addView(actionsRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12, density)
        })

        container.addView(collapsed, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dock?.height ?: dp(32, density)))
        container.addView(expanded, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2, density) })
        root.addView(container, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))

        val params = WindowManager.LayoutParams(
            dock?.width ?: IslandFormatter.computeFloatingMinPillWidthPx(preset, cutoutWidthPx, density, rom.vendor),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            title = "TwinStudy Focus Capsule"
            x = dock?.xOffset ?: 0
            y = dock?.top ?: IslandFormatter.computeFloatingTopY(preset, safeTopPx, density, rom.vendor)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setFitInsetsTypes(0)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val attached = runCatching {
            windowManager.addView(root, params)
            true
        }.getOrDefault(false)

        if (attached) {
            rootFrame = root
            collapsedRow = collapsed
            expandedBox = expanded
            statusDotView = dot
            compactClockView = compactClock
            statusLane = statusWing
            expandedTitleView = titleView
            expandedClockView = bigClock
            expandedPartnerPill = partnerPill
            expandedProgressFill = progressFill
            expandedProgressTrack = progressTrack
            cameraGap = gap
            toggleButtonView = toggleBtn
            finishButtonView = finishBtn
            layoutParams = params
            isExpanded = false
        }
    }

    private fun setExpanded(expand: Boolean) {
        if (isExpanded == expand) return
        val root = rootFrame ?: return
        isExpanded = expand
        runCatching {
            TransitionManager.beginDelayedTransition(root, AutoTransition().apply {
                duration = 200L
            })
        }

        expandedBox?.visibility = if (expand) View.VISIBLE else View.GONE
        collapsedRow?.contentDescription = if (expand) "收起专注胶囊" else "展开专注胶囊"
        collapsedRow?.setOnClickListener { setExpanded(!isExpanded) }
        lastPayload?.let { bindPayload(it, lastPreset) }
    }

    private fun bindPayload(payload: LiveIslandPayload, preset: CutoutPreset) {
        val density = appContext.resources.displayMetrics.density
        val rom = DeviceRomDetector.detect()
        val (safeTopPx, cutoutWidthPx) = measureTopSafeInsets()

        val dock = CameraDock.read(appContext, rootFrame, preset)
        val screenWidth = appContext.resources.displayMetrics.widthPixels
        val compactWidth = dock?.width ?: IslandFormatter.computeFloatingMinPillWidthPx(preset, cutoutWidthPx, density, rom.vendor)
        val width = if (isExpanded) min(screenWidth - dp(24, density), dp(340, density)) else compactWidth
        val x = if (isExpanded) 0 else dock?.xOffset ?: 0
        val top = dock?.top ?: IslandFormatter.computeFloatingTopY(preset, safeTopPx, density, rom.vendor)
        val params = layoutParams
        val root = rootFrame
        root?.minimumHeight = if (isExpanded) 0 else max(dp(48, density), safeTopPx - top + dp(20, density))
        if (params != null && root != null && (params.width != width || params.y != top || params.x != x)) {
            params.width = width
            params.y = top
            params.x = x
            runCatching { windowManager.updateViewLayout(root, params) }
        }
        setLaneWidth(compactClockView, dock?.clockLane ?: dp(48, density))
        setLaneWidth(cameraGap, dock?.gap ?: dp(4, density))
        setLaneWidth(statusLane, dock?.dotLane ?: dp(12, density))
        val compactHeight = dock?.height ?: dp(32, density)
        collapsedRow?.let { row ->
            if (row.layoutParams.height != compactHeight || row.layoutParams.width != compactWidth) {
                row.layoutParams = LinearLayout.LayoutParams(compactWidth, compactHeight)
            }
            row.translationX = if (isExpanded) (dock?.xOffset ?: 0).toFloat() else 0f
        }
        val panelTopMargin = max(dp(2, density), safeTopPx - top - compactHeight + dp(2, density))
        expandedBox?.let { panel ->
            val params = panel.layoutParams as LinearLayout.LayoutParams
            if (params.topMargin != panelTopMargin) {
                params.topMargin = panelTopMargin
                panel.layoutParams = params
            }
        }
        val accentColor = when {
            payload.isPaused -> COLOR_AMBER_BRIGHT
            payload.isCoStudying -> COLOR_CORAL_BRIGHT
            else -> COLOR_SAGE_BRIGHT
        }
        (statusDotView?.background as? GradientDrawable)?.setColor(accentColor)

        collapsedRow?.contentDescription = "${IslandFormatter.contentTitle(payload)}，${if (isExpanded) "收起" else "展开"}专注胶囊"
        compactClockView?.text = IslandFormatter.shortCriticalText(payload)

        expandedTitleView?.text = if (payload.isPreview) "专注预览 · ${payload.subject}" else payload.subject
        expandedClockView?.text = payload.clockText
        expandedClockView?.setTextColor(accentColor)

        val partnerView = expandedPartnerPill
        if (partnerView != null) {
            if (payload.isCoStudying) {
                val pAvatar = payload.partnerAvatar?.ifBlank { "💕" } ?: "💕"
                val pName = payload.partnerName?.ifBlank { "Ta" } ?: "Ta"
                partnerView.text = "$pAvatar $pName 正在同频自习 · ${payload.partnerSubject}"
                partnerView.visibility = View.VISIBLE
            } else if (payload.isPreview) {
                partnerView.text = "灵动岛预览"
                partnerView.visibility = View.VISIBLE
            } else {
                partnerView.visibility = View.GONE
            }
        }

        val track = expandedProgressTrack
        val fill = expandedProgressFill
        if (track != null && fill != null) {
            (fill.background as? GradientDrawable)?.setColor(accentColor)
            val fraction = (payload.progressPermille / 1000f).coerceIn(0.03f, 1f)
            val totalWidth = if (track.width > 0) {
                track.width
            } else {
                val screenWidth = appContext.resources.displayMetrics.widthPixels
                width - dp(32, density)
            }
            val fillWidth = (totalWidth * fraction).toInt().coerceAtLeast(dp(8, density))
            val lp = fill.layoutParams
            if (lp != null && lp.width != fillWidth) {
                lp.width = fillWidth
                fill.layoutParams = lp
            }
        }

        if (payload.isPreview) {
            toggleButtonView?.visibility = View.GONE
            finishButtonView?.text = "结束预览"
        } else {
            toggleButtonView?.visibility = View.VISIBLE
            toggleButtonView?.text = if (payload.isRunning) "暂停" else "继续"
            finishButtonView?.text = "完成结算"
        }
    }

    private fun detachInternal() {
        val root = rootFrame ?: return
        runCatching { windowManager.removeViewImmediate(root) }
        rootFrame = null
        collapsedRow = null
        expandedBox = null
        statusDotView = null
        compactClockView = null
        statusLane = null
        expandedTitleView = null
        expandedClockView = null
        expandedPartnerPill = null
        expandedProgressFill = null
        expandedProgressTrack = null
        cameraGap = null
        toggleButtonView = null
        finishButtonView = null
        layoutParams = null
        isExpanded = false
    }

    private fun measureTopSafeInsets(): Pair<Int, Int> {
        val statusBarFallback = runCatching {
            val resId = appContext.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) appContext.resources.getDimensionPixelSize(resId) else 0
        }.getOrDefault(0)

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val insets = windowManager.currentWindowMetrics.windowInsets
                val statusTop = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                val cutout = insets.displayCutout
                val cutoutTop = cutout?.safeInsetTop ?: 0
                val cutoutWidth = cutout?.boundingRectTop?.takeIf { !it.isEmpty }?.width() ?: 0
                max(statusTop, max(cutoutTop, statusBarFallback)) to cutoutWidth
            } else {
                statusBarFallback to 0
            }
        }.getOrDefault(statusBarFallback to 0)
    }

    private fun openFocusRoom() {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, "focus")
        }
        runCatching { appContext.startActivity(intent) }
    }

    private fun createActionChip(
        label: String,
        bgColor: Int,
        textColor: Int,
        density: Float,
        onClick: () -> Unit
    ): TextView {
        return TextView(appContext).apply {
            text = label
            gravity = Gravity.CENTER
            minimumHeight = dp(48, density)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(8, density), dp(8, density), dp(8, density), dp(8, density))
            background = createPillDrawable(bgColor, dp(14, density))
            setOnClickListener { onClick() }
        }
    }

    private fun setLaneWidth(view: View?, width: Int) {
        val params = view?.layoutParams ?: return
        if (params.width != width) {
            params.width = width
            view.layoutParams = params
        }
    }

    private fun createPillDrawable(color: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(color)
        }
    }

    private fun createCircleDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun dp(value: Int, density: Float): Int = (value * density + 0.5f).toInt()

    companion object {
        private val COLOR_SAGE_BRIGHT = Color.parseColor("#54C5A3")
        private val COLOR_CORAL_BRIGHT = Color.parseColor("#F48469")
        private val COLOR_AMBER_BRIGHT = Color.parseColor("#F2B84B")
    }
}
