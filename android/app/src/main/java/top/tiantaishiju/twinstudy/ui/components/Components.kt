package top.tiantaishiju.twinstudy.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.FocusHistoryDay
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/* ------------------------------------------------------------------------------------------
 * 1.0 核心暖色卡片、按钮、顶栏与插画组件（保留按压微缩放动效优化）
 * ---------------------------------------------------------------------------------------- */

@Composable
fun Modifier.twinPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.98f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = TwinMotion.standard(TwinMotion.SHORT),
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun TwinCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TwinColors.SurfaceCard,
    borderColor: Color = TwinColors.BorderSubtle,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = if (borderColor == Color.Transparent) null else BorderStroke(1.dp, borderColor)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .twinPressScale(interaction, 0.99f),
            shape = RoundedCornerShape(20.dp),
            color = containerColor,
            border = border,
            shadowElevation = 0.dp,
            interactionSource = interaction
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = containerColor,
            border = border,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun TwinPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = TwinColors.SagePrimary,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .heightIn(min = 48.dp)
            .twinPressScale(interaction),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
            disabledContainerColor = if (loading) containerColor.copy(alpha = 0.72f) else TwinColors.SurfaceMuted,
            disabledContentColor = if (loading) Color.White else TwinColors.InkSecondary
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        interactionSource = interaction
    ) {
        TwinButtonLabel(text = text, leadingIcon = leadingIcon, loading = loading, loadingColor = Color.White, weight = FontWeight.SemiBold)
    }
}

@Composable
fun TwinSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = TwinColors.BorderSubtle,
    contentColor: Color = TwinColors.InkPrimary,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .heightIn(min = 48.dp)
            .twinPressScale(interaction),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        interactionSource = interaction
    ) {
        TwinButtonLabel(text = text, leadingIcon = leadingIcon, loading = loading, loadingColor = contentColor, weight = FontWeight.Medium)
    }
}

@Composable
private fun RowScope.TwinButtonLabel(
    text: String,
    leadingIcon: ImageVector?,
    loading: Boolean,
    loadingColor: Color,
    weight: FontWeight
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = loadingColor,
            strokeWidth = 2.dp
        )
        Spacer(Modifier.width(8.dp))
    } else if (leadingIcon != null) {
        Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
    }
    Text(
        text = text,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun TwinTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    overline: String? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TwinColors.BgCanvas)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .padding(
                start = if (leading != null) 6.dp else 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (!overline.isNullOrBlank()) {
                TwinOverline(text = overline)
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkSecondary,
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
                color = TwinColors.InkSecondary,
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
    modifier: Modifier = Modifier,
    isFocusing: Boolean = false,
    partnerFocusing: Boolean = false,
    levelUpTrigger: Int = 0
) {
    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
    val transition = rememberInfiniteTransition(label = "treeSpark")
    val sparkAlpha = if (animatorsEnabled) {
        val animated by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sparkAlpha"
        )
        animated
    } else {
        0.85f
    }
    val swayDegrees = if (animatorsEnabled) {
        val animated by transition.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "canopySway"
        )
        animated
    } else {
        0f
    }
    val auraPulse = if (animatorsEnabled && (isFocusing || partnerFocusing)) {
        val animated by transition.animateFloat(
            initialValue = 0.16f,
            targetValue = 0.36f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "focusAuraPulse"
        )
        animated
    } else {
        0.22f
    }

    val bounceScale = remember { Animatable(1f) }
    val burstProgress = remember { Animatable(0f) }
    LaunchedEffect(levelUpTrigger, animatorsEnabled) {
        if (levelUpTrigger > 0 && animatorsEnabled) {
            launch {
                bounceScale.snapTo(1f)
                bounceScale.animateTo(
                    targetValue = 1.12f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
                bounceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                burstProgress.snapTo(0f)
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 820, easing = LinearEasing)
                )
                burstProgress.snapTo(0f)
            }
        } else {
            bounceScale.snapTo(1f)
            burstProgress.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = bounceScale.value
            scaleY = bounceScale.value
        }
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Warm soft backdrop aura
        drawCircle(
            color = TwinColors.SageContainer.copy(alpha = 0.7f),
            radius = minOf(w, h) * 0.44f,
            center = Offset(cx, h * 0.52f)
        )

        // Dual-tone focus nourishment aura (Sage for self, Coral for partner)
        if (isFocusing && partnerFocusing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TwinColors.SagePrimary.copy(alpha = auraPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx - w * 0.12f, h * 0.48f),
                    radius = minOf(w, h) * 0.44f
                ),
                radius = minOf(w, h) * 0.44f,
                center = Offset(cx - w * 0.12f, h * 0.48f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TwinColors.CoralPartner.copy(alpha = auraPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx + w * 0.12f, h * 0.48f),
                    radius = minOf(w, h) * 0.44f
                ),
                radius = minOf(w, h) * 0.44f,
                center = Offset(cx + w * 0.12f, h * 0.48f)
            )
        } else if (isFocusing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TwinColors.SagePrimary.copy(alpha = auraPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.50f),
                    radius = minOf(w, h) * 0.48f
                ),
                radius = minOf(w, h) * 0.48f,
                center = Offset(cx, h * 0.50f)
            )
        } else if (partnerFocusing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TwinColors.CoralPartner.copy(alpha = auraPulse),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.50f),
                    radius = minOf(w, h) * 0.48f
                ),
                radius = minOf(w, h) * 0.48f,
                center = Offset(cx, h * 0.50f)
            )
        }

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

        // Organic canopy sway around soil pivot
        rotate(degrees = swayDegrees, pivot = Offset(cx, h * 0.80f)) {
            when (treeLevel.coerceIn(1, 6)) {
                1 -> {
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
                    drawCircle(color = TwinColors.CoralPartner, radius = w * 0.045f, center = Offset(cx - w * 0.16f, h * 0.34f))
                    drawCircle(color = TwinColors.CoralPartner, radius = w * 0.045f, center = Offset(cx + w * 0.14f, h * 0.38f))
                    drawCircle(color = TwinColors.CoralPartner, radius = w * 0.05f, center = Offset(cx + w * 0.02f, h * 0.22f))
                }
                5 -> {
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
                    drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.058f, center = Offset(cx - w * 0.10f, h * 0.20f))
                    drawCircle(color = TwinColors.CoralPartner.copy(alpha = sparkAlpha), radius = w * 0.055f, center = Offset(cx + w * 0.10f, h * 0.20f))
                    drawCircle(color = TwinColors.AmberStarlight.copy(alpha = sparkAlpha), radius = w * 0.04f, center = Offset(cx, h * 0.36f))
                }
            }
        }

        // Luminous annual ring halos for Lv.7+ infinite growth
        if (treeLevel >= 7) {
            val ringCount = (treeLevel - 6).coerceAtMost(4)
            val baseRadius = minOf(w, h) * 0.39f
            for (r in 0 until ringCount) {
                val radius = baseRadius + r * (minOf(w, h) * 0.025f)
                val ringAlpha = (0.38f - r * 0.07f).coerceAtLeast(0.14f) * sparkAlpha
                drawCircle(
                    color = TwinColors.AmberStarlight.copy(alpha = ringAlpha),
                    radius = radius,
                    center = Offset(cx, h * 0.45f),
                    style = Stroke(width = w * 0.016f)
                )
            }
        }

        // Radiating starlight particles on level-up
        val bp = burstProgress.value
        if (bp > 0f) {
            val pAlpha = (1f - bp).coerceIn(0f, 1f)
            val count = 8
            for (i in 0 until count) {
                val angle = (2.0 * PI * i) / count
                val dist = minOf(w, h) * (0.16f + 0.32f * bp)
                val px = cx + (cos(angle) * dist).toFloat()
                val py = h * 0.44f + (sin(angle) * dist).toFloat()
                val pColor = if (i % 2 == 0) TwinColors.AmberStarlight else TwinColors.CoralPartner
                drawCircle(
                    color = pColor.copy(alpha = pAlpha),
                    radius = w * (0.038f * (1f - bp * 0.4f)),
                    center = Offset(px, py)
                )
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
    diameter: Dp = 224.dp,
    pulseTrigger: Int = 0,
    accentColorOverride: Color? = null,
    glowColorOverride: Color? = null
) {
    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
    val fontScale = LocalConfiguration.current.fontScale
    val clockFontSize = when {
        clockText.length > 5 && fontScale >= 1.25f -> 26.sp
        clockText.length > 5 -> 30.sp
        fontScale >= 1.25f -> 33.sp
        else -> 38.sp
    }

    val ringPulseScale = remember { Animatable(1f) }
    LaunchedEffect(pulseTrigger, animatorsEnabled) {
        if (pulseTrigger > 0 && animatorsEnabled) {
            ringPulseScale.snapTo(0.96f)
            ringPulseScale.animateTo(
                targetValue = 1.02f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
            )
            ringPulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            ringPulseScale.snapTo(1f)
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            accentColorOverride != null -> accentColorOverride
            isRunning -> TwinColors.SagePrimary
            isPaused -> TwinColors.AmberStarlight
            else -> TwinColors.SagePrimary.copy(alpha = 0.45f)
        },
        label = "ringColor"
    )
    val infinite = rememberInfiniteTransition(label = "breathingGlow")
    val glowAlpha = if (animatorsEnabled) {
        val animated by infinite.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glowAlpha"
        )
        animated
    } else {
        0.15f
    }

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = ringPulseScale.value
                scaleY = ringPulseScale.value
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            if (isRunning) {
                val baseGlow = glowColorOverride ?: TwinColors.SageContainer
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseGlow.copy(alpha = glowAlpha * 2.5f),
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
                    fontSize = clockFontSize,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    letterSpacing = 0.5.sp
                ),
                color = TwinColors.InkPrimary,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(6.dp))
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
    modifier: Modifier = Modifier,
    selectedDayIndex: Int? = null,
    onSelectDay: ((Int?) -> Unit)? = null
) {
    val haptics = rememberTwinHaptics()
    val visibleDays = days.takeLast(7)
    val maxMinutes = max(
        30,
        visibleDays.maxOfOrNull { max(it.myMinutes, it.partnerMinutes) } ?: 30
    )
    var internalSelected by rememberSaveable { mutableStateOf<Int?>(null) }
    val activeDayIndex = if (onSelectDay != null) selectedDayIndex else internalSelected
    val clampedIndex = activeDayIndex?.takeIf { it in visibleDays.indices }

    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
    val myTotalMinutes = visibleDays.sumOf { it.myMinutes }
    val partnerTotalMinutes = visibleDays.sumOf { it.partnerMinutes }

    val animatedMyFractions = List(7) { idx ->
        val day = visibleDays.getOrNull(idx)
        val target = if (day != null && day.myMinutes > 0) (day.myMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f) else 0f
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = if (animatorsEnabled) tween(durationMillis = 420 + idx * 35, easing = FastOutSlowInEasing) else tween(0),
            label = "myBar_$idx"
        )
        animated
    }
    val animatedPartnerFractions = List(7) { idx ->
        val day = visibleDays.getOrNull(idx)
        val target = if (day != null && day.partnerMinutes > 0) (day.partnerMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f) else 0f
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = if (animatorsEnabled) tween(durationMillis = 420 + idx * 35, easing = FastOutSlowInEasing) else tween(0),
            label = "partnerBar_$idx"
        )
        animated
    }

    fun selectDay(idx: Int) {
        haptics.perform(TwinHapticEvent.TAP_LIGHT)
        val next = if (clampedIndex == idx) null else idx
        if (onSelectDay != null) {
            onSelectDay(next)
        } else {
            internalSelected = next
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (partnerName == null) "近 7 日专注趋势" else "近 7 日双人专注对比",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(end = 10.dp)
            )
            if (visibleDays.any { it.myMinutes > 0 || it.partnerMinutes > 0 }) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LegendChip(color = TwinColors.SagePrimary, label = myName.ifBlank { "我" })
                    if (!partnerName.isNullOrBlank()) {
                        LegendChip(color = TwinColors.CoralPartner, label = partnerName)
                    }
                }
            }
        }

        if (visibleDays.any { it.myMinutes > 0 || it.partnerMinutes > 0 }) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TwinColors.SageContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = buildString {
                            append("近 7 天我 ${myTotalMinutes}m")
                            if (partnerName != null) {
                                append(" · Ta ${partnerTotalMinutes}m")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TwinColors.SagePrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                val inspectedDay = clampedIndex?.let { visibleDays.getOrNull(it) }
                if (inspectedDay != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.AmberContainer
                    ) {
                        Text(
                            text = buildString {
                                val shortDate = if (inspectedDay.date.length >= 10) inspectedDay.date.substring(5) else inspectedDay.date
                                append("$shortDate：我 ${inspectedDay.myMinutes}m")
                                if (partnerName != null) {
                                    append(" · Ta ${inspectedDay.partnerMinutes}m")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = TwinColors.AmberStarlight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (visibleDays.none { it.myMinutes > 0 || it.partnerMinutes > 0 }) {
            Text(
                text = "还没有近 7 天专注记录，开启第一轮番茄钟吧",
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary
            )
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .pointerInput(visibleDays.size) {
                        detectTapGestures { offset ->
                            val count = visibleDays.size.coerceAtLeast(1)
                            val slotW = size.width.toFloat() / count
                            val idx = (offset.x / slotW).toInt().coerceIn(0, count - 1)
                            selectDay(idx)
                        }
                    }
            ) {
                val count = visibleDays.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.24f).coerceIn(8.dp.toPx(), 16.dp.toPx())
                val gap = 4.dp.toPx()
                val chartHeight = size.height - 6.dp.toPx()

                drawLine(
                    color = TwinColors.BorderSubtle,
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 1.dp.toPx()
                )

                val zeroH = 3.dp.toPx()
                visibleDays.forEachIndexed { idx, day ->
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val isSelected = clampedIndex == idx
                    if (isSelected) {
                        drawRoundRect(
                            color = TwinColors.SageContainer.copy(alpha = 0.45f),
                            topLeft = Offset(slotWidth * idx + 2.dp.toPx(), 0f),
                            size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), chartHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    val myFrac = animatedMyFractions.getOrElse(idx) { 0f }
                    val partnerFrac = animatedPartnerFractions.getOrElse(idx) { 0f }
                    val myH = if (day.myMinutes > 0) max(6.dp.toPx(), myFrac * (chartHeight - 4.dp.toPx())) else 0f
                    val partnerH = if (day.partnerMinutes > 0) max(6.dp.toPx(), partnerFrac * (chartHeight - 4.dp.toPx())) else 0f

                    val myX = if (partnerName != null) centerX - barWidth - gap / 2f else centerX - barWidth / 2f
                    drawRoundRect(
                        color = if (myH > 0f) TwinColors.SagePrimary else TwinColors.BorderSubtle,
                        topLeft = Offset(myX, chartHeight - max(zeroH, myH)),
                        size = Size(barWidth, max(zeroH, myH)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )

                    if (partnerName != null) {
                        val partnerX = centerX + gap / 2f
                        drawRoundRect(
                            color = if (partnerH > 0f) TwinColors.CoralPartner else TwinColors.BorderSubtle,
                            topLeft = Offset(partnerX, chartHeight - max(zeroH, partnerH)),
                            size = Size(barWidth, max(zeroH, partnerH)),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                visibleDays.forEachIndexed { idx, day ->
                    val shortDate = if (day.date.length >= 10) day.date.substring(5) else day.date
                    val selected = clampedIndex == idx
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) TwinColors.SageContainer else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectDay(idx) }
                    ) {
                        Text(
                            text = shortDate,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) TwinColors.SagePrimary else TwinColors.InkSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
            var showDetails by rememberSaveable { mutableStateOf(false) }
            TextButton(
                onClick = {
                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    showDetails = !showDetails
                },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(if (showDetails) "收起每日时长" else "查看每日时长", color = TwinColors.SagePrimary)
            }
            AnimatedVisibility(showDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    visibleDays.forEach { day ->
                        Text(
                            "${day.date}  我 ${day.myMinutes} 分钟" +
                                if (partnerName != null) " · Ta ${day.partnerMinutes} 分钟" else "",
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

/* ------------------------------------------------------------------------------------------
 * 设置页与检查更新弹窗保留的辅助原语（自动适配 1.0 暖纸松绿配色）
 * ---------------------------------------------------------------------------------------- */

enum class TwinTone(val accent: Color, val container: Color) {
    Neutral(TwinColors.InkSecondary, TwinColors.SurfaceMuted),
    Sage(TwinColors.SagePrimary, TwinColors.SageContainer),
    Partner(TwinColors.CoralPartner, TwinColors.CoralContainer),
    Starlight(TwinColors.AmberStarlight, TwinColors.AmberContainer),
    Error(TwinColors.ErrorRed, TwinColors.ErrorContainer)
}

@Composable
fun TwinListGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    TwinCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = TwinSpace.card, vertical = TwinSpace.xxs),
        content = content
    )
}

@Composable
fun TwinListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = TwinColors.InkSecondary,
    leading: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = TwinColors.InkPrimary,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled, onClick = onClick)
                } else Modifier
            )
            .padding(vertical = TwinSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(TwinSpace.md))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(TwinSpace.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) titleColor else TwinColors.InkDisabled
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkSecondary
                )
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(TwinSpace.sm))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkSecondary,
                maxLines = 1
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(TwinSpace.sm))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(TwinSpace.xxs))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = TwinColors.InkTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun TwinDivider(
    modifier: Modifier = Modifier,
    color: Color = TwinColors.BorderSubtle
) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = color)
}

@Composable
fun TwinOverline(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TwinColors.InkSecondary
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun TwinTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = TwinColors.SagePrimary,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 40.dp),
        shape = TwinShapes.pill,
        colors = ButtonDefaults.textButtonColors(
            contentColor = color,
            disabledContentColor = TwinColors.InkDisabled
        ),
        contentPadding = PaddingValues(horizontal = TwinSpace.sm, vertical = TwinSpace.xs)
    ) {
        if (leadingIcon != null) {
            Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun TwinChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    selectedContainer: Color = TwinColors.SagePrimary,
    selectedContent: Color = Color.White,
    horizontalPadding: Dp = 14.dp
) {
    val container by animateColorAsState(
        if (selected) selectedContainer else TwinColors.SurfaceMuted,
        TwinMotion.standard(), label = "chipContainer"
    )
    val content by animateColorAsState(
        when {
            !enabled -> TwinColors.InkDisabled
            selected -> selectedContent
            else -> TwinColors.InkPrimary
        },
        TwinMotion.standard(), label = "chipContent"
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 36.dp)
            .semantics { this.selected = selected },
        shape = TwinShapes.pill,
        color = container,
        contentColor = content,
        border = if (selected) null else BorderStroke(1.dp, TwinColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun TwinTag(
    text: String,
    modifier: Modifier = Modifier,
    tone: TwinTone = TwinTone.Neutral
) {
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tone.container)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        color = tone.accent,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
fun TwinAvatar(
    emoji: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = TwinColors.SurfaceMuted,
    ringColor: Color? = null
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .size(size)
            .then(if (ringColor != null) Modifier.border(1.5.dp, ringColor, CircleShape) else Modifier)
            .padding(if (ringColor != null) 3.dp else 0.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = emoji.ifBlank { "🦊" },
            fontSize = with(density) { (size * 0.46f).toSp() },
            maxLines = 1
        )
    }
}

@Composable
fun TwinTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        textStyle = textStyle,
        label = label?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        placeholder = placeholder?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = TwinShapes.control,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TwinColors.SagePrimary,
            unfocusedBorderColor = TwinColors.BorderSubtle,
            focusedLabelColor = TwinColors.SagePrimary,
            cursorColor = TwinColors.SagePrimary
        )
    )
}

@Composable
fun TwinAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    text: String? = null,
    dismissLabel: String? = "取消",
    onDismiss: () -> Unit = onDismissRequest,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = TwinColors.BgCanvas,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge, color = TwinColors.InkPrimary) },
        text = if (text != null || content != null) {
            {
                Column {
                    if (text != null) {
                        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TwinColors.InkSecondary)
                    }
                    if (content != null) {
                        if (text != null) Spacer(Modifier.height(TwinSpace.sm))
                        content()
                    }
                }
            }
        } else null,
        confirmButton = {
            TwinTextButton(
                text = confirmLabel,
                onClick = onConfirm,
                enabled = confirmEnabled,
                color = if (destructive) TwinColors.ErrorRed else TwinColors.SagePrimary
            )
        },
        dismissButton = dismissLabel?.let {
            { TwinTextButton(text = it, onClick = onDismiss, color = TwinColors.InkSecondary) }
        }
    )
}

@Composable
fun TwinBanner(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    tone: TwinTone = TwinTone.Neutral,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = tone.container
    ) {
        Row(
            modifier = Modifier.padding(start = TwinSpace.md, end = TwinSpace.xs, top = TwinSpace.sm, bottom = TwinSpace.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tone.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(TwinSpace.sm))
            }
            Column(modifier = Modifier.weight(1f).padding(end = TwinSpace.xs)) {
                if (!title.isNullOrBlank()) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = tone.accent)
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tone == TwinTone.Error) tone.accent else TwinColors.InkSecondary
                )
            }
            if (actionLabel != null && onAction != null) {
                TwinTextButton(text = actionLabel, onClick = onAction, color = tone.accent)
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 时间格式化工具
 * ---------------------------------------------------------------------------------------- */

private val shanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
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
        when (zoned.toLocalDate()) {
            today -> zoned.format(timeFormatter)
            today.minusDays(1) -> "昨天 ${zoned.format(timeFormatter)}"
            else -> zoned.format(monthDayClockFormatter)
        }
    }.getOrDefault("")
}

fun formatRemainingInvite(expiresAt: Double): String {
    val nowSec = System.currentTimeMillis() / 1000.0
    val left = (expiresAt - nowSec).toLong().coerceAtLeast(0L)
    val hours = left / 3600
    val minutes = (left % 3600) / 60
    return if (hours > 0) "有效期剩余 ${hours}小时${minutes}分" else "有效期剩余 ${minutes}分钟"
}
