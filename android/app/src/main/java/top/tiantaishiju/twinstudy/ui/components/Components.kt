package top.tiantaishiju.twinstudy.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.tiantaishiju.twinstudy.data.FocusHistoryDay
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max

@Composable
fun TwinCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TwinColors.SurfaceCard,
    borderColor: Color = TwinColors.BorderSubtle,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun TwinPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = TwinColors.SagePrimary
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
            disabledContainerColor = TwinColors.SurfaceMuted,
            disabledContentColor = TwinColors.InkSecondary
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TwinSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = TwinColors.BorderSubtle,
    contentColor: Color = TwinColors.InkPrimary
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TwinTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TwinColors.BgCanvas)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun TwinErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = TwinColors.ErrorContainer,
        border = BorderStroke(1.dp, TwinColors.ErrorRed.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = TwinColors.ErrorRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.ErrorRed,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = TwinColors.ErrorRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("重试", color = TwinColors.ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun TwinLoadingCard(
    message: String = "正在同步你们的学习进度…",
    modifier: Modifier = Modifier
) {
    TwinCard(
        modifier = modifier,
        containerColor = TwinColors.SurfaceCard
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = TwinColors.SagePrimary,
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkSecondary
            )
        }
    }
}

@Composable
fun TwinEmptyState(
    emoji: String,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    TwinCard(
        modifier = modifier,
        containerColor = TwinColors.SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(TwinColors.SurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Text(text = emoji, fontSize = 26.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                TwinPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun PulsingDot(
    color: Color = TwinColors.SagePrimary,
    size: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun EnergyTreeCanvas(
    treeLevel: Int,
    modifier: Modifier = Modifier
) {
    // The illustration moves when growth changes, without a continuous idle shimmer.
    val sparkAlpha by animateFloatAsState(if (treeLevel >= 5) 0.95f else 0.65f,
        animationSpec = tween(320), label = "growthSpark")

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Warm soft backdrop aura
        drawCircle(
            color = TwinColors.SageContainer.copy(alpha = 0.7f),
            radius = minOf(w, h) * 0.44f,
            center = Offset(cx, h * 0.52f)
        )

        // Soil mound
        drawArc(
            color = Color(0xFFD8CBB8),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - w * 0.28f, h * 0.78f),
            size = Size(w * 0.56f, h * 0.22f)
        )

        val trunkColor = Color(0xFF7B5E47)
        val sageDark = TwinColors.SagePrimary
        val sageLight = Color(0xFF569E89)

        when (treeLevel.coerceIn(1, 6)) {
            1 -> {
                // Lv.1 嫩芽萌动: tiny stem + 2 tender cotyledons
                drawLine(
                    color = sageDark,
                    start = Offset(cx, h * 0.82f),
                    end = Offset(cx, h * 0.55f),
                    strokeWidth = w * 0.055f,
                    cap = StrokeCap.Round
                )
                drawOval(
                    color = sageLight,
                    topLeft = Offset(cx - w * 0.22f, h * 0.46f),
                    size = Size(w * 0.20f, h * 0.12f)
                )
                drawOval(
                    color = sageDark,
                    topLeft = Offset(cx + w * 0.02f, h * 0.44f),
                    size = Size(w * 0.20f, h * 0.12f)
                )
            }
            2 -> {
                // Lv.2 晨露小苗: taller stem + 4 leaves + dewdrop
                drawLine(
                    color = sageDark,
                    start = Offset(cx, h * 0.82f),
                    end = Offset(cx, h * 0.40f),
                    strokeWidth = w * 0.06f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = sageLight, radius = w * 0.14f, center = Offset(cx - w * 0.12f, h * 0.46f))
                drawCircle(color = sageDark, radius = w * 0.14f, center = Offset(cx + w * 0.12f, h * 0.44f))
                drawCircle(color = sageLight, radius = w * 0.12f, center = Offset(cx, h * 0.33f))
                drawCircle(color = Color(0xFF8FD3E8), radius = w * 0.035f, center = Offset(cx + w * 0.15f, h * 0.38f))
            }
            3 -> {
                // Lv.3 向阳枝桠: wood trunk + twin branches + lush clusters
                drawLine(
                    color = trunkColor,
                    start = Offset(cx, h * 0.82f),
                    end = Offset(cx, h * 0.46f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = sageDark, radius = w * 0.19f, center = Offset(cx - w * 0.14f, h * 0.42f))
                drawCircle(color = sageLight, radius = w * 0.18f, center = Offset(cx + w * 0.14f, h * 0.40f))
                drawCircle(color = sageDark, radius = w * 0.20f, center = Offset(cx, h * 0.28f))
            }
            4 -> {
                // Lv.4 繁花初绽: fuller canopy + terracotta coral blossoms
                drawLine(
                    color = trunkColor,
                    start = Offset(cx, h * 0.82f),
                    end = Offset(cx, h * 0.44f),
                    strokeWidth = w * 0.09f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = sageDark, radius = w * 0.22f, center = Offset(cx - w * 0.16f, h * 0.42f))
                drawCircle(color = sageLight, radius = w * 0.22f, center = Offset(cx + w * 0.16f, h * 0.42f))
                drawCircle(color = sageDark, radius = w * 0.24f, center = Offset(cx, h * 0.28f))
                // Coral blossoms
                drawCircle(color = TwinColors.CoralPartner, radius = w * 0.045f, center = Offset(cx - w * 0.16f, h * 0.34f))
                drawCircle(color = TwinColors.CoralPartner, radius = w * 0.045f, center = Offset(cx + w * 0.14f, h * 0.38f))
                drawCircle(color = TwinColors.CoralPartner, radius = w * 0.05f, center = Offset(cx + w * 0.02f, h * 0.22f))
            }
            5 -> {
                // Lv.5 星光树冠: grand canopy + amber starlight fruits
                drawLine(
                    color = trunkColor,
                    start = Offset(cx, h * 0.82f),
                    end = Offset(cx, h * 0.42f),
                    strokeWidth = w * 0.10f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = sageDark, radius = w * 0.25f, center = Offset(cx - w * 0.17f, h * 0.42f))
                drawCircle(color = sageLight, radius = w * 0.25f, center = Offset(cx + w * 0.17f, h * 0.42f))
                drawCircle(color = sageDark, radius = w * 0.27f, center = Offset(cx, h * 0.27f))
                drawCircle(color = TwinColors.CoralPartner, radius = w * 0.042f, center = Offset(cx - w * 0.18f, h * 0.36f))
                drawCircle(color = TwinColors.CoralPartner, radius = w * 0.042f, center = Offset(cx + w * 0.17f, h * 0.35f))
                drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.055f, center = Offset(cx, h * 0.21f))
                drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.042f, center = Offset(cx - w * 0.12f, h * 0.45f))
                drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.042f, center = Offset(cx + w * 0.13f, h * 0.45f))
            }
            else -> {
                // Lv.6 双星守望树: twin intertwined trunks + glowing twin stars
                drawLine(
                    color = trunkColor,
                    start = Offset(cx - w * 0.05f, h * 0.82f),
                    end = Offset(cx - w * 0.02f, h * 0.42f),
                    strokeWidth = w * 0.07f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF9A7559),
                    start = Offset(cx + w * 0.05f, h * 0.82f),
                    end = Offset(cx + w * 0.02f, h * 0.44f),
                    strokeWidth = w * 0.065f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = sageDark, radius = w * 0.26f, center = Offset(cx - w * 0.18f, h * 0.40f))
                drawCircle(color = sageLight, radius = w * 0.26f, center = Offset(cx + w * 0.18f, h * 0.40f))
                drawCircle(color = sageDark, radius = w * 0.28f, center = Offset(cx, h * 0.26f))
                // Twin stars
                drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.058f, center = Offset(cx - w * 0.10f, h * 0.20f))
                drawCircle(color = TwinColors.CoralPartner.copy(alpha = sparkAlpha), radius = w * 0.055f, center = Offset(cx + w * 0.10f, h * 0.20f))
                drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.04f, center = Offset(cx, h * 0.36f))
            }
        }
    }
}

@Composable
fun FocusRingCanvas(
    progress: Float,
    isRunning: Boolean,
    isPaused: Boolean,
    clockText: String,
    subtitleText: String,
    modifier: Modifier = Modifier,
    diameter: Dp = 224.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            isRunning -> TwinColors.SagePrimary
            isPaused -> TwinColors.AmberStarlight
            else -> TwinColors.SagePrimary.copy(alpha = 0.45f)
        },
        label = "ringColor"
    )
    val glowAlpha by animateFloatAsState(if (isRunning) 0.16f else 0f,
        animationSpec = tween(220), label = "focusGlow")
    val isCompact = diameter < 200.dp

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = if (isCompact) 12.dp.toPx() else 14.dp.toPx()
            val inset = strokePx / 2f + if (isCompact) 8.dp.toPx() else 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            if (isRunning) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            TwinColors.SageContainer.copy(alpha = glowAlpha * 2.5f),
                            Color.Transparent
                        )
                    ),
                    radius = size.minDimension * 0.5f
                )
            }

            drawArc(
                color = TwinColors.SurfaceMuted,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = if (isCompact) 34.sp else 38.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    letterSpacing = 0.5.sp
                ),
                color = TwinColors.InkPrimary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SevenDayComparisonChart(
    days: List<FocusHistoryDay>,
    myName: String,
    partnerName: String?,
    modifier: Modifier = Modifier
) {
    val visibleDays = days.takeLast(7)
    val maxMinutes = max(
        30,
        visibleDays.maxOfOrNull { max(it.myMinutes, it.partnerMinutes) } ?: 30
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (partnerName == null) "近 7 日专注" else "近 7 日双人专注对比",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (visibleDays.any { it.myMinutes > 0 || it.partnerMinutes > 0 }) {
                Text(
                    text = "0–${maxMinutes}m",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkSecondary
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (visibleDays.none { it.myMinutes > 0 || it.partnerMinutes > 0 }) {
            Text(
                "完成第一次专注后，这里会显示近七天趋势。",
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkSecondary
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LegendChip(color = TwinColors.SagePrimary, label = myName.ifBlank { "我" })
                if (partnerName != null) {
                    LegendChip(color = TwinColors.CoralPartner, label = partnerName)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
            ) {
                val count = visibleDays.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.24f).coerceIn(8.dp.toPx(), 15.dp.toPx())
                val gap = 4.dp.toPx()
                val baselineY = size.height - 4.dp.toPx()
                val usableHeight = baselineY - 6.dp.toPx()

                // Subtle horizontal guide & baseline so zero-minute days stay visually anchored
                drawLine(
                    color = TwinColors.BorderSubtle.copy(alpha = 0.65f),
                    start = Offset(0f, baselineY * 0.5f),
                    end = Offset(size.width, baselineY * 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = TwinColors.BorderSubtle,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 1.dp.toPx()
                )

                val minDotHeight = 3.dp.toPx()
                visibleDays.forEachIndexed { idx, day ->
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val myH = if (day.myMinutes > 0) {
                        max(6.dp.toPx(), (day.myMinutes.toFloat() / maxMinutes.toFloat()) * usableHeight)
                    } else 0f
                    val partnerH = if (day.partnerMinutes > 0) {
                        max(6.dp.toPx(), (day.partnerMinutes.toFloat() / maxMinutes.toFloat()) * usableHeight)
                    } else 0f

                    val myX = if (partnerName != null) centerX - barWidth - gap / 2f else centerX - barWidth / 2f
                    drawRoundRect(
                        color = if (myH > 0f) TwinColors.SagePrimary else TwinColors.BorderSubtle,
                        topLeft = Offset(myX, baselineY - max(minDotHeight, myH)),
                        size = Size(barWidth, max(minDotHeight, myH)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )

                    if (partnerName != null) {
                        val partnerX = centerX + gap / 2f
                        drawRoundRect(
                            color = if (partnerH > 0f) TwinColors.CoralPartner else TwinColors.BorderSubtle,
                            topLeft = Offset(partnerX, baselineY - max(minDotHeight, partnerH)),
                            size = Size(barWidth, max(minDotHeight, partnerH)),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                visibleDays.forEach { day ->
                    val shortDate = if (day.date.length >= 10) day.date.substring(5) else day.date
                    Text(
                        text = shortDate,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.InkSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            var showDetails by rememberSaveable { mutableStateOf(false) }
            TextButton(
                onClick = { showDetails = !showDetails },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(if (showDetails) "收起每日时长" else "查看每日时长")
            }
            AnimatedVisibility(showDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    visibleDays.forEach { day ->
                        Text(
                            "${day.date}　我 ${day.myMinutes} 分钟" +
                                if (partnerName != null) "　·　Ta ${day.partnerMinutes} 分钟" else "",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private val shanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val monthDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
private val monthDayClockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

fun formatEpochClock(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return ""
    return runCatching {
        val instant = Instant.ofEpochSecond(epochSeconds.toLong())
        instant.atZone(shanghaiZone).format(timeFormatter)
    }.getOrDefault("")
}

fun formatFriendlyEpoch(
    epochSeconds: Double,
    today: LocalDate = LocalDate.now(shanghaiZone)
): String {
    if (epochSeconds <= 0.0) return ""
    return runCatching {
        val zoned = Instant.ofEpochSecond(epochSeconds.toLong()).atZone(shanghaiZone)
        val date = zoned.toLocalDate()
        when (date) {
            today -> zoned.format(timeFormatter)
            today.minusDays(1) -> "昨天 ${zoned.format(timeFormatter)}"
            else -> zoned.format(monthDayClockFormatter)
        }
    }.getOrDefault("")
}

fun formatShortDate(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return ""
    return runCatching {
        Instant.ofEpochSecond(epochSeconds.toLong()).atZone(shanghaiZone).format(monthDayFormatter)
    }.getOrDefault("")
}

fun formatRemainingInvite(expiresAt: Double): String {
    val nowSec = System.currentTimeMillis() / 1000.0
    val left = (expiresAt - nowSec).toLong().coerceAtLeast(0L)
    val hours = left / 3600
    val minutes = (left % 3600) / 60
    return if (hours > 0) "有效期剩余 ${hours}小时${minutes}分" else "有效期剩余 ${minutes}分钟"
}
