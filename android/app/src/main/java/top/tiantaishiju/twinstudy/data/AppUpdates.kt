package top.tiantaishiju.twinstudy.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject

internal data class UpdateApk(
    val tag: String,
    val sizeBytes: Long,
    val fileName: String = "Deskmate-$tag.apk",
) {
    val downloadUrl: String get() = "$RELEASES_URL/download/$tag/$fileName"
    val notesUrl: String get() = "$RELEASES_URL/tag/$tag"
}

internal sealed interface UpdateCheck {
    data object Current : UpdateCheck
    data class Available(val apk: UpdateApk) : UpdateCheck
    data class Unavailable(val message: String) : UpdateCheck
}

private const val REPOSITORY = "FuSheng-cs/twinstudy"
private const val RELEASES_URL = "https://github.com/$REPOSITORY/releases"
private val VERSION_PATTERN = Regex("(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})")

internal object GitHubUpdates {
    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    suspend fun check(installedVersion: String): UpdateCheck = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPOSITORY/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Deskmate/$installedVersion")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> readLatest(JSONObject(response.body?.string().orEmpty()), installedVersion)
                    response.code == 404 -> UpdateCheck.Unavailable("目前还没有正式版可下载。")
                    response.code == 429 || response.header("X-RateLimit-Remaining") == "0" ->
                        UpdateCheck.Unavailable("GitHub 暂时限制了查询次数，请稍后重试。")
                    else -> UpdateCheck.Unavailable("无法从 GitHub 获取版本信息，请稍后重试。")
                }
            }
        } catch (_: IOException) {
            UpdateCheck.Unavailable("连接 GitHub 失败，请检查网络后重试。")
        } catch (_: JSONException) {
            UpdateCheck.Unavailable("版本信息格式异常，请稍后重试。")
        }
    }

    fun readLatest(release: JSONObject, installedVersion: String): UpdateCheck {
        val tag = release.optString("tag_name")
        val latest = tag.takeIf { it.startsWith('v') }?.let { Version.parse(it.drop(1)) }
        val installed = Version.parse(installedVersion)
        if (latest == null || installed == null || release.optBoolean("draft") || release.optBoolean("prerelease")) {
            return UpdateCheck.Unavailable("正式版版本信息不可用。")
        }
        if (latest <= installed) return UpdateCheck.Current

        val assets = release.optJSONArray("assets")
        val acceptedNames = listOf("Deskmate-$tag.apk", "TwinStudy-$tag.apk")
        for (preferredName in acceptedNames) {
            for (index in 0 until (assets?.length() ?: 0)) {
                val asset = assets?.optJSONObject(index) ?: continue
                val apk = UpdateApk(tag, asset.optLong("size"), preferredName)
                if (apk.sizeBytes > 0 && asset.optString("state") == "uploaded" &&
                    asset.optString("name") == apk.fileName && asset.optString("browser_download_url") == apk.downloadUrl
                ) return UpdateCheck.Available(apk)
            }
        }
        return UpdateCheck.Unavailable("已发布 $tag，安装包暂未就绪。")
    }

    private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
        override fun compareTo(other: Version): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

        companion object {
            fun parse(value: String): Version? {
                val (major, minor, patch) = VERSION_PATTERN.matchEntire(value)?.destructured ?: return null
                return Version(major.toInt(), minor.toInt(), patch.toInt())
            }
        }
    }
}
