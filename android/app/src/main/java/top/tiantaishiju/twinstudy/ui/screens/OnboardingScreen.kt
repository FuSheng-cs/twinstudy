package top.tiantaishiju.twinstudy.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinDivider
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinOverline
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSegmentedControl
import top.tiantaishiju.twinstudy.ui.components.TwinTextButton
import top.tiantaishiju.twinstudy.ui.components.TwinTextField
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    uiState: AppUiState,
    repository: StudyRepository
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var isRegisterMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableStateOf("🦊") }
    var studyGoal by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    var showServerPanel by remember { mutableStateOf(false) }
    var serverDraft by remember(uiState.serverUrl) { mutableStateOf(uiState.serverUrl) }
    var serverStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testingServer by remember { mutableStateOf(false) }

    val submitAction: () -> Unit = {
        localError = null
        repository.clearAuthNotice()
        val u = username.trim()
        val p = password
        val d = displayName.trim()

        val validationError = when {
            u.length < 3 || u.length > 32 -> "用户名需要 3–32 个字符"
            p.length < 6 -> "密码至少需要 6 位"
            isRegisterMode && d.isBlank() -> "请填写你的昵称"
            isRegisterMode && d.length > 24 -> "昵称请控制在 24 个字符以内"
            else -> null
        }

        if (validationError != null) {
            localError = validationError
        } else {
            scope.launch {
                if (isRegisterMode) {
                    repository.register(u, p, d, selectedAvatar, studyGoal.trim())
                } else {
                    repository.login(u, p)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = TwinSpace.page, vertical = TwinSpace.xl),
        horizontalAlignment = Alignment.Start
    ) {
        Spacer(Modifier.height(TwinSpace.md))

        TwinBrandMark(modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(TwinSpace.lg))
        TwinOverline(text = "TWINSTUDY")
        Spacer(Modifier.height(6.dp))
        Text(
            text = "双影共学",
            style = MaterialTheme.typography.headlineLarge,
            color = TwinColors.InkPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "把两个人的自习室、计划与微光连在一起",
            style = MaterialTheme.typography.bodyMedium,
            color = TwinColors.InkSecondary
        )

        Spacer(Modifier.height(TwinSpace.xl))

        val displayError = localError ?: uiState.authNotice
        AnimatedVisibility(
            visible = !displayError.isNullOrBlank(),
            enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
            exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
        ) {
            Column {
                TwinErrorBanner(message = displayError.orEmpty())
                Spacer(Modifier.height(TwinSpace.sm))
            }
        }

        TwinCard(modifier = Modifier.animateContentSize(TwinMotion.standard())) {
            TwinSegmentedControl(
                options = listOf("登录", "注册"),
                selectedIndex = if (isRegisterMode) 1 else 0,
                onSelect = { idx ->
                    isRegisterMode = idx == 1
                    localError = null
                    repository.clearAuthNotice()
                }
            )

            Spacer(Modifier.height(TwinSpace.lg))

            TwinTextField(
                value = username,
                onValueChange = { username = it },
                label = "用户名",
                placeholder = "3–32 位字母或数字",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(Modifier.height(TwinSpace.sm))

            TwinTextField(
                value = password,
                onValueChange = { password = it },
                label = "密码",
                placeholder = "至少 6 位",
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                            tint = TwinColors.InkTertiary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = if (isRegisterMode) ImeAction.Next else ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!isRegisterMode) submitAction() }
                )
            )

            AnimatedVisibility(
                visible = isRegisterMode,
                enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
            ) {
                Column {
                    Spacer(Modifier.height(TwinSpace.sm))
                    TwinTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = "昵称",
                        placeholder = "例如：林默",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                    )

                    Spacer(Modifier.height(TwinSpace.lg))
                    TwinOverline(text = "头像")
                    Spacer(Modifier.height(TwinSpace.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                    ) {
                        TwinConstants.AVATAR_EMOJIS.forEach { emoji ->
                            val picked = emoji == selectedAvatar
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (picked) TwinColors.SageContainer else TwinColors.SurfaceMuted)
                                    .then(
                                        if (picked) Modifier.border(1.5.dp, TwinColors.SagePrimary, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { selectedAvatar = emoji }
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = picked
                                        contentDescription = "选择头像 $emoji"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(TwinSpace.md))
                    TwinTextField(
                        value = studyGoal,
                        onValueChange = { studyGoal = it },
                        label = "近期目标（选填）",
                        placeholder = "如：考研高数冲刺",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitAction() })
                    )
                }
            }

            Spacer(Modifier.height(TwinSpace.lg))

            TwinPrimaryButton(
                text = if (isRegisterMode) "创建账号" else "进入自习室",
                loading = uiState.isAuthBusy,
                onClick = submitAction,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(TwinSpace.stack))

        TwinCard(
            modifier = Modifier.animateContentSize(TwinMotion.standard()),
            contentPadding = PaddingValues(0.dp)
        ) {
            val chevronRotation by animateFloatAsState(
                if (showServerPanel) 90f else 0f, TwinMotion.standard(), label = "serverChevron"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showServerPanel = !showServerPanel }
                    .padding(horizontal = TwinSpace.card, vertical = TwinSpace.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "服务器地址",
                        style = MaterialTheme.typography.titleSmall,
                        color = TwinColors.InkPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = uiState.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(TwinSpace.xs))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TwinColors.InkTertiary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }

            if (showServerPanel) {
                TwinDivider(modifier = Modifier.padding(horizontal = TwinSpace.card))
                Column(modifier = Modifier.padding(TwinSpace.card)) {
                    TwinTextField(
                        value = serverDraft,
                        onValueChange = { serverDraft = it },
                        label = "服务地址",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                    Spacer(Modifier.height(TwinSpace.xs))
                    Row(
                        modifier = Modifier.offset(x = (-12).dp),
                        horizontalArrangement = Arrangement.spacedBy(TwinSpace.xxs)
                    ) {
                        TwinTextButton(
                            text = "默认云端",
                            onClick = { serverDraft = TwinConstants.DEFAULT_SERVER_URL }
                        )
                        if (BuildConfig.DEBUG) {
                            TwinTextButton(
                                text = "本地调试 10.0.2.2",
                                color = TwinColors.CoralPartner,
                                onClick = { serverDraft = TwinConstants.DEBUG_LOCAL_URL }
                            )
                        }
                    }
                    Spacer(Modifier.height(TwinSpace.sm))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TwinSecondaryButton(
                            text = "测试连接",
                            loading = testingServer,
                            onClick = {
                                scope.launch {
                                    testingServer = true
                                    val res = repository.testServerConnection(serverDraft)
                                    serverStatus = res.fold(
                                        onSuccess = { true to it },
                                        onFailure = { false to (it.message ?: "连接失败") }
                                    )
                                    testingServer = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TwinPrimaryButton(
                            text = "保存地址",
                            onClick = {
                                val res = repository.updateServerUrl(serverDraft)
                                serverStatus = res.fold(
                                    onSuccess = { true to "已切换至 $it" },
                                    onFailure = { false to (it.message ?: "地址无效") }
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    serverStatus?.let { (ok, msg) ->
                        Spacer(Modifier.height(TwinSpace.sm))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) TwinColors.SagePrimary else TwinColors.ErrorRed
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(TwinSpace.xxl))
    }
}

/**
 * 简洁几何双叶徽标：左松绿、右陶土，上方一点赭金星光。
 */
@Composable
private fun TwinBrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        drawCircle(color = TwinColors.SageContainer, radius = minOf(w, h) * 0.5f, center = Offset(cx, cy))

        val leftLeaf = Path().apply {
            moveTo(cx, h * 0.74f)
            lineTo(cx, h * 0.45f)
            cubicTo(cx, h * 0.32f, w * 0.39f, h * 0.26f, w * 0.26f, h * 0.29f)
            cubicTo(w * 0.26f, h * 0.43f, w * 0.35f, h * 0.54f, cx, h * 0.54f)
            close()
        }
        drawPath(leftLeaf, TwinColors.SagePrimary)

        val rightLeaf = Path().apply {
            moveTo(cx, h * 0.74f)
            lineTo(cx, h * 0.49f)
            cubicTo(cx, h * 0.38f, w * 0.61f, h * 0.32f, w * 0.74f, h * 0.35f)
            cubicTo(w * 0.74f, h * 0.48f, w * 0.65f, h * 0.58f, cx, h * 0.58f)
            close()
        }
        drawPath(rightLeaf, TwinColors.CoralPartner)

        val starR = w * 0.065f
        val starY = h * 0.24f
        val star = Path().apply {
            moveTo(cx, starY - starR)
            lineTo(cx + starR * 0.34f, starY - starR * 0.34f)
            lineTo(cx + starR, starY)
            lineTo(cx + starR * 0.34f, starY + starR * 0.34f)
            lineTo(cx, starY + starR)
            lineTo(cx - starR * 0.34f, starY + starR * 0.34f)
            lineTo(cx - starR, starY)
            lineTo(cx - starR * 0.34f, starY - starR * 0.34f)
            close()
        }
        drawPath(star, TwinColors.AmberStarlight)
    }
}
