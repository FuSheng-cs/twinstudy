package top.tiantaishiju.twinstudy.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class ApiException(
    val statusCode: Int,
    override val message: String,
    val retryAfterSeconds: Int? = null
) : IOException(message) {
    val isUnauthorized: Boolean get() = statusCode == 401
}

class ApiClient(
    private val sessionStore: SessionStore,
    private val onUnauthorized: () -> Unit = {}
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private fun baseUrl(): String = sessionStore.getServerUrl().trim().replace(Regex("/+$"), "")

    suspend fun healthCheck(customBaseUrl: String? = null): JSONObject {
        val target = (customBaseUrl ?: baseUrl()).trim().replace(Regex("/+$"), "")
        return execute(
            method = "GET",
            fullUrl = "$target/healthz",
            body = null,
            requiresAuth = false
        )
    }

    suspend fun register(
        username: String,
        password: String,
        displayName: String,
        avatarEmoji: String,
        studyGoal: String,
        server: String
    ): AuthResult {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("password", password)
            .put("display_name", displayName.trim())
            .put("avatar_emoji", avatarEmoji)
            .put("study_goal", studyGoal.trim())
        val res = execute("POST", "$server/api/v1/auth/register", payload, requiresAuth = false)
        return AuthResult.fromJson(res)
    }

    suspend fun login(username: String, password: String, server: String): AuthResult {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("password", password)
        val res = execute("POST", "$server/api/v1/auth/login", payload, requiresAuth = false)
        return AuthResult.fromJson(res)
    }

    suspend fun logout() {
        execute("POST", "${baseUrl()}/api/v1/auth/logout", JSONObject(), requiresAuth = true)
    }

    suspend fun getMe(): MeResponse {
        val res = execute("GET", "${baseUrl()}/api/v1/me", null, requiresAuth = true)
        return MeResponse.fromJson(res)
    }

    suspend fun updateMe(
        displayName: String? = null,
        avatarEmoji: String? = null,
        studyGoal: String? = null,
        dailyTargetMinutes: Int? = null
    ): UserProfile {
        val payload = JSONObject().apply {
            if (displayName != null) put("display_name", displayName.trim())
            if (avatarEmoji != null) put("avatar_emoji", avatarEmoji)
            if (studyGoal != null) put("study_goal", studyGoal.trim())
            if (dailyTargetMinutes != null) put("daily_target_minutes", dailyTargetMinutes)
        }
        val res = execute("PATCH", "${baseUrl()}/api/v1/me", payload, requiresAuth = true)
        return UserProfile.fromJson(res.optJSONObject("user") ?: res)
    }

    suspend fun createInvite(): InviteResponse {
        val res = execute("POST", "${baseUrl()}/api/v1/couple/invite", JSONObject(), requiresAuth = true)
        return InviteResponse.fromJson(res)
    }

    suspend fun bindCouple(code: String): CoupleSummary {
        val payload = JSONObject().put("code", code.trim().uppercase())
        val res = execute("POST", "${baseUrl()}/api/v1/couple/bind", payload, requiresAuth = true)
        return CoupleSummary.fromJson(res.optJSONObject("couple") ?: res)
    }

    suspend fun unbindCouple() {
        execute("POST", "${baseUrl()}/api/v1/couple/unbind", JSONObject(), requiresAuth = true)
    }

    suspend fun getOverview(date: String? = null): CoupleOverview {
        val url = if (date.isNullOrBlank()) {
            "${baseUrl()}/api/v1/couple/overview"
        } else {
            "${baseUrl()}/api/v1/couple/overview?date=${encode(date)}"
        }
        val res = execute("GET", url, null, requiresAuth = true)
        return CoupleOverview.fromJson(res)
    }

    suspend fun getPlans(date: String? = null): PlansResponse {
        val url = if (date.isNullOrBlank()) {
            "${baseUrl()}/api/v1/plans"
        } else {
            "${baseUrl()}/api/v1/plans?date=${encode(date)}"
        }
        val res = execute("GET", url, null, requiresAuth = true)
        return PlansResponse.fromJson(res)
    }

    suspend fun createPlan(
        title: String,
        category: String,
        scope: String,
        targetMinutes: Int,
        dueDate: String,
        requestKey: String,
        note: String,
        timerMode: String = "pomodoro"
    ): PlanTask {
        val isFree = timerMode == "free"
        val payload = JSONObject()
            .put("title", title.trim())
            .put("category", category)
            .put("scope", scope)
            .put("target_minutes", if (isFree) 0 else targetMinutes)
            .put("due_date", dueDate)
            .put("note", note.trim())
        if (isFree) {
            payload.put("timer_mode", "free")
        }
        val res = execute("POST", "${baseUrl()}/api/v1/plans", payload, requiresAuth = true, requestKey = requestKey)
        return PlanTask.fromJson(res.optJSONObject("task") ?: res)
    }

    suspend fun updatePlan(
        planId: String,
        title: String,
        category: String,
        targetMinutes: Int,
        note: String,
        timerMode: String? = null
    ): PlanTask {
        val isFree = timerMode == "free"
        val payload = JSONObject()
            .put("title", title.trim())
            .put("category", category)
            .put("target_minutes", if (isFree) 0 else targetMinutes)
            .put("note", note.trim())
        if (timerMode != null) {
            payload.put("timer_mode", timerMode)
        }
        val res = execute("PATCH", "${baseUrl()}/api/v1/plans/${encode(planId)}", payload, requiresAuth = true)
        return PlanTask.fromJson(res.optJSONObject("task") ?: res)
    }

    suspend fun togglePlan(planId: String, completed: Boolean? = null): Triple<PlanTask, Int, Int> {
        val payload = JSONObject().apply {
            if (completed != null) put("completed", completed)
        }
        val res = execute("POST", "${baseUrl()}/api/v1/plans/${encode(planId)}/toggle", payload, requiresAuth = true)
        val task = PlanTask.fromJson(res.optJSONObject("task") ?: res)
        val starlight = res.optInt("starlight_points", 0)
        val pointsDelta = res.optInt("points_delta", 0)
        return Triple(task, starlight, pointsDelta)
    }

    suspend fun deletePlan(planId: String) {
        execute("DELETE", "${baseUrl()}/api/v1/plans/${encode(planId)}", null, requiresAuth = true)
    }

    suspend fun getFocusState(): FocusStateResponse {
        val res = execute("GET", "${baseUrl()}/api/v1/focus/state", null, requiresAuth = true)
        return FocusStateResponse.fromJson(res)
    }

    suspend fun startFocus(
        subject: String,
        mode: String,
        plannedMinutes: Int,
        planId: String? = null
    ): FocusSession {
        val payload = JSONObject()
            .put("subject", subject.trim())
            .put("mode", mode)
            .put("planned_minutes", plannedMinutes)
        if (!planId.isNullOrBlank()) {
            payload.put("plan_id", planId)
        }
        val res = execute("POST", "${baseUrl()}/api/v1/focus/start", payload, requiresAuth = true)
        return FocusSession.fromJson(res.optJSONObject("session") ?: res)
    }

    suspend fun heartbeatFocus(
        sessionId: String,
        action: String
    ): Pair<FocusSession, FocusSession?> {
        val payload = JSONObject().put("action", action)
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/focus/${encode(sessionId)}/heartbeat",
            payload,
            requiresAuth = true
        )
        val session = FocusSession.fromJson(res.optJSONObject("session") ?: res)
        val partnerActive = res.optJSONObject("partner_active")?.let { FocusSession.fromJson(it) }
        return session to partnerActive
    }

    suspend fun finishFocus(sessionId: String, note: String = ""): FinishFocusResult {
        val payload = JSONObject().put("note", note.trim())
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/focus/${encode(sessionId)}/finish",
            payload,
            requiresAuth = true
        )
        return FinishFocusResult.fromJson(res)
    }

    suspend fun abandonFocus(sessionId: String): FocusSession {
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/focus/${encode(sessionId)}/abandon",
            JSONObject(),
            requiresAuth = true
        )
        return FocusSession.fromJson(res.optJSONObject("session") ?: res)
    }

    suspend fun getFocusHistory(days: Int = 7): FocusHistoryResponse {
        val res = execute("GET", "${baseUrl()}/api/v1/focus/history?days=$days", null, requiresAuth = true)
        return FocusHistoryResponse.fromJson(res)
    }

    suspend fun getNudges(limit: Int = 30, unreadOnly: Boolean = false): NudgesResponse {
        val res = execute(
            "GET",
            "${baseUrl()}/api/v1/nudges?limit=$limit&unread_only=$unreadOnly",
            null,
            requiresAuth = true
        )
        return NudgesResponse.fromJson(res)
    }

    suspend fun sendNudge(
        kind: String,
        message: String,
        presetKey: String? = null
    ): NudgeItem {
        val payload = JSONObject()
            .put("kind", kind)
            .put("message", message.trim())
        if (!presetKey.isNullOrBlank()) {
            payload.put("preset_key", presetKey)
        }
        val res = execute("POST", "${baseUrl()}/api/v1/nudges", payload, requiresAuth = true)
        return NudgeItem.fromJson(res.optJSONObject("nudge") ?: res)
    }

    suspend fun ackNudge(nudgeId: String, reply: String? = null): NudgeItem {
        val payload = JSONObject().apply {
            if (!reply.isNullOrBlank()) put("reply", reply.trim())
        }
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/nudges/${encode(nudgeId)}/ack",
            payload,
            requiresAuth = true
        )
        return NudgeItem.fromJson(res.optJSONObject("nudge") ?: res)
    }

    suspend fun getRewards(): RewardsResponse {
        val res = execute("GET", "${baseUrl()}/api/v1/rewards", null, requiresAuth = true)
        return RewardsResponse.fromJson(res)
    }

    suspend fun createReward(
        title: String,
        description: String,
        costPoints: Int,
        poolType: String = "personal"
    ): RewardCoupon {
        val payload = JSONObject()
            .put("title", title.trim())
            .put("description", description.trim())
            .put("cost_points", costPoints)
            .put("pool_type", poolType)
        val res = execute("POST", "${baseUrl()}/api/v1/rewards", payload, requiresAuth = true)
        return RewardCoupon.fromJson(res.optJSONObject("reward") ?: res)
    }

    suspend fun updateReward(
        rewardId: String,
        title: String,
        description: String,
        costPoints: Int,
        poolType: String = "personal"
    ): RewardCoupon {
        val payload = JSONObject()
            .put("title", title.trim())
            .put("description", description.trim())
            .put("cost_points", costPoints)
            .put("pool_type", poolType)
        val res = execute("PATCH", "${baseUrl()}/api/v1/rewards/${encode(rewardId)}", payload, requiresAuth = true)
        return RewardCoupon.fromJson(res.optJSONObject("reward") ?: res)
    }

    suspend fun deleteReward(rewardId: String) {
        execute("DELETE", "${baseUrl()}/api/v1/rewards/${encode(rewardId)}", null, requiresAuth = true)
    }

    suspend fun redeemReward(rewardId: String): RedeemRewardResult {
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/rewards/${encode(rewardId)}/redeem",
            JSONObject(),
            requiresAuth = true
        )
        val reward = RewardCoupon.fromJson(res.optJSONObject("reward") ?: res)
        val replacement = res.optJSONObject("replacement_reward")?.let { RewardCoupon.fromJson(it) }
        val starlight = res.optInt("starlight_points", 0)
        return RedeemRewardResult(
            reward = reward,
            replacementReward = replacement,
            starlightPoints = starlight
        )
    }

    suspend fun fulfillReward(rewardId: String): RewardCoupon {
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/rewards/${encode(rewardId)}/fulfill",
            JSONObject(),
            requiresAuth = true
        )
        return RewardCoupon.fromJson(res.optJSONObject("reward") ?: res)
    }

    suspend fun withdrawReward(rewardId: String): WithdrawRewardResult {
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/rewards/${encode(rewardId)}/withdraw",
            JSONObject(),
            requiresAuth = true
        )
        return WithdrawRewardResult.fromJson(res)
    }

    suspend fun reorderRewards(rewardIds: List<String>): RewardsResponse {
        val payload = JSONObject().put("reward_ids", JSONArray(rewardIds))
        val res = execute(
            "POST",
            "${baseUrl()}/api/v1/rewards/reorder",
            payload,
            requiresAuth = true
        )
        return RewardsResponse.fromJson(res)
    }

    private suspend fun execute(
        method: String,
        fullUrl: String,
        body: JSONObject?,
        requiresAuth: Boolean,
        requestKey: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val token = if (requiresAuth) sessionStore.tokenForRequest(fullUrl) else null
        if (requiresAuth && token.isNullOrBlank()) {
            throw ApiException(401, "登录状态已过期，请重新登录")
        }

        val reqBuilder = Request.Builder()
            .url(fullUrl)
            .header("Accept", "application/json")

        if (requestKey != null) reqBuilder.header("Idempotency-Key", requestKey)
        if (token != null) {
            reqBuilder.header("Authorization", "Bearer $token")
        }

        when (method) {
            "GET" -> reqBuilder.get()
            "DELETE" -> reqBuilder.delete(body?.toString()?.toRequestBody(jsonMediaType))
            "POST" -> reqBuilder.post((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
            "PATCH" -> reqBuilder.patch((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
            else -> error("Unsupported HTTP method: $method")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching {
                    if (raw.isBlank()) JSONObject() else JSONObject(raw)
                }.getOrDefault(JSONObject())

                if (requiresAuth && token != sessionStore.tokenForRequest(fullUrl)) {
                    throw ApiException(401, "当前登录会话已变更")
                }
                if (!response.isSuccessful) {
                    val code = response.code
                    val retryAfter = response.header("Retry-After")?.toIntOrNull()
                    val detail = json.optString("detail", "").ifBlank {
                        when (code) {
                            401 -> "登录状态已过期，请重新登录"
                            403 -> "当前操作没有权限"
                            404 -> "请求的记录不存在"
                            405 -> "当前服务端暂不支持此操作，请升级服务端"
                            409 -> "状态已变化，请刷新后重试"
                            429 -> "操作太快啦，请稍后再试"
                            in 500..599 -> "服务器暂时开小差了，请稍后重试"
                            else -> "请求失败（$code）"
                        }
                    }
                    if (code == 401 && token != null) {
                        sessionStore.expireToken(fullUrl, token, onUnauthorized)
                    }
                    throw ApiException(code, detail, retryAfter)
                }
                json
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException(0, "网络连接失败，请检查网络或服务器地址", null)
        }
    }

    private fun encode(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }
}
