package top.tiantaishiju.twinstudy.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class UpdateDownloadStatus { NOT_STARTED, DOWNLOADING, READY, FAILED }

internal class UpdateDownloads(context: Context) {
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val downloads = context.getSharedPreferences("app_update_downloads", Context.MODE_PRIVATE)

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && manager != null

    suspend fun status(apk: UpdateApk): UpdateDownloadStatus = withContext(Dispatchers.IO) {
        readStatus(apk)
    }

    suspend fun installUri(apk: UpdateApk): Uri? = withContext(Dispatchers.IO) {
        val service = manager ?: return@withContext null
        val id = downloads.getLong(apk.fileName, -1L)
        if (id <= 0) return@withContext null
        runCatching { service.getUriForDownloadedFile(id) }.getOrNull()
    }

    suspend fun enqueue(apk: UpdateApk): UpdateDownloadStatus = withContext(Dispatchers.IO) {
        val service = manager ?: return@withContext UpdateDownloadStatus.FAILED
        val current = readStatus(apk)
        if (current == UpdateDownloadStatus.DOWNLOADING || current == UpdateDownloadStatus.READY) {
            return@withContext current
        }

        try {
            val request = DownloadManager.Request(Uri.parse(apk.downloadUrl))
                .setTitle(apk.fileName)
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, apk.fileName)
            val id = service.enqueue(request)
            if (id <= 0) return@withContext UpdateDownloadStatus.FAILED
            downloads.edit().putLong(apk.fileName, id).apply()
            UpdateDownloadStatus.DOWNLOADING
        } catch (_: RuntimeException) {
            UpdateDownloadStatus.FAILED
        }
    }

    private fun readStatus(apk: UpdateApk): UpdateDownloadStatus {
        val service = manager ?: return UpdateDownloadStatus.NOT_STARTED
        val id = downloads.getLong(apk.fileName, -1L)
        if (id <= 0) return UpdateDownloadStatus.NOT_STARTED
        return try {
            service.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
                if (!cursor.moveToFirst()) return@use UpdateDownloadStatus.NOT_STARTED
                when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        if (service.getUriForDownloadedFile(id) != null) UpdateDownloadStatus.READY
                        else UpdateDownloadStatus.NOT_STARTED
                    }
                    DownloadManager.STATUS_FAILED -> UpdateDownloadStatus.FAILED
                    else -> UpdateDownloadStatus.DOWNLOADING
                }
            } ?: UpdateDownloadStatus.NOT_STARTED
        } catch (_: RuntimeException) {
            UpdateDownloadStatus.FAILED
        }
    }
}
