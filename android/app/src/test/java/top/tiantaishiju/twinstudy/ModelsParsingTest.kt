package top.tiantaishiju.twinstudy

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.CoupleOverview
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
        assertEquals("晨露小苗", EnergyTreeProgression.stageForPoints(100).name)
        assertEquals("向阳枝桠", EnergyTreeProgression.stageForPoints(300).name)
        assertEquals("繁花初绽", EnergyTreeProgression.stageForPoints(650).name)
        assertEquals("星光树冠", EnergyTreeProgression.stageForPoints(1200).name)
        assertEquals("双星守望树", EnergyTreeProgression.stageForPoints(2000).name)
        assertEquals(0.5f, EnergyTreeProgression.levelProgressFraction(2, 200, 300), 0.001f)
    }
}
