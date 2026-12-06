package top.tiantaishiju.twinstudy.island

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.TimerMath
import kotlin.math.max

enum class DeviceVendor {
    VIVO,
    HONOR,
    OTHER
}

enum class CutoutPreset(
    val key: String,
    val label: String,
    val minTopClearanceDp: Int,
    val minPillWidthDp: Int
) {
    AUTO("auto", "自动识别挖孔", 32, 132),
    VIVO_PUNCH("vivo_punch", "vivo X100 单孔", 38, 138),
    HONOR_PILL("honor_pill", "荣耀 400 Pro 胶囊孔", 44, 168);

    companion object {
        fun fromKey(key: String?): CutoutPreset {
            return entries.firstOrNull { it.key == key } ?: AUTO
        }
    }
}

data class DeviceRomInfo(
    val vendor: DeviceVendor,
    val manufacturer: String,
    val model: String,
    val osDisplayName: String,
    val apiLevel: Int
) {
    val isVivo: Boolean get() = vendor == DeviceVendor.VIVO
    val isHonor: Boolean get() = vendor == DeviceVendor.HONOR
    val supportsNativeLiveUpdates: Boolean get() = apiLevel >= 36

    val islandFeatureName: String
        get() = when (vendor) {
            DeviceVendor.VIVO -> "vivo 原子岛"
            DeviceVendor.HONOR -> "荣耀灵动胶囊"
            DeviceVendor.OTHER -> "系统实况胶囊"
        }

    val summaryTag: String
        get() = "$osDisplayName · Android ${androidReleaseLabel(apiLevel)}"

    val setupGuideSteps: List<String>
        get() = when (vendor) {
            DeviceVendor.VIVO -> if (supportsNativeLiveUpdates) {
                listOf(
                    "1. 应用内胶囊根据摄像头开孔定位。桌面显示需要开启悬浮胶囊并授予系统悬浮窗权限。",
                    "2. 点桌面胶囊下缘可展开专注控制。下拉通知栏也可以暂停或结算。",
                    "3. Android 16 实况通知的展示位置由 OriginOS 和系统权限共同决定。"
                )
            } else {
                listOf(
                    "1. 当前系统版本低于 Android 16，未上架应用商店的个人安装包受 OriginOS 原子岛白名单限制。",
                    "2. 推荐开启上方「全局悬浮灵动胶囊」（已针对 vivo X100 居中单挖孔精准对齐），切回桌面或刷微信也能实时看倒计时与伴侣同频状态。",
                    "3. 同时建议在「后台保活设置」中允许后台高耗电，保证锁屏计时卡片不断连。"
                )
            }

            DeviceVendor.HONOR -> if (supportsNativeLiveUpdates) {
                listOf(
                    "1. 已适配荣耀居中双挖孔药丸安全区与 Android 16 实况通知卡片（Notification.ProgressStyle），锁屏与通知中心实时联动。",
                    "2. MagicOS 顶部「荣耀灵动胶囊」需在荣耀开发者后台申请智慧服务白名单；建议同步开启「全局悬浮灵动胶囊」并选择「荣耀 400 Pro 胶囊孔」预设。",
                    "3. 请在「后台保活设置」关闭自动管理并允许后台活动，确保切后台计时精准不断连。"
                )
            } else {
                listOf(
                    "1. 当前系统版本低于 Android 16，MagicOS 9 灵动胶囊暂仅向系统白名单应用开放。",
                    "2. 强烈推荐开启上方「全局悬浮灵动胶囊」并选「荣耀 400 Pro 胶囊孔」，可无缝贴合居中双挖孔药丸区，点击展开直接暂停/结算。",
                    "3. 建议前往「后台保活设置」关闭应用自动管理并允许后台活动，确保通知栏实时计时器稳定运行。"
                )
            }

            DeviceVendor.OTHER -> if (supportsNativeLiveUpdates) {
                listOf(
                    "1. 点击「实况上岛设置」开启系统实况通知（Live Updates）权限。",
                    "2. 开始一轮番茄钟后，系统状态栏与锁屏界面将自动升格展示实时进度胶囊。",
                    "3. 也可以按需开启上方「全局悬浮灵动胶囊」体验跨应用贴孔状态胶囊。"
                )
            } else {
                listOf(
                    "1. 开启基础通知权限后，开始专注将在状态栏与锁屏展示实时计时卡片。",
                    "2. 如希望获得类似 vivo 原子岛 / 荣耀灵动胶囊的顶部悬浮交互，可开启上方「全局悬浮灵动胶囊」。"
                )
            }
        }

    companion object {
        fun androidReleaseLabel(apiLevel: Int): String = when {
            apiLevel >= 36 -> "16"
            apiLevel == 35 -> "15"
            apiLevel == 34 -> "14"
            apiLevel == 33 -> "13"
            apiLevel == 32 -> "12L"
            apiLevel == 31 -> "12"
            apiLevel == 30 -> "11"
            else -> "API $apiLevel"
        }
    }
}

object DeviceRomDetector {

    fun detect(): DeviceRomInfo {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val model = Build.MODEL.orEmpty()
        val vivoVer = getSystemProperty("ro.vivo.os.build.display.id")
            .ifBlank { getSystemProperty("ro.vivo.os.version") }
        val magicVer = getSystemProperty("ro.build.version.magic")
            .ifBlank { getSystemProperty("msc.config.magic.version") }
        return classify(
            manufacturer = manufacturer,
            brand = brand,
            model = model,
            vivoOsVersion = vivoVer,
            magicOsVersion = magicVer,
            apiLevel = Build.VERSION.SDK_INT
        )
    }

    fun classify(
        manufacturer: String,
        brand: String,
        model: String,
        vivoOsVersion: String = "",
        magicOsVersion: String = "",
        apiLevel: Int = Build.VERSION.SDK_INT
    ): DeviceRomInfo {
        val m = manufacturer.lowercase()
        val b = brand.lowercase()
        val vendor = when {
            m.contains("vivo") || b.contains("vivo") || b.contains("iqoo") || vivoOsVersion.isNotBlank() ->
                DeviceVendor.VIVO
            m.contains("honor") || b.contains("honor") || magicOsVersion.isNotBlank() ->
                DeviceVendor.HONOR
            else -> DeviceVendor.OTHER
        }
        val osDisplayName = when (vendor) {
            DeviceVendor.VIVO -> {
                val clean = vivoOsVersion.trim()
                when {
                    clean.startsWith("OriginOS", ignoreCase = true) -> clean
                    clean.isNotBlank() -> "OriginOS $clean"
                    else -> "vivo OriginOS"
                }
            }
            DeviceVendor.HONOR -> {
                val clean = magicOsVersion.trim()
                when {
                    clean.startsWith("Magic", ignoreCase = true) -> clean
                    clean.isNotBlank() -> "MagicOS $clean"
                    else -> "荣耀 MagicOS"
                }
            }
            DeviceVendor.OTHER -> if (manufacturer.isNotBlank()) manufacturer else "Android"
        }
        return DeviceRomInfo(
            vendor = vendor,
            manufacturer = manufacturer,
            model = model,
            osDisplayName = osDisplayName,
            apiLevel = apiLevel
        )
    }

    private fun getSystemProperty(key: String): String {
        return runCatching {
            val spClass = Class.forName("android.os.SystemProperties")
            val getMethod = spClass.getMethod("get", String::class.java, String::class.java)
            (getMethod.invoke(null, key, "") as? String).orEmpty()
        }.getOrDefault("")
    }
}

data class LiveIslandPayload(
    val sessionId: String,
    val subject: String,
    val mode: String,
    val plannedMinutes: Int,
    val status: String,
    val liveElapsedSeconds: Int,
    val partnerName: String? = null,
    val partnerAvatar: String? = null,
    val partnerSubject: String? = null,
    val isPreview: Boolean = false,
    val isLongBreak: Boolean = false,
    val breakRoundInCycle: Int = 0
) {
    val isPomodoro: Boolean get() = mode == "pomodoro"
    val isBreak: Boolean get() = mode == "break"
    val isCountdown: Boolean get() = isPomodoro || isBreak
    val isRunning: Boolean get() = status == "running"
    val isPaused: Boolean get() = status == "paused"
    val isCoStudying: Boolean get() = !isBreak && !partnerSubject.isNullOrBlank()

    private fun toSnapshotSession(): FocusSession = FocusSession(
        id = sessionId,
        userId = "",
        coupleId = null,
        planId = null,
        subject = subject,
        mode = mode,
        plannedMinutes = plannedMinutes,
        status = status,
        startedAt = 0.0,
        lastResumedAt = 0.0,
        accumulatedSeconds = liveElapsedSeconds,
        elapsedSeconds = liveElapsedSeconds,
        endedAt = null,
        earnedPoints = 0,
        note = ""
    )

    val remainingSeconds: Int
        get() = TimerMath.computeRemainingSeconds(toSnapshotSession(), liveElapsedSeconds)

    val displaySeconds: Int
        get() = TimerMath.computeDisplaySeconds(toSnapshotSession(), liveElapsedSeconds)

    val clockText: String
        get() = TimerMath.formatClock(displaySeconds)

    val progressPermille: Int
        get() = IslandFormatter.computeProgressPermille(this)
}

object IslandFormatter {

    /**
     * Android 16 status-bar chip has a 96dp budget and renders full text reliably at <= 6 chars.
     * Keep output strictly concise so SystemUI / OriginOS / MagicOS never collapses the chip to icon-only.
     */
    fun shortCriticalText(payload: LiveIslandPayload): String {
        if (payload.isPaused) return "暂停"
        val sec = max(0, payload.displaySeconds)
        return if (sec < 3600) {
            "%02d:%02d".format(sec / 60, sec % 60)
        } else {
            val hours = sec / 3600
            val mins = (sec % 3600) / 60
            "%dh%02dm".format(hours, mins)
        }
    }

    fun computeProgressPermille(payload: LiveIslandPayload): Int {
        return if (payload.isCountdown) {
            val total = max(1, payload.plannedMinutes * 60)
            ((payload.liveElapsedSeconds.toLong() * 1000L) / total.toLong())
                .toInt()
                .coerceIn(0, 1000)
        } else {
            val cycleSeconds = payload.liveElapsedSeconds % 3600
            if (payload.liveElapsedSeconds > 0 && cycleSeconds == 0) {
                1000
            } else {
                ((cycleSeconds.toLong() * 1000L) / 3600L).toInt().coerceIn(0, 1000)
            }
        }
    }

    fun computeChronometerBaseWallMs(payload: LiveIslandPayload, nowWallMs: Long): Long {
        return if (payload.isCountdown) {
            nowWallMs + payload.remainingSeconds * 1000L
        } else {
            (nowWallMs - payload.liveElapsedSeconds * 1000L).coerceAtLeast(0L)
        }
    }

    fun contentTitle(payload: LiveIslandPayload): String {
        val cleanSubject = payload.subject.ifBlank { "专注学习" }
        val compactClock = shortCriticalText(payload)
        return when {
            payload.isPreview -> "$compactClock · 预览 ${cleanSubject.take(4)}"
            payload.isBreak -> "${payload.clockText} · ${if (payload.isLongBreak) "深度长休" else "课间休息"}"
            payload.isPaused -> "已暂停 · ${cleanSubject.take(5)} ${payload.clockText}"
            else -> "${payload.clockText} · ${cleanSubject.take(6)}"
        }
    }

    /**
     * Shade/lockscreen title tuned for OEM ROMs (like OriginOS 6) whose ProgressStyle card hides
     * the system Chronometer text: shows live seconds in preview / final minute, and clean minute
     * granularity for longer sessions to stay within notification update rate budgets.
     */
    fun notificationTitle(payload: LiveIslandPayload): String {
        val cleanSubject = payload.subject.ifBlank { "专注学习" }
        return when {
            payload.isPreview -> "${shortCriticalText(payload)} · 专注预览"
            payload.isBreak && payload.remainingSeconds <= 60 ->
                "${payload.clockText} · ${if (payload.isLongBreak) "深度长休" else "课间休息"}"
            payload.isBreak -> {
                val mins = max(1, (payload.remainingSeconds + 59) / 60)
                "休息剩余 ${mins} 分钟 · ${if (payload.isLongBreak) "深度长休" else "课间休息"}"
            }
            payload.isPaused -> "已暂停 · ${cleanSubject.take(6)} ${payload.clockText}"
            payload.isPomodoro && payload.remainingSeconds <= 60 ->
                "${payload.clockText} · ${cleanSubject.take(6)}"
            payload.isPomodoro -> {
                val mins = max(1, (payload.remainingSeconds + 59) / 60)
                "剩余 ${mins} 分钟 · ${cleanSubject.take(6)}"
            }
            payload.liveElapsedSeconds >= 60 ->
                "已专注 ${payload.liveElapsedSeconds / 60} 分钟 · ${cleanSubject.take(6)}"
            else -> "专注中 · ${cleanSubject.take(6)}"
        }
    }

    fun contentText(payload: LiveIslandPayload): String {
        return when {
            payload.isPreview -> "切到桌面体验悬浮胶囊 · 点击此处结束"
            payload.isBreak -> if (payload.isLongBreak) {
                "已完成 4/4 轮番茄 · 放松 15 分钟再出发"
            } else {
                val round = payload.breakRoundInCycle.coerceIn(1, 4)
                "已完成 $round/4 轮番茄 · 喝口水放松片刻"
            }
            payload.isCoStudying -> {
                val pAvatar = payload.partnerAvatar?.ifBlank { "💕" } ?: "💕"
                val pName = payload.partnerName?.ifBlank { "Ta" } ?: "Ta"
                "$pAvatar $pName 正在同频学「${payload.partnerSubject}」"
            }
            payload.isPaused -> "已专注 ${payload.liveElapsedSeconds / 60} 分钟 · 点此继续学习"
            payload.isPomodoro -> "番茄目标 ${payload.plannedMinutes} 分钟 · 专注进行中"
            else -> "自由自习中 · 双影共学陪伴"
        }
    }

    fun collapsedLabel(payload: LiveIslandPayload): String {
        val cleanSubject = payload.subject.ifBlank { "专注" }
        return when {
            payload.isPreview -> "${cleanSubject.take(4)}·预览"
            payload.isBreak -> if (payload.isLongBreak) "长休中" else "休息中"
            payload.isCoStudying -> cleanSubject.take(4)
            else -> cleanSubject.take(5)
        }
    }

    fun subText(payload: LiveIslandPayload): String {
        return when {
            payload.isPreview -> "上岛预览"
            payload.isBreak -> if (payload.isLongBreak) "🌿 深度长休" else "☕ 课间休息"
            payload.isCoStudying -> "💕 同频共学"
            payload.isPaused -> "休息片刻"
            else -> "双影共学"
        }
    }

    fun computeFloatingTopY(
        preset: CutoutPreset,
        measuredSafeTopPx: Int,
        density: Float,
        vendor: DeviceVendor
    ): Int {
        val safeDensity = density.coerceAtLeast(1f)
        val extraGapPx = (4f * safeDensity).toInt()
        val presetMinPx = when {
            preset != CutoutPreset.AUTO -> (preset.minTopClearanceDp * safeDensity).toInt()
            vendor == DeviceVendor.HONOR -> (CutoutPreset.HONOR_PILL.minTopClearanceDp * safeDensity).toInt()
            vendor == DeviceVendor.VIVO -> (CutoutPreset.VIVO_PUNCH.minTopClearanceDp * safeDensity).toInt()
            else -> (CutoutPreset.AUTO.minTopClearanceDp * safeDensity).toInt()
        }
        return max(measuredSafeTopPx, presetMinPx) + extraGapPx
    }

    fun computeFloatingMinPillWidthPx(
        preset: CutoutPreset,
        measuredCutoutWidthPx: Int,
        density: Float,
        vendor: DeviceVendor
    ): Int {
        val safeDensity = density.coerceAtLeast(1f)
        val baseDp = when {
            preset != CutoutPreset.AUTO -> preset.minPillWidthDp
            vendor == DeviceVendor.HONOR -> CutoutPreset.HONOR_PILL.minPillWidthDp
            vendor == DeviceVendor.VIVO -> CutoutPreset.VIVO_PUNCH.minPillWidthDp
            else -> CutoutPreset.AUTO.minPillWidthDp
        }
        val basePx = (baseDp * safeDensity).toInt()
        return max(basePx, measuredCutoutWidthPx + (36f * safeDensity).toInt())
    }
}

object IslandSettingsNavigator {

    fun canPostPromotedNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun canDrawOverlay(context: Context): Boolean {
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    fun openPromotedNotificationSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 36) {
            val promoIntent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, promoIntent)) return
        }
        openAppNotificationSettings(context)
    }

    fun openLiveChannelSettings(context: Context, channelId: String) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, intent)) {
            openAppNotificationSettings(context)
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, intent)) {
            openAppDetailsSettings(context)
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(context, intent)) {
            openAppDetailsSettings(context)
        }
    }

    fun openVendorKeepAliveSettings(context: Context, vendor: DeviceVendor) {
        val candidates: List<Pair<String, String>> = when (vendor) {
            DeviceVendor.VIVO -> listOf(
                "com.iqoo.powersaving" to "com.iqoo.powersaving.PowerSavingManagerActivity",
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
            )
            DeviceVendor.HONOR -> listOf(
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity",
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
            )
            DeviceVendor.OTHER -> emptyList()
        }

        val pm = context.packageManager
        for ((pkg, cls) in candidates) {
            val intent = Intent().apply {
                component = ComponentName(pkg, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolvable = runCatching { pm.resolveActivity(intent, 0) != null }.getOrDefault(false)
            if (resolvable && tryStart(context, intent)) {
                return
            }
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStart(context, intent)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
