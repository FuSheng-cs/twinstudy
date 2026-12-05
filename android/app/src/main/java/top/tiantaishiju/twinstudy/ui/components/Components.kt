package top.tiantaishiju.twinstudy.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.tiantaishiju.twinstudy.data.FocusHistoryDay
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/* ------------------------------------------------------------------------------------------
 * 语气：所有需要「带一点颜色」的组件都从这里取，避免页面里随手调色。
 * ---------------------------------------------------------------------------------------- */

enum class TwinTone(val accent: Color, val container: Color) {
    Neutral(TwinColors.InkSecondary, TwinColors.SurfaceMuted),
    Sage(TwinColors.SagePrimary, TwinColors.SageContainer),
    Partner(TwinColors.CoralPartner, TwinColors.CoralContainer),
    Starlight(TwinColors.AmberStarlight, TwinColors.AmberContainer),
    Error(TwinColors.ErrorRed, TwinColors.ErrorContainer)
}

/** 按压时轻微收缩，给触感但不喧哗。 */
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

/* ------------------------------------------------------------------------------------------
 * 容器
 * ---------------------------------------------------------------------------------------- */

@Composable
fun TwinCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TwinColors.SurfaceCard,
    borderColor: Color = TwinColors.BorderSubtle,
    contentPadding: PaddingValues = PaddingValues(TwinSpace.card),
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
            shape = TwinShapes.card,
            color = containerColor,
            border = border,
            interactionSource = interaction
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = TwinShapes.card,
            color = containerColor,
            border = border
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

/** 列表分组：卡片内多行，行之间用细线分隔。 */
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
                    color = TwinColors.InkTertiary
                )
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(TwinSpace.sm))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkTertiary,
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

/* ------------------------------------------------------------------------------------------
 * 标题与分组
 * ---------------------------------------------------------------------------------------- */

@Composable
fun TwinTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    overline: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TwinColors.BgCanvas)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .padding(start = TwinSpace.page, end = TwinSpace.xs, top = TwinSpace.lg, bottom = TwinSpace.sm),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!overline.isNullOrBlank()) {
                TwinOverline(text = overline)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(TwinSpace.xs))
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}

/** 题眉：小字号、加字距，用于日期、分组名等辅助信息。 */
@Composable
fun TwinOverline(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TwinColors.InkTertiary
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
fun TwinSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!caption.isNullOrBlank()) {
                Spacer(Modifier.width(TwinSpace.xs))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkTertiary,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TwinTextButton(text = actionLabel, onClick = onAction, leadingIcon = actionIcon)
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 按钮
 * ---------------------------------------------------------------------------------------- */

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
            .heightIn(min = 52.dp)
            .twinPressScale(interaction),
        shape = TwinShapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
            disabledContainerColor = if (loading) containerColor.copy(alpha = 0.7f) else TwinColors.SurfaceSunken,
            disabledContentColor = if (loading) Color.White else TwinColors.InkTertiary
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = TwinSpace.lg, vertical = TwinSpace.sm),
        interactionSource = interaction
    ) {
        ButtonContent(text = text, leadingIcon = leadingIcon, loading = loading, loadingColor = Color.White)
    }
}

/** 次要按钮：默认是安静的纸色底；传入 [borderColor] 时改为描边样式。 */
@Composable
fun TwinSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = Color.Unspecified,
    contentColor: Color = TwinColors.InkPrimary,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    if (borderColor == Color.Unspecified) {
        Button(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = modifier
                .heightIn(min = 52.dp)
                .twinPressScale(interaction),
            shape = TwinShapes.control,
            colors = ButtonDefaults.buttonColors(
                containerColor = TwinColors.SurfaceMuted,
                contentColor = contentColor,
                disabledContainerColor = TwinColors.SurfaceMuted.copy(alpha = 0.6f),
                disabledContentColor = TwinColors.InkDisabled
            ),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            contentPadding = PaddingValues(horizontal = TwinSpace.lg, vertical = TwinSpace.sm),
            interactionSource = interaction
        ) {
            ButtonContent(text = text, leadingIcon = leadingIcon, loading = loading, loadingColor = contentColor)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = modifier
                .heightIn(min = 52.dp)
                .twinPressScale(interaction),
            shape = TwinShapes.control,
            border = BorderStroke(1.dp, if (enabled) borderColor else TwinColors.BorderSubtle),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = contentColor,
                disabledContentColor = TwinColors.InkDisabled
            ),
            contentPadding = PaddingValues(horizontal = TwinSpace.lg, vertical = TwinSpace.sm),
            interactionSource = interaction
        ) {
            ButtonContent(text = text, leadingIcon = leadingIcon, loading = loading, loadingColor = contentColor)
        }
    }
}

@Composable
private fun RowScope.ButtonContent(
    text: String,
    leadingIcon: ImageVector?,
    loading: Boolean,
    loadingColor: Color
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = loadingColor,
            strokeWidth = 1.8.dp
        )
        Spacer(Modifier.width(TwinSpace.xs))
    } else if (leadingIcon != null) {
        Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(TwinSpace.xs))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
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
fun TwinIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TwinColors.InkSecondary,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(44.dp),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tint,
            disabledContentColor = TwinColors.InkDisabled
        )
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

/* ------------------------------------------------------------------------------------------
 * 选择
 * ---------------------------------------------------------------------------------------- */

/** 胶囊选择：选中为墨色实底，未选为细线。适合可换行的多个选项。 */
@Composable
fun TwinChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    selectedContainer: Color = TwinColors.InkPrimary,
    selectedContent: Color = Color.White,
    horizontalPadding: Dp = 14.dp
) {
    val container by animateColorAsState(
        if (selected) selectedContainer else Color.Transparent,
        TwinMotion.standard(), label = "chipContainer"
    )
    val content by animateColorAsState(
        when {
            !enabled -> TwinColors.InkDisabled
            selected -> selectedContent
            else -> TwinColors.InkSecondary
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
        border = if (selected) null else BorderStroke(1.dp, TwinColors.BorderStrong.copy(alpha = if (enabled) 1f else 0.5f))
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
            Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}

/** 分段控件：同一维度的 2–4 个互斥选项，滑块平移切换。 */
@Composable
fun TwinSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(TwinShapes.pill)
            .background(TwinColors.SurfaceSunken)
            .padding(3.dp)
    ) {
        val segment = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segment * selectedIndex.coerceIn(0, options.lastIndex),
            animationSpec = TwinMotion.standard(),
            label = "segmentThumb"
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segment)
                .fillMaxHeight()
                .shadow(1.dp, TwinShapes.pill, clip = false, ambientColor = TwinColors.InkPrimary.copy(alpha = 0.08f), spotColor = TwinColors.InkPrimary.copy(alpha = 0.08f))
                .clip(TwinShapes.pill)
                .background(TwinColors.SurfaceCard)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val color by animateColorAsState(
                    if (isSelected) TwinColors.InkPrimary else TwinColors.InkTertiary,
                    TwinMotion.standard(), label = "segmentText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(TwinShapes.pill)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 信息单元
 * ---------------------------------------------------------------------------------------- */

@Composable
fun TwinTag(
    text: String,
    modifier: Modifier = Modifier,
    tone: TwinTone = TwinTone.Neutral
) {
    Text(
        text = text,
        modifier = modifier
            .clip(TwinShapes.pill)
            .background(tone.container)
            .padding(horizontal = 8.dp, vertical = 2.dp),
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
            text = emoji.ifBlank { "🙂" },
            fontSize = with(density) { (size * 0.46f).toSp() },
            maxLines = 1
        )
    }
}

@Composable
fun TwinStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TwinColors.InkPrimary,
    valueStyle: TextStyle = MaterialTheme.typography.titleLarge,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start
) {
    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = value,
            style = valueStyle.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TwinColors.InkTertiary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun TwinProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = TwinColors.SagePrimary,
    trackColor: Color = TwinColors.SurfaceSunken,
    height: Dp = 4.dp
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = TwinMotion.standard(TwinMotion.LONG),
        label = "progressBar"
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        if (animated > 0f) {
            drawRoundRect(
                color = color,
                size = Size(max(size.height, size.width * animated), size.height),
                cornerRadius = radius
            )
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 输入
 * ---------------------------------------------------------------------------------------- */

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
            focusedTextColor = TwinColors.InkPrimary,
            unfocusedTextColor = TwinColors.InkPrimary,
            disabledTextColor = TwinColors.InkTertiary,
            focusedContainerColor = TwinColors.SurfaceCard,
            unfocusedContainerColor = TwinColors.SurfaceCard,
            disabledContainerColor = TwinColors.SurfaceMuted,
            errorContainerColor = TwinColors.SurfaceCard,
            cursorColor = TwinColors.SagePrimary,
            focusedBorderColor = TwinColors.SagePrimary,
            unfocusedBorderColor = TwinColors.BorderSubtle,
            disabledBorderColor = TwinColors.BorderSubtle,
            errorBorderColor = TwinColors.ErrorRed,
            focusedLabelColor = TwinColors.SagePrimary,
            unfocusedLabelColor = TwinColors.InkTertiary,
            disabledLabelColor = TwinColors.InkDisabled,
            errorLabelColor = TwinColors.ErrorRed,
            focusedPlaceholderColor = TwinColors.InkTertiary,
            unfocusedPlaceholderColor = TwinColors.InkTertiary,
            focusedSupportingTextColor = TwinColors.InkTertiary,
            unfocusedSupportingTextColor = TwinColors.InkTertiary,
            errorSupportingTextColor = TwinColors.ErrorRed,
            focusedLeadingIconColor = TwinColors.InkSecondary,
            unfocusedLeadingIconColor = TwinColors.InkTertiary,
            focusedTrailingIconColor = TwinColors.InkSecondary,
            unfocusedTrailingIconColor = TwinColors.InkTertiary
        )
    )
}

/* ------------------------------------------------------------------------------------------
 * 面板与对话框
 * ---------------------------------------------------------------------------------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TwinBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = TwinShapes.sheet,
        containerColor = TwinColors.BgCanvas,
        contentColor = TwinColors.InkPrimary,
        tonalElevation = 0.dp,
        scrimColor = TwinColors.InkPrimary.copy(alpha = 0.32f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = TwinSpace.sm, bottom = TwinSpace.xs)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(TwinShapes.pill)
                    .background(TwinColors.BorderStrong)
            )
        },
        content = content
    )
}

@Composable
fun TwinSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.headlineMedium, color = TwinColors.InkPrimary)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TwinColors.InkSecondary)
        }
    }
}

/** 统一的确认对话框：标题陈述后果，按钮用动词。 */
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
        containerColor = TwinColors.SurfaceCard,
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

/* ------------------------------------------------------------------------------------------
 * 反馈
 * ---------------------------------------------------------------------------------------- */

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

@Composable
fun TwinErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    TwinBanner(
        message = message,
        modifier = modifier,
        tone = TwinTone.Error,
        icon = Icons.Rounded.WarningAmber,
        actionLabel = if (onRetry != null) "重试" else null,
        onAction = onRetry
    )
}

@Composable
fun TwinLoadingCard(
    message: String = "正在同步你们的学习进度…",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = TwinSpace.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = TwinColors.InkTertiary,
            strokeWidth = 1.6.dp
        )
        Spacer(Modifier.width(TwinSpace.sm))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = TwinColors.InkTertiary)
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
        contentPadding = PaddingValues(horizontal = TwinSpace.xl, vertical = TwinSpace.xxl)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (emoji.isNotBlank()) {
                TwinAvatar(emoji = emoji, size = 48.dp)
                Spacer(Modifier.height(TwinSpace.md))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TwinColors.InkPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(TwinSpace.lg))
                TwinSecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    contentColor = TwinColors.SagePrimary
                )
            }
        }
    }
}

/** 缓慢呼吸的状态点，表示「正在进行」。 */
@Composable
fun PulsingDot(
    color: Color = TwinColors.SagePrimary,
    size: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = TwinMotion.EaseStandard),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(color)
    )
}

/* ------------------------------------------------------------------------------------------
 * 插画与图表
 * ---------------------------------------------------------------------------------------- */

/**
 * 能量树：同一色系的深浅松绿叠出树冠，陶土色花、赭金色星光只在高等级点缀。
 */
@Composable
fun EnergyTreeCanvas(
    treeLevel: Int,
    modifier: Modifier = Modifier
) {
    val sparkAlpha by animateFloatAsState(
        if (treeLevel >= 5) 1f else 0.8f,
        animationSpec = TwinMotion.standard(), label = "growthSpark"
    )
    val deep = TwinColors.SagePrimary
    val mid = Color(0xFF5E8577)
    val light = Color(0xFF9DB7AC)
    val wood = Color(0xFF6F5D4E)
    val woodLight = Color(0xFF8C7663)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val groundY = h * 0.80f

        drawCircle(
            color = TwinColors.SageContainer,
            radius = minOf(w, h) * 0.48f,
            center = Offset(cx, h / 2f)
        )
        drawLine(
            color = TwinColors.BorderStrong,
            start = Offset(cx - w * 0.24f, groundY),
            end = Offset(cx + w * 0.24f, groundY),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        fun trunk(top: Float, width: Float, color: Color = wood, dx: Float = 0f, topDx: Float = 0f) {
            drawLine(
                color = color,
                start = Offset(cx + dx, groundY),
                end = Offset(cx + topDx, top),
                strokeWidth = width,
                cap = StrokeCap.Round
            )
        }

        when (treeLevel.coerceIn(1, 6)) {
            1 -> {
                trunk(h * 0.58f, w * 0.035f, deep)
                drawOval(mid, topLeft = Offset(cx - w * 0.19f, h * 0.50f), size = Size(w * 0.18f, h * 0.09f))
                drawOval(deep, topLeft = Offset(cx + w * 0.01f, h * 0.47f), size = Size(w * 0.18f, h * 0.09f))
            }
            2 -> {
                trunk(h * 0.44f, w * 0.04f, deep)
                drawCircle(light, radius = w * 0.11f, center = Offset(cx - w * 0.11f, h * 0.50f))
                drawCircle(mid, radius = w * 0.12f, center = Offset(cx + w * 0.10f, h * 0.47f))
                drawCircle(deep, radius = w * 0.10f, center = Offset(cx, h * 0.36f))
            }
            3 -> {
                trunk(h * 0.48f, w * 0.05f)
                drawCircle(light, radius = w * 0.16f, center = Offset(cx - w * 0.13f, h * 0.45f))
                drawCircle(mid, radius = w * 0.16f, center = Offset(cx + w * 0.13f, h * 0.43f))
                drawCircle(deep, radius = w * 0.17f, center = Offset(cx, h * 0.31f))
            }
            4 -> {
                trunk(h * 0.46f, w * 0.055f)
                drawCircle(light, radius = w * 0.18f, center = Offset(cx - w * 0.15f, h * 0.44f))
                drawCircle(mid, radius = w * 0.18f, center = Offset(cx + w * 0.15f, h * 0.43f))
                drawCircle(deep, radius = w * 0.20f, center = Offset(cx, h * 0.29f))
                drawCircle(TwinColors.CoralPartner, radius = w * 0.028f, center = Offset(cx - w * 0.17f, h * 0.38f))
                drawCircle(TwinColors.CoralPartner, radius = w * 0.028f, center = Offset(cx + w * 0.16f, h * 0.40f))
                drawCircle(TwinColors.CoralPartner, radius = w * 0.03f, center = Offset(cx + w * 0.03f, h * 0.22f))
            }
            5 -> {
                trunk(h * 0.44f, w * 0.06f)
                drawCircle(light, radius = w * 0.20f, center = Offset(cx - w * 0.16f, h * 0.43f))
                drawCircle(mid, radius = w * 0.20f, center = Offset(cx + w * 0.16f, h * 0.43f))
                drawCircle(deep, radius = w * 0.22f, center = Offset(cx, h * 0.28f))
                drawCircle(TwinColors.CoralPartner, radius = w * 0.026f, center = Offset(cx - w * 0.18f, h * 0.37f))
                drawCircle(TwinColors.CoralPartner, radius = w * 0.026f, center = Offset(cx + w * 0.18f, h * 0.38f))
                drawStar(TwinColors.AmberStarlight.copy(alpha = sparkAlpha), Offset(cx, h * 0.20f), w * 0.045f)
                drawStar(TwinColors.AmberStarlight.copy(alpha = sparkAlpha), Offset(cx - w * 0.10f, h * 0.47f), w * 0.032f)
                drawStar(TwinColors.AmberStarlight.copy(alpha = sparkAlpha), Offset(cx + w * 0.11f, h * 0.48f), w * 0.032f)
            }
            else -> {
                trunk(h * 0.42f, w * 0.045f, wood, dx = -w * 0.04f, topDx = -w * 0.015f)
                trunk(h * 0.44f, w * 0.04f, woodLight, dx = w * 0.04f, topDx = w * 0.015f)
                drawCircle(light, radius = w * 0.21f, center = Offset(cx - w * 0.17f, h * 0.41f))
                drawCircle(mid, radius = w * 0.21f, center = Offset(cx + w * 0.17f, h * 0.41f))
                drawCircle(deep, radius = w * 0.23f, center = Offset(cx, h * 0.27f))
                drawStar(TwinColors.AmberStarlight.copy(alpha = sparkAlpha), Offset(cx - w * 0.09f, h * 0.20f), w * 0.048f)
                drawStar(TwinColors.CoralPartner.copy(alpha = sparkAlpha), Offset(cx + w * 0.09f, h * 0.20f), w * 0.044f)
                drawStar(TwinColors.AmberStarlight.copy(alpha = sparkAlpha), Offset(cx, h * 0.38f), w * 0.032f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStar(color: Color, center: Offset, radius: Float) {
    val path = androidx.compose.ui.graphics.Path()
    for (i in 0 until 8) {
        val r = if (i % 2 == 0) radius else radius * 0.38f
        val angle = Math.toRadians((i * 45.0) - 90.0)
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

/**
 * 专注圆环：细轨道 + 进度弧 + 端点，数字用细体等宽。
 */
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
        animationSpec = TwinMotion.standard(TwinMotion.LONG),
        label = "ringProgress"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            isPaused -> TwinColors.AmberStarlight
            isRunning -> TwinColors.SagePrimary
            else -> TwinColors.SagePrimary.copy(alpha = 0.55f)
        },
        animationSpec = TwinMotion.standard(),
        label = "ringColor"
    )
    val isCompact = diameter < 200.dp
    val density = LocalDensity.current
    val clockSize = when {
        clockText.length > 5 -> if (isCompact) 34.dp else 42.dp
        else -> if (isCompact) 42.dp else 52.dp
    }

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = (if (isCompact) 4.dp else 5.dp).toPx()
            val knob = strokePx * 1.3f
            val inset = knob + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val radius = arcSize.width / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                color = TwinColors.BorderSubtle,
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            // 60 个分钟刻度只在轨道内侧轻轻出现，给时间一个秩序的骨架。
            val tickOuter = radius - strokePx - 4.dp.toPx()
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val len = if (major) 6.dp.toPx() else 3.dp.toPx()
                val angle = Math.toRadians(i * 6.0 - 90.0)
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                drawLine(
                    color = if (major) TwinColors.BorderStrong else TwinColors.BorderSubtle,
                    start = Offset(center.x + c * tickOuter, center.y + s * tickOuter),
                    end = Offset(center.x + c * (tickOuter - len), center.y + s * (tickOuter - len)),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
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
                val headAngle = Math.toRadians(-90.0 + 360.0 * animatedProgress)
                val head = Offset(
                    center.x + radius * cos(headAngle).toFloat(),
                    center.y + radius * sin(headAngle).toFloat()
                )
                drawCircle(color = ringColor, radius = knob, center = head)
                drawCircle(color = TwinColors.SurfaceCard, radius = knob * 0.42f, center = head)
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = with(density) { clockSize.toSp() },
                    lineHeight = with(density) { (clockSize * 1.1f).toSp() }
                ),
                color = TwinColors.InkPrimary,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(TwinSpace.xxs))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.labelMedium,
                color = TwinColors.InkTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private val weekdayGlyphs = arrayOf("一", "二", "三", "四", "五", "六", "日")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SevenDayComparisonChart(
    days: List<FocusHistoryDay>,
    myName: String,
    partnerName: String?,
    modifier: Modifier = Modifier
) {
    val visibleDays = days.takeLast(7)
    val maxMinutes = max(30, visibleDays.maxOfOrNull { max(it.myMinutes, it.partnerMinutes) } ?: 30)
    val hasData = visibleDays.any { it.myMinutes > 0 || it.partnerMinutes > 0 }
    val today = LocalDate.now(shanghaiZone)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "近 7 日",
                style = MaterialTheme.typography.titleMedium,
                color = TwinColors.InkPrimary,
                modifier = Modifier.weight(1f)
            )
            if (hasData) {
                Text(
                    text = "最高 ${maxMinutes} 分钟",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkTertiary
                )
            }
        }
        Spacer(Modifier.height(TwinSpace.sm))
        if (!hasData) {
            Text(
                "完成第一次专注后，这里会显示近七天的节奏。",
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkSecondary
            )
            return@Column
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.lg),
            verticalArrangement = Arrangement.spacedBy(TwinSpace.xxs)
        ) {
            LegendTotal(
                color = TwinColors.SagePrimary,
                label = myName.ifBlank { "我" },
                minutes = visibleDays.sumOf { it.myMinutes }
            )
            if (partnerName != null) {
                LegendTotal(
                    color = TwinColors.CoralPartner,
                    label = partnerName,
                    minutes = visibleDays.sumOf { it.partnerMinutes }
                )
            }
        }
        Spacer(Modifier.height(TwinSpace.md))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
        ) {
            val count = visibleDays.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = 6.dp.toPx()
            val gap = 3.dp.toPx()
            val baselineY = size.height
            val usableHeight = baselineY - 4.dp.toPx()
            val dot = 3.dp.toPx()
            val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

            // 中线
            val midY = baselineY - usableHeight / 2f
            var x = 0f
            val dash = 3.dp.toPx()
            while (x < size.width) {
                drawLine(
                    color = TwinColors.BorderSubtle,
                    start = Offset(x, midY),
                    end = Offset((x + dash).coerceAtMost(size.width), midY),
                    strokeWidth = 1.dp.toPx()
                )
                x += dash * 2
            }

            visibleDays.forEachIndexed { idx, day ->
                val centerX = slotWidth * idx + slotWidth / 2f
                fun bar(minutes: Int, left: Float, color: Color) {
                    if (minutes <= 0) {
                        drawCircle(
                            color = TwinColors.BorderStrong,
                            radius = dot / 2f,
                            center = Offset(left + barWidth / 2f, baselineY - dot / 2f)
                        )
                    } else {
                        val h = max(barWidth, minutes.toFloat() / maxMinutes * usableHeight)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, baselineY - h),
                            size = Size(barWidth, h),
                            cornerRadius = radius
                        )
                    }
                }
                if (partnerName != null) {
                    bar(day.myMinutes, centerX - barWidth - gap / 2f, TwinColors.SagePrimary)
                    bar(day.partnerMinutes, centerX + gap / 2f, TwinColors.CoralPartner)
                } else {
                    bar(day.myMinutes, centerX - barWidth / 2f, TwinColors.SagePrimary)
                }
            }
        }
        Spacer(Modifier.height(TwinSpace.xs))
        Row(modifier = Modifier.fillMaxWidth()) {
            visibleDays.forEach { day ->
                val date = runCatching { LocalDate.parse(day.date.take(10)) }.getOrNull()
                val isToday = date == today
                val glyph = when {
                    date == null -> day.date.takeLast(5)
                    isToday -> "今"
                    else -> weekdayGlyphs[date.dayOfWeek.value - 1]
                }
                Text(
                    text = glyph,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isToday) TwinColors.InkPrimary else TwinColors.InkTertiary,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        var showDetails by rememberSaveable { mutableStateOf(false) }
        Spacer(Modifier.height(TwinSpace.xs))
        TwinTextButton(
            text = if (showDetails) "收起每日时长" else "查看每日时长",
            onClick = { showDetails = !showDetails },
            color = TwinColors.InkSecondary,
            modifier = Modifier.offset(x = (-12).dp)
        )
        AnimatedVisibility(
            visible = showDetails,
            enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
            exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)) {
                visibleDays.forEach { day ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            day.date.takeLast(5),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkTertiary,
                            modifier = Modifier.width(56.dp)
                        )
                        Text(
                            "我 ${day.myMinutes} 分钟",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (partnerName != null) {
                            Text(
                                "Ta ${day.partnerMinutes} 分钟",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.InkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendTotal(color: Color, label: String, minutes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TwinColors.InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 120.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "${minutes}m",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
            color = TwinColors.InkPrimary,
            maxLines = 1
        )
    }
}

/* ------------------------------------------------------------------------------------------
 * 时间格式
 * ---------------------------------------------------------------------------------------- */

private val shanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val monthDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
private val monthDayClockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
private val overlineDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M 月 d 日")

/** 页面题眉用的日期，例如「12 月 5 日 · 周六」。 */
fun formatOverlineDate(today: LocalDate = LocalDate.now(shanghaiZone)): String {
    return "${today.format(overlineDateFormatter)} · 周${weekdayGlyphs[today.dayOfWeek.value - 1]}"
}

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
