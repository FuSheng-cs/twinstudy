package top.tiantaishiju.twinstudy.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.TextButton
import top.tiantaishiju.twinstudy.island.CameraDock
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.IslandFormatter
import top.tiantaishiju.twinstudy.island.LiveIslandPayload
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

/**
 * Indicates whether the top status-bar & display-cutout safe inset has already
 * been consumed by the docked [InAppTwinIsland] above the current screen.
 */
val LocalTopSafeInsetConsumed = compositionLocalOf { false }

private val IslandObsidian = Color(0xFF18201E)
private val IslandObsidianBorder = Color(0x33FFFFFF)
private val IslandSageGlow = Color(0xFF54C5A3)
private val IslandCoralGlow = Color(0xFFF48469)
private val IslandAmberGlow = Color(0xFFF2B84B)

/**
 * Tactile, spring-animated Dynamic Island pill docked right beneath the physical
 * camera cutout (vivo X100 punch-hole / Honor 400 Pro pill cutout) whenever a focus
 * session or partner co-study is active while browsing other tabs.
 */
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
    cutoutPreset: CutoutPreset,
    modifier: Modifier = Modifier,
    previewPayload: LiveIslandPayload? = null,
    onStopPreview: () -> Unit = {}
) {
    val myLive = activeSession?.takeIf { it.isActive }
    val partnerLive = partnerActive?.takeIf { it.isActive }
    val effectivePayload: LiveIslandPayload? = when {
        myLive != null -> LiveIslandPayload(
            sessionId = myLive.id,
            subject = myLive.subject,
            mode = myLive.mode,
            plannedMinutes = myLive.plannedMinutes,
            status = myLive.status,
            liveElapsedSeconds = liveElapsedSeconds,
            partnerName = partnerName,
            partnerAvatar = partnerAvatar,
            partnerSubject = partnerLive?.subject,
            isPreview = false
        )
        previewPayload != null -> previewPayload
        else -> null
    }
    val shouldShow = effectivePayload != null || partnerLive != null

    var expanded by remember(myLive?.id, partnerLive?.id, previewPayload != null) { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val inset = WindowInsets.displayCutout.getTop(density)
    val dock = remember(LocalConfiguration.current, inset, cutoutPreset) {
        CameraDock.read(context, view, cutoutPreset)
    }

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn() + expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut() + shrinkVertically()
    ) {
        if (dock != null) {
            val clock = effectivePayload?.let { IslandFormatter.shortCriticalText(it) } ?: "陪学"
            val label = when {
                effectivePayload?.isPaused == true -> "暂停"
                effectivePayload?.isPreview == true -> "预览"
                effectivePayload?.isCoStudying == true -> "同频"
                myLive != null -> "专注"
                else -> "伙伴"
            }
            Column(modifier.fillMaxWidth().padding(top = with(density) { dock.top.toDp() }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.offset(x = with(density) { dock.xOffset.toDp() })
                    .width(with(density) { dock.width.toDp() }).heightIn(min = 48.dp)
                    .clickable(onClickLabel = "$label · ${if (expanded) "收起" else "展开"}专注胶囊") { expanded = !expanded },
                    contentAlignment = Alignment.TopCenter) {
                    Row(Modifier.fillMaxWidth().height(with(density) { dock.height.toDp() })
                        .background(Color.Black, RoundedCornerShape(100)),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(with(density) { dock.clockLane.toDp() }).padding(end = 2.dp),
                            contentAlignment = Alignment.CenterEnd) {
                            Text(clock, color = Color.White, maxLines = 1, softWrap = false,
                                fontSize = with(density) { 9.5.dp.toSp() }, fontFamily = FontFamily.Monospace)
                        }
                        Spacer(Modifier.width(with(density) { dock.gap.toDp() }))
                        Box(Modifier.width(with(density) { dock.dotLane.toDp() }), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(3.dp).background(when {
                                effectivePayload?.isPaused == true -> IslandAmberGlow
                                effectivePayload?.isCoStudying == true -> IslandCoralGlow
                                else -> IslandSageGlow
                            }, CircleShape))
                        }
                    }
                }
                AnimatedVisibility(expanded) {
                    Surface(shape = RoundedCornerShape(20.dp), color = Color.Black,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(effectivePayload?.subject ?: partnerLive?.subject.orEmpty(), color = Color.White,
                                style = MaterialTheme.typography.titleMedium)
                            Row {
                                if (effectivePayload != null) {
                                    TextButton(enabled = !isBusy, onClick = {
                                        if (effectivePayload.isPreview) onStopPreview() else onTogglePause()
                                    }) {
                                        Text(if (effectivePayload.isPreview) "结束预览" else if (effectivePayload.isPaused) "继续" else "暂停", color = IslandSageGlow)
                                    }
                                }
                                TextButton(onClick = { expanded = false; onOpenFocusRoom() }) {
                                    Text("进入自习室", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        } else Box(
            modifier = modifier
                .fillMaxWidth()
                .background(TwinColors.BgCanvas)
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (effectivePayload != null) {
                ActiveFocusIslandCard(
                    payload = effectivePayload,
                    expanded = expanded,
                    isBusy = isBusy,
                    onToggleExpand = { expanded = !expanded },
                    onPrimaryAction = {
                        if (effectivePayload.isPreview) {
                            expanded = false
                            onStopPreview()
                        } else {
                            onTogglePause()
                        }
                    },
                    onOpenFocusRoom = {
                        expanded = false
                        onOpenFocusRoom()
                    }
                )
            } else if (partnerLive != null) {
                PartnerOnlyIslandPill(
                    partnerLive = partnerLive,
                    partnerName = partnerName ?: "Ta",
                    partnerAvatar = partnerAvatar ?: "🐰",
                    onJoinRoom = onOpenFocusRoom
                )
            }
        }
    }
}

@Composable
private fun ActiveFocusIslandCard(
    payload: LiveIslandPayload,
    expanded: Boolean,
    isBusy: Boolean,
    onToggleExpand: () -> Unit,
    onPrimaryAction: () -> Unit,
    onOpenFocusRoom: () -> Unit
) {
    val clockText = payload.clockText
    val progressTarget = payload.progressPermille / 1000f
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "inAppIslandProgress"
    )
    val isCoStudying = payload.isCoStudying
    val accentColor = when {
        payload.isPaused -> IslandAmberGlow
        isCoStudying -> IslandCoralGlow
        else -> IslandSageGlow
    }

    Surface(
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .clip(RoundedCornerShape(if (expanded) 24.dp else 999.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(if (expanded) 24.dp else 999.dp),
        color = IslandObsidian,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        shadowElevation = 6.dp
    ) {
        if (!expanded) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (payload.isRunning) {
                    PulsingDot(color = IslandSageGlow, size = 7.dp)
                    if (isCoStudying) {
                        PulsingDot(color = IslandCoralGlow, size = 7.dp)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(IslandAmberGlow)
                    )
                }
                Text(
                    text = IslandFormatter.collapsedLabel(payload),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCoStudying) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = IslandCoralGlow.copy(alpha = 0.24f)
                    ) {
                        Text(
                            text = if (payload.isPreview) "💕同频预览" else "💕同频",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = Color(0xFFFFD8CE),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = if (payload.isPaused) "已暂停 $clockText" else clockText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (payload.isRunning) {
                            PulsingDot(color = IslandSageGlow, size = 8.dp)
                            if (isCoStudying) {
                                PulsingDot(color = IslandCoralGlow, size = 8.dp)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(IslandAmberGlow)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${payload.subject} · ${
                                    when {
                                        payload.isPreview -> "灵动岛预览中"
                                        payload.isPaused -> "已暂停"
                                        payload.isPomodoro -> "番茄专注中"
                                        else -> "自由自习中"
                                    }
                                }",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!payload.partnerSubject.isNullOrBlank()) {
                                Text(
                                    text = "${payload.partnerAvatar ?: "🐰"} ${payload.partnerName ?: "Ta"} 正在同频学「${payload.partnerSubject}」",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = Color(0xFFFFD8CE),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "收起灵动胶囊",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (payload.isPreview) IslandCoralGlow.copy(alpha = 0.28f) else accentColor.copy(alpha = 0.22f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isBusy, onClick = onPrimaryAction)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    payload.isPreview -> Icons.Rounded.Close
                                    payload.isRunning -> Icons.Rounded.Pause
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    payload.isPreview -> "结束预览"
                                    payload.isRunning -> "暂停专注"
                                    else -> "继续专注"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenFocusRoom)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (payload.isPreview) "进入自习室" else "回到自习室",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerOnlyIslandPill(
    partnerLive: FocusSession,
    partnerName: String,
    partnerAvatar: String,
    onJoinRoom: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onJoinRoom),
        shape = RoundedCornerShape(999.dp),
        color = IslandObsidian,
        border = BorderStroke(1.dp, IslandCoralGlow.copy(alpha = 0.35f)),
        shadowElevation = 5.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            PulsingDot(color = IslandCoralGlow, size = 7.dp)
            Text(text = partnerAvatar, fontSize = 14.sp)
            Text(
                text = "$partnerName 正在学「${partnerLive.subject}」",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = IslandCoralGlow.copy(alpha = 0.28f)
            ) {
                Text(
                    text = "去陪学",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = Color(0xFFFFE4DC),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
