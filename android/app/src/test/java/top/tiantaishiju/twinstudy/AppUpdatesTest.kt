package top.tiantaishiju.twinstudy

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.GitHubUpdates
import top.tiantaishiju.twinstudy.data.UpdateCheck

class AppUpdatesTest {
    @Test fun offersPublishedApkWhenVersionIsNumericallyNewer() {
        val release = release("v1.10.0")
        val result = GitHubUpdates.readLatest(release, "1.9.9") as UpdateCheck.Available

        assertEquals("v1.10.0", result.apk.tag)
        assertEquals("TwinStudy-v1.10.0.apk", result.apk.fileName)
        assertEquals(1024L, result.apk.sizeBytes)
        assertEquals("https://github.com/FuSheng-cs/twinstudy/releases/download/v1.10.0/TwinStudy-v1.10.0.apk", result.apk.downloadUrl)
    }

    @Test fun sameOrOlderVersionDoesNotOfferInstallation() {
        val release = release("v1.2.1")
        assertEquals(UpdateCheck.Current, GitHubUpdates.readLatest(release, "1.2.1"))
        assertEquals(UpdateCheck.Current, GitHubUpdates.readLatest(release, "2.0.0"))
    }

    @Test fun ignoresDraftPrereleaseAndMalformedTags() {
        val releases = listOf(
            release("v1.2.1").put("draft", true),
            release("v1.2.1").put("prerelease", true),
            release("v1.2.1-rc.1"),
            release("v1.2.9999999999999999")
        )
        assertTrue(releases.all { GitHubUpdates.readLatest(it, "1.2.0") is UpdateCheck.Unavailable })
    }

    @Test fun requiresTheUploadedApkFromThisRepositoryAndTag() {
        val tag = "v1.2.1"
        val invalidAssets = listOf(
            asset(tag).put("name", "TwinStudy-debug.apk"),
            asset(tag).put("state", "starter"),
            asset(tag).put("size", 0),
            asset(tag).put("browser_download_url", "https://github.com/another/twinstudy/releases/download/$tag/TwinStudy-$tag.apk"),
            asset(tag).put("browser_download_url", "https://github.com/FuSheng-cs/twinstudy/releases/download/v1.2.0/TwinStudy-v1.2.0.apk")
        )
        val incomplete = release(tag).put("assets", JSONArray(invalidAssets))
        assertTrue(GitHubUpdates.readLatest(incomplete, "1.2.0") is UpdateCheck.Unavailable)
        incomplete.getJSONArray("assets").put(asset(tag))
        assertTrue(GitHubUpdates.readLatest(incomplete, "1.2.0") is UpdateCheck.Available)
    }

    @Test fun prefersDeskmateApkWhenBothAssetsExist() {
        val tag = "v2.3.0"
        val both = release(tag).put(
            "assets",
            JSONArray().put(asset(tag)).put(deskmateAsset(tag))
        )
        val result = GitHubUpdates.readLatest(both, "2.2.0") as UpdateCheck.Available
        assertEquals("Deskmate-$tag.apk", result.apk.fileName)
        assertEquals("https://github.com/FuSheng-cs/twinstudy/releases/download/$tag/Deskmate-$tag.apk", result.apk.downloadUrl)
    }

    private fun release(tag: String): JSONObject = JSONObject()
        .put("tag_name", tag)
        .put("draft", false)
        .put("prerelease", false)
        .put("assets", JSONArray().put(asset(tag)))

    private fun asset(tag: String): JSONObject = JSONObject()
        .put("state", "uploaded")
        .put("name", "TwinStudy-$tag.apk")
        .put("size", 1024)
        .put("browser_download_url", "https://github.com/FuSheng-cs/twinstudy/releases/download/$tag/TwinStudy-$tag.apk")

    private fun deskmateAsset(tag: String): JSONObject = JSONObject()
        .put("state", "uploaded")
        .put("name", "Deskmate-$tag.apk")
        .put("size", 1024)
        .put("browser_download_url", "https://github.com/FuSheng-cs/twinstudy/releases/download/$tag/Deskmate-$tag.apk")
}
