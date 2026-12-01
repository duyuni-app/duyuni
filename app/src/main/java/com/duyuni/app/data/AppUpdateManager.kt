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
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ReleaseAsset(
    val id: Long,
    val name: String,
    val contentType: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val sha256: String? = null
)

data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val asset: ReleaseAsset,
    val isUpdateAvailable: Boolean,
    val currentVersion: String,
    val sha256: String? = asset.sha256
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

        private val SHA256_EXACT_REGEX = Regex("^[a-fA-F0-9]{64}$")
        private val SHA256_TOKEN_REGEX = Regex("\\b([a-fA-F0-9]{64})\\b")

        fun parseSha256Digest(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw.trim()
                .removePrefix("sha256:")
                .removePrefix("SHA256:")
                .trim()
            val match = SHA256_EXACT_REGEX.find(cleaned)
                ?: SHA256_TOKEN_REGEX.find(cleaned)
            return match?.value?.lowercase()
        }

        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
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
                val sha256AssetUrls = mutableMapOf<String, String>()
                if (assetsArray != null) {
                    for (i in 0 until assetsArray.length()) {
                        val assetObj = assetsArray.getJSONObject(i)
                        val assetName = assetObj.optString("name", "")
                        val assetDownloadUrl = assetObj.optString("browser_download_url", "")
                        if (assetName.endsWith(".sha256", ignoreCase = true) && assetDownloadUrl.isNotBlank()) {
                            sha256AssetUrls[assetName.lowercase()] = assetDownloadUrl
                        } else if (assetName.endsWith(".apk", ignoreCase = true)) {
                            val candidate = ReleaseAsset(
                                id = assetObj.optLong("id", 0L),
                                name = assetName,
                                contentType = assetObj.optString("content_type", "application/vnd.android.package-archive"),
                                sizeBytes = assetObj.optLong("size", 0L),
                                downloadUrl = assetDownloadUrl,
                                sha256 = parseSha256Digest(assetObj.optString("digest", ""))
                            )
                            if (apkAsset == null || assetName.equals("app-release.apk", ignoreCase = true)) {
                                apkAsset = candidate
                            }
                        }
                    }
                }

                if (apkAsset == null || apkAsset.downloadUrl.isBlank()) {
                    val errorMsg = "No APK asset found in latest GitHub release ($tagName)"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(Exception(errorMsg))
                }

                var resolvedSha256 = apkAsset.sha256
                if (resolvedSha256 == null) {
                    val companionUrl = sha256AssetUrls["${apkAsset.name.lowercase()}.sha256"]
                        ?: sha256AssetUrls.values.firstOrNull()
                    if (companionUrl != null) {
                        resolvedSha256 = fetchRemoteSha256(companionUrl)
                    }
                }

                if (resolvedSha256 == null) {
                    val errorMsg = "Missing or invalid SHA-256 digest for release asset (${apkAsset.name})"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(SecurityException(errorMsg))
                }

                val verifiedAsset = apkAsset.copy(sha256 = resolvedSha256)
                val isAvailable = isNewerVersion(remoteVersion, currentVersion)
                val updateInfo = UpdateInfo(
                    tagName = tagName,
                    versionName = remoteVersion,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    asset = verifiedAsset,
                    isUpdateAvailable = isAvailable,
                    currentVersion = currentVersion,
                    sha256 = resolvedSha256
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

    private fun fetchRemoteSha256(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Duyuni-Android-App")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                parseSha256Digest(response.body?.string())
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadUpdate(
        updateInfo: UpdateInfo,
        onProgress: ((downloaded: Long, total: Long, percent: Int) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val expectedSha256 = parseSha256Digest(updateInfo.sha256 ?: updateInfo.asset.sha256)
        if (expectedSha256 == null) {
            val errorMsg = "Missing expected SHA-256 digest; refusing unverified APK download."
            _updateStatus.value = UpdateStatus.Error(errorMsg)
            return@withContext Result.failure(SecurityException(errorMsg))
        }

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

                val actualSha256 = computeSha256(tempFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    if (targetFile.exists()) targetFile.delete()
                    val errorMsg = "APK integrity check failed (SHA-256 mismatch)."
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(
                        SecurityException("$errorMsg Expected $expectedSha256, got $actualSha256")
                    )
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

    fun installApk(apkFile: File, expectedSha256: String? = null): Result<Unit> {
        return try {
            val targetHash = parseSha256Digest(expectedSha256)
                ?: (_updateStatus.value as? UpdateStatus.Downloaded)?.let {
                    parseSha256Digest(it.info.sha256 ?: it.info.asset.sha256)
                }
            if (targetHash == null) {
                val errorMsg = "Missing expected SHA-256 digest; refusing to install APK."
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return Result.failure(SecurityException(errorMsg))
            }
            if (!apkFile.exists()) {
                val errorMsg = "Downloaded APK file no longer exists."
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return Result.failure(IllegalStateException(errorMsg))
            }
            val actualHash = computeSha256(apkFile)
            if (!actualHash.equals(targetHash, ignoreCase = true)) {
                apkFile.delete()
                val errorMsg = "APK integrity check failed before installation."
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return Result.failure(SecurityException("$errorMsg Expected $targetHash, got $actualHash"))
            }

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
