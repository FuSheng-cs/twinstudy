package top.tiantaishiju.twinstudy.island

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Shared by the Activity and the optional overlay. Window bounds can change independently
 * of the drawing; the physical camera stays in the empty lane throughout the transition. */
internal class FocusIslandView(context: Context) : FrameLayout(context) {
    var onToggle: () -> Unit = {}
    var onFinish: () -> Unit = {}
    var onOpenRoom: () -> Unit = {}
    var onExpansion: (Boolean) -> Unit = {}
    var onEnvelope: (Boolean) -> Unit = {}
    var overlay: Boolean = false

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val head = RectF()
    private val body = RectF()
    private val neck = Path()
    private val clip = Path()
    private val clockInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
        textSize = dp(10f)
    }
    private val headButton = View(context)
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(16), px(7), px(16), px(7))
    }
    private val subject = label(16f, Color.WHITE, true)
    private val detail = label(12f, MUTED)
    private val time = label(23f, Color.WHITE, true).apply { setFontFeatureSettings("tnum") }
    private val meter = View(context)
    private val track = FrameLayout(context)
    private val primary = action()
    private val finish = action()
    private val stateLabel = label(12f, SAGE, true)
    private val close = action().apply {
        text = "收起"
        contentDescription = "收起专注胶囊"
    }
    private var payload: LiveIslandPayload? = null
    private var partnerOnly = false
    private var dock: CameraDock? = null
    private var safeBelow = 0
    private var wideWidth = px(304)
    private var fallbackWidth = px(80)
    private var phase = 0f
    private var expanded = false
    private var envelopeOpen = false
    private var accent = SAGE
    private var chipText = ""
    private var progress = 0f

    private val compactHeight get() = dock?.height ?: px(30)
    val compactWidth get() = dock?.width ?: fallbackWidth
    val compactSpace get() = max(px(48), safeBelow + px(18))
    val panelWidth get() = wideWidth
    val needsWideWindow get() = envelopeOpen

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 340
        interpolator = PathInterpolator(.22f, .82f, .18f, 1f)
        addUpdateListener { setPhase(it.animatedValue as Float) }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (!expanded && phase <= 0f) setEnvelope(false)
            }
        })
    }

    init {
        setWillNotDraw(false)
        headButton.isFocusable = true
        headButton.setOnClickListener { expand(!expanded) }
        addView(panel)
        // The lower lip of the camera remains the toggle even where the panel grows underneath it.
        addView(headButton)
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val identity = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(stateLabel)
            addView(subject)
        }
        heading.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(time, LinearLayout.LayoutParams(-2, -2).apply { marginStart = px(8) })
        panel.addView(heading)
        panel.addView(detail, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(4) })
        track.background = shape(0xFF34403D.toInt(), 2f)
        meter.background = shape(SAGE, 2f)
        track.addView(meter, LayoutParams(0, -1))
        panel.addView(track, LinearLayout.LayoutParams(-1, px(3)).apply { topMargin = px(9) })
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        actions.addView(primary, LinearLayout.LayoutParams(-2, -2))
        actions.addView(finish, LinearLayout.LayoutParams(-2, -2))
        actions.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        actions.addView(close)
        panel.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(3) })
        panel.contentDescription = "进入自习室"
        panel.setOnClickListener { expand(false); onOpenRoom() }
        close.setOnClickListener { expand(false) }
        primary.setOnClickListener { if (partnerOnly) onOpenRoom() else onToggle() }
        finish.setOnClickListener { onFinish() }
        panel.visibility = INVISIBLE
    }

    fun configure(camera: CameraDock?, windowWidth: Int, clearance: Int) {
        val available = (windowWidth - px(20)).coerceAtLeast(1)
        val target = min(px(310), available)
        val fallback = min(px(80), available)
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
        chipText = if (onlyPartner) "陪学" else IslandFormatter.shortCriticalText(data)
        accent = when { data.isPaused -> AMBER; data.isCoStudying || onlyPartner -> CORAL; else -> SAGE }
        val status = when {
            onlyPartner -> "伙伴自习"
            data.isPreview -> "专注预览"
            data.isPaused -> "已暂停"
            data.isCoStudying -> "同频专注"
            data.isPomodoro -> "番茄专注"
            else -> "自由专注"
        }
        stateLabel.showText(status)
        stateLabel.setTextColor(accent)
        subject.showText(data.subject)
        time.showText(data.clockText)
        detail.showText(when {
            onlyPartner -> "${data.partnerName ?: "伙伴"} · ${if (data.isPaused) "已暂停" else "正在专注"}"
            data.isCoStudying -> "${data.partnerName ?: "伙伴"}正在学「${data.partnerSubject}」"
            data.isPomodoro -> "本轮目标 ${data.plannedMinutes} 分钟"
            else -> "本轮累计时长"
        })
        track.visibility = if (data.isPomodoro) VISIBLE else GONE
        progress = data.progressPermille / 1000f
        (meter.background as GradientDrawable).setColor(accent)
        primary.showText(when {
            onlyPartner -> "去陪学"
            data.isPaused -> "继续"
            else -> "暂停"
        })
        primary.setTextColor(accent)
        primary.visibility = if (data.isPreview) GONE else VISIBLE
        primary.isEnabled = !busy
        finish.visibility = if (onlyPartner) GONE else VISIBLE
        finish.showText(if (data.isPreview) "结束预览" else "完成")
        finish.isEnabled = !busy
        headButton.contentDescription = "${data.subject}，$status，${data.clockText}，${if (expanded) "收起" else "展开"}"
        updateMeter()
        invalidate()
    }

    fun expand(open: Boolean) {
        if (expanded == open) return
        expanded = open
        if (open) setEnvelope(true)
        onExpansion(open)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            animator.cancel()
            setPhase(if (open) 1f else 0f)
            if (!open) setEnvelope(false)
        } else if (animator.isRunning) {
            animator.reverse()
        } else if (open) animator.start() else animator.reverse()
    }

    private fun setEnvelope(wide: Boolean) {
        if (envelopeOpen == wide) return
        envelopeOpen = wide
        onEnvelope(wide)
        requestLayout()
    }

    private fun resetExpansion() {
        expanded = false
        animator.cancel()
        setPhase(0f)
        setEnvelope(false)
        onExpansion(false)
    }

    override fun onDetachedFromWindow() {
        resetExpansion()
        super.onDetachedFromWindow()
    }

    private fun setPhase(value: Float) {
        phase = value
        panel.visibility = if (value > 0f) VISIBLE else INVISIBLE
        panel.alpha = ((value - .20f) / .80f).coerceIn(0f, 1f)
        panel.importantForAccessibility = if (value >= .95f) IMPORTANT_FOR_ACCESSIBILITY_AUTO else IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val measuredPanelWidth = if (overlay) wideWidth else min(wideWidth, w.coerceAtLeast(1))
        panel.measure(MeasureSpec.makeMeasureSpec(measuredPanelWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        headButton.measure(MeasureSpec.makeMeasureSpec(compactWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(compactSpace, MeasureSpec.EXACTLY))
        val desired = if (envelopeOpen) max(compactSpace, panelY() + panel.measuredHeight) else compactSpace
        setMeasuredDimension(w, resolveSize(desired, heightMeasureSpec))
    }

    private fun panelY() = max(compactHeight, safeBelow) + px(2)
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
        meter.pivotX = 0f
        if (track.width > 0 && meter.layoutParams.width != track.width) {
            meter.layoutParams = LayoutParams(track.width, -1)
        }
        meter.scaleX = progress.coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = compactHeight.toFloat()
        val x = headLeft(width).toFloat()
        val t = phase
        val camera = dock
        val leftInset = (camera?.clockLane ?: 0) * t
        val rightInset = (camera?.dotLane ?: 0) * t
        head.set(x + leftInset, 0f, x + compactWidth - rightInset, h)
        val targetX = (width - panel.measuredWidth) / 2f
        fun lerp(a: Float, b: Float) = a + (b - a) * t
        body.set(lerp(head.left, targetX), lerp(0f, panelY().toFloat()),
            lerp(head.right, targetX + panel.measuredWidth), lerp(h, panelY() + panel.measuredHeight.toFloat()))
        ink.color = Color.BLACK
        canvas.drawRoundRect(head, h / 2f, h / 2f, ink)
        if (t > 0f) {
            val cx = head.centerX()
            val waist = min(h * .38f, dp(10f))
            val y1 = h * .65f
            val y2 = body.top + min(body.height() / 2f, dp(20f))
            neck.reset()
            neck.moveTo(cx - waist, y1)
            neck.cubicTo(cx - waist, h, cx - waist, body.top, cx - waist * 2, y2)
            neck.lineTo(cx + waist * 2, y2)
            neck.cubicTo(cx + waist, body.top, cx + waist, h, cx + waist, y1)
            neck.close()
            canvas.drawPath(neck, ink)
            val radius = lerp(h / 2f, dp(22f))
            canvas.drawRoundRect(body, radius, radius, ink)
        }
        val gap = dock?.gap ?: px(6)
        val clockEnd = x + (dock?.clockLane?.toFloat() ?: ((compactWidth - gap) * .72f)) - dp(2f)
        val baseline = head.centerY() - (clockInk.ascent() + clockInk.descent()) / 2f
        val compactAlpha = (255 * (1f - t * 2.5f).coerceIn(0f, 1f)).roundToInt()
        clockInk.alpha = compactAlpha
        canvas.drawText(chipText, clockEnd, baseline, clockInk)
        val dotX = x + compactWidth - (dock?.dotLane ?: px(10)) / 2f
        ink.color = accent
        ink.alpha = compactAlpha
        canvas.drawCircle(dotX, head.centerY(), dp(1.8f), ink)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (child !== panel || phase >= 1f) return super.drawChild(canvas, child, drawingTime)
        canvas.save()
        clip.reset()
        clip.addRoundRect(body, dp(22f), dp(22f), Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.translate(0f, -dp(8f) * (1f - phase))
        val drawn = super.drawChild(canvas, child, drawingTime)
        canvas.restore()
        return drawn
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_OUTSIDE && expanded) {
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

    private fun action() = label(14f, Color.WHITE).apply {
        gravity = Gravity.CENTER
        minimumWidth = px(48)
        minimumHeight = px(48)
        setPadding(px(7), 0, px(7), 0)
        background = RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, shape(Color.WHITE, 12f))
        isFocusable = true
    }

    private fun shape(color: Int, radius: Float) = GradientDrawable().apply {
        cornerRadius = dp(radius)
        setColor(color)
    }
    private fun dp(value: Float) = resources.displayMetrics.density * value
    private fun px(value: Int) = dp(value.toFloat()).roundToInt()

    companion object {
        private val MUTED = 0xFFB8C6C0.toInt()
        private val SAGE = 0xFF8BDBBC.toInt()
        private val CORAL = 0xFFFFAD95.toInt()
        private val AMBER = 0xFFFFCD78.toInt()
    }
}
