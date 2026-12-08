package top.tiantaishiju.twinstudy

import top.tiantaishiju.twinstudy.island.CameraDock
import top.tiantaishiju.twinstudy.island.IslandLayoutMath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.AppStateReducer
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.DeviceRomDetector
import top.tiantaishiju.twinstudy.island.DeviceVendor
import top.tiantaishiju.twinstudy.island.IslandFormatter
import top.tiantaishiju.twinstudy.island.LiveIslandPayload

class IslandPlatformTest {

    @Test
    fun deviceRomDetectorClassifiesVivoAndHonorAcrossAndroid15And16() {
        val vivo16 = DeviceRomDetector.classify(
            manufacturer = "vivo",
            brand = "vivo",
            model = "V2309A",
            vivoOsVersion = "OriginOS 6",
            apiLevel = 36
        )
        assertEquals(DeviceVendor.VIVO, vivo16.vendor)
        assertTrue(vivo16.isVivo)
        assertFalse(vivo16.isHonor)
        assertTrue(vivo16.supportsNativeLiveUpdates)
        assertEquals("vivo 原子岛", vivo16.islandFeatureName)
        assertEquals("OriginOS 6 · Android 16", vivo16.summaryTag)

        val honor15 = DeviceRomDetector.classify(
            manufacturer = "HONOR",
            brand = "HONOR",
            model = "DNN-AN00",
            magicOsVersion = "9.0",
            apiLevel = 35
        )
        assertEquals(DeviceVendor.HONOR, honor15.vendor)
        assertTrue(honor15.isHonor)
        assertFalse(honor15.supportsNativeLiveUpdates)
        assertEquals("荣耀灵动胶囊", honor15.islandFeatureName)
        assertEquals("MagicOS 9.0 · Android 15", honor15.summaryTag)

        val honor16 = DeviceRomDetector.classify(
            manufacturer = "HONOR",
            brand = "HONOR",
            model = "DNN-AN00",
            magicOsVersion = "MagicOS 10.0",
            apiLevel = 36
        )
        assertTrue(honor16.supportsNativeLiveUpdates)
        assertEquals("MagicOS 10.0 · Android 16", honor16.summaryTag)
        assertTrue(honor16.setupGuideSteps.isNotEmpty())
    }

    @Test
    fun shortCriticalTextStaysWithinAndroid16ChipBudget() {
        val cases = listOf(
            LiveIslandPayload("s1", "高数", "pomodoro", 25, "running", 0),
            LiveIslandPayload("s2", "高数", "pomodoro", 25, "running", 1495),
            LiveIslandPayload("s3", "英语", "pomodoro", 60, "paused", 600),
            LiveIslandPayload("s4", "刷题", "free", 0, "running", 3905),
            LiveIslandPayload("s5", "论文", "free", 0, "running", 14399)
        )
        cases.forEach { payload ->
            val chip = IslandFormatter.shortCriticalText(payload)
            assertTrue("Chip text '$chip' exceeded 6 chars", chip.length <= 6)
            assertTrue(chip.isNotBlank())
        }
        assertEquals("25:00", IslandFormatter.shortCriticalText(cases[0]))
        assertEquals("00:05", IslandFormatter.shortCriticalText(cases[1]))
        assertEquals("暂停", IslandFormatter.shortCriticalText(cases[2]))
        assertEquals("1h05m", IslandFormatter.shortCriticalText(cases[3]))
    }

    @Test
    fun chronometerBaseAndProgressPermilleAreAccurate() {
        val nowWall = 1_700_000_000_000L
        val pomo = LiveIslandPayload(
            sessionId = "p1",
            subject = "专业课",
            mode = "pomodoro",
            plannedMinutes = 25,
            status = "running",
            liveElapsedSeconds = 750,
            partnerName = "小希",
            partnerAvatar = "🐰",
            partnerSubject = "英语"
        )
        assertEquals(500, IslandFormatter.computeProgressPermille(pomo))
        assertEquals(nowWall + 750_000L, IslandFormatter.computeChronometerBaseWallMs(pomo, nowWall))
        assertTrue(IslandFormatter.contentTitle(pomo).contains("12:30"))
        assertTrue(IslandFormatter.contentTitle(pomo).contains("专业课"))
        assertTrue(IslandFormatter.contentText(pomo).contains("小希"))
        assertTrue(IslandFormatter.contentText(pomo).contains("英语"))
        assertEquals("💕 同频共学", IslandFormatter.subText(pomo))
        assertEquals("专业课", IslandFormatter.collapsedLabel(pomo))

        val previewPayload = pomo.copy(isPreview = true, subject = "高数冲刺", plannedMinutes = 1, liveElapsedSeconds = 45)
        assertTrue(IslandFormatter.contentTitle(previewPayload).contains("00:15"))
        assertTrue(IslandFormatter.contentTitle(previewPayload).contains("高数冲刺"))
        assertEquals("高数冲刺·预览", IslandFormatter.collapsedLabel(previewPayload))
        assertEquals("00:15 · 专注预览", IslandFormatter.notificationTitle(previewPayload))
        assertEquals("剩余 13 分钟 · 专业课", IslandFormatter.notificationTitle(pomo))
        assertEquals(
            "00:45 · 专业课",
            IslandFormatter.notificationTitle(pomo.copy(plannedMinutes = 1, liveElapsedSeconds = 15))
        )
        assertEquals(
            "已暂停 · 专业课 12:30",
            IslandFormatter.notificationTitle(pomo.copy(status = "paused"))
        )

        val free = LiveIslandPayload(
            sessionId = "f1",
            subject = "阅读",
            mode = "free",
            plannedMinutes = 0,
            status = "running",
            liveElapsedSeconds = 900
        )
        assertEquals(250, IslandFormatter.computeProgressPermille(free))
        assertEquals(nowWall - 900_000L, IslandFormatter.computeChronometerBaseWallMs(free, nowWall))
    }

    @Test
    fun centredCameraReservesBothTextLanes() {
        val x100 = CameraDock.calculate(1260, 3.5f, 585, 0, 675, 120)!!
        val left = 630 + x100.xOffset - x100.width / 2
        assertTrue(kotlin.math.abs(left + x100.clockLane + x100.gap / 2 - 630) <= 1)
        assertTrue(x100.top in 1..38)
        assertTrue(x100.top + x100.height in 112..126)
        assertTrue(x100.gap >= 90)
        assertTrue(x100.clockLane > x100.dotLane)
        assertTrue(x100.dotLane in (6 * 3.5f).toInt()..(8 * 3.5f).toInt())
        assertEquals(null, CameraDock.calculate(1080, 3f, 0, 0, 0, 0))
        assertEquals(null, CameraDock.calculate(1080, 3f, 12, 10, 85, 80))
        val wide = CameraDock.calculate(1080, 3f, 448, 22, 652, 92, wide = true)!!
        assertTrue(wide.gap >= 204)
        val gapCentre = 540 + wide.xOffset - wide.width / 2 + wide.clockLane + wide.gap / 2
        assertTrue(kotlin.math.abs(gapCentre - 550) <= 1)
    }

    @Test
    fun wideNotchesAndOffscreenCameraBoundsUseTheInsetFallback() {
        assertEquals(null, CameraDock.calculate(720, 2f, 180, 0, 540, 90))
        assertEquals(null, CameraDock.calculate(720, 2f, 345, 120, 375, 150))
        assertEquals(null, CameraDock.calculate(720, 2f, 345, 0, 375, 230))
    }

    @Test
    fun floatingTopClearanceAndPillWidthRespectPresetAndVendorDefaults() {
        val density = 3f
        val vivoTop = IslandFormatter.computeFloatingTopY(CutoutPreset.VIVO_PUNCH, 0, density, DeviceVendor.OTHER)
        val honorTop = IslandFormatter.computeFloatingTopY(CutoutPreset.HONOR_PILL, 0, density, DeviceVendor.OTHER)
        assertEquals((38 * density + 4 * density).toInt(), vivoTop)
        assertEquals((44 * density + 4 * density).toInt(), honorTop)
        assertTrue(honorTop > vivoTop)

        // When measured cutout inset is larger than preset minimum, honor measured safe top + 4dp
        val tallCutoutTop = IslandFormatter.computeFloatingTopY(CutoutPreset.AUTO, 160, density, DeviceVendor.HONOR)
        assertEquals(160 + (4 * density).toInt(), tallCutoutTop)

        val honorWidth = IslandFormatter.computeFloatingMinPillWidthPx(CutoutPreset.AUTO, 0, density, DeviceVendor.HONOR)
        val vivoWidth = IslandFormatter.computeFloatingMinPillWidthPx(CutoutPreset.AUTO, 0, density, DeviceVendor.VIVO)
        assertTrue(honorWidth > vivoWidth)
    }

    @Test
    fun breakPayloadFormatsShortAndLongBreakForDynamicIsland() {
        val nowWall = 1_700_000_000_000L
        val shortBreak = LiveIslandPayload(
            sessionId = "b_short",
            subject = "课间休息",
            mode = "break",
            plannedMinutes = 5,
            status = "running",
            liveElapsedSeconds = 120,
            isLongBreak = false,
            breakRoundInCycle = 2
        )
        assertTrue(shortBreak.isBreak)
        assertTrue(shortBreak.isCountdown)
        assertFalse(shortBreak.isCoStudying)
        assertEquals(180, shortBreak.remainingSeconds)
        assertEquals("03:00", IslandFormatter.shortCriticalText(shortBreak))
        assertTrue(IslandFormatter.shortCriticalText(shortBreak).length <= 6)
        assertEquals(400, IslandFormatter.computeProgressPermille(shortBreak))
        assertEquals(nowWall + 180_000L, IslandFormatter.computeChronometerBaseWallMs(shortBreak, nowWall))
        assertEquals("休息中", IslandFormatter.collapsedLabel(shortBreak))
        assertEquals("☕ 课间休息", IslandFormatter.subText(shortBreak))
        assertEquals("休息剩余 3 分钟 · 课间休息", IslandFormatter.notificationTitle(shortBreak))
        assertEquals("00:45 · 课间休息", IslandFormatter.notificationTitle(shortBreak.copy(liveElapsedSeconds = 255)))
        assertTrue(IslandFormatter.contentText(shortBreak).contains("2/4"))

        val longBreak = LiveIslandPayload(
            sessionId = "b_long",
            subject = "深度长休",
            mode = "break",
            plannedMinutes = 15,
            status = "running",
            liveElapsedSeconds = 300,
            isLongBreak = true,
            breakRoundInCycle = 4
        )
        assertEquals("10:00", IslandFormatter.shortCriticalText(longBreak))
        assertEquals("长休中", IslandFormatter.collapsedLabel(longBreak))
        assertEquals("🌿 深度长休", IslandFormatter.subText(longBreak))
        assertTrue(IslandFormatter.contentTitle(longBreak).contains("深度长休"))
        assertTrue(IslandFormatter.contentText(longBreak).contains("15 分钟"))
    }

    @Test
    fun compactTouchHeightAvoidsOverhangAndNeverOverlapsPanel() {
        // vivo X100 punch-hole (1260x2800 @ 3.5x, bar=120, dock.top=31, height=88, safeBelow=89)
        val x100Compact = IslandLayoutMath.computeCompactTouchHeightPx(compactHeightPx = 88, safeBelowPx = 89, density = 3.5f)
        val x100PanelY = IslandLayoutMath.computePanelTopPx(compactHeightPx = 88, safeBelowPx = 89, density = 3.5f)
        assertEquals(89 + 28, x100Compact) // exactly 8dp lower lip below status bar (was ~20.6dp)
        assertTrue(x100Compact <= x100PanelY)

        // Honor 400 Pro pill (density=3.0, bar=132, dock.top=20, height=75, safeBelow=112)
        val honorCompact = IslandLayoutMath.computeCompactTouchHeightPx(compactHeightPx = 75, safeBelowPx = 112, density = 3.0f)
        val honorPanelY = IslandLayoutMath.computePanelTopPx(compactHeightPx = 75, safeBelowPx = 112, density = 3.0f)
        assertEquals(112 + 24, honorCompact)
        assertTrue(honorCompact <= honorPanelY)

        // Fallback without cutout (pill already below status bar, safeBelow=0): zero invisible overhang
        val fallbackCompact = IslandLayoutMath.computeCompactTouchHeightPx(compactHeightPx = 84, safeBelowPx = 0, density = 3.0f)
        val fallbackPanelY = IslandLayoutMath.computePanelTopPx(compactHeightPx = 84, safeBelowPx = 0, density = 3.0f)
        assertEquals(84, fallbackCompact)
        assertTrue(fallbackCompact < fallbackPanelY)

        // Pill already extending past status bar: never add extra overhang past visual pill
        val exposedCompact = IslandLayoutMath.computeCompactTouchHeightPx(compactHeightPx = 90, safeBelowPx = 10, density = 3.0f)
        assertEquals(90, exposedCompact)
    }

    @Test
    fun envelopeClosesImmediatelyOnceCollapseMotionSettles() {
        assertTrue(IslandLayoutMath.shouldCloseEnvelope(expanded = false, motionDone = true, phase = 0f))
        assertTrue(IslandLayoutMath.shouldCloseEnvelope(expanded = false, motionDone = true, phase = -0.001f))
        assertFalse(IslandLayoutMath.shouldCloseEnvelope(expanded = false, motionDone = false, phase = 0f))
        assertFalse(IslandLayoutMath.shouldCloseEnvelope(expanded = false, motionDone = true, phase = 0.04f))
        assertFalse(IslandLayoutMath.shouldCloseEnvelope(expanded = true, motionDone = true, phase = 0f))
    }

    @Test
    fun reducerPreservesIslandPreferencesOnLogoutAndUnauthorized() {
        val state = AppUiState(
            isAuthenticated = true,
            timerVibrationEnabled = true,
            floatingIslandEnabled = true,
            cutoutPreset = CutoutPreset.HONOR_PILL,
            vivoSuperxEnabled = false
        )
        val loggedOut = AppStateReducer.onLoggedOut(state)
        assertTrue(loggedOut.timerVibrationEnabled)
        assertTrue(loggedOut.floatingIslandEnabled)
        assertEquals(CutoutPreset.HONOR_PILL, loggedOut.cutoutPreset)
        assertFalse(loggedOut.vivoSuperxEnabled)

        val unauth = AppStateReducer.onUnauthorized(state)
        assertTrue(unauth.timerVibrationEnabled)
        assertTrue(unauth.floatingIslandEnabled)
        assertEquals(CutoutPreset.HONOR_PILL, unauth.cutoutPreset)
        assertFalse(unauth.vivoSuperxEnabled)
    }
}
