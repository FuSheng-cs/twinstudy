package top.tiantaishiju.twinstudy.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import top.tiantaishiju.twinstudy.R
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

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
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Brand mark
        Image(
            painter = painterResource(id = R.drawable.ic_deskmate_mark),
            contentDescription = "同桌 Deskmate",
            modifier = Modifier.size(68.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "同桌 · Deskmate",
            style = MaterialTheme.typography.headlineMedium,
            fontSize = 24.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "隔着屏幕，也做彼此的同桌",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(modifier = Modifier.height(18.dp))

        val displayError = localError ?: uiState.authNotice
        AnimatedVisibility(visible = !displayError.isNullOrBlank()) {
            Column {
                TwinErrorBanner(message = displayError.orEmpty())
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        TwinCard(modifier = Modifier.animateContentSize()) {
            // 2-tab switch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = TwinColors.SurfaceMuted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    AuthModePill(
                        label = "登录",
                        selected = !isRegisterMode,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            isRegisterMode = false
                            localError = null
                            repository.clearAuthNotice()
                        }
                    )
                    AuthModePill(
                        label = "注册",
                        selected = isRegisterMode,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            isRegisterMode = true
                            localError = null
                            repository.clearAuthNotice()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TwinColors.SagePrimary,
                unfocusedBorderColor = TwinColors.BorderSubtle,
                focusedLabelColor = TwinColors.SagePrimary,
                cursorColor = TwinColors.SagePrimary
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("用户名（3–32位字母或数字）") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码（至少 6 位）") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                            tint = TwinColors.InkSecondary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = if (isRegisterMode) ImeAction.Next else ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!isRegisterMode) submitAction() }
                ),
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(visible = isRegisterMode) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("你的昵称（比如：阿明）") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "选择一个头像伙伴",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TwinConstants.AVATAR_EMOJIS.forEach { emoji ->
                            val picked = emoji == selectedAvatar
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (picked) TwinColors.SageContainer else TwinColors.SurfaceMuted)
                                    .border(
                                        width = if (picked) 2.dp else 1.dp,
                                        color = if (picked) TwinColors.SagePrimary else TwinColors.BorderSubtle,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedAvatar = emoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = studyGoal,
                        onValueChange = { studyGoal = it },
                        label = { Text("近期目标（选填，如：考研高数冲刺）") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitAction() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (uiState.isAuthBusy) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = TwinColors.SagePrimary,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp
                    )
                }
            } else {
                TwinPrimaryButton(
                    text = if (isRegisterMode) "创建账号并成为同桌" else "回到同桌自习室",
                    onClick = submitAction,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Expandable server toggle
        TwinCard(
            modifier = Modifier.animateContentSize(),
            containerColor = TwinColors.SurfaceCard
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showServerPanel = !showServerPanel },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "高级：切换服务器",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = uiState.serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (showServerPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TwinColors.InkSecondary
                )
            }

            AnimatedVisibility(visible = showServerPanel) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    OutlinedTextField(
                        value = serverDraft,
                        onValueChange = { serverDraft = it },
                        label = { Text("服务器地址") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = { serverDraft = TwinConstants.DEFAULT_SERVER_URL }) {
                            Text("默认云端", color = TwinColors.SagePrimary)
                        }
                        if (BuildConfig.DEBUG) {
                            TextButton(onClick = { serverDraft = TwinConstants.DEBUG_LOCAL_URL }) {
                                Text("本地调试 10.0.2.2", color = TwinColors.CoralPartner)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TwinSecondaryButton(
                            text = if (testingServer) "检测中…" else "测试连接",
                            enabled = !testingServer,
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
                                    onSuccess = { true to "已切换服务器：$it" },
                                    onFailure = { false to (it.message ?: "地址无效") }
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (serverStatus != null) {
                        val (ok, msg) = serverStatus!!
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) TwinColors.SagePrimary else TwinColors.ErrorRed
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AuthModePill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) TwinColors.SurfaceCard else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, TwinColors.BorderSubtle) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) TwinColors.InkPrimary else TwinColors.InkSecondary
            )
        }
    }
}
