package com.duyuni.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.duyuni.app.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
    val sha256: String? = asset.sha256,
    val versionCode: Int = 0
)

internal data class RemoteUpdatePayload(
    val versionCode: Long?,
    val versionName: String?,
    val apkUrl: String?,
    val sha256: String?,
    val releaseTitle: String? = null,
    val releaseNotes: String? = null,
    val publishedAt: String? = null,
    val sizeBytes: Long? = null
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
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val original = chain.request()
            val request = if (original.header("User-Agent") == null) {
                original.newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
            } else {
                original
            }
            chain.proceed(request)
        }
        .build()
) {

    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    internal var testUpdateConfigFetcher: (suspend () -> RemoteUpdatePayload)? = null

    companion object {
        const val FIRESTORE_CONFIG_COLLECTION = "app_config"
        const val FIRESTORE_UPDATE_DOCUMENT = "update"
        const val CACHE_DIR_NAME = "updates"
        const val DEFAULT_APK_NAME = "app-release.apk"
        const val USER_AGENT = "Duyuni-Update"
        const val ALLOWED_APK_URL_PREFIX = "https://github.com/duyuni-app/duyuni/releases/download/"
        const val MAX_APK_SIZE_BYTES = 100L * 1024L * 1024L

        fun isAllowedApkUrl(rawUrl: String): Boolean {
            val url = rawUrl.trim()
            if (!url.startsWith(ALLOWED_APK_URL_PREFIX)) return false
            val remainder = url.removePrefix(ALLOWED_APK_URL_PREFIX)
            if (remainder.isBlank() || remainder.contains("..")) return false
            val uri = try {
                URI(url)
            } catch (_: Exception) {
                return false
            }
            return uri.scheme == "https" &&
                uri.host.equals("github.com", ignoreCase = true) &&
                uri.userInfo == null &&
                uri.rawPath?.startsWith("/duyuni-app/duyuni/releases/download/") == true &&
                !uri.rawPath.contains("..")
        }

        private fun formatExceptionReason(e: Exception): String {
            val type = e::class.java.simpleName.ifBlank { "Exception" }
            val msg = e.message?.trim()
            return if (e is FirebaseFirestoreException) {
                val code = e.code.name
                if (!msg.isNullOrEmpty()) "$type [$code]: $msg" else "$type [$code]"
            } else if (!msg.isNullOrEmpty()) {
                "$type: $msg"
            } else {
                type
            }
        }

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

    fun getCurrentVersionCode(): Int {
        return try {
            BuildConfig.VERSION_CODE
        } catch (e: Exception) {
            try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                PackageInfoCompat.getLongVersionCode(pInfo).toInt()
            } catch (e2: Exception) {
                1
            }
        }
    }

    private suspend fun fetchFirestoreUpdatePayload(): RemoteUpdatePayload {
        if (FirebaseApp.getApps(context).isEmpty()) {
            throw IllegalStateException("Firebase is not initialized")
        }
        val firestore = FirebaseFirestore.getInstance()
        val snapshot = suspendCancellableCoroutine { cont ->
            firestore.collection(FIRESTORE_CONFIG_COLLECTION)
                .document(FIRESTORE_UPDATE_DOCUMENT)
                .get(Source.SERVER)
                .addOnSuccessListener { doc ->
                    if (cont.isActive) cont.resume(doc)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }
        if (!snapshot.exists()) {
            throw IllegalStateException("Update configuration document ($FIRESTORE_CONFIG_COLLECTION/$FIRESTORE_UPDATE_DOCUMENT) does not exist")
        }
        val rawVersionCode = snapshot.get("versionCode")
        val parsedVersionCode = when (rawVersionCode) {
            null -> null
            is Number -> rawVersionCode.toLong()
            else -> throw IllegalArgumentException("Field 'versionCode' must be a number, got: $rawVersionCode")
        }
        return RemoteUpdatePayload(
            versionCode = parsedVersionCode,
            versionName = snapshot.getString("versionName"),
            apkUrl = snapshot.getString("apkUrl"),
            sha256 = snapshot.getString("sha256"),
            releaseTitle = snapshot.getString("releaseTitle"),
            releaseNotes = snapshot.getString("releaseNotes"),
            publishedAt = snapshot.getString("publishedAt"),
            sizeBytes = (snapshot.get("sizeBytes") as? Number)?.toLong()
        )
    }

    suspend fun checkForUpdate(
        currentVersion: String = getCurrentVersionName(),
        currentVersionCode: Int = getCurrentVersionCode()
    ): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        _updateStatus.value = UpdateStatus.Checking
        try {
            val payload = testUpdateConfigFetcher?.invoke() ?: fetchFirestoreUpdatePayload()

            val remoteVersionCodeLong = payload.versionCode
            if (remoteVersionCodeLong == null || remoteVersionCodeLong <= 0L) {
                val errorMsg = "Missing or invalid versionCode in Firestore update configuration"
                Log.e("AppUpdateManager", errorMsg)
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return@withContext Result.failure(IllegalArgumentException(errorMsg))
            }

            val rawVersionName = payload.versionName?.trim().orEmpty()
            if (rawVersionName.isBlank()) {
                val errorMsg = "Missing versionName in Firestore update configuration"
                Log.e("AppUpdateManager", errorMsg)
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return@withContext Result.failure(IllegalArgumentException(errorMsg))
            }

            val apkUrl = payload.apkUrl?.trim().orEmpty()
            if (!isAllowedApkUrl(apkUrl)) {
                val errorMsg = "Invalid APK download URL: must match $ALLOWED_APK_URL_PREFIX"
                Log.e("AppUpdateManager", errorMsg)
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return@withContext Result.failure(SecurityException(errorMsg))
            }

            val resolvedSha256 = parseSha256Digest(payload.sha256)
            if (resolvedSha256 == null) {
                val errorMsg = "Missing or invalid SHA-256 digest in Firestore update configuration"
                Log.e("AppUpdateManager", errorMsg)
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return@withContext Result.failure(SecurityException(errorMsg))
            }

            val remoteVersion = cleanVersion(rawVersionName)
            val remoteVersionCode = remoteVersionCodeLong.toInt()
            val tagName = if (rawVersionName.startsWith("v", ignoreCase = true)) rawVersionName else "v$remoteVersion"

            val apkAsset = ReleaseAsset(
                id = remoteVersionCodeLong,
                name = DEFAULT_APK_NAME,
                contentType = "application/vnd.android.package-archive",
                sizeBytes = payload.sizeBytes ?: 0L,
                downloadUrl = apkUrl,
                sha256 = resolvedSha256
            )

            val isAvailable = remoteVersionCodeLong > currentVersionCode.toLong()
            val updateInfo = UpdateInfo(
                tagName = tagName,
                versionName = remoteVersion,
                releaseTitle = payload.releaseTitle?.takeIf { it.isNotBlank() } ?: tagName,
                releaseNotes = payload.releaseNotes ?: "",
                publishedAt = payload.publishedAt ?: "",
                asset = apkAsset,
                isUpdateAvailable = isAvailable,
                currentVersion = currentVersion,
                sha256 = resolvedSha256,
                versionCode = remoteVersionCode
            )

            if (isAvailable) {
                _updateStatus.value = UpdateStatus.Available(updateInfo)
            } else {
                _updateStatus.value = UpdateStatus.UpToDate(currentVersion)
            }

            Result.success(updateInfo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detailedError = formatExceptionReason(e)
            Log.e("AppUpdateManager", "Failed to check for updates: $detailedError", e)
            _updateStatus.value = UpdateStatus.Error(detailedError, e)
            Result.failure(e)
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
        if (apkAsset.sizeBytes > MAX_APK_SIZE_BYTES) {
            val errorMsg = "APK size (${apkAsset.sizeBytes} bytes) exceeds maximum allowed limit of $MAX_APK_SIZE_BYTES bytes"
            _updateStatus.value = UpdateStatus.Error(errorMsg)
            return@withContext Result.failure(IOException(errorMsg))
        }

        val targetFileName = apkAsset.name.ifBlank { DEFAULT_APK_NAME }
        val updatesDir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }

        val targetFile = File(updatesDir, targetFileName)
        val tempFile = File(updatesDir, "$targetFileName.tmp")

        _updateStatus.value = UpdateStatus.Downloading(0, 0L, apkAsset.sizeBytes)

        var call: Call? = null
        val completionHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                call?.cancel()
            }
        }

        try {
            val request = Request.Builder()
                .url(apkAsset.downloadUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            val activeCall = client.newCall(request)
            call = activeCall

            val response = suspendCancellableCoroutine<Response> { cont ->
                cont.invokeOnCancellation {
                    activeCall.cancel()
                    if (tempFile.exists()) tempFile.delete()
                }
                activeCall.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) {
                            cont.resumeWithException(e)
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isActive) {
                            cont.resume(response) { _, _, _ ->
                                response.close()
                            }
                        } else {
                            response.close()
                        }
                    }
                })
            }

            response.use { res ->
                if (!res.isSuccessful) {
                    val statusDetail = res.message.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    val errorMsg = "Download failed with HTTP ${res.code}$statusDetail"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(IOException(errorMsg))
                }

                val body = res.body ?: throw IllegalStateException("Empty response body")
                val contentLength = body.contentLength()
                if (contentLength > MAX_APK_SIZE_BYTES) {
                    val errorMsg = "APK Content-Length ($contentLength bytes) exceeds maximum allowed limit of $MAX_APK_SIZE_BYTES bytes"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(IOException(errorMsg))
                }

                val totalBytes = if (apkAsset.sizeBytes > 0) apkAsset.sizeBytes else contentLength

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesDownloaded = 0L
                        var lastPercent = -1
                        var read: Int

                        while (input.read(buffer).also { read = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            bytesDownloaded += read
                            if (bytesDownloaded > MAX_APK_SIZE_BYTES) {
                                throw IOException("APK download exceeded maximum allowed size of $MAX_APK_SIZE_BYTES bytes")
                            }
                            output.write(buffer, 0, read)

                            val percent = if (totalBytes > 0) {
                                ((bytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }

                            if (percent != lastPercent) {
                                lastPercent = percent
                                _updateStatus.value = UpdateStatus.Downloading(percent, bytesDownloaded, totalBytes)
                                onProgress?.invoke(bytesDownloaded, totalBytes, percent)
                            }
                        }
                        output.flush()
                    }
                }

                currentCoroutineContext().ensureActive()

                val actualSha256 = computeSha256(tempFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    if (targetFile.exists()) targetFile.delete()
                    val errorMsg = "APK integrity check failed (SHA-256 mismatch). Expected $expectedSha256, got $actualSha256"
                    _updateStatus.value = UpdateStatus.Error(errorMsg)
                    return@withContext Result.failure(SecurityException(errorMsg))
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
        } catch (e: CancellationException) {
            if (tempFile.exists()) tempFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to download update: ${e.message}", e)
            if (tempFile.exists()) tempFile.delete()
            val detailedError = formatExceptionReason(e)
            _updateStatus.value = UpdateStatus.Error(detailedError, e)
            Result.failure(e)
        } finally {
            completionHandle?.dispose()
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
                val errorMsg = "APK integrity check failed before installation. Expected $targetHash, got $actualHash"
                _updateStatus.value = UpdateStatus.Error(errorMsg)
                return Result.failure(SecurityException(errorMsg))
            }

            val intent = createInstallIntent(apkFile)
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AppUpdateManager", "Failed to launch installer: ${e.message}", e)
            val detailedError = formatExceptionReason(e)
            _updateStatus.value = UpdateStatus.Error(detailedError, e)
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
