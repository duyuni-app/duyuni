package com.duyuni.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.duyuni.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseAsset(
    val id: Long,
    val name: String,
    val contentType: String,
    val sizeBytes: Long,
    val downloadUrl: String
)

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val asset: ReleaseAsset,
    val isUpdateAvailable: Boolean,
    val currentVersion: String
)

sealed class UpdateStatus {
    object Idle : UpdateStatus()
    object Checking : UpdateStatus()
    data class Available(val info: UpdateInfo) : UpdateStatus()
    data class UpToDate(val currentVersion: String) : UpdateStatus()
    data class Downloading(val progressPercent: Int, val downloadedBytes: Long, val totalBytes: Long) : UpdateStatus()
    data class Downloaded(val apkFile: File, val info: UpdateInfo) : UpdateStatus()
    data class Error(val message: String, val throwable: Throwable? = null) : UpdateStatus()
}

class AppUpdateManager(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {

    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    companion object {
        const val GITHUB_OWNER = "duyuni-app"
        const val GITHUB_REPO = "duyuni"
        const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/duyuni-app/duyuni/releases/latest"
        const val CACHE_DIR_NAME = "updates"
        const val DEFAULT_APK_NAME = "app-release.apk"

        fun cleanVersion(version: String): String {
            return version.trim().removePrefix("v").removePrefix("V").trim()
        }

        fun compareVersions(v1: String, v2: String): Int {
            val clean1 = cleanVersion(v1)
            val clean2 = cleanVersion(v2)

            val parts1 = clean1.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
            val parts2 = clean2.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }

            val maxLength = maxOf(parts1.size, parts2.size)
            for (i in 0 until maxLength) {
                val num1 = parts1.getOrElse(i) { 0 }
                val num2 = parts2.getOrElse(i) { 0 }
                if (num1 != num2) {
                    return num1.compareTo(num2)
                }
            }
            return 0
        }

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            return compareVersions(remoteVersion, currentVersion) > 0
        }
    }

    fun getCurrentVersionName(): String {
        return try {
            BuildConfig.VERSION_NAME
        } catch (e: Exception) {
            try {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
            } catch (e2: Exception) {
                "1.0"
            }
        }
    }

    suspend fun checkForUpdate(
        currentVersion: String = getCurrentVersionName(),
        apiUrl: String = GITHUB_LATEST_RELEASE_URL
    ): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        _updateStatus.value = UpdateStatus.Checking
        try {
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Duyuni-Android-App")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorMsg = "GitHub API returned HTTP ${response.code}: ${response.message}"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(Exception(errorMsg))
                }

                val responseBody = response.body?.string() ?: ""
                if (responseBody.isBlank()) {
                    val errorMsg = "Empty response received from GitHub API"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(Exception(errorMsg))
                }

                val json = JSONObject(responseBody)
                val tagName = json.optString("tag_name", "")
                val releaseTitle = json.optString("name", tagName)
                val releaseNotes = json.optString("body", "")
                val publishedAt = json.optString("published_at", "")
                val remoteVersion = cleanVersion(tagName)

                val assetsArray = json.optJSONArray("assets")
                var apkAsset: ReleaseAsset? = null
                if (assetsArray != null) {
                    for (i in 0 until assetsArray.length()) {
                        val assetObj = assetsArray.getJSONObject(i)
                        val assetName = assetObj.optString("name", "")
                        if (assetName.endsWith(".apk", ignoreCase = true)) {
                            apkAsset = ReleaseAsset(
                                id = assetObj.optLong("id", 0L),
                                name = assetName,
                                contentType = assetObj.optString("content_type", "application/vnd.android.package-archive"),
                                sizeBytes = assetObj.optLong("size", 0L),
                                downloadUrl = assetObj.optString("browser_download_url", "")
                            )
                            if (assetName.equals("app-release.apk", ignoreCase = true)) {
                                break
                            }
                        }
                    }
                }

                if (apkAsset == null || apkAsset.downloadUrl.isBlank()) {
                    val errorMsg = "No APK asset found in latest GitHub release ($tagName)"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(Exception(errorMsg))
                }

                val isAvailable = isNewerVersion(remoteVersion, currentVersion)
                val updateInfo = UpdateInfo(
                    tagName = tagName,
                    versionName = remoteVersion,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    asset = apkAsset,
                    isUpdateAvailable = isAvailable,
                    currentVersion = currentVersion
                )

                if (isAvailable) {
                    _updateStatus.value = UpdateStatus.Available(updateInfo)
                } else {
                    _updateStatus.value = UpdateStatus.UpToDate(currentVersion)
                }

                Result.success(updateInfo)
            }
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to check for updates: ${e.message}", e)
            _updateStatus.value = UpdateStatus.Error(e.message ?: "Unknown error checking update", e)
            Result.failure(e)
        }
    }

    suspend fun downloadUpdate(
        updateInfo: UpdateInfo,
        onProgress: ((downloaded: Long, total: Long, percent: Int) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val apkAsset = updateInfo.asset
        val targetFileName = apkAsset.name.ifBlank { DEFAULT_APK_NAME }
        val updatesDir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }

        val targetFile = File(updatesDir, targetFileName)
        val tempFile = File(updatesDir, "$targetFileName.tmp")

        _updateStatus.value = UpdateStatus.Downloading(0, 0L, apkAsset.sizeBytes)

        try {
            val request = Request.Builder()
                .url(apkAsset.downloadUrl)
                .header("User-Agent", "Duyuni-Android-App")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorMsg = "Download failed with HTTP ${response.code}: ${response.message}"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(Exception(errorMsg))
                }

                val body = response.body ?: throw IllegalStateException("Empty response body")
                val totalBytes = if (apkAsset.sizeBytes > 0) apkAsset.sizeBytes else body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesDownloaded = 0L
                        var read: Int

                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesDownloaded += read

                            val percent = if (totalBytes > 0) {
                                ((bytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }

                            _updateStatus.value = UpdateStatus.Downloading(percent, bytesDownloaded, totalBytes)
                            onProgress?.invoke(bytesDownloaded, totalBytes, percent)
                        }
                        output.flush()
                    }
                }

                if (tempFile.exists()) {
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                }

                _updateStatus.value = UpdateStatus.Downloaded(targetFile, updateInfo)
                Result.success(targetFile)
            }
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to download update: ${e.message}", e)
            if (tempFile.exists()) tempFile.delete()
            _updateStatus.value = UpdateStatus.Error(e.message ?: "Download failed", e)
            Result.failure(e)
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createManageUnknownAppSourcesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun getApkUri(apkFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
    }

    fun createInstallIntent(apkFile: File): Intent {
        val apkUri = getApkUri(apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installApk(apkFile: File): Result<Unit> {
        return try {
            val intent = createInstallIntent(apkFile)
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to launch installer: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun resetStatus() {
        _updateStatus.value = UpdateStatus.Idle
    }

    fun clearCachedUpdates(): Boolean {
        return try {
            val updatesDir = File(context.cacheDir, CACHE_DIR_NAME)
            if (updatesDir.exists()) {
                updatesDir.deleteRecursively()
            } else {
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
