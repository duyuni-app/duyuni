package com.duyuni.app

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppUpdateManager
import com.duyuni.app.data.ReleaseAsset
import com.duyuni.app.data.UpdateInfo
import com.duyuni.app.data.UpdateStatus
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppUpdateManagerTest {

    private lateinit var context: Context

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
        // Equal versions
        assertEquals(0, AppUpdateManager.compareVersions("1.0", "1.0"))
        assertEquals(0, AppUpdateManager.compareVersions("v1.0", "1.0"))
        assertEquals(0, AppUpdateManager.compareVersions("1.0.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0", "1.0"))

        // Remote is newer
        assertTrue(AppUpdateManager.compareVersions("1.1", "1.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("v1.1", "1.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("2.0", "1.9.9") > 0)
        assertTrue(AppUpdateManager.compareVersions("1.10", "1.9") > 0)
        assertTrue(AppUpdateManager.isNewerVersion("1.1", "1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.1", "1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.0.0", "1.0"))

        // Remote is older
        assertTrue(AppUpdateManager.compareVersions("1.0", "1.1") < 0)
        assertTrue(AppUpdateManager.compareVersions("0.9", "1.0") < 0)
        assertFalse(AppUpdateManager.isNewerVersion("0.9", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.1"))
    }

    private val validSha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    @Test
    fun testUpdateCheck_withMockClient_newerVersionAvailable() = runBlocking {
        val mockJson = """
            {
              "tag_name": "v1.1",
              "name": "Duyuni v1.1",
              "body": "- Added new features\n- Bug fixes",
              "published_at": "2026-10-12T14:00:00Z",
              "assets": [
                {
                  "id": 12345,
                  "name": "app-release.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 20000000,
                  "digest": "sha256:$validSha256",
                  "browser_download_url": "https://github.com/duyuni-app/duyuni/releases/download/v1.1/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val mockClient = createMockOkHttpClient(200, mockJson)
        val manager = AppUpdateManager(context, mockClient)

        val result = manager.checkForUpdate(currentVersion = "1.0")
        assertTrue(result.isSuccess)

        val updateInfo = result.getOrNull()
        assertNotNull(updateInfo)
        assertEquals("v1.1", updateInfo!!.tagName)
        assertEquals("1.1", updateInfo.versionName)
        assertEquals("Duyuni v1.1", updateInfo.releaseTitle)
        assertEquals("- Added new features\n- Bug fixes", updateInfo.releaseNotes)
        assertTrue(updateInfo.isUpdateAvailable)
        assertEquals("app-release.apk", updateInfo.asset.name)
        assertEquals(20000000L, updateInfo.asset.sizeBytes)
        assertEquals(validSha256, updateInfo.sha256)
        assertEquals(validSha256, updateInfo.asset.sha256)

        assertTrue(manager.updateStatus.value is UpdateStatus.Available)
    }

    @Test
    fun testUpdateCheck_withMockClient_sameVersionUpToDate() = runBlocking {
        val mockJson = """
            {
              "tag_name": "v1.0",
              "name": "v1.0",
              "body": "Initial release",
              "published_at": "2026-10-12T12:00:00Z",
              "assets": [
                {
                  "id": 12345,
                  "name": "app-release.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 20000000,
                  "digest": "sha256:$validSha256",
                  "browser_download_url": "https://github.com/duyuni-app/duyuni/releases/download/v1.0/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val mockClient = createMockOkHttpClient(200, mockJson)
        val manager = AppUpdateManager(context, mockClient)

        val result = manager.checkForUpdate(currentVersion = "1.0")
        assertTrue(result.isSuccess)

        val updateInfo = result.getOrNull()
        assertNotNull(updateInfo)
        assertFalse(updateInfo!!.isUpdateAvailable)
        assertTrue(manager.updateStatus.value is UpdateStatus.UpToDate)
    }

    @Test
    fun testUpdateCheck_withMockClient_noApkAssetReturnsFailure() = runBlocking {
        val mockJson = """
            {
              "tag_name": "v1.1",
              "name": "v1.1",
              "body": "No APK",
              "assets": []
            }
        """.trimIndent()

        val mockClient = createMockOkHttpClient(200, mockJson)
        val manager = AppUpdateManager(context, mockClient)

        val result = manager.checkForUpdate(currentVersion = "1.0")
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
    fun testUpdateCheck_missingSha256Digest_failsClosed() = runBlocking {
        val mockJson = """
            {
              "tag_name": "v1.1",
              "name": "Duyuni v1.1",
              "body": "Release without digest",
              "published_at": "2026-10-12T14:00:00Z",
              "assets": [
                {
                  "id": 12345,
                  "name": "app-release.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/duyuni-app/duyuni/releases/download/v1.1/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val mockClient = createMockOkHttpClient(200, mockJson)
        val manager = AppUpdateManager(context, mockClient)

        val result = manager.checkForUpdate(currentVersion = "1.0")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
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
            id = 1L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = apkBytes.size.toLong(),
            downloadUrl = "https://example.com/app-release.apk",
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
            sha256 = expectedDifferentHash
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
            id = 2L,
            name = "app-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = apkBytes.size.toLong(),
            downloadUrl = "https://example.com/app-release.apk",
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
            sha256 = actualHash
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
        assertTrue(manager.updateStatus.value is UpdateStatus.Error)
    }

    private fun createMockOkHttpClient(responseCode: Int, responseBody: String): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(responseCode)
                    .message(if (responseCode == 200) "OK" else "Error")
                    .body(responseBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }
}
