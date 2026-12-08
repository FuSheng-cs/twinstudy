package top.tiantaishiju.twinstudy.island

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared Dynamic Island view used by both MainActivity (in-app) and FloatingIslandController
 * (desktop overlay). Wraps the centered camera cutout cleanly in compact mode and uses real
 * under-damped spring physics ("Q-bounce") with seamless liquid detach on expansion.
 */
internal class FocusIslandView(context: Context) : FrameLayout(context) {
    var onToggle: () -> Unit = {}
    var onFinish: () -> Unit = {}
    var onOpenRoom: () -> Unit = {}
    var onExpansion: (Boolean) -> Unit = {}
    var onEnvelope: (Boolean) -> Unit = {}
    var overlay: Boolean = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.9f)
    }
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
        textSize = dp(10.0f)
        fontFeatureSettings = "tnum"
    }

    private val headRect = RectF()
    private val bodyRect = RectF()
    private val neckPath = Path()
    private val clipPath = Path()

    private val headButton = View(context)
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(16), px(13), px(16), px(13))
    }

    private val badgeIcon = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTextColor(Color.WHITE)
        includeFontPadding = false
    }
    private val stateBadge = label(10.5f, SAGE, true).apply {
        setPadding(px(7), px(2), px(7), px(2))
    }
    private val subjectView = label(15.5f, Color.WHITE, true)
    private val detailView = label(12f, MUTED)
    private val timeView = label(22f, Color.WHITE, true).apply {
        typeface = Typeface.MONOSPACE
        paint.isFakeBoldText = true
        fontFeatureSettings = "tnum"
    }
    private val meterView = View(context)
    private val trackView = FrameLayout(context)
    private val primaryBtn = pillButton()
    private val finishBtn = pillButton()
    private val roomBtn = pillButton().apply {
        text = "自习室"
        contentDescription = "进入自习室"
    }
    private val closeBtn = pillButton().apply {
        text = "收起"
        contentDescription = "收起专注胶囊"
    }

    private var payload: LiveIslandPayload? = null
    private var partnerOnly = false
    private var isCoStudying = false
    private var isRunning = false
    private var dock: CameraDock? = null
    private var safeBelow = 0
    private var wideWidth = px(320)
    private var fallbackWidth = px(108)

    // Spring physics state (phase: 0 = compact, 1 = expanded; overshoots naturally to ~1.055)
    private var phase = 0f
    private var velocity = 0f
    private var targetPhase = 0f
    private var expanded = false
    private var envelopeOpen = false
    private var pendingOpenAfterResize = false

    // Press squish spring state (1f idle, 0.93f pressed)
    private var pressScale = 1f
    private var pressVelocity = 0f
    private var pressTarget = 1f

    // Subtle breathing pulse for status dots
    private var pulseRadians = 0f
    private var lastFrameNanos = 0L
    private var frameCallbackPosted = false

    private var accent = SAGE
    private var chipText = ""
    private var progress = 0f

    private val compactHeight get() = dock?.height ?: px(28)
    val compactWidth get() = dock?.width ?: fallbackWidth
    val compactSpace
        get() = IslandLayoutMath.computeCompactTouchHeightPx(
            compactHeightPx = compactHeight,
            safeBelowPx = safeBelow,
            density = resources.displayMetrics.density
        )
    val panelWidth get() = wideWidth
    val needsWideWindow get() = envelopeOpen

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameCallbackPosted = false
            val dt = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
            }
            lastFrameNanos = frameTimeNanos

            val motionDone = stepMainSpring(dt)
            val pressDone = stepPressSpring(dt)
            if (IslandLayoutMath.shouldCloseEnvelope(expanded, motionDone, phase)) {
                phase = 0f
                velocity = 0f
                setEnvelope(false)
            }

            val shouldPulse = isRunning && !expanded && phase <= 0.05f && ValueAnimator.areAnimatorsEnabled()
            if (shouldPulse) {
                pulseRadians = ((pulseRadians + dt * 2.6f) % (2.0 * PI).toFloat())
            } else {
                pulseRadians = 0f
            }

            applyVisualPhase()
            if (!motionDone || !pressDone || shouldPulse) {
                scheduleFrame()
            } else {
                lastFrameNanos = 0L
            }
        }
    }

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false

        headButton.isFocusable = true
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        var downX = 0f
        var downY = 0f
        var trackingTap = false
        headButton.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    trackingTap = true
                    setPressTarget(0.93f)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (trackingTap) {
                        val dx = event.x - downX
                        val dy = event.y - downY
                        val inside = event.x >= -touchSlop && event.x <= v.width + touchSlop &&
                            event.y >= -touchSlop && event.y <= v.height + touchSlop
                        if (!inside || (dx * dx + dy * dy) > touchSlop * touchSlop) {
                            trackingTap = false
                            setPressTarget(1f)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    setPressTarget(1f)
                    if (trackingTap) {
                        trackingTap = false
                        expand(!expanded)
                        v.performClick()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    trackingTap = false
                    setPressTarget(1f)
                    true
                }
                else -> false
            }
        }

        addView(panel)
        addView(headButton)

        // Header row: rounded icon badge + status/subject + tabular clock
        val heading = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        badgeIcon.background = shape(0x288BDBBC, 12f)
        heading.addView(badgeIcon, LinearLayout.LayoutParams(px(40), px(40)).apply {
            marginEnd = px(11)
        })

        val identity = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleLine.addView(subjectView, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginEnd = px(6)
        })
        titleLine.addView(stateBadge, LinearLayout.LayoutParams(-2, -2))
        identity.addView(titleLine, LinearLayout.LayoutParams(-1, -2))
        identity.addView(detailView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(3) })

        heading.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(timeView, LinearLayout.LayoutParams(-2, -2).apply { marginStart = px(8) })
        panel.addView(heading, LinearLayout.LayoutParams(-1, -2))

        // Progress bar
        trackView.background = shape(0xFF28322F.toInt(), 3f)
        meterView.background = shape(SAGE, 3f)
        trackView.addView(meterView, LayoutParams(0, -1))
        panel.addView(trackView, LinearLayout.LayoutParams(-1, px(4)).apply { topMargin = px(11) })

        // Tactile pill action buttons row
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actions.addView(primaryBtn, LinearLayout.LayoutParams(0, px(36), 1f).apply { marginEnd = px(7) })
        actions.addView(finishBtn, LinearLayout.LayoutParams(0, px(36), 1f).apply { marginEnd = px(7) })
        actions.addView(roomBtn, LinearLayout.LayoutParams(0, px(36), 1f).apply { marginEnd = px(7) })
        actions.addView(closeBtn, LinearLayout.LayoutParams(-2, px(36)))
        panel.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(11) })

        panel.contentDescription = "专注胶囊详情"
        panel.setOnClickListener {
            if (payload?.isPreview == true) {
                expand(false)
            } else {
                expand(false)
                onOpenRoom()
            }
        }
        closeBtn.setOnClickListener { expand(false) }
        roomBtn.setOnClickListener {
            expand(false)
            onOpenRoom()
        }
        primaryBtn.setOnClickListener {
            if (partnerOnly) {
                expand(false)
                onOpenRoom()
            } else {
                onToggle()
            }
        }
        finishBtn.setOnClickListener {
            expand(false)
            onFinish()
        }
        panel.visibility = INVISIBLE
    }

    fun configure(camera: CameraDock?, windowWidth: Int, clearance: Int) {
        val available = (windowWidth - px(24)).coerceAtLeast(1)
        val target = min(px(336), available)
        val fallback = min(px(108), available)
        if (dock == camera && safeBelow == clearance && wideWidth == target && fallbackWidth == fallback) return
        dock = camera
        safeBelow = clearance.coerceAtLeast(0)
        wideWidth = target
        fallbackWidth = fallback
        requestLayout()
        invalidate()
    }

    fun bind(data: LiveIslandPayload, onlyPartner: Boolean = false, busy: Boolean = false) {
        if (payload?.sessionId != data.sessionId || partnerOnly != onlyPartner) resetExpansion()
        payload = data
        partnerOnly = onlyPartner
        isCoStudying = !data.isBreak && (data.isCoStudying || onlyPartner)
        isRunning = data.isRunning
        chipText = if (onlyPartner) "陪学" else IslandFormatter.shortCriticalText(data)
        accent = when {
            data.isBreak -> AMBER
            data.isPaused -> AMBER
            isCoStudying -> CORAL
            else -> SAGE
        }
        val status = when {
            onlyPartner -> "伙伴自习"
            data.isPreview -> "预览"
            data.isBreak -> if (data.isLongBreak) "长休中" else "休息中"
            data.isPaused -> "已暂停"
            data.isCoStudying -> "同频"
            data.isPomodoro -> "番茄中"
            else -> "自由学"
        }

        badgeIcon.text = when {
            data.isBreak -> if (data.isLongBreak) "🌿" else "☕"
            isCoStudying -> data.partnerAvatar?.ifBlank { "🐰" } ?: "🐰"
            data.isPaused -> "☕"
            else -> "🌱"
        }
        badgeIcon.background = shape(withAlpha(accent, 42), 12f)

        stateBadge.showText(status)
        stateBadge.setTextColor(accent)
        stateBadge.background = shape(withAlpha(accent, 38), 8f)

        subjectView.showText(
            when {
                data.isBreak -> if (data.isLongBreak) "深度长休 15 分钟" else "课间休息 5 分钟"
                else -> data.subject
            }
        )
        timeView.showText(data.clockText)
        timeView.setTextColor(if (data.isPaused || data.isBreak) AMBER else Color.WHITE)
        detailView.showText(
            when {
                onlyPartner -> "${data.partnerName ?: "伙伴"} · ${if (data.isPaused) "已暂停" else "正在专注"}"
                data.isBreak -> if (data.isLongBreak) {
                    "已完成 4/4 轮 · 彻底放松一下"
                } else {
                    "已完成 ${data.breakRoundInCycle.coerceIn(1, 4)}/4 轮 · 喝口水放松"
                }
                data.isCoStudying -> "${data.partnerName ?: "伙伴"}正在同频学「${data.partnerSubject}」"
                data.isPomodoro -> "本轮目标 ${data.plannedMinutes} 分钟"
                else -> "本轮自由专注计时中"
            }
        )

        trackView.visibility = if (data.isCountdown) VISIBLE else GONE
        progress = data.progressPermille / 1000f
        (meterView.background as GradientDrawable).setColor(accent)

        primaryBtn.showText(
            when {
                onlyPartner -> "去陪学"
                data.isPaused -> "继续"
                else -> "暂停"
            }
        )
        primaryBtn.setTextColor(Color.WHITE)
        primaryBtn.background = pillRipple(withAlpha(accent, 68), 18f)
        primaryBtn.visibility = if (data.isPreview || data.isBreak) GONE else VISIBLE
        primaryBtn.isEnabled = !busy

        finishBtn.visibility = if (onlyPartner) GONE else VISIBLE
        finishBtn.showText(
            when {
                data.isPreview -> "结束预览"
                data.isBreak -> "跳过休息"
                else -> "完成"
            }
        )
        finishBtn.setTextColor(if (data.isBreak) Color(0xFFFFF4DE) else Color(0xFFFFE5DD))
        finishBtn.background = pillRipple(withAlpha(if (data.isBreak) AMBER else CORAL, 74), 18f)
        finishBtn.isEnabled = !busy

        roomBtn.visibility = if (onlyPartner) GONE else VISIBLE
        roomBtn.setTextColor(Color.WHITE)
        roomBtn.background = pillRipple(0x28FFFFFF, 18f)

        closeBtn.setTextColor(MUTED)
        closeBtn.background = pillRipple(0x1EFFFFFF, 18f)

        headButton.contentDescription = "${data.subject}，$status，${data.clockText}，${if (expanded) "收起" else "展开"}"
        updateMeter()

        if (isRunning && !expanded && ValueAnimator.areAnimatorsEnabled()) {
            scheduleFrame()
        }
        invalidate()
    }

    fun expand(open: Boolean) {
        if (expanded == open) return
        expanded = open
        onExpansion(open)

        if (!ValueAnimator.areAnimatorsEnabled()) {
            pendingOpenAfterResize = false
            targetPhase = if (open) 1f else 0f
            phase = targetPhase
            velocity = 0f
            setEnvelope(open)
            applyVisualPhase()
            return
        }

        if (open) {
            setEnvelope(true)
            // Wait one layout pass when the overlay window widens from compactWidth -> panelWidth
            // so the spring never renders clipped against the old narrow window surface.
            if (overlay && width < panelWidth) {
                pendingOpenAfterResize = true
                targetPhase = 0f
                post {
                    if (pendingOpenAfterResize && expanded) {
                        pendingOpenAfterResize = false
                        targetPhase = 1f
                        scheduleFrame()
                    }
                }
                return
            }
            pendingOpenAfterResize = false
            targetPhase = 1f
            scheduleFrame()
        } else {
            pendingOpenAfterResize = false
            targetPhase = 0f
            if (phase <= 0.001f && abs(velocity) < 0.008f) {
                phase = 0f
                velocity = 0f
                setEnvelope(false)
                applyVisualPhase()
            } else {
                scheduleFrame()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (pendingOpenAfterResize && expanded && w >= panelWidth) {
            pendingOpenAfterResize = false
            targetPhase = 1f
            scheduleFrame()
        }
    }

    private fun setPressTarget(target: Float) {
        pressTarget = target
        if (!ValueAnimator.areAnimatorsEnabled()) {
            pressScale = target
            pressVelocity = 0f
            invalidate()
        } else {
            scheduleFrame()
        }
    }

    private fun stepMainSpring(dt: Float): Boolean {
        val displacement = phase - targetPhase
        if (abs(displacement) < 0.0012f && abs(velocity) < 0.008f) {
            phase = targetPhase
            velocity = 0f
            return true
        }
        val opening = targetPhase > 0.5f
        val stiffness = if (opening) 310f else 390f
        val dampingRatio = if (opening) 0.66f else 0.76f
        val damping = 2f * dampingRatio * sqrt(stiffness)
        val accel = -stiffness * displacement - damping * velocity
        velocity += accel * dt
        phase = (phase + velocity * dt).coerceIn(-0.04f, 1.12f)
        return false
    }

    private fun stepPressSpring(dt: Float): Boolean {
        val displacement = pressScale - pressTarget
        if (abs(displacement) < 0.0015f && abs(pressVelocity) < 0.01f) {
            pressScale = pressTarget
            pressVelocity = 0f
            return true
        }
        val stiffness = 520f
        val damping = 2f * 0.68f * sqrt(stiffness)
        val accel = -stiffness * displacement - damping * pressVelocity
        pressVelocity += accel * dt
        pressScale = (pressScale + pressVelocity * dt).coerceIn(0.88f, 1.06f)
        return false
    }

    private fun scheduleFrame() {
        if (!isAttachedToWindow || frameCallbackPosted) return
        frameCallbackPosted = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun cancelFrames() {
        if (frameCallbackPosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            frameCallbackPosted = false
        }
        lastFrameNanos = 0L
    }

    private fun applyVisualPhase() {
        val clamped = phase.coerceIn(0f, 1f)
        panel.visibility = if (clamped > 0.04f) VISIBLE else INVISIBLE
        panel.alpha = ((clamped - 0.24f) / 0.68f).coerceIn(0f, 1f)
        panel.importantForAccessibility =
            if (clamped >= 0.92f) IMPORTANT_FOR_ACCESSIBILITY_AUTO
            else IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        invalidate()
    }

    private fun setEnvelope(wide: Boolean) {
        if (envelopeOpen == wide) return
        envelopeOpen = wide
        requestLayout()
        onEnvelope(wide)
    }

    private fun resetExpansion() {
        expanded = false
        pendingOpenAfterResize = false
        targetPhase = 0f
        phase = 0f
        velocity = 0f
        pressTarget = 1f
        pressScale = 1f
        pressVelocity = 0f
        cancelFrames()
        setEnvelope(false)
        applyVisualPhase()
        onExpansion(false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isRunning && !expanded && ValueAnimator.areAnimatorsEnabled()) {
            scheduleFrame()
        }
    }

    override fun onDetachedFromWindow() {
        resetExpansion()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val measuredPanelWidth = if (overlay) wideWidth else min(wideWidth, w.coerceAtLeast(1))
        panel.measure(
            MeasureSpec.makeMeasureSpec(measuredPanelWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        headButton.measure(
            MeasureSpec.makeMeasureSpec(compactWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(compactSpace, MeasureSpec.EXACTLY)
        )
        // Extra bottom margin accounts for Q-bounce vertical spring overshoot (~6%)
        val overshootPad = px(12)
        val desired = if (envelopeOpen) max(compactSpace, panelY() + panel.measuredHeight + overshootPad) else compactSpace
        setMeasuredDimension(w, resolveSize(desired, heightMeasureSpec))
    }

    private fun panelY() = IslandLayoutMath.computePanelTopPx(
        compactHeightPx = compactHeight,
        safeBelowPx = safeBelow,
        density = resources.displayMetrics.density
    )

    private fun headLeft(w: Int): Int {
        val offset = if (overlay && w <= compactWidth) 0 else dock?.xOffset ?: 0
        return (w - compactWidth) / 2 + offset
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = headLeft(width)
        headButton.layout(left, 0, left + compactWidth, compactSpace)
        val x = (width - panel.measuredWidth) / 2
        panel.layout(x, panelY(), x + panel.measuredWidth, panelY() + panel.measuredHeight)
        updateMeter()
    }

    private fun updateMeter() {
        meterView.pivotX = 0f
        if (trackView.width > 0 && meterView.layoutParams.width != trackView.width) {
            meterView.layoutParams = LayoutParams(trackView.width, -1)
        }
        meterView.scaleX = progress.coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = compactHeight.toFloat()
        val x = headLeft(width).toFloat()
        val rawT = phase
        val t = rawT.coerceIn(0f, 1f)
        val overshoot = (rawT - 1f).coerceAtLeast(0f)

        val camera = dock
        val shrinkFactor = (t / 0.55f).coerceIn(0f, 1f)
        val leftInset = (camera?.clockLane ?: 0) * shrinkFactor
        val rightInset = (camera?.dotLane ?: 0) * shrinkFactor

        // Apply tactile press squish around compact pill centre when collapsed
        val pillCx = x + compactWidth / 2f
        val pillCy = h / 2f
        val compactScale = if (t < 0.25f) pressScale else 1f
        val scaledLeft = pillCx + (x + leftInset - pillCx) * compactScale
        val scaledRight = pillCx + (x + compactWidth - rightInset - pillCx) * compactScale
        val scaledTop = pillCy - (h / 2f) * compactScale
        val scaledBottom = pillCy + (h / 2f) * compactScale
        headRect.set(scaledLeft, scaledTop, scaledRight, scaledBottom)

        val targetX = (width - panel.measuredWidth) / 2f
        val targetTop = panelY().toFloat()
        val targetBottom = targetTop + panel.measuredHeight.toFloat()
        val bounceX = panel.measuredWidth * overshoot * 0.18f
        val bounceY = panel.measuredHeight * overshoot * 0.24f

        fun lerp(a: Float, b: Float) = a + (b - a) * t
        bodyRect.set(
            lerp(headRect.left, targetX) - bounceX,
            lerp(0f, targetTop),
            lerp(headRect.right, targetX + panel.measuredWidth) + bounceX,
            lerp(h, targetBottom) + bounceY
        )

        // Smoothly dissolve the compact halo and liquid neck once the card detaches cleanly,
        // preventing any "mushroom lollipop" stem above the expanded card.
        val headAlpha = ((1f - ((t - 0.32f) / 0.36f)).coerceIn(0f, 1f) * 255f).roundToInt()
        if (headAlpha > 0) {
            fillPaint.color = ISLAND_BLACK
            fillPaint.alpha = headAlpha
            canvas.drawRoundRect(headRect, headRect.height() / 2f, headRect.height() / 2f, fillPaint)

            // Crisp subtle obsidian rim so the compact pill stays legible against dark wallpapers
            strokePaint.color = withAlpha(accent, (headAlpha * 0.34f).roundToInt())
            canvas.drawRoundRect(headRect, headRect.height() / 2f, headRect.height() / 2f, strokePaint)
        }

        if (t > 0.01f) {
            // Brief elastic liquid bridge only during early emergence (t in 0.02..0.58)
            val neckFade = (1f - ((t - 0.22f) / 0.36f)).coerceIn(0f, 1f)
            if (neckFade > 0.02f && bodyRect.top > headRect.bottom * 0.45f) {
                val cx = headRect.centerX()
                val waist = min(h * 0.42f, dp(12f)) * neckFade
                val y1 = headRect.centerY() + h * 0.15f
                val y2 = bodyRect.top + min(bodyRect.height() * 0.35f, dp(18f))
                neckPath.reset()
                neckPath.moveTo(cx - waist, y1)
                neckPath.cubicTo(cx - waist, h, cx - waist * 0.8f, bodyRect.top, cx - waist * 2.2f, y2)
                neckPath.lineTo(cx + waist * 2.2f, y2)
                neckPath.cubicTo(cx + waist * 0.8f, bodyRect.top, cx + waist, h, cx + waist, y1)
                neckPath.close()
                fillPaint.color = ISLAND_BLACK
                fillPaint.alpha = (neckFade * 255f).roundToInt()
                canvas.drawPath(neckPath, fillPaint)
            }

            // Expanded obsidian card with crisp luminous accent edge
            val radius = lerp(h / 2f, dp(26f))
            fillPaint.color = CARD_OBSIDIAN
            fillPaint.alpha = 255
            canvas.drawRoundRect(bodyRect, radius, radius, fillPaint)

            strokePaint.color = withAlpha(accent, (76 * t).roundToInt())
            canvas.drawRoundRect(bodyRect, radius, radius, strokePaint)
        }

        // Compact wing contents (fade out quickly during first 32% of expand)
        val compactAlpha = (255f * (1f - t * 3.1f).coerceIn(0f, 1f)).roundToInt()
        if (compactAlpha > 0) {
            val gap = dock?.gap ?: px(6)
            val clockEnd = x + (dock?.clockLane?.toFloat() ?: ((compactWidth - gap) * 0.72f)) - dp(1.5f)
            val baseline = headRect.centerY() - (clockPaint.ascent() + clockPaint.descent()) / 2f
            clockPaint.alpha = compactAlpha
            canvas.drawText(chipText, clockEnd, baseline, clockPaint)

            val rightLane = (dock?.dotLane ?: px(9)).toFloat()
            val dotCentreX = x + compactWidth - rightLane * 0.56f
            val dotCentreY = headRect.centerY()
            val pulse = if (isRunning) (0.72f + 0.28f * ((sin(pulseRadians.toDouble()).toFloat() + 1f) * 0.5f)) else 1f

            if (isCoStudying) {
                // Vertically paired twin glowing couple dots fit cleanly inside the right rounded cap
                // even when the status bar has 6 icons (Sleep + Alarm + Mute + Speed + 5G + Battery).
                val sepY = dp(3.4f)
                val r = dp(2.0f)
                fillPaint.color = SAGE
                fillPaint.alpha = (compactAlpha * pulse).roundToInt()
                canvas.drawCircle(dotCentreX, dotCentreY - sepY, r, fillPaint)
                fillPaint.color = CORAL
                fillPaint.alpha = (compactAlpha * (1.28f - pulse * 0.28f).coerceIn(0.65f, 1f)).roundToInt()
                canvas.drawCircle(dotCentreX, dotCentreY + sepY, r, fillPaint)
            } else {
                // Glowing single status indicator with subtle halo
                fillPaint.color = accent
                fillPaint.alpha = (compactAlpha * 0.28f * pulse).roundToInt()
                canvas.drawCircle(dotCentreX, dotCentreY, dp(3.8f), fillPaint)
                fillPaint.alpha = (compactAlpha * pulse).roundToInt()
                canvas.drawCircle(dotCentreX, dotCentreY, dp(2.2f), fillPaint)
            }
        }
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (child !== panel || (phase >= 0.999f && phase <= 1.001f)) {
            return super.drawChild(canvas, child, drawingTime)
        }
        canvas.save()
        clipPath.reset()
        val radius = dp(26f)
        clipPath.addRoundRect(bodyRect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        val clamped = phase.coerceIn(0f, 1f)
        canvas.translate(0f, -dp(10f) * (1f - clamped))
        val drawn = super.drawChild(canvas, child, drawingTime)
        canvas.restore()
        return drawn
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (expanded && (event.actionMasked == MotionEvent.ACTION_OUTSIDE ||
                (overlay && event.actionMasked == MotionEvent.ACTION_DOWN))
        ) {
            expand(false)
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun TextView.showText(value: String) {
        if (text != value) text = value
    }

    private fun label(sp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
    }

    private fun pillButton() = label(13f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        minimumWidth = px(54)
        setPadding(px(12), 0, px(12), 0)
        isFocusable = true
    }

    private fun pillRipple(color: Int, radiusDp: Float) = RippleDrawable(
        ColorStateList.valueOf(0x38FFFFFF),
        shape(color, radiusDp),
        shape(Color.WHITE, radiusDp)
    )

    private fun shape(color: Int, radius: Float) = GradientDrawable().apply {
        cornerRadius = dp(radius)
        setColor(color)
    }

    private fun Color(argb: Long): Int = argb.toInt()
    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float) = resources.displayMetrics.density * value
    private fun px(value: Int) = dp(value.toFloat()).roundToInt()

    companion object {
        private val ISLAND_BLACK = 0xFF000000.toInt()
        private val CARD_OBSIDIAN = 0xFF0C1110.toInt()
        private val MUTED = 0xFFB8C6C0.toInt()
        private val SAGE = 0xFF54C5A3.toInt()
        private val CORAL = 0xFFF48469.toInt()
        private val AMBER = 0xFFF2B84B.toInt()
    }
}
