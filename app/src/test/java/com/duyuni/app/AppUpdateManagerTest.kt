package com.duyuni.app

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppUpdateManager
import com.duyuni.app.data.ReleaseAsset
import com.duyuni.app.data.RemoteUpdatePayload
import com.duyuni.app.data.UpdateInfo
import com.duyuni.app.data.UpdateStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppUpdateManagerTest {

    private lateinit var context: Context
    private val validSha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testVersionCleanUp() {
        assertEquals("1.0", AppUpdateManager.cleanVersion("v1.0"))
        assertEquals("1.0", AppUpdateManager.cleanVersion("V1.0"))
        assertEquals("1.2.3", AppUpdateManager.cleanVersion("  v1.2.3  "))
        assertEquals("2.0.0", AppUpdateManager.cleanVersion("2.0.0"))
    }

    @Test
    fun testVersionComparisons() {
        assertEquals(0, AppUpdateManager.compareVersions("1.0", "1.0"))
        assertEquals(0, AppUpdateManager.compareVersions("v1.0", "1.0"))
        assertEquals(0, AppUpdateManager.compareVersions("1.0.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0", "1.0"))

        assertTrue(AppUpdateManager.compareVersions("1.1", "1.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("v1.1", "1.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("2.0", "1.9.9") > 0)
        assertTrue(AppUpdateManager.compareVersions("1.10", "1.9") > 0)
        assertTrue(AppUpdateManager.isNewerVersion("1.1", "1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.1", "1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.0", "1.0"))

        assertTrue(AppUpdateManager.compareVersions("1.0", "1.1") < 0)
        assertTrue(AppUpdateManager.compareVersions("0.9", "1.0") < 0)
        assertFalse(AppUpdateManager.isNewerVersion("0.9", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.1"))
    }

    @Test
    fun testCheckForUpdate_higherFirestoreVersionCode_returnsAvailable() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                RemoteUpdatePayload(
                    versionCode = 6L,
                    versionName = "1.5",
                    apkUrl = "https://github.com/duyuni-app/duyuni/releases/download/v1.5/app-release.apk",
                    sha256 = validSha256,
                    releaseTitle = "Duyuni v1.5",
                    releaseNotes = "Bug fixes",
                    sizeBytes = 20_000_000L
                )
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isSuccess)

        val updateInfo = result.getOrNull()
        assertNotNull(updateInfo)
        assertTrue(updateInfo!!.isUpdateAvailable)
        assertEquals(6, updateInfo.versionCode)
        assertEquals("1.5", updateInfo.versionName)
        assertEquals("v1.5", updateInfo.tagName)
        assertEquals(
            "https://github.com/duyuni-app/duyuni/releases/download/v1.5/app-release.apk",
            updateInfo.asset.downloadUrl
        )
        assertEquals(validSha256, updateInfo.sha256)
        assertEquals(validSha256, updateInfo.asset.sha256)
        assertTrue(manager.updateStatus.value is UpdateStatus.Available)
    }

    @Test
    fun testCheckForUpdate_equalOrLowerFirestoreVersionCode_returnsUpToDate() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                RemoteUpdatePayload(
                    versionCode = 5L,
                    versionName = "1.4",
                    apkUrl = "https://github.com/duyuni-app/duyuni/releases/download/v1.4/app-release.apk",
                    sha256 = validSha256
                )
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isSuccess)
        val updateInfo = result.getOrNull()!!
        assertFalse(updateInfo.isUpdateAvailable)
        assertEquals(5, updateInfo.versionCode)
        assertTrue(manager.updateStatus.value is UpdateStatus.UpToDate)
    }

    @Test
    fun testCheckForUpdate_nonHttpsUrl_failsClosed() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                RemoteUpdatePayload(
                    versionCode = 6L,
                    versionName = "1.5",
                    apkUrl = "http://insecure.example.com/app-release.apk",
                    sha256 = validSha256
                )
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
    }

    @Test
    fun testCheckForUpdate_disallowedHttpsHost_failsClosed() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                RemoteUpdatePayload(
                    versionCode = 6L,
                    versionName = "1.5",
                    apkUrl = "https://evil.example.com/app-release.apk",
                    sha256 = validSha256
                )
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
    }

    @Test
    fun testCheckForUpdate_otherGithubRepoOrUserContentUrl_failsClosed() = runBlocking {
        val disallowedUrls = listOf(
            "https://github.com/example/duyuni/releases/download/v1.5/app-release.apk",
            "https://objects.githubusercontent.com/github-production-release-asset/app-release.apk",
            "https://github.com/duyuni-app/duyuni/releases/download/../../other/repo/app.apk",
            "https://github.com/duyuni-app/duyuni/releases/download/"
        )
        for (url in disallowedUrls) {
            val manager = AppUpdateManager(context).apply {
                testUpdateConfigFetcher = {
                    RemoteUpdatePayload(
                        versionCode = 6L,
                        versionName = "1.5",
                        apkUrl = url,
                        sha256 = validSha256
                    )
                }
            }
            val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
            assertTrue("Expected SecurityException for URL: $url", result.isFailure)
            assertTrue("Expected SecurityException for URL: $url", result.exceptionOrNull() is SecurityException)
            assertTrue(manager.updateStatus.value is UpdateStatus.Error)
        }
    }

    @Test
    fun testCheckForUpdate_invalidOrMissingSha256_failsClosed() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                RemoteUpdatePayload(
                    versionCode = 6L,
                    versionName = "1.5",
                    apkUrl = "https://github.com/duyuni-app/duyuni/releases/download/v1.5/app-release.apk",
                    sha256 = "not-a-valid-sha256"
                )
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
    }

    @Test
    fun testCheckForUpdate_firestoreError_failsClosedWithoutFallback() = runBlocking {
        val manager = AppUpdateManager(context).apply {
            testUpdateConfigFetcher = {
                throw IllegalStateException("Firestore unavailable")
            }
        }

        val result = manager.checkForUpdate(currentVersion = "1.4", currentVersionCode = 5)
        assertTrue(result.isFailure)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
    }

    @Test
    fun testInstallIntentGeneration() {
        val manager = AppUpdateManager(context)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val testApk = File(updatesDir, "test.apk").apply { writeText("fake apk content") }

        val intent = manager.createInstallIntent(testApk)
        assertNotNull(intent)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun testUnknownAppSourcesIntent() {
        val manager = AppUpdateManager(context)
        val intent = manager.createManageUnknownAppSourcesIntent()
        assertNotNull(intent)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun testClearCachedUpdates() {
        val manager = AppUpdateManager(context)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val testApk = File(updatesDir, "cached.apk").apply { writeText("cached") }
        assertTrue(testApk.exists())

        manager.clearCachedUpdates()
        assertFalse(testApk.exists())
    }

    @Test
    fun testDownloadUpdate_sha256Mismatch_deletesFileAndFails() = runBlocking {
        val apkBytes = "malicious-or-corrupted-apk-bytes".toByteArray()
        val expectedDifferentHash = "0000000000000000000000000000000000000000000000000000000000000000"

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(apkBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()

        val manager = AppUpdateManager(context, mockClient)
        manager.clearCachedUpdates()

        val asset = ReleaseAsset(
            id = 6L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = apkBytes.size.toLong(),
            downloadUrl = "https://cdn.example.com/app-release.apk",
            sha256 = expectedDifferentHash
        )
        val updateInfo = UpdateInfo(
            tagName = "v1.5",
            versionName = "1.5",
            releaseTitle = "v1.5",
            releaseNotes = "",
            publishedAt = "",
            asset = asset,
            isUpdateAvailable = true,
            currentVersion = "1.4",
            sha256 = expectedDifferentHash,
            versionCode = 6
        )

        val result = manager.downloadUpdate(updateInfo)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)

        val updatesDir = File(context.cacheDir, AppUpdateManager.CACHE_DIR_NAME)
        assertFalse(File(updatesDir, "app-release.apk").exists())
        assertFalse(File(updatesDir, "app-release.apk.tmp").exists())
    }

    @Test
    fun testDownloadUpdate_matchingSha256_succeedsAndInstallChecksIntegrity() = runBlocking {
        val apkBytes = "valid-apk-payload-bytes".toByteArray()
        val tempFile = File(context.cacheDir, "hash_ref.bin").apply { writeBytes(apkBytes) }
        val actualHash = AppUpdateManager.computeSha256(tempFile)
        tempFile.delete()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(apkBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()

        val manager = AppUpdateManager(context, mockClient)
        manager.clearCachedUpdates()

        val asset = ReleaseAsset(
            id = 6L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = apkBytes.size.toLong(),
            downloadUrl = "https://cdn.example.com/app-release.apk",
            sha256 = actualHash
        )
        val updateInfo = UpdateInfo(
            tagName = "v1.5",
            versionName = "1.5",
            releaseTitle = "v1.5",
            releaseNotes = "",
            publishedAt = "",
            asset = asset,
            isUpdateAvailable = true,
            currentVersion = "1.4",
            sha256 = actualHash,
            versionCode = 6
        )

        val downloadResult = manager.downloadUpdate(updateInfo)
        assertTrue(downloadResult.isSuccess)
        val downloadedApk = downloadResult.getOrThrow()
        assertTrue(downloadedApk.exists())
        assertTrue(manager.updateStatus.value is UpdateStatus.Downloaded)

        // Tamper with the downloaded APK before installApk runs
        downloadedApk.writeText("tampered-after-download")
        val installResult = manager.installApk(downloadedApk, actualHash)
        assertTrue(installResult.isFailure)
        assertTrue(installResult.exceptionOrNull() is SecurityException)
        assertFalse(downloadedApk.exists())
        val installError = manager.updateStatus.value as? UpdateStatus.Error
        assertNotNull(installError)
        assertTrue(installError!!.message.contains("Expected $actualHash"))
    }

    @Test
    fun testDownloadUpdate_sendsDuyuniUpdateUserAgentAndPropagatesHttp404Detail() = runBlocking {
        var capturedUserAgent: String? = null
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                capturedUserAgent = chain.request().header("User-Agent")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val manager = AppUpdateManager(context, mockClient)
        val asset = ReleaseAsset(
            id = 7L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = 100L,
            downloadUrl = "https://github.com/example/repo/releases/download/v1.6/app-release.apk",
            sha256 = validSha256
        )
        val updateInfo = UpdateInfo(
            tagName = "v1.6",
            versionName = "1.6",
            releaseTitle = "v1.6",
            releaseNotes = "",
            publishedAt = "",
            asset = asset,
            isUpdateAvailable = true,
            currentVersion = "1.5",
            sha256 = validSha256,
            versionCode = 7
        )

        val result = manager.downloadUpdate(updateInfo)
        assertEquals(AppUpdateManager.USER_AGENT, capturedUserAgent)
        assertTrue(result.isFailure)
        val err = manager.updateStatus.value as? UpdateStatus.Error
        assertNotNull(err)
        assertTrue(err!!.message.contains("HTTP 404"))
        assertTrue(err.message.contains("Not Found"))
    }

    @Test
    fun testDownloadUpdate_networkTimeoutPropagatesExactExceptionReason() = runBlocking {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { _ ->
                throw java.net.SocketTimeoutException("Read timed out")
            }
            .build()

        val manager = AppUpdateManager(context, mockClient)
        val asset = ReleaseAsset(
            id = 7L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = 100L,
            downloadUrl = "https://github.com/example/repo/releases/download/v1.6/app-release.apk",
            sha256 = validSha256
        )
        val updateInfo = UpdateInfo(
            tagName = "v1.6",
            versionName = "1.6",
            releaseTitle = "v1.6",
            releaseNotes = "",
            publishedAt = "",
            asset = asset,
            isUpdateAvailable = true,
            currentVersion = "1.5",
            sha256 = validSha256,
            versionCode = 7
        )

        val result = manager.downloadUpdate(updateInfo)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is java.net.SocketTimeoutException)
        val err = manager.updateStatus.value as? UpdateStatus.Error
        assertNotNull(err)
        assertTrue(err!!.message.contains("SocketTimeoutException"))
        assertTrue(err.message.contains("Read timed out"))
    }

    @Test
    fun testDownloadUpdate_exceedingMaxApkSizeUpFrontOrWhileStreaming_failsAndDeletesTemp() = runBlocking {
        val managerNoNetwork = AppUpdateManager(context)
        managerNoNetwork.clearCachedUpdates()

        val oversizedMetadataInfo = UpdateInfo(
            tagName = "v1.6",
            versionName = "1.6",
            releaseTitle = "v1.6",
            releaseNotes = "",
            publishedAt = "",
            asset = ReleaseAsset(
                id = 7L,
                name = "app-release.apk",
                contentType = "application/vnd.android.package-archive",
                sizeBytes = AppUpdateManager.MAX_APK_SIZE_BYTES + 1L,
                downloadUrl = "https://github.com/duyuni-app/duyuni/releases/download/v1.6/app-release.apk",
                sha256 = validSha256
            ),
            isUpdateAvailable = true,
            currentVersion = "1.5",
            sha256 = validSha256,
            versionCode = 7
        )

        val metaResult = managerNoNetwork.downloadUpdate(oversizedMetadataInfo)
        assertTrue(metaResult.isFailure)
        assertTrue(metaResult.exceptionOrNull() is IOException)
        assertTrue(managerNoNetwork.updateStatus.value is UpdateStatus.Error)

        // Streaming overflow test (unknown Content-Length -1L, stream emits > 100 MB)
        val chunk = ByteArray(64 * 1024)
        var remaining = AppUpdateManager.MAX_APK_SIZE_BYTES + 65_536L
        val streamingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val oversizedBody = object : ResponseBody() {
                    override fun contentType() = "application/vnd.android.package-archive".toMediaType()
                    override fun contentLength() = -1L
                    override fun source(): BufferedSource {
                        return object : Source {
                            override fun read(sink: Buffer, byteCount: Long): Long {
                                if (remaining <= 0L) return -1L
                                val toWrite = minOf(byteCount, chunk.size.toLong(), remaining).toInt()
                                sink.write(chunk, 0, toWrite)
                                remaining -= toWrite
                                return toWrite.toLong()
                            }

                            override fun timeout(): Timeout = Timeout.NONE
                            override fun close() {}
                        }.buffer()
                    }
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(oversizedBody)
                    .build()
            }
            .build()

        val streamManager = AppUpdateManager(context, streamingClient)
        val streamInfo = oversizedMetadataInfo.copy(
            asset = oversizedMetadataInfo.asset.copy(sizeBytes = 0L)
        )
        val streamResult = streamManager.downloadUpdate(streamInfo)
        assertTrue(streamResult.isFailure)
        assertTrue(streamResult.exceptionOrNull() is IOException)
        assertTrue(streamManager.updateStatus.value is UpdateStatus.Error)

        val updatesDir = File(context.cacheDir, AppUpdateManager.CACHE_DIR_NAME)
        assertFalse(File(updatesDir, "app-release.apk").exists())
        assertFalse(File(updatesDir, "app-release.apk.tmp").exists())
    }

    @Test
    fun testDownloadUpdate_coroutineCancellationCancelsOkHttpCallAndRethrows() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val observedCallCancelled = CompletableDeferred<Boolean>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                started.complete(Unit)
                val deadline = System.currentTimeMillis() + 3_000L
                while (!chain.call().isCanceled() && System.currentTimeMillis() < deadline) {
                    Thread.sleep(10)
                }
                observedCallCancelled.complete(chain.call().isCanceled())
                throw IOException("Canceled")
            }
            .build()

        val manager = AppUpdateManager(context, mockClient)
        manager.clearCachedUpdates()

        val updateInfo = UpdateInfo(
            tagName = "v1.6",
            versionName = "1.6",
            releaseTitle = "v1.6",
            releaseNotes = "",
            publishedAt = "",
            asset = ReleaseAsset(
                id = 7L,
                name = "app-release.apk",
                contentType = "application/vnd.android.package-archive",
                sizeBytes = 1024L,
                downloadUrl = "https://github.com/duyuni-app/duyuni/releases/download/v1.6/app-release.apk",
                sha256 = validSha256
            ),
            isUpdateAvailable = true,
            currentVersion = "1.5",
            sha256 = validSha256,
            versionCode = 7
        )

        val deferred = async {
            manager.downloadUpdate(updateInfo)
        }
        started.await()
        deferred.cancel()

        val awaited = runCatching { deferred.await() }
        assertTrue(deferred.isCancelled)
        assertTrue(awaited.exceptionOrNull() is CancellationException)
        assertTrue(observedCallCancelled.await())
        assertFalse(manager.updateStatus.value is UpdateStatus.Error)

        val updatesDir = File(context.cacheDir, AppUpdateManager.CACHE_DIR_NAME)
        assertFalse(File(updatesDir, "app-release.apk.tmp").exists())
    }
}
