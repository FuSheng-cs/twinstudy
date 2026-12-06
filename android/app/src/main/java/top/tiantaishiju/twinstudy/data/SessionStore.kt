package top.tiantaishiju.twinstudy.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)



    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(KEY_ALIAS)) {
            val generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generator.generateKey()
        }
        return ks.getKey(KEY_ALIAS, null) as SecretKey
    }

    fun saveToken(token: String, server: String) {
        synchronized(lock) {
            check(getServerUrl() == server) { "服务器已切换，请重新登录" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
            prefs.edit()
                .putString(KEY_TOKEN, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_TOKEN_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(KEY_TOKEN_SERVER, server)
                .apply()
        }
    }

    fun getToken(): String? {
        synchronized(lock) {
            if (prefs.getString(KEY_TOKEN_SERVER, null) != getServerUrl()) return null
            val encoded = prefs.getString(KEY_TOKEN, null) ?: return null
            val iv = prefs.getString(KEY_TOKEN_IV, null) ?: return null
            return runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    getOrCreateKey(),
                    GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
                )
                String(
                    cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP)),
                    StandardCharsets.UTF_8
                )
            }.getOrNull()
        }
    }

    fun isLoggedIn(): Boolean = !getToken().isNullOrBlank()

    fun saveUserCache(user: UserProfile) {
        synchronized(lock) {
            prefs.edit()
                .putString(KEY_USER_ID, user.id)
                .putString(KEY_DISPLAY_NAME, user.displayName)
                .putString(KEY_AVATAR_EMOJI, user.avatarEmoji)
                .apply()
        }
    }

    fun getCachedUserId(): String = prefs.getString(KEY_USER_ID, "") ?: ""
    fun getCachedDisplayName(): String = prefs.getString(KEY_DISPLAY_NAME, "") ?: ""
    fun getCachedAvatarEmoji(): String = prefs.getString(KEY_AVATAR_EMOJI, "🦊") ?: "🦊"

    fun getServerUrl(): String {
        return prefs.getString(KEY_SERVER_URL, TwinConstants.DEFAULT_SERVER_URL)
            ?: TwinConstants.DEFAULT_SERVER_URL
    }

    fun tokenForRequest(url: String): String? = synchronized(lock) {
        if (url.substringBeforeLast("/api/v1/") != getServerUrl()) null else getToken()
    }

    fun expireToken(url: String, expected: String, notify: () -> Unit) = synchronized(lock) {
        if (tokenForRequest(url) == expected) {
            clearSession()
            notify()
        }
    }

    fun setServerUrl(url: String) {
        synchronized(lock) {
            if (url != getServerUrl()) {
                clearSession()
                prefs.edit().putString(KEY_SERVER_URL, url).apply()
            }
        }
    }

    fun isNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun setNotificationsEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
        }
    }

    fun isFloatingIslandEnabled(): Boolean = prefs.getBoolean(KEY_FLOATING_ISLAND_ENABLED, false)

    fun setFloatingIslandEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_FLOATING_ISLAND_ENABLED, enabled).apply()
        }
    }

    fun getCutoutPresetKey(): String = prefs.getString(KEY_CUTOUT_PRESET, "auto") ?: "auto"

    fun setCutoutPresetKey(key: String) {
        synchronized(lock) {
            prefs.edit().putString(KEY_CUTOUT_PRESET, key).apply()
        }
    }

    fun isVivoSuperxEnabled(): Boolean = prefs.getBoolean(KEY_VIVO_SUPERX_ENABLED, true)

    fun setVivoSuperxEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_VIVO_SUPERX_ENABLED, enabled).apply()
        }
    }

    fun isTimerVibrationEnabled(): Boolean = prefs.getBoolean(KEY_TIMER_VIBRATION_ENABLED, false)

    fun setTimerVibrationEnabled(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(KEY_TIMER_VIBRATION_ENABLED, enabled).apply()
        }
    }

    fun getPomodoroCycleCount(todayDate: String): Int {
        synchronized(lock) {
            return PomodoroBreakCycle.normalizedCountForDate(
                storedCount = prefs.getInt(KEY_POMODORO_CYCLE_COUNT, 0),
                storedDate = prefs.getString(KEY_POMODORO_CYCLE_DATE, null),
                todayDate = todayDate
            )
        }
    }

    fun getPomodoroCycleDate(): String? = prefs.getString(KEY_POMODORO_CYCLE_DATE, null)

    fun savePomodoroCycle(count: Int, date: String) {
        synchronized(lock) {
            prefs.edit()
                .putInt(KEY_POMODORO_CYCLE_COUNT, count.coerceIn(0, PomodoroBreakCycle.ROUNDS_PER_LONG_BREAK - 1))
                .putString(KEY_POMODORO_CYCLE_DATE, date)
                .apply()
        }
    }

    fun getActiveBreak(nowEpochMs: Long = System.currentTimeMillis()): PomodoroBreakState? {
        synchronized(lock) {
            val id = prefs.getString(KEY_BREAK_ID, null)?.takeIf { it.isNotBlank() } ?: return null
            val endMs = prefs.getLong(KEY_BREAK_END_MS, 0L)
            val totalSec = prefs.getInt(KEY_BREAK_TOTAL_SEC, 0)
            if (endMs <= nowEpochMs || totalSec <= 0) {
                clearActiveBreakLocked()
                return null
            }
            return PomodoroBreakState(
                id = id,
                totalSeconds = totalSec,
                endEpochMs = endMs,
                isLongBreak = prefs.getBoolean(KEY_BREAK_IS_LONG, false),
                completedRoundInCycle = prefs.getInt(KEY_BREAK_ROUND, 1).coerceIn(1, PomodoroBreakCycle.ROUNDS_PER_LONG_BREAK),
                lastSubject = prefs.getString(KEY_BREAK_LAST_SUBJECT, "高数").orEmpty().ifBlank { "高数" },
                lastPlannedMinutes = prefs.getInt(KEY_BREAK_LAST_MINUTES, 25).coerceIn(1, 240)
            )
        }
    }

    fun saveActiveBreak(state: PomodoroBreakState?) {
        synchronized(lock) {
            if (state == null) {
                clearActiveBreakLocked()
                return
            }
            prefs.edit()
                .putString(KEY_BREAK_ID, state.id)
                .putInt(KEY_BREAK_TOTAL_SEC, state.totalSeconds)
                .putLong(KEY_BREAK_END_MS, state.endEpochMs)
                .putBoolean(KEY_BREAK_IS_LONG, state.isLongBreak)
                .putInt(KEY_BREAK_ROUND, state.completedRoundInCycle)
                .putString(KEY_BREAK_LAST_SUBJECT, state.lastSubject)
                .putInt(KEY_BREAK_LAST_MINUTES, state.lastPlannedMinutes)
                .apply()
        }
    }

    fun clearActiveBreak() {
        synchronized(lock) {
            clearActiveBreakLocked()
        }
    }

    private fun clearActiveBreakLocked() {
        prefs.edit()
            .remove(KEY_BREAK_ID)
            .remove(KEY_BREAK_TOTAL_SEC)
            .remove(KEY_BREAK_END_MS)
            .remove(KEY_BREAK_IS_LONG)
            .remove(KEY_BREAK_ROUND)
            .remove(KEY_BREAK_LAST_SUBJECT)
            .remove(KEY_BREAK_LAST_MINUTES)
            .apply()
    }

    fun getSeenNudgeIds(): List<String> {
        synchronized(lock) {
            val raw = prefs.getString(KEY_SEEN_NUDGE_IDS, "[]") ?: "[]"
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i, "")
                        if (id.isNotBlank()) add(id)
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun markNudgesSeen(ids: List<String>) {
        if (ids.isEmpty()) return
        synchronized(lock) {
            val updated = NudgeDeduplicator.appendSeen(getSeenNudgeIds(), ids)
            val arr = JSONArray()
            updated.forEach { arr.put(it) }
            prefs.edit().putString(KEY_SEEN_NUDGE_IDS, arr.toString()).apply()
        }
    }

    fun clearSession() {
        synchronized(lock) {
            prefs.edit()
                .remove(KEY_TOKEN)
                .remove(KEY_TOKEN_IV)
                .remove(KEY_TOKEN_SERVER)
                .remove(KEY_USER_ID)
                .remove(KEY_DISPLAY_NAME)
                .remove(KEY_AVATAR_EMOJI)
                .remove(KEY_SEEN_NUDGE_IDS)
                .remove(KEY_POMODORO_CYCLE_COUNT)
                .remove(KEY_POMODORO_CYCLE_DATE)
                .remove(KEY_BREAK_ID)
                .remove(KEY_BREAK_TOTAL_SEC)
                .remove(KEY_BREAK_END_MS)
                .remove(KEY_BREAK_IS_LONG)
                .remove(KEY_BREAK_ROUND)
                .remove(KEY_BREAK_LAST_SUBJECT)
                .remove(KEY_BREAK_LAST_MINUTES)
                .apply()
        }
    }

    companion object {
        private val lock = Any()
        private const val PREFS_NAME = "twinstudy_secure_prefs"
        private const val KEY_ALIAS = "twinstudy-auth-aes-gcm"
        private const val KEY_TOKEN = "auth_token_enc"
        private const val KEY_TOKEN_SERVER = "auth_server"
        private const val KEY_TOKEN_IV = "auth_token_iv"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_USER_ID = "cached_user_id"
        private const val KEY_DISPLAY_NAME = "cached_display_name"
        private const val KEY_AVATAR_EMOJI = "cached_avatar_emoji"
        private const val KEY_SEEN_NUDGE_IDS = "seen_nudge_ids"
        private const val KEY_FLOATING_ISLAND_ENABLED = "floating_island_enabled"
        private const val KEY_CUTOUT_PRESET = "cutout_preset_key"
        private const val KEY_VIVO_SUPERX_ENABLED = "vivo_superx_enabled"
        private const val KEY_TIMER_VIBRATION_ENABLED = "timer_vibration_enabled"
        private const val KEY_POMODORO_CYCLE_COUNT = "pomodoro_cycle_count"
        private const val KEY_POMODORO_CYCLE_DATE = "pomodoro_cycle_date"
        private const val KEY_BREAK_ID = "active_break_id"
        private const val KEY_BREAK_TOTAL_SEC = "active_break_total_sec"
        private const val KEY_BREAK_END_MS = "active_break_end_ms"
        private const val KEY_BREAK_IS_LONG = "active_break_is_long"
        private const val KEY_BREAK_ROUND = "active_break_round"
        private const val KEY_BREAK_LAST_SUBJECT = "active_break_last_subject"
        private const val KEY_BREAK_LAST_MINUTES = "active_break_last_minutes"
    }
}
