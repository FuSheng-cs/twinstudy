package top.tiantaishiju.twinstudy.ui.components

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.data.GitHubUpdates
import top.tiantaishiju.twinstudy.data.UpdateCheck
import top.tiantaishiju.twinstudy.data.UpdateDownloadStatus
import top.tiantaishiju.twinstudy.data.UpdateDownloads
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

@Composable
internal fun AppUpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val downloads = remember(context) { UpdateDownloads(context.applicationContext) }
    var checkAttempt by remember { mutableIntStateOf(0) }
    val result by produceState<UpdateCheck?>(null, checkAttempt) {
        value = null
        value = GitHubUpdates.check(BuildConfig.VERSION_NAME)
    }
    val apk = (result as? UpdateCheck.Available)?.apk
    var downloadStatus by remember(apk) { mutableStateOf(UpdateDownloadStatus.NOT_STARTED) }
    var startingDownload by remember(apk) { mutableStateOf(false) }
    var downloadAttempt by remember(apk) { mutableIntStateOf(0) }
    var actionError by remember(apk) { mutableStateOf<String?>(null) }

    LaunchedEffect(apk, downloadAttempt, lifecycle) {
        if (apk == null || !downloads.supported) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                downloadStatus = downloads.status(apk)
                if (downloadStatus == UpdateDownloadStatus.DOWNLOADING) delay(1000)
            } while (downloadStatus == UpdateDownloadStatus.DOWNLOADING)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TwinColors.SurfaceCard,
        title = { Text("应用更新") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前版本 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                Column(
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (val checked = result) {
                        null -> {
                            Text("正在检查更新…")
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        UpdateCheck.Current -> Text("当前已是最新版本。")
                        is UpdateCheck.Unavailable -> Text(checked.message)
                        is UpdateCheck.Available -> {
                            val size = Formatter.formatShortFileSize(context, checked.apk.sizeBytes)
                            Text("发现新版本 ${checked.apk.tag} · $size", style = MaterialTheme.typography.titleMedium)
                            when (downloadStatus) {
                                UpdateDownloadStatus.NOT_STARTED -> Text("下载完成后，可从系统下载记录打开 APK 安装。")
                                UpdateDownloadStatus.DOWNLOADING -> {
                                    Text("APK 下载中…")
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                }
                                UpdateDownloadStatus.READY -> Text("已下载到「下载」文件夹。")
                                UpdateDownloadStatus.FAILED -> Text("下载失败，请重试或从发布页下载。")
                            }
                        }
                    }
                    actionError?.let { Text(it, color = TwinColors.ErrorRed) }
                }
                if (apk != null) {
                    TextButton(onClick = {
                        if (!openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(apk.notesUrl)))) {
                            actionError = "无法打开浏览器，请在 GitHub 查看双影共学的发布页。"
                        }
                    }) { Text("查看 GitHub 发布页") }
                }
            }
        },
        confirmButton = {
            if (result is UpdateCheck.Unavailable) {
                TextButton(onClick = { checkAttempt++ }) { Text("重试") }
            } else if (apk != null) {
                Button(
                    enabled = !startingDownload && downloadStatus != UpdateDownloadStatus.DOWNLOADING,
                    onClick = {
                        actionError = null
                        when {
                            downloadStatus == UpdateDownloadStatus.READY -> {
                                scope.launch {
                                    val uri = downloads.installUri(apk)
                                    val installIntent = uri?.let {
                                        Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(it, "application/vnd.android.package-archive")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    }
                                    val opened = (installIntent != null && openExternal(context, installIntent)) ||
                                        openExternal(context, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                    if (!opened) {
                                        actionError = "请在文件管理的「下载」文件夹打开 ${apk.fileName}。"
                                    }
                                }
                            }
                            !downloads.supported -> {
                                if (!openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(apk.downloadUrl)))) {
                                    actionError = "无法打开浏览器，请从 GitHub 发布页下载。"
                                }
                            }
                            else -> {
                                startingDownload = true
                                scope.launch {
                                    try {
                                        downloadStatus = downloads.enqueue(apk)
                                        if (downloadStatus == UpdateDownloadStatus.DOWNLOADING) downloadAttempt++
                                    } finally {
                                        startingDownload = false
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(when (downloadStatus) {
                        UpdateDownloadStatus.READY -> "立即安装"
                        UpdateDownloadStatus.FAILED -> "重试下载"
                        UpdateDownloadStatus.DOWNLOADING -> "下载中"
                        UpdateDownloadStatus.NOT_STARTED -> "下载 APK"
                    })
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

private fun openExternal(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
