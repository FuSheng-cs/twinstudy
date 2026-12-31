package top.tiantaishiju.twinstudy

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.CoupleOverview
import top.tiantaishiju.twinstudy.data.CoupleSummary
import top.tiantaishiju.twinstudy.data.EnergyTreeProgression
import top.tiantaishiju.twinstudy.data.FinishFocusResult
import top.tiantaishiju.twinstudy.data.FocusHistoryResponse
import top.tiantaishiju.twinstudy.data.FocusStateResponse
import top.tiantaishiju.twinstudy.data.NudgesResponse
import top.tiantaishiju.twinstudy.data.PlansResponse
import top.tiantaishiju.twinstudy.data.RewardsResponse

class ModelsParsingTest {

    @Test
    fun parsePairedAndUnpairedCoupleOverview() {
        val pairedJson = JSONObject(
            """
            {
              "date": "2026-12-04",
              "me": {
                "profile": {
                  "id": "u_1",
                  "username": "ming",
                  "display_name": "阿明",
                  "avatar_emoji": "🦊",
                  "study_goal": "考研高数",
                  "daily_target_minutes": 120,
                  "couple_id": "c_1"
                },
                "today_focus_minutes": 50,
                "today_tasks_done": 2,
                "today_tasks_total": 4,
                "streak_days": 3,
                "active_focus": null,
                "live_status_text": "今天已专注 50 分钟"
              },
              "partner": {
                "profile": {
                  "id": "u_2",
                  "username": "xi",
                  "display_name": "小希",
                  "avatar_emoji": "🐰",
                  "study_goal": "英语六级",
                  "daily_target_minutes": 90,
                  "couple_id": "c_1"
                },
                "today_focus_minutes": 45,
                "today_tasks_done": 3,
                "today_tasks_total": 4,
                "streak_days": 4,
                "active_focus": {
                  "id": "f_9",
                  "user_id": "u_2",
                  "couple_id": "c_1",
                  "plan_id": null,
                  "subject": "英语阅读",
                  "mode": "pomodoro",
                  "planned_minutes": 25,
                  "status": "running",
                  "started_at": 1764820000.0,
                  "last_resumed_at": 1764820000.0,
                  "accumulated_seconds": 0,
                  "elapsed_seconds": 1080,
                  "ended_at": null,
                  "earned_points": 0,
                  "note": ""
                },
                "live_status_text": "正在专注 英语阅读 · 已坚持 18 分钟"
              },
              "couple": {
                "id": "c_1",
                "starlight_points": 240,
                "tree_level": 2,
                "tree_stage_name": "晨露小苗",
                "next_level_points": 300,
                "paired_days": 12,
                "today_combined_minutes": 95,
                "co_study_bonus_unlocked": true
              },
              "unread_nudges": [
                {
                  "id": "n_1",
                  "couple_id": "c_1",
                  "sender_id": "u_2",
                  "sender_name": "小希",
                  "sender_avatar": "🐰",
                  "receiver_id": "u_1",
                  "kind": "nudge",
                  "preset_key": "start_focus",
                  "message": "一起进25分钟自习室吧 📚",
                  "created_at": 1764820500.0,
                  "read_at": null,
                  "ack_reply": null
                }
              ],
              "daily_card": {
                "date": "2026-12-04",
                "headline": "双人同频共学日",
                "my_minutes": 50,
                "partner_minutes": 45,
                "combined_minutes": 95,
                "my_tasks_done": 2,
                "partner_tasks_done": 3,
                "highlight_text": "今天你们并肩学习了 95 分钟"
              }
            }
            """.trimIndent()
        )
        val paired = CoupleOverview.fromJson(pairedJson)
        assertEquals("阿明", paired.me.profile.displayName)
        assertNotNull(paired.partner)
        assertEquals("英语阅读", paired.partner!!.activeFocus!!.subject)
        assertEquals(2, paired.couple!!.treeLevel)
        assertTrue(paired.couple!!.coStudyBonusUnlocked)
        assertEquals(1, paired.unreadNudges.size)
        assertEquals("双人同频共学日", paired.dailyCard!!.headline)

        val unpairedJson = JSONObject(
            """
            {
              "date": "2026-12-04",
              "me": {
                "profile": { "id": "u_1", "username": "ming", "display_name": "阿明", "couple_id": null },
                "today_focus_minutes": 0,
                "today_tasks_done": 0,
                "today_tasks_total": 0,
                "streak_days": 0,
                "active_focus": null,
                "live_status_text": "今天还没开始"
              },
              "partner": null,
              "couple": null,
              "unread_nudges": [],
              "daily_card": null
            }
            """.trimIndent()
        )
        val unpaired = CoupleOverview.fromJson(unpairedJson)
        assertNull(unpaired.me.profile.coupleId)
        assertNull(unpaired.partner)
        assertNull(unpaired.couple)
        assertTrue(unpaired.unreadNudges.isEmpty())
        assertNull(unpaired.dailyCard)
    }

    @Test
    fun parsePlansFocusNudgesAndRewards() {
        val plans = PlansResponse.fromJson(
            JSONObject(
                """
                {
                  "date": "2026-12-04",
                  "my_tasks": [
                    {
                      "id": "p_1", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "背单词", "category": "英语", "target_minutes": 30,
                      "due_date": "2026-12-04", "note": "", "my_completed": true,
                      "partner_completed": false, "created_at": 100.0
                    }
                  ],
                  "partner_tasks": [],
                  "shared_tasks": [
                    {
                      "id": "p_2", "couple_id": "c_1", "creator_id": "u_2", "scope": "shared",
                      "title": "高数真题", "category": "专业课", "target_minutes": 90,
                      "due_date": "2026-12-04", "note": "复盘", "my_completed": false,
                      "partner_completed": true, "created_at": 101.0
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertEquals(1, plans.myTasks.size)
        assertNull(plans.myTasks.first().coupleId)
        assertTrue(plans.sharedTasks.first().isShared)
        assertTrue(plans.sharedTasks.first().partnerCompleted)
        assertFalse(plans.sharedTasks.first().myCompleted)

        val finish = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": { "id": "f_1", "user_id": "u_1", "subject": "高数", "mode": "pomodoro", "planned_minutes": 25, "status": "completed", "elapsed_seconds": 1500, "earned_points": 25 },
                  "earned_points": 25,
                  "co_study_bonus": 15,
                  "starlight_points": 280,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗"
                }
                """.trimIndent()
            )
        )
        assertEquals(25, finish.earnedPoints)
        assertEquals(15, finish.coStudyBonus)
        assertEquals("晨露小苗", finish.treeStageName)
        // Legacy v2.1.0 server omitting new fields falls back cleanly
        assertEquals(2, finish.previousTreeLevel)
        assertFalse(finish.leveledUp)
        assertEquals(1500, finish.nextLevelPoints)
        assertNull(finish.totalStarlightEarned)
        assertEquals(0, finish.focusBonus)

        val rewards = RewardsResponse.fromJson(
            JSONObject(
                """
                {
                  "starlight_points": 180,
                  "tree_level": 3,
                  "tree_stage_name": "向阳枝桠",
                  "next_level_points": 650,
                  "rewards": [
                    {
                      "id": "r_1", "couple_id": "c_1", "creator_id": "u_1", "creator_name": "阿明",
                      "title": "周末奶茶", "description": "加双倍小料", "cost_points": 80,
                      "status": "available", "redeemed_by": null, "redeemed_by_name": null,
                      "redeemed_at": null, "fulfilled_at": null, "created_at": 100.0
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertEquals(180, rewards.starlightPoints)
        assertTrue(rewards.rewards.first().isAvailable)

        val focusState = FocusStateResponse.fromJson(
            JSONObject("""{"active": null, "partner_active": null, "today_sessions": [], "today_total_minutes": 50, "partner_today_minutes": 45}""")
        )
        assertEquals(50, focusState.todayTotalMinutes)

        val history = FocusHistoryResponse.fromJson(
            JSONObject("""{"days": [{"date": "2026-12-04", "my_minutes": 50, "partner_minutes": 45, "sessions_count": 2}], "recent_sessions": []}""")
        )
        assertEquals(1, history.days.size)

        val nudges = NudgesResponse.fromJson(JSONObject("""{"items": [], "unread_count": 0}"""))
        assertEquals(0, nudges.unreadCount)
    }

    @Test
    fun energyTreeStagesMatchContract() {
        assertEquals("嫩芽萌动", EnergyTreeProgression.stageForPoints(0).name)
        assertEquals("嫩芽萌动", EnergyTreeProgression.stageForPoints(299).name)
        assertEquals("晨露小苗", EnergyTreeProgression.stageForPoints(300).name)
        assertEquals("晨露小苗", EnergyTreeProgression.stageForPoints(1499).name)
        assertEquals("向阳枝桠", EnergyTreeProgression.stageForPoints(1500).name)
        assertEquals("向阳枝桠", EnergyTreeProgression.stageForPoints(4999).name)
        assertEquals("繁花初绽", EnergyTreeProgression.stageForPoints(5000).name)
        assertEquals("繁花初绽", EnergyTreeProgression.stageForPoints(11999).name)
        assertEquals("星光树冠", EnergyTreeProgression.stageForPoints(12000).name)
        assertEquals("星光树冠", EnergyTreeProgression.stageForPoints(23999).name)
        assertEquals("双星守望树", EnergyTreeProgression.stageForPoints(24000).name)
        assertEquals("双星守望树", EnergyTreeProgression.stageForPoints(31999).name)
        assertEquals(7, EnergyTreeProgression.stageForPoints(32000).level)
        assertEquals("守望年轮·第1圈", EnergyTreeProgression.stageForPoints(32000).name)
        assertEquals(40000, EnergyTreeProgression.stageForPoints(32000).nextPoints)
        assertEquals(8, EnergyTreeProgression.stageForPoints(40000).level)
        assertEquals("守望年轮·第2圈", EnergyTreeProgression.stageForPoints(40000).name)
        assertEquals(48000, EnergyTreeProgression.stageForPoints(40000).nextPoints)

        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(1, 150, 300), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(2, 900, 1500), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(3, 3250, 5000), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(4, 8500, 12000), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(5, 18000, 24000), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(6, 28000, 32000), 0.001f)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(7, 36000, 40000), 0.001f)
        // Fallback when nextLevelPoints <= minPoints
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(6, 28000, 0), 0.001f)
        assertEquals(32000, EnergyTreeProgression.stageForLevel(6).nextPoints)
    }

    @Test
    fun parseEnrichedCoupleSummaryAndFinishFocus() {
        val legacyCouple = CoupleSummary.fromJson(
            JSONObject(
                """
                {
                  "id": "c_legacy",
                  "starlight_points": 420,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗",
                  "next_level_points": 1500,
                  "paired_days": 5,
                  "today_combined_minutes": 40,
                  "co_study_bonus_unlocked": false
                }
                """.trimIndent()
            )
        )
        assertEquals(0, legacyCouple.currentStageMinPoints)
        assertEquals(0, legacyCouple.pointsToNextLevel)
        assertEquals(0, legacyCouple.myTreeFocusMinutes)
        assertEquals(0, legacyCouple.partnerTreeFocusMinutes)
        assertEquals(0, legacyCouple.totalTreeFocusMinutes)
        assertEquals(420, legacyCouple.toTreeSnapshot().growthPoints)

        val enrichedCouple = CoupleSummary.fromJson(
            JSONObject(
                """
                {
                  "id": "c_1",
                  "starlight_points": 380,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗",
                  "next_level_points": 1500,
                  "shared_plan_count": 2,
                  "pending_reward_count": 1,
                  "total_starlight_earned": 620,
                  "paired_days": 8,
                  "today_combined_minutes": 75,
                  "co_study_bonus_unlocked": true,
                  "current_stage_min_points": 300,
                  "points_to_next_level": 880,
                  "my_tree_focus_minutes": 90,
                  "partner_tree_focus_minutes": 60,
                  "total_tree_focus_minutes": 150
                }
                """.trimIndent()
            )
        )
        assertEquals(300, enrichedCouple.currentStageMinPoints)
        assertEquals(880, enrichedCouple.pointsToNextLevel)
        assertEquals(90, enrichedCouple.myTreeFocusMinutes)
        assertEquals(60, enrichedCouple.partnerTreeFocusMinutes)
        assertEquals(150, enrichedCouple.totalTreeFocusMinutes)
        assertEquals(620, enrichedCouple.toTreeSnapshot().growthPoints)

        val enrichedFinish = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": { "id": "f_2", "user_id": "u_1", "subject": "英语", "mode": "pomodoro", "planned_minutes": 25, "status": "completed", "elapsed_seconds": 1500, "earned_points": 30 },
                  "earned_points": 30,
                  "focus_bonus": 5,
                  "co_study_bonus": 20,
                  "starlight_points": 320,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗",
                  "previous_tree_level": 1,
                  "leveled_up": true,
                  "next_level_points": 1500,
                  "total_starlight_earned": 320
                }
                """.trimIndent()
            )
        )
        assertEquals(5, enrichedFinish.focusBonus)
        assertEquals(20, enrichedFinish.coStudyBonus)
        assertEquals(1, enrichedFinish.previousTreeLevel)
        assertTrue(enrichedFinish.leveledUp)
        assertEquals(1500, enrichedFinish.nextLevelPoints)
        assertEquals(320, enrichedFinish.totalStarlightEarned)

        val annualRingFinish = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": { "id": "f_3", "user_id": "u_1", "subject": "论文", "mode": "free", "planned_minutes": 0, "status": "completed", "elapsed_seconds": 3600, "earned_points": 75 },
                  "earned_points": 75,
                  "focus_bonus": 15,
                  "co_study_bonus": 0,
                  "starlight_points": 1200,
                  "tree_level": 7,
                  "tree_stage_name": "守望年轮·第1圈",
                  "previous_tree_level": 6,
                  "leveled_up": true,
                  "next_level_points": 40000,
                  "total_starlight_earned": 32030
                }
                """.trimIndent()
            )
        )
        assertEquals(7, annualRingFinish.treeLevel)
        assertEquals("守望年轮·第1圈", annualRingFinish.treeStageName)
        assertEquals(40000, annualRingFinish.nextLevelPoints)
        assertEquals(32030, annualRingFinish.totalStarlightEarned)
        assertEquals(15, annualRingFinish.focusBonus)
    }

    @Test
    fun parseDualPersonalAndSharedCoStudyPools() {
        val overview = CoupleOverview.fromJson(
            JSONObject(
                """
                {
                  "date": "2026-12-08",
                  "me": {
                    "profile": {
                      "id": "u_1", "username": "alice", "display_name": "小绿",
                      "avatar_emoji": "🦊", "study_goal": "", "daily_target_minutes": 120,
                      "couple_id": "c_1", "starlight_points": 180, "total_starlight_earned": 240
                    },
                    "today_focus_minutes": 45, "today_tasks_done": 2, "today_tasks_total": 3,
                    "streak_days": 5, "active_focus": null, "live_status_text": "等待开始学习"
                  },
                  "partner": {
                    "profile": {
                      "id": "u_2", "username": "bob", "display_name": "小橘",
                      "avatar_emoji": "🐰", "study_goal": "", "daily_target_minutes": 120,
                      "couple_id": "c_1", "starlight_points": 95, "total_starlight_earned": 150
                    },
                    "today_focus_minutes": 30, "today_tasks_done": 1, "today_tasks_total": 2,
                    "streak_days": 4, "active_focus": null, "live_status_text": "等待开始学习"
                  },
                  "couple": {
                    "id": "c_1",
                    "starlight_points": 65,
                    "shared_starlight_points": 65,
                    "my_starlight_points": 180,
                    "partner_starlight_points": 95,
                    "tree_level": 2,
                    "tree_stage_name": "晨露小苗",
                    "next_level_points": 1500,
                    "paired_days": 6,
                    "today_combined_minutes": 75,
                    "today_co_study_minutes": 25,
                    "total_co_study_minutes": 45,
                    "co_study_bonus_unlocked": true,
                    "total_starlight_earned": 455
                  },
                  "unread_nudges": [],
                  "daily_card": {
                    "date": "2026-12-08",
                    "headline": "同桌共学日报",
                    "my_minutes": 45,
                    "partner_minutes": 30,
                    "combined_minutes": 75,
                    "co_study_minutes": 25,
                    "my_tasks_done": 2,
                    "partner_tasks_done": 1,
                    "highlight_text": "今天累计专注 75 分钟，并肩同频共学 25 分钟 ✨"
                  }
                }
                """.trimIndent()
            )
        )
        assertEquals(180, overview.me.profile.starlightPoints)
        assertEquals(240, overview.me.profile.totalStarlightEarned)
        assertEquals(95, overview.partner!!.profile.starlightPoints)
        assertEquals(65, overview.couple!!.sharedStarlightPoints)
        assertEquals(180, overview.couple!!.myStarlightPoints)
        assertEquals(95, overview.couple!!.partnerStarlightPoints)
        assertEquals(25, overview.couple!!.todayCoStudyMinutes)
        assertEquals(45, overview.couple!!.totalCoStudyMinutes)
        assertEquals(25, overview.dailyCard!!.coStudyMinutes)

        val finish = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": {
                    "id": "f_co", "user_id": "u_1", "subject": "高数", "mode": "pomodoro",
                    "planned_minutes": 25, "status": "completed", "elapsed_seconds": 1500,
                    "earned_points": 30, "co_study_minutes": 25, "shared_points_earned": 45
                  },
                  "earned_points": 30,
                  "focus_bonus": 5,
                  "co_study_minutes": 25,
                  "co_study_points": 25,
                  "co_study_bonus": 20,
                  "shared_points_earned": 45,
                  "my_starlight_points": 210,
                  "shared_starlight_points": 110,
                  "starlight_points": 110,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗",
                  "previous_tree_level": 2,
                  "leveled_up": false,
                  "next_level_points": 1500,
                  "total_starlight_earned": 530
                }
                """.trimIndent()
            )
        )
        assertEquals(25, finish.session.coStudyMinutes)
        assertEquals(45, finish.session.sharedPointsEarned)
        assertEquals(25, finish.coStudyMinutes)
        assertEquals(25, finish.coStudyPoints)
        assertEquals(20, finish.coStudyBonus)
        assertEquals(45, finish.sharedPointsEarned)
        assertEquals(210, finish.myStarlightPoints)
        assertEquals(110, finish.sharedStarlightPoints)

        val rewards = RewardsResponse.fromJson(
            JSONObject(
                """
                {
                  "starlight_points": 110,
                  "shared_starlight_points": 110,
                  "my_starlight_points": 210,
                  "partner_starlight_points": 95,
                  "tree_level": 2,
                  "tree_stage_name": "晨露小苗",
                  "next_level_points": 1500,
                  "rewards": [
                    {
                      "id": "r_personal", "couple_id": "c_1", "creator_id": "u_1", "creator_name": "小绿",
                      "title": "奶茶", "description": "", "cost_points": 120, "pool_type": "personal",
                      "status": "available", "redeemed_by": null, "redeemed_by_name": null,
                      "redeemed_at": null, "fulfilled_at": null, "created_at": 100.0, "sort_order": 3
                    },
                    {
                      "id": "r_shared", "couple_id": "c_1", "creator_id": "u_2", "creator_name": "小橘",
                      "title": "双人电影", "description": "", "cost_points": 100, "pool_type": "shared",
                      "status": "redeemed", "redeemed_by": "u_1", "redeemed_by_name": "小绿",
                      "redeemed_at": 150.0, "fulfilled_at": null, "created_at": 101.0
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertEquals(210, rewards.myStarlightPoints)
        assertEquals(95, rewards.partnerStarlightPoints)
        assertEquals(110, rewards.sharedStarlightPoints)
        assertTrue(rewards.rewards[0].isPersonalPool)
        assertFalse(rewards.rewards[0].isSharedPool)
        assertEquals(3, rewards.rewards[0].sortOrder)
        assertFalse(rewards.rewards[0].isRedeemedOrFulfilled)
        assertTrue(rewards.rewards[1].isSharedPool)
        assertEquals(0, rewards.rewards[1].sortOrder)
        assertTrue(rewards.rewards[1].isRedeemedOrFulfilled)
    }

    @Test
    fun parsePlanTaskTimerModeAndLegacyFreeFallback() {
        val plans = PlansResponse.fromJson(
            JSONObject(
                """
                {
                  "date": "2026-12-31",
                  "my_tasks": [
                    {
                      "id": "p_free", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "自由阅读", "category": "阅读", "target_minutes": 0, "timer_mode": "free",
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 100.0
                    },
                    {
                      "id": "p_pomo", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "高数真题", "category": "专业课", "target_minutes": 45, "timer_mode": "pomodoro",
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 101.0
                    },
                    {
                      "id": "p_legacy_free", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "旧版自由任务", "category": "英语", "target_minutes": 25,
                      "due_date": "2026-12-31", "note": "[free]", "my_completed": false,
                      "partner_completed": false, "created_at": 102.0
                    },
                    {
                      "id": "p_legacy_pomo", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "旧版番茄", "category": "刷题", "target_minutes": 30,
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 103.0
                    }
                  ],
                  "partner_tasks": [],
                  "shared_tasks": []
                }
                """.trimIndent()
            )
        )
        assertEquals("free", plans.myTasks[0].timerMode)
        assertTrue(plans.myTasks[0].isFreeTimer)
        assertEquals(0, plans.myTasks[0].targetMinutes)

        assertEquals("pomodoro", plans.myTasks[1].timerMode)
        assertFalse(plans.myTasks[1].isFreeTimer)
        assertEquals(45, plans.myTasks[1].targetMinutes)

        assertEquals("free", plans.myTasks[2].timerMode)
        assertTrue(plans.myTasks[2].isFreeTimer)

        assertEquals("pomodoro", plans.myTasks[3].timerMode)
        assertFalse(plans.myTasks[3].isFreeTimer)
        assertEquals(0, plans.myTasks[3].myFocusedMinutes)
        assertEquals(0, plans.myTasks[3].partnerFocusedMinutes)
    }

    @Test
    fun parsePlanFocusedMinutesAndFinishLinkedPlan() {
        val plans = PlansResponse.fromJson(
            JSONObject(
                """
                {
                  "date": "2026-12-31",
                  "my_tasks": [
                    {
                      "id": "p_pomo", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "高数刷题", "category": "专业课", "target_minutes": 45, "timer_mode": "pomodoro",
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 100.0,
                      "my_focused_minutes": 25, "partner_focused_minutes": 0
                    },
                    {
                      "id": "p_legacy", "couple_id": null, "creator_id": "u_1", "scope": "personal",
                      "title": "旧版接口无专注分钟", "category": "阅读", "target_minutes": 30,
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 101.0
                    }
                  ],
                  "partner_tasks": [
                    {
                      "id": "p_partner", "couple_id": "c_1", "creator_id": "u_2", "scope": "personal",
                      "title": "英语精读", "category": "英语", "target_minutes": 60, "timer_mode": "pomodoro",
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": false, "created_at": 102.0,
                      "my_focused_minutes": 0, "partner_focused_minutes": 40
                    }
                  ],
                  "shared_tasks": [
                    {
                      "id": "p_shared", "couple_id": "c_1", "creator_id": "u_1", "scope": "shared",
                      "title": "共同背单词", "category": "英语", "target_minutes": 0, "timer_mode": "free",
                      "due_date": "2026-12-31", "note": "", "my_completed": false,
                      "partner_completed": true, "created_at": 103.0,
                      "my_focused_minutes": 18, "partner_focused_minutes": 32
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        assertEquals(25, plans.myTasks[0].myFocusedMinutes)
        assertEquals(0, plans.myTasks[0].partnerFocusedMinutes)
        assertEquals(0, plans.myTasks[1].myFocusedMinutes)
        assertEquals(40, plans.partnerTasks[0].partnerFocusedMinutes)
        assertEquals(18, plans.sharedTasks[0].myFocusedMinutes)
        assertEquals(32, plans.sharedTasks[0].partnerFocusedMinutes)
        assertTrue(plans.sharedTasks[0].isFreeTimer)

        val finishWithPlan = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": {
                    "id": "f_plan", "user_id": "u_1", "plan_id": "p_shared",
                    "subject": "共同背单词", "mode": "free", "planned_minutes": 0,
                    "status": "completed", "elapsed_seconds": 1080, "earned_points": 18
                  },
                  "earned_points": 18,
                  "co_study_bonus": 0,
                  "starlight_points": 100,
                  "tree_level": 1,
                  "tree_stage_name": "嫩芽萌动",
                  "linked_plan": {
                    "id": "p_shared",
                    "title": "共同背单词",
                    "scope": "shared",
                    "timer_mode": "free",
                    "target_minutes": 0,
                    "my_completed": false,
                    "my_focused_minutes": 36
                  }
                }
                """.trimIndent()
            )
        )
        assertNotNull(finishWithPlan.linkedPlan)
        assertEquals("p_shared", finishWithPlan.linkedPlan!!.id)
        assertEquals("共同背单词", finishWithPlan.linkedPlan!!.title)
        assertTrue(finishWithPlan.linkedPlan!!.isShared)
        assertTrue(finishWithPlan.linkedPlan!!.isFreeTimer)
        assertEquals(0, finishWithPlan.linkedPlan!!.targetMinutes)
        assertFalse(finishWithPlan.linkedPlan!!.myCompleted)
        assertEquals(36, finishWithPlan.linkedPlan!!.myFocusedMinutes)

        val finishNullPlan = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": { "id": "f_null", "user_id": "u_1", "subject": "高数", "mode": "pomodoro", "planned_minutes": 25, "status": "completed", "elapsed_seconds": 1500, "earned_points": 30 },
                  "earned_points": 30,
                  "co_study_bonus": 0,
                  "starlight_points": 100,
                  "tree_level": 1,
                  "tree_stage_name": "嫩芽萌动",
                  "linked_plan": null
                }
                """.trimIndent()
            )
        )
        assertNull(finishNullPlan.linkedPlan)

        val finishLegacyNoPlanKey = FinishFocusResult.fromJson(
            JSONObject(
                """
                {
                  "session": { "id": "f_legacy", "user_id": "u_1", "subject": "高数", "mode": "pomodoro", "planned_minutes": 25, "status": "completed", "elapsed_seconds": 1500, "earned_points": 30 },
                  "earned_points": 30,
                  "co_study_bonus": 0,
                  "starlight_points": 100,
                  "tree_level": 1,
                  "tree_stage_name": "嫩芽萌动"
                }
                """.trimIndent()
            )
        )
        assertNull(finishLegacyNoPlanKey.linkedPlan)
    }
}
