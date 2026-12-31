package top.tiantaishiju.twinstudy.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import kotlin.math.max
import kotlin.math.min

object TwinConstants {
    const val DEFAULT_SERVER_URL = "https://tiantaishiju.top/twinstudy"
    const val DEBUG_LOCAL_URL = "http://10.0.2.2:47870"
    val AVATAR_EMOJIS = listOf("🦊", "🐰", "🐻", "🐱", "🐼", "🐨", "🦉", "🌱")
    val PLAN_CATEGORIES = listOf("专业课", "英语", "刷题", "阅读", "论文", "其他")
    val FOCUS_SUBJECT_PRESETS = listOf("高数", "英语", "专业课", "刷题", "阅读")
    val POMODORO_PRESETS = listOf(25, 45, 60)
    val PLAN_TARGET_PRESETS = listOf(15, 25, 45, 60, 90, 120)
    val NUDGE_PRESETS = listOf(
        "start_focus" to "该开启第一轮专注啦 ✨",
        "join_room" to "一起进25分钟自习室吧 📚",
        "drink_water" to "喝口水休息一下，我陪你 🍵",
        "cheer_up" to "看到你在认真学，超棒 💛"
    )
}

data class UserProfile(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarEmoji: String,
    val studyGoal: String,
    val dailyTargetMinutes: Int,
    val coupleId: String?,
    val starlightPoints: Int = 0,
    val totalStarlightEarned: Int = 0
) {
    companion object {
        fun fromJson(obj: JSONObject): UserProfile = UserProfile(
            id = obj.optString("id", ""),
            username = obj.optString("username", ""),
            displayName = obj.optString("display_name", obj.optString("username", "")),
            avatarEmoji = obj.optString("avatar_emoji", "🦊").ifBlank { "🦊" },
            studyGoal = obj.optString("study_goal", ""),
            dailyTargetMinutes = obj.optInt("daily_target_minutes", 120),
            coupleId = obj.optNullableString("couple_id"),
            starlightPoints = obj.optInt("starlight_points", 0),
            totalStarlightEarned = obj.optInt("total_starlight_earned", 0)
        )
    }
}

data class FocusSession(
    val id: String,
    val userId: String,
    val coupleId: String?,
    val planId: String?,
    val subject: String,
    val mode: String,
    val plannedMinutes: Int,
    val status: String,
    val startedAt: Double,
    val lastResumedAt: Double,
    val accumulatedSeconds: Int,
    val elapsedSeconds: Int,
    val endedAt: Double?,
    val earnedPoints: Int,
    val note: String,
    val coStudyMinutes: Int = 0,
    val sharedPointsEarned: Int = 0
) {
    val isRunning: Boolean get() = status == "running"
    val isPaused: Boolean get() = status == "paused"
    val isActive: Boolean get() = isRunning || isPaused
    val isPomodoro: Boolean get() = mode == "pomodoro"
    val isBreak: Boolean get() = mode == "break"
    val isCountdown: Boolean get() = isPomodoro || isBreak

    companion object {
        fun fromJson(obj: JSONObject): FocusSession = FocusSession(
            id = obj.optString("id", ""),
            userId = obj.optString("user_id", ""),
            coupleId = obj.optNullableString("couple_id"),
            planId = obj.optNullableString("plan_id"),
            subject = obj.optString("subject", "专注学习"),
            mode = obj.optString("mode", "pomodoro"),
            plannedMinutes = obj.optInt("planned_minutes", 25),
            status = obj.optString("status", "running"),
            startedAt = obj.optDouble("started_at", 0.0),
            lastResumedAt = obj.optDouble("last_resumed_at", 0.0),
            accumulatedSeconds = obj.optInt("accumulated_seconds", 0),
            elapsedSeconds = obj.optInt("elapsed_seconds", 0),
            endedAt = obj.optNullableDouble("ended_at"),
            earnedPoints = obj.optInt("earned_points", 0),
            note = obj.optString("note", ""),
            coStudyMinutes = obj.optInt("co_study_minutes", 0),
            sharedPointsEarned = obj.optInt("shared_points_earned", 0)
        )
    }
}

data class PlanTask(
    val id: String,
    val coupleId: String?,
    val creatorId: String,
    val scope: String,
    val title: String,
    val category: String,
    val targetMinutes: Int,
    val dueDate: String,
    val note: String,
    val myCompleted: Boolean,
    val partnerCompleted: Boolean,
    val createdAt: Double,
    val timerMode: String = "pomodoro",
    val myFocusedMinutes: Int = 0,
    val partnerFocusedMinutes: Int = 0
) {
    val isShared: Boolean get() = scope == "shared"
    val isFreeTimer: Boolean get() = timerMode == "free"

    companion object {
        fun fromJson(obj: JSONObject): PlanTask {
            val note = obj.optString("note", "")
            val rawMode = obj.optString("timer_mode", "").trim().lowercase()
            val resolvedMode = when {
                rawMode == "free" -> "free"
                rawMode == "pomodoro" -> "pomodoro"
                note.contains("[free]") -> "free"
                else -> "pomodoro"
            }
            val defaultMinutes = if (resolvedMode == "free") 0 else 45
            return PlanTask(
                id = obj.optString("id", ""),
                coupleId = obj.optNullableString("couple_id"),
                creatorId = obj.optString("creator_id", ""),
                scope = obj.optString("scope", "personal"),
                title = obj.optString("title", ""),
                category = obj.optString("category", "其他"),
                targetMinutes = obj.optInt("target_minutes", defaultMinutes),
                dueDate = obj.optString("due_date", ""),
                note = note,
                myCompleted = obj.optBoolean("my_completed", false),
                partnerCompleted = obj.optBoolean("partner_completed", false),
                createdAt = obj.optDouble("created_at", 0.0),
                timerMode = resolvedMode,
                myFocusedMinutes = obj.optInt("my_focused_minutes", 0).coerceAtLeast(0),
                partnerFocusedMinutes = obj.optInt("partner_focused_minutes", 0).coerceAtLeast(0)
            )
        }
    }
}

data class NudgeItem(
    val id: String,
    val coupleId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatar: String,
    val receiverId: String,
    val kind: String,
    val presetKey: String?,
    val message: String,
    val createdAt: Double,
    val readAt: Double?,
    val ackReply: String?
) {
    val isRead: Boolean get() = readAt != null

    companion object {
        fun fromJson(obj: JSONObject): NudgeItem = NudgeItem(
            id = obj.optString("id", ""),
            coupleId = obj.optString("couple_id", ""),
            senderId = obj.optString("sender_id", ""),
            senderName = obj.optString("sender_name", ""),
            senderAvatar = obj.optString("sender_avatar", "🐰").ifBlank { "🐰" },
            receiverId = obj.optString("receiver_id", ""),
            kind = obj.optString("kind", "nudge"),
            presetKey = obj.optNullableString("preset_key"),
            message = obj.optString("message", ""),
            createdAt = obj.optDouble("created_at", 0.0),
            readAt = obj.optNullableDouble("read_at"),
            ackReply = obj.optNullableString("ack_reply")
        )
    }
}

data class RewardCoupon(
    val id: String,
    val coupleId: String,
    val creatorId: String,
    val creatorName: String,
    val title: String,
    val description: String,
    val costPoints: Int,
    val status: String,
    val redeemedBy: String?,
    val redeemedByName: String?,
    val redeemedAt: Double?,
    val fulfilledAt: Double?,
    val createdAt: Double,
    val poolType: String = "personal",
    val sortOrder: Int = 0
) {
    val isAvailable: Boolean get() = status == "available"
    val isRedeemed: Boolean get() = status == "redeemed"
    val isFulfilled: Boolean get() = status == "fulfilled"
    val isRedeemedOrFulfilled: Boolean get() = isRedeemed || isFulfilled
    val isSharedPool: Boolean get() = poolType == "shared"
    val isPersonalPool: Boolean get() = !isSharedPool

    companion object {
        fun fromJson(obj: JSONObject): RewardCoupon = RewardCoupon(
            id = obj.optString("id", ""),
            coupleId = obj.optString("couple_id", ""),
            creatorId = obj.optString("creator_id", ""),
            creatorName = obj.optString("creator_name", ""),
            title = obj.optString("title", ""),
            description = obj.optString("description", ""),
            costPoints = obj.optInt("cost_points", 240),
            status = obj.optString("status", "available"),
            redeemedBy = obj.optNullableString("redeemed_by"),
            redeemedByName = obj.optNullableString("redeemed_by_name"),
            redeemedAt = obj.optNullableDouble("redeemed_at"),
            fulfilledAt = obj.optNullableDouble("fulfilled_at"),
            createdAt = obj.optDouble("created_at", 0.0),
            poolType = obj.optString("pool_type", "personal").ifBlank { "personal" },
            sortOrder = obj.optInt("sort_order", 0)
        )
    }
}

data class RedeemRewardResult(
    val reward: RewardCoupon,
    val replacementReward: RewardCoupon?,
    val starlightPoints: Int
)

data class WithdrawRewardResult(
    val refundedPoints: Int,
    val poolType: String,
    val myStarlightPoints: Int,
    val partnerStarlightPoints: Int,
    val sharedStarlightPoints: Int
) {
    companion object {
        fun fromJson(obj: JSONObject): WithdrawRewardResult = WithdrawRewardResult(
            refundedPoints = obj.optInt("refunded_points", 0),
            poolType = obj.optString("pool_type", "personal").ifBlank { "personal" },
            myStarlightPoints = obj.optInt("my_starlight_points", 0),
            partnerStarlightPoints = obj.optInt("partner_starlight_points", 0),
            sharedStarlightPoints = obj.optInt("shared_starlight_points", 0)
        )
    }
}

data class CoupleSummary(
    val id: String,
    val starlightPoints: Int,
    val treeLevel: Int,
    val treeStageName: String,
    val nextLevelPoints: Int,
    val pairedDays: Int,
    val todayCombinedMinutes: Int,
    val coStudyBonusUnlocked: Boolean,
    val sharedPlanCount: Int? = null,
    val pendingRewardCount: Int? = null,
    val totalStarlightEarned: Int? = null,
    val currentStageMinPoints: Int = 0,
    val pointsToNextLevel: Int = 0,
    val myTreeFocusMinutes: Int = 0,
    val partnerTreeFocusMinutes: Int = 0,
    val totalTreeFocusMinutes: Int = 0,
    val sharedStarlightPoints: Int = starlightPoints,
    val myStarlightPoints: Int = 0,
    val partnerStarlightPoints: Int = 0,
    val todayCoStudyMinutes: Int = 0,
    val totalCoStudyMinutes: Int = 0
) {
    fun toTreeSnapshot(): TreeSyncSnapshot = TreeSyncSnapshot(
        coupleId = id,
        treeLevel = treeLevel,
        growthPoints = totalStarlightEarned ?: starlightPoints
    )

    companion object {
        fun fromJson(obj: JSONObject): CoupleSummary {
            val sharedPts = if (obj.has("shared_starlight_points") && !obj.isNull("shared_starlight_points")) {
                obj.optInt("shared_starlight_points", 0)
            } else {
                obj.optInt("starlight_points", 0)
            }
            return CoupleSummary(
                id = obj.optString("id", ""),
                starlightPoints = obj.optInt("starlight_points", sharedPts),
                treeLevel = obj.optInt("tree_level", 1),
                treeStageName = obj.optString("tree_stage_name", "嫩芽萌动"),
                nextLevelPoints = obj.optInt("next_level_points", 300),
                pairedDays = obj.optInt("paired_days", 1),
                todayCombinedMinutes = obj.optInt("today_combined_minutes", 0),
                coStudyBonusUnlocked = obj.optBoolean("co_study_bonus_unlocked", false),
                sharedPlanCount = if (obj.isNull("shared_plan_count")) null else obj.getInt("shared_plan_count"),
                pendingRewardCount = if (obj.isNull("pending_reward_count")) null else obj.getInt("pending_reward_count"),
                totalStarlightEarned = if (obj.isNull("total_starlight_earned")) null else obj.getInt("total_starlight_earned"),
                currentStageMinPoints = obj.optInt("current_stage_min_points", 0),
                pointsToNextLevel = obj.optInt("points_to_next_level", 0),
                myTreeFocusMinutes = obj.optInt("my_tree_focus_minutes", 0),
                partnerTreeFocusMinutes = obj.optInt("partner_tree_focus_minutes", 0),
                totalTreeFocusMinutes = obj.optInt("total_tree_focus_minutes", 0),
                sharedStarlightPoints = sharedPts,
                myStarlightPoints = obj.optInt("my_starlight_points", 0),
                partnerStarlightPoints = obj.optInt("partner_starlight_points", 0),
                todayCoStudyMinutes = obj.optInt("today_co_study_minutes", 0),
                totalCoStudyMinutes = obj.optInt("total_co_study_minutes", 0)
            )
        }
    }
}

data class PartnerSlotSummary(
    val profile: UserProfile,
    val todayFocusMinutes: Int,
    val todayTasksDone: Int,
    val todayTasksTotal: Int,
    val streakDays: Int,
    val activeFocus: FocusSession?,
    val liveStatusText: String
) {
    companion object {
        fun fromJson(obj: JSONObject): PartnerSlotSummary = PartnerSlotSummary(
            profile = UserProfile.fromJson(obj.optJSONObject("profile") ?: JSONObject()),
            todayFocusMinutes = obj.optInt("today_focus_minutes", 0),
            todayTasksDone = obj.optInt("today_tasks_done", 0),
            todayTasksTotal = obj.optInt("today_tasks_total", 0),
            streakDays = obj.optInt("streak_days", 0),
            activeFocus = obj.optJSONObject("active_focus")?.let { FocusSession.fromJson(it) },
            liveStatusText = obj.optString("live_status_text", "休息中")
        )
    }
}

data class DailyCard(
    val date: String,
    val headline: String,
    val myMinutes: Int,
    val partnerMinutes: Int,
    val combinedMinutes: Int,
    val myTasksDone: Int,
    val partnerTasksDone: Int,
    val highlightText: String,
    val coStudyMinutes: Int = 0
) {
    companion object {
        fun fromJson(obj: JSONObject): DailyCard = DailyCard(
            date = obj.optString("date", ""),
            headline = obj.optString("headline", "今日共学日报"),
            myMinutes = obj.optInt("my_minutes", 0),
            partnerMinutes = obj.optInt("partner_minutes", 0),
            combinedMinutes = obj.optInt("combined_minutes", 0),
            myTasksDone = obj.optInt("my_tasks_done", 0),
            partnerTasksDone = obj.optInt("partner_tasks_done", 0),
            highlightText = obj.optString("highlight_text", ""),
            coStudyMinutes = obj.optInt("co_study_minutes", 0)
        )
    }
}

data class CoupleOverview(
    val date: String,
    val me: PartnerSlotSummary,
    val partner: PartnerSlotSummary?,
    val couple: CoupleSummary?,
    val unreadNudges: List<NudgeItem>,
    val dailyCard: DailyCard?
) {
    companion object {
        fun fromJson(obj: JSONObject): CoupleOverview = CoupleOverview(
            date = obj.optString("date", ""),
            me = PartnerSlotSummary.fromJson(obj.optJSONObject("me") ?: JSONObject()),
            partner = obj.optJSONObject("partner")?.let { PartnerSlotSummary.fromJson(it) },
            couple = obj.optJSONObject("couple")?.let { CoupleSummary.fromJson(it) },
            unreadNudges = obj.optJSONArray("unread_nudges").toList { NudgeItem.fromJson(it) },
            dailyCard = obj.optJSONObject("daily_card")?.let { DailyCard.fromJson(it) }
        )
    }
}

data class PlansResponse(
    val date: String,
    val myTasks: List<PlanTask>,
    val partnerTasks: List<PlanTask>,
    val sharedTasks: List<PlanTask>
) {
    companion object {
        fun fromJson(obj: JSONObject): PlansResponse = PlansResponse(
            date = obj.optString("date", ""),
            myTasks = obj.optJSONArray("my_tasks").toList { PlanTask.fromJson(it) },
            partnerTasks = obj.optJSONArray("partner_tasks").toList { PlanTask.fromJson(it) },
            sharedTasks = obj.optJSONArray("shared_tasks").toList { PlanTask.fromJson(it) }
        )
    }
}

data class FocusStateResponse(
    val active: FocusSession?,
    val partnerActive: FocusSession?,
    val todaySessions: List<FocusSession>,
    val todayTotalMinutes: Int,
    val partnerTodayMinutes: Int
) {
    companion object {
        fun fromJson(obj: JSONObject): FocusStateResponse = FocusStateResponse(
            active = obj.optJSONObject("active")?.let { FocusSession.fromJson(it) },
            partnerActive = obj.optJSONObject("partner_active")?.let { FocusSession.fromJson(it) },
            todaySessions = obj.optJSONArray("today_sessions").toList { FocusSession.fromJson(it) },
            todayTotalMinutes = obj.optInt("today_total_minutes", 0),
            partnerTodayMinutes = obj.optInt("partner_today_minutes", 0)
        )
    }
}

data class FocusHistoryDay(
    val date: String,
    val myMinutes: Int,
    val partnerMinutes: Int,
    val sessionsCount: Int
) {
    companion object {
        fun fromJson(obj: JSONObject): FocusHistoryDay = FocusHistoryDay(
            date = obj.optString("date", ""),
            myMinutes = obj.optInt("my_minutes", 0),
            partnerMinutes = obj.optInt("partner_minutes", 0),
            sessionsCount = obj.optInt("sessions_count", 0)
        )
    }
}

data class FocusHistoryResponse(
    val days: List<FocusHistoryDay>,
    val recentSessions: List<FocusSession>
) {
    companion object {
        fun fromJson(obj: JSONObject): FocusHistoryResponse = FocusHistoryResponse(
            days = obj.optJSONArray("days").toList { FocusHistoryDay.fromJson(it) },
            recentSessions = obj.optJSONArray("recent_sessions").toList { FocusSession.fromJson(it) }
        )
    }
}

data class LinkedPlanSummary(
    val id: String,
    val title: String,
    val scope: String,
    val timerMode: String,
    val targetMinutes: Int,
    val myCompleted: Boolean,
    val myFocusedMinutes: Int
) {
    val isShared: Boolean get() = scope == "shared"
    val isFreeTimer: Boolean get() = timerMode == "free"

    companion object {
        fun fromJson(obj: JSONObject): LinkedPlanSummary {
            val rawMode = obj.optString("timer_mode", "").trim().lowercase()
            val resolvedMode = if (rawMode == "free") "free" else "pomodoro"
            val defaultMinutes = if (resolvedMode == "free") 0 else 45
            return LinkedPlanSummary(
                id = obj.optString("id", ""),
                title = obj.optString("title", ""),
                scope = obj.optString("scope", "personal"),
                timerMode = resolvedMode,
                targetMinutes = obj.optInt("target_minutes", defaultMinutes).coerceAtLeast(0),
                myCompleted = obj.optBoolean("my_completed", false),
                myFocusedMinutes = obj.optInt("my_focused_minutes", 0).coerceAtLeast(0)
            )
        }
    }
}

data class FinishFocusResult(
    val session: FocusSession,
    val earnedPoints: Int,
    val coStudyBonus: Int,
    val starlightPoints: Int,
    val treeLevel: Int,
    val treeStageName: String,
    val previousTreeLevel: Int = treeLevel,
    val leveledUp: Boolean = false,
    val nextLevelPoints: Int = EnergyTreeProgression.stageForLevel(treeLevel).nextPoints,
    val totalStarlightEarned: Int? = null,
    val focusBonus: Int = 0,
    val isAutoCompleted: Boolean = false,
    val coStudyMinutes: Int = 0,
    val coStudyPoints: Int = 0,
    val sharedPointsEarned: Int = coStudyPoints + coStudyBonus,
    val myStarlightPoints: Int = 0,
    val sharedStarlightPoints: Int = starlightPoints,
    val linkedPlan: LinkedPlanSummary? = null
) {
    companion object {
        fun fromJson(obj: JSONObject): FinishFocusResult {
            val level = obj.optInt("tree_level", 1)
            val fallbackNext = EnergyTreeProgression.stageForLevel(level).nextPoints
            val coBonus = obj.optInt("co_study_bonus", 0)
            val coPts = obj.optInt("co_study_points", 0)
            val sharedDelta = if (obj.has("shared_points_earned") && !obj.isNull("shared_points_earned")) {
                obj.optInt("shared_points_earned", coPts + coBonus)
            } else {
                coPts + coBonus
            }
            val sharedBal = if (obj.has("shared_starlight_points") && !obj.isNull("shared_starlight_points")) {
                obj.optInt("shared_starlight_points", 0)
            } else {
                obj.optInt("starlight_points", 0)
            }
            val parsedLinkedPlan = obj.optJSONObject("linked_plan")
                ?.let { LinkedPlanSummary.fromJson(it) }
                ?.takeIf { it.id.isNotBlank() }
            return FinishFocusResult(
                session = FocusSession.fromJson(obj.optJSONObject("session") ?: JSONObject()),
                earnedPoints = obj.optInt("earned_points", 0),
                coStudyBonus = coBonus,
                starlightPoints = obj.optInt("starlight_points", sharedBal),
                treeLevel = level,
                treeStageName = obj.optString("tree_stage_name", "嫩芽萌动"),
                previousTreeLevel = if (obj.isNull("previous_tree_level")) level else obj.optInt("previous_tree_level", level),
                leveledUp = obj.optBoolean("leveled_up", false),
                nextLevelPoints = if (obj.isNull("next_level_points")) fallbackNext else obj.optInt("next_level_points", fallbackNext),
                totalStarlightEarned = if (obj.isNull("total_starlight_earned")) null else obj.getInt("total_starlight_earned"),
                focusBonus = obj.optInt("focus_bonus", 0),
                coStudyMinutes = obj.optInt("co_study_minutes", 0),
                coStudyPoints = coPts,
                sharedPointsEarned = sharedDelta,
                myStarlightPoints = obj.optInt("my_starlight_points", 0),
                sharedStarlightPoints = sharedBal,
                linkedPlan = parsedLinkedPlan
            )
        }
    }
}

data class RewardsResponse(
    val starlightPoints: Int,
    val treeLevel: Int,
    val treeStageName: String,
    val nextLevelPoints: Int,
    val rewards: List<RewardCoupon>,
    val sharedStarlightPoints: Int = starlightPoints,
    val myStarlightPoints: Int = 0,
    val partnerStarlightPoints: Int = 0
) {
    companion object {
        fun fromJson(obj: JSONObject): RewardsResponse {
            val sharedPts = if (obj.has("shared_starlight_points") && !obj.isNull("shared_starlight_points")) {
                obj.optInt("shared_starlight_points", 0)
            } else {
                obj.optInt("starlight_points", 0)
            }
            return RewardsResponse(
                starlightPoints = obj.optInt("starlight_points", sharedPts),
                treeLevel = obj.optInt("tree_level", 1),
                treeStageName = obj.optString("tree_stage_name", "嫩芽萌动"),
                nextLevelPoints = obj.optInt("next_level_points", 300),
                rewards = obj.optJSONArray("rewards").toList { RewardCoupon.fromJson(it) },
                sharedStarlightPoints = sharedPts,
                myStarlightPoints = obj.optInt("my_starlight_points", 0),
                partnerStarlightPoints = obj.optInt("partner_starlight_points", 0)
            )
        }
    }
}

data class NudgesResponse(
    val items: List<NudgeItem>,
    val unreadCount: Int
) {
    companion object {
        fun fromJson(obj: JSONObject): NudgesResponse = NudgesResponse(
            items = obj.optJSONArray("items").toList { NudgeItem.fromJson(it) },
            unreadCount = obj.optInt("unread_count", 0)
        )
    }
}

data class InviteResponse(
    val code: String,
    val expiresAt: Double
) {
    companion object {
        fun fromJson(obj: JSONObject): InviteResponse = InviteResponse(
            code = obj.optString("code", ""),
            expiresAt = obj.optDouble("expires_at", 0.0)
        )
    }
}

data class AuthResult(
    val token: String,
    val user: UserProfile
) {
    companion object {
        fun fromJson(obj: JSONObject): AuthResult = AuthResult(
            token = obj.optString("token", ""),
            user = UserProfile.fromJson(obj.optJSONObject("user") ?: JSONObject())
        )
    }
}

data class MeResponse(
    val user: UserProfile,
    val couple: CoupleSummary?
) {
    companion object {
        fun fromJson(obj: JSONObject): MeResponse = MeResponse(
            user = UserProfile.fromJson(obj.optJSONObject("user") ?: JSONObject()),
            couple = obj.optJSONObject("couple")?.let { CoupleSummary.fromJson(it) }
        )
    }
}

enum class PlanFilter(val label: String) {
    ALL("全部"),
    SHARED("共同约定"),
    MINE("我的"),
    PARTNER("Ta 的")
}

enum class RewardFilter(val label: String) {
    ALL("全部"),
    AVAILABLE("可兑换"),
    REDEEMED("待兑现"),
    FULFILLED("已兑现")
}

enum class RewardPoolFilter(val label: String) {
    ALL("全部"),
    PERSONAL("普通·个人"),
    SHARED("特殊·共同")
}

enum class RewardsTab(val label: String) {
    SHELF("兑换货架"),
    VAULT("已兑券夹")
}

enum class RedeemedPoolFilter(val label: String) {
    ALL("全部"),
    PENDING("待兑现"),
    FULFILLED("已兑现")
}

object RewardCatalog {
    private fun statusRank(reward: RewardCoupon): Int = when {
        reward.isRedeemed -> 0
        reward.isAvailable -> 1
        else -> 2
    }

    fun filterAndSort(rewards: List<RewardCoupon>, filter: RewardFilter): List<RewardCoupon> {
        val filtered = when (filter) {
            RewardFilter.ALL -> rewards
            RewardFilter.AVAILABLE -> rewards.filter { it.isAvailable }
            RewardFilter.REDEEMED -> rewards.filter { it.isRedeemed }
            RewardFilter.FULFILLED -> rewards.filter { it.isFulfilled }
        }
        return filtered.sortedWith(
            compareBy<RewardCoupon> { statusRank(it) }
                .thenByDescending { it.sortOrder }
                .thenByDescending { it.createdAt }
                .thenBy { it.id }
        )
    }

    fun filterByPool(rewards: List<RewardCoupon>, poolFilter: RewardPoolFilter): List<RewardCoupon> {
        return when (poolFilter) {
            RewardPoolFilter.ALL -> rewards
            RewardPoolFilter.PERSONAL -> rewards.filter { it.isPersonalPool }
            RewardPoolFilter.SHARED -> rewards.filter { it.isSharedPool }
        }
    }

    fun availableShelf(
        rewards: List<RewardCoupon>,
        poolFilter: RewardPoolFilter = RewardPoolFilter.ALL
    ): List<RewardCoupon> {
        return filterByPool(rewards.filter { it.isAvailable }, poolFilter).sortedWith(
            compareByDescending<RewardCoupon> { it.sortOrder }
                .thenByDescending { it.createdAt }
                .thenBy { it.id }
        )
    }

    fun redeemedVault(
        rewards: List<RewardCoupon>,
        filter: RedeemedPoolFilter = RedeemedPoolFilter.ALL
    ): List<RewardCoupon> {
        val vaultItems = when (filter) {
            RedeemedPoolFilter.ALL -> rewards.filter { it.isRedeemedOrFulfilled }
            RedeemedPoolFilter.PENDING -> rewards.filter { it.isRedeemed }
            RedeemedPoolFilter.FULFILLED -> rewards.filter { it.isFulfilled }
        }
        return vaultItems.sortedWith(
            compareBy<RewardCoupon> { if (it.isRedeemed) 0 else 1 }
                .thenByDescending {
                    if (it.isFulfilled) {
                        it.fulfilledAt ?: it.redeemedAt ?: it.createdAt
                    } else {
                        it.redeemedAt ?: it.createdAt
                    }
                }
                .thenByDescending { it.createdAt }
                .thenBy { it.id }
        )
    }

    fun pendingCount(rewards: List<RewardCoupon>): Int = rewards.count { it.isRedeemed }

    fun fulfilledCount(rewards: List<RewardCoupon>): Int = rewards.count { it.isFulfilled }

    fun moveItem(list: List<RewardCoupon>, fromIndex: Int, toIndex: Int): List<RewardCoupon> {
        if (fromIndex == toIndex || fromIndex !in list.indices || toIndex !in list.indices) {
            return list
        }
        val mutable = list.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun applyLocalShelfOrder(
        allRewards: List<RewardCoupon>,
        orderedSubsetIds: List<String>
    ): List<RewardCoupon> {
        if (orderedSubsetIds.size < 2 || orderedSubsetIds.toSet().size != orderedSubsetIds.size) {
            return allRewards
        }
        val currentShelfIds = availableShelf(allRewards).map { it.id }
        val subsetSet = orderedSubsetIds.toSet()
        if (!subsetSet.all { it in currentShelfIds }) {
            return allRewards
        }
        val positions = currentShelfIds.indices.filter { currentShelfIds[it] in subsetSet }
        if (positions.size != orderedSubsetIds.size) {
            return allRewards
        }
        val newOrder = currentShelfIds.toMutableList()
        positions.zip(orderedSubsetIds).forEach { (pos, id) ->
            newOrder[pos] = id
        }
        val sortById = newOrder.mapIndexed { idx, id -> id to (newOrder.size - idx) }.toMap()
        return allRewards.map { coupon ->
            val nextSort = sortById[coupon.id]
            if (coupon.isAvailable && nextSort != null) coupon.copy(sortOrder = nextSort) else coupon
        }
    }
}

object PlanFiltering {
    fun filterTasks(
        plans: PlansResponse?,
        myUserId: String,
        filter: PlanFilter
    ): List<PlanTask> {
        if (plans == null) return emptyList()
        val dedupShared = LinkedHashMap<String, PlanTask>()
        plans.sharedTasks.forEach { dedupShared[it.id] = it }
        val sharedIds = dedupShared.keys

        val raw = when (filter) {
            PlanFilter.ALL -> {
                val combined = LinkedHashMap<String, PlanTask>()
                plans.sharedTasks.forEach { combined[it.id] = it }
                plans.myTasks.forEach { combined[it.id] = it }
                plans.partnerTasks.forEach { combined[it.id] = it }
                combined.values.toList()
            }
            PlanFilter.SHARED -> dedupShared.values.toList()
            PlanFilter.MINE -> {
                val combined = LinkedHashMap<String, PlanTask>()
                plans.myTasks.filter { !it.isShared || it.creatorId == myUserId || it.id !in sharedIds }
                    .forEach { combined[it.id] = it }
                plans.sharedTasks.forEach { combined[it.id] = it }
                combined.values.toList()
            }
            PlanFilter.PARTNER -> {
                plans.partnerTasks
            }
        }

        val isCompleted: (PlanTask) -> Boolean = if (filter == PlanFilter.PARTNER) {
            { it.partnerCompleted }
        } else {
            { it.myCompleted }
        }

        return raw.sortedWith(
            compareBy<PlanTask> { if (isCompleted(it)) 1 else 0 }
                .thenBy { it.createdAt }
        )
    }
}

object TimerMath {
    const val MAX_FREE_SECONDS = 240 * 60

    fun maxSecondsFor(session: FocusSession): Int {
        return if (session.isCountdown) {
            max(60, session.plannedMinutes * 60)
        } else {
            MAX_FREE_SECONDS
        }
    }

    fun computeLiveElapsedSeconds(
        session: FocusSession,
        nowElapsedRealtimeMs: Long,
        anchorElapsedRealtimeMs: Long,
        anchorBaseSeconds: Int
    ): Int {
        val cap = maxSecondsFor(session)
        if (!session.isRunning) {
            return session.elapsedSeconds.coerceIn(0, cap)
        }
        val deltaSeconds = max(0L, (nowElapsedRealtimeMs - anchorElapsedRealtimeMs) / 1000L).toInt()
        return (anchorBaseSeconds + deltaSeconds).coerceIn(0, cap)
    }

    fun computeRemainingSeconds(session: FocusSession, liveElapsedSeconds: Int): Int {
        if (!session.isCountdown) return 0
        val target = max(60, session.plannedMinutes * 60)
        return max(0, target - liveElapsedSeconds)
    }

    fun computeDisplaySeconds(session: FocusSession, liveElapsedSeconds: Int): Int {
        return if (session.isCountdown) {
            computeRemainingSeconds(session, liveElapsedSeconds)
        } else {
            liveElapsedSeconds.coerceIn(0, MAX_FREE_SECONDS)
        }
    }

    fun isPomodoroReachedZero(session: FocusSession, liveElapsedSeconds: Int): Boolean {
        return session.isPomodoro && session.isRunning &&
            session.plannedMinutes > 0 &&
            liveElapsedSeconds >= session.plannedMinutes * 60
    }

    fun progressFraction(session: FocusSession, liveElapsedSeconds: Int): Float {
        return if (session.isCountdown) {
            val total = max(1, session.plannedMinutes * 60)
            (liveElapsedSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else {
            val cycleSeconds = liveElapsedSeconds % 3600
            if (liveElapsedSeconds > 0 && cycleSeconds == 0) 1f
            else (cycleSeconds / 3600f).coerceIn(0f, 1f)
        }
    }

    fun formatClock(totalSeconds: Int): String {
        val safe = max(0, totalSeconds)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    data class LiveStarlightEstimate(
        val elapsedMinutes: Int,
        val estimatedPersonalPoints: Int,
        val currentBonus: Int,
        val nextMilestoneMinutes: Int?,
        val minutesToNextMilestone: Int?,
        val nextMilestoneBonus: Int?
    )

    fun focusDurationBonus(minutes: Int): Int = when {
        minutes >= 60 -> 15
        minutes >= 45 -> 10
        minutes >= 25 -> 5
        else -> 0
    }

    fun estimateLiveStarlight(elapsedSeconds: Int): LiveStarlightEstimate {
        val mins = max(0, elapsedSeconds) / 60
        val bonus = focusDurationBonus(mins)
        val personal = if (mins > 0) mins + bonus else 0
        return when {
            mins < 25 -> LiveStarlightEstimate(mins, personal, bonus, 25, 25 - mins, 5)
            mins < 45 -> LiveStarlightEstimate(mins, personal, bonus, 45, 45 - mins, 10)
            mins < 60 -> LiveStarlightEstimate(mins, personal, bonus, 60, 60 - mins, 15)
            else -> LiveStarlightEstimate(mins, personal, bonus, null, null, null)
        }
    }
}

data class PomodoroBreakState(
    val id: String,
    val totalSeconds: Int,
    val endEpochMs: Long,
    val isLongBreak: Boolean,
    val completedRoundInCycle: Int,
    val lastSubject: String,
    val lastPlannedMinutes: Int
) {
    val plannedMinutes: Int get() = (totalSeconds / 60).coerceAtLeast(1)

    fun remainingSeconds(nowEpochMs: Long): Int {
        if (endEpochMs <= nowEpochMs) return 0
        return ((endEpochMs - nowEpochMs + 999L) / 1000L).toInt().coerceIn(0, totalSeconds)
    }

    fun elapsedSeconds(nowEpochMs: Long): Int {
        return (totalSeconds - remainingSeconds(nowEpochMs)).coerceIn(0, totalSeconds)
    }

    fun progressFraction(nowEpochMs: Long): Float {
        if (totalSeconds <= 0) return 1f
        return (elapsedSeconds(nowEpochMs).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    }
}

object PomodoroBreakCycle {
    const val SHORT_BREAK_SECONDS = 5 * 60
    const val LONG_BREAK_SECONDS = 15 * 60
    const val ROUNDS_PER_LONG_BREAK = 4

    data class AdvanceResult(
        val nextStoredCount: Int,
        val completedRoundInCycle: Int,
        val isLongBreak: Boolean,
        val durationSeconds: Int
    )

    fun normalizedCountForDate(storedCount: Int, storedDate: String?, todayDate: String): Int {
        if (storedDate != todayDate) return 0
        return storedCount.coerceIn(0, ROUNDS_PER_LONG_BREAK - 1)
    }

    fun advanceOnNaturalCompletion(
        storedCount: Int,
        storedDate: String?,
        todayDate: String
    ): AdvanceResult {
        val current = normalizedCountForDate(storedCount, storedDate, todayDate)
        val completedRound = current + 1
        val isLong = completedRound >= ROUNDS_PER_LONG_BREAK
        return AdvanceResult(
            nextStoredCount = if (isLong) 0 else completedRound,
            completedRoundInCycle = completedRound,
            isLongBreak = isLong,
            durationSeconds = if (isLong) LONG_BREAK_SECONDS else SHORT_BREAK_SECONDS
        )
    }
}

object EnergyTreeProgression {
    const val RING_BASE_POINTS = 24_000
    const val RING_STEP_POINTS = 8_000

    data class Stage(
        val level: Int,
        val name: String,
        val minPoints: Int,
        val nextPoints: Int
    )

    val stages = listOf(
        Stage(1, "嫩芽萌动", 0, 300),
        Stage(2, "晨露小苗", 300, 1500),
        Stage(3, "向阳枝桠", 1500, 5000),
        Stage(4, "繁花初绽", 5000, 12000),
        Stage(5, "星光树冠", 12000, 24000),
        Stage(6, "双星守望树", 24000, 32000)
    )

    fun stageForLevel(level: Int): Stage {
        if (level <= 1) return stages.first()
        if (level <= stages.size) return stages[level - 1]
        val extraRings = level - stages.size
        val minPts = RING_BASE_POINTS + extraRings * RING_STEP_POINTS
        return Stage(
            level = level,
            name = "守望年轮·第${extraRings}圈",
            minPoints = minPts,
            nextPoints = minPts + RING_STEP_POINTS
        )
    }

    fun stageForPoints(totalEarned: Int): Stage {
        val safe = max(0, totalEarned)
        if (safe >= RING_BASE_POINTS) {
            val extraRings = (safe - RING_BASE_POINTS) / RING_STEP_POINTS
            return stageForLevel(stages.size + extraRings)
        }
        return stages.lastOrNull { safe >= it.minPoints } ?: stages.first()
    }

    fun levelProgressFraction(treeLevel: Int, starlightPoints: Int, nextLevelPoints: Int): Float {
        val currentStage = stageForLevel(treeLevel)
        val effectiveNext = if (nextLevelPoints > currentStage.minPoints) {
            nextLevelPoints
        } else {
            currentStage.nextPoints
        }
        val span = max(1, effectiveNext - currentStage.minPoints)
        val clamped = max(0, starlightPoints - currentStage.minPoints)
        return min(1f, clamped.toFloat() / span.toFloat())
    }
}

enum class TwinHapticEvent {
    TAP_LIGHT,
    TASK_CHECK,
    FOCUS_START,
    FOCUS_PAUSE_RESUME,
    FOCUS_SETTLE,
    TREE_LEVEL_UP,
    WARNING_REJECT
}

enum class TreeVisualCue {
    NONE,
    NOURISH_GLOW,
    STAGE_UP_BURST
}

data class TreeSyncSnapshot(
    val coupleId: String,
    val treeLevel: Int,
    val growthPoints: Int
)

data class TreeFeedbackCue(
    val haptic: TwinHapticEvent?,
    val visual: TreeVisualCue,
    val leveledUpTo: Int?
)

object TwinFeedbackEngine {
    fun evaluateTreeTransition(
        previous: TreeSyncSnapshot?,
        current: TreeSyncSnapshot?
    ): TreeFeedbackCue {
        if (current == null) {
            return TreeFeedbackCue(null, TreeVisualCue.NONE, null)
        }
        if (previous == null || previous.coupleId != current.coupleId) {
            return TreeFeedbackCue(null, TreeVisualCue.NONE, null)
        }
        if (current.treeLevel > previous.treeLevel) {
            return TreeFeedbackCue(
                haptic = TwinHapticEvent.TREE_LEVEL_UP,
                visual = TreeVisualCue.STAGE_UP_BURST,
                leveledUpTo = current.treeLevel
            )
        }
        if (current.growthPoints > previous.growthPoints) {
            return TreeFeedbackCue(
                haptic = null,
                visual = TreeVisualCue.NOURISH_GLOW,
                leveledUpTo = null
            )
        }
        return TreeFeedbackCue(null, TreeVisualCue.NONE, null)
    }

    fun evaluateFocusSettleCue(
        lastProcessedSessionId: String?,
        result: FinishFocusResult?,
        lastCelebratedTreeLevel: Int = 0,
        timerVibrationEnabled: Boolean = false
    ): TwinHapticEvent? {
        if (result == null || result.session.id == lastProcessedSessionId) {
            return null
        }
        if (result.isAutoCompleted && !timerVibrationEnabled) {
            return null
        }
        if (result.leveledUp) {
            return if (result.treeLevel > lastCelebratedTreeLevel) TwinHapticEvent.TREE_LEVEL_UP else null
        }
        return TwinHapticEvent.FOCUS_SETTLE
    }
}

object UrlSanitizer {
    fun sanitize(raw: String, isDebugBuild: Boolean): Result<String> {
        val trimmed = raw.trim().replace(Regex("/+$"), "")
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("请输入服务器地址"))
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("服务器地址格式无效"))
        val scheme = uri.scheme?.lowercase() ?: ""
        val host = uri.host?.lowercase() ?: ""
        val allowedLocal = isDebugBuild && scheme == "http" && host in setOf("10.0.2.2", "127.0.0.1", "localhost")
        if ((scheme != "https" && !allowedLocal) || host.isBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
            return Result.failure(
                IllegalArgumentException(
                    if (isDebugBuild) "请输入有效的 HTTPS 地址（调试模式允许 10.0.2.2 / localhost）"
                    else "正式版仅支持安全的 HTTPS 服务器地址"
                )
            )
        }
        return Result.success(trimmed)
    }
}

object NudgeDeduplicator {
    const val MAX_SEEN = 100

    fun filterUnseen(unread: List<NudgeItem>, seenIds: List<String>): List<NudgeItem> {
        val seenSet = seenIds.toHashSet()
        return unread.filter { it.id.isNotBlank() && it.id !in seenSet }
    }

    fun appendSeen(existing: List<String>, newlySeen: List<String>): List<String> {
        if (newlySeen.isEmpty()) return existing.takeLast(MAX_SEEN)
        val ordered = LinkedHashSet<String>(existing.size + newlySeen.size)
        ordered.addAll(existing)
        ordered.addAll(newlySeen)
        val list = ordered.toList()
        return if (list.size > MAX_SEEN) list.takeLast(MAX_SEEN) else list
    }
}

private fun JSONObject.optNullableString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key, "")
    return value.ifEmpty { null }
}

private fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return optDouble(key)
}

private inline fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    val list = ArrayList<T>(length())
    for (i in 0 until length()) {
        val obj = optJSONObject(i) ?: continue
        list.add(mapper(obj))
    }
    return list
}
