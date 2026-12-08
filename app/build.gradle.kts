import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val localProperties = Properties().apply {
  val localPropsFile = File(rootDir, "local.properties")
  if (localPropsFile.exists()) {
    FileInputStream(localPropsFile).use { stream -> load(stream) }
  }
}
val releaseStoreFilePath = localProperties.getProperty("RELEASE_STORE_FILE")?.takeIf { it.isNotBlank() }
val releaseStoreFile = releaseStoreFilePath?.let { path ->
  val raw = File(path)
  if (raw.isAbsolute) raw
  else {
    val fromRoot = File(rootDir, path)
    if (fromRoot.exists()) fromRoot else file(path)
  }
} ?: file("${project.projectDir}/keystore/release-keystore.jks")
val releaseStorePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasReleaseSigning = releaseStorePassword != null &&
  releaseKeyAlias != null &&
  releaseKeyPassword != null &&
  releaseStoreFile.exists()

android {
  namespace = "com.duyuni.app"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.duyuni.app"
    minSdk = 24
    targetSdk = 36
    versionCode = 13
    versionName = "2.1"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      if (hasReleaseSigning) {
        storeFile = releaseStoreFile
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
      if (!file("${project.projectDir}/google-services.json").exists()) {
        resValue("string", "default_web_client_id", "")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
    buildConfig = true
    resValues = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.testLogging {
          events("failed")
          showExceptions = true
          showCauses = true
          showStackTraces = true
          exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

val isReleaseBuildRequested = gradle.startParameter.taskNames.any {
  it.contains("release", ignoreCase = true)
}

googleServices {
  missingGoogleServicesStrategy = if (isReleaseBuildRequested) {
    MissingGoogleServicesStrategy.ERROR
  } else {
    MissingGoogleServicesStrategy.WARN
  }
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  implementation(libs.firebase.firestore)

  // Firebase Auth and Google Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
  coreLibraryDesugaring(libs.desugar.jdk.libs)
}

abstract class RestoreDebugKeystoreTask : DefaultTask() {
  @get:InputFile
  @get:Optional
  abstract val base64File: RegularFileProperty

  @get:OutputFile
  abstract val targetKeystoreFile: RegularFileProperty

  @get:Input
  abstract val expectedSha1: Property<String>

  @TaskAction
  fun restore() {
    val b64File = base64File.orNull?.asFile
    val target = targetKeystoreFile.get().asFile
    val expected = expectedSha1.get()

    if (b64File == null || !b64File.exists()) {
      logger.warn("[restoreDebugKeystore] Warning: Base64 backup file not found. Skipping.")
      return
    }

    val tempKeystore = File.createTempFile("debug_keystore_check", ".jks")
    try {
      val base64Content = b64File.readText().trim()
      val decodedBytes = Base64.getMimeDecoder().decode(base64Content)
      tempKeystore.writeBytes(decodedBytes)

      val decodedSha1 = computeKeystoreSha1(tempKeystore)
      if (decodedSha1 == null) {
        logger.warn("[restoreDebugKeystore] Warning: Could not read certificate fingerprint from decoded ${b64File.name}.")
        return
      }

      if (!decodedSha1.equals(expected, ignoreCase = true)) {
        logger.warn("[restoreDebugKeystore] Warning: ${b64File.name} SHA-1 ($decodedSha1) does not match expected SHA-1 ($expected). Skipping restore.")
        return
      }

      val currentSha1 = computeKeystoreSha1(target)
      if (currentSha1 == null || !currentSha1.equals(expected, ignoreCase = true)) {
        Files.copy(
          tempKeystore.toPath(),
          target.toPath(),
          StandardCopyOption.REPLACE_EXISTING
        )
        println("[restoreDebugKeystore] Restored ${target.name} from ${b64File.name} (SHA-1: $expected)")
      } else {
        println("[restoreDebugKeystore] ${target.name} already has the expected SHA-1: $expected")
      }
    } catch (e: Exception) {
      logger.warn("[restoreDebugKeystore] Warning: Failed to restore debug.keystore: ${e.message}")
    } finally {
      tempKeystore.delete()
    }
  }

  private fun computeKeystoreSha1(keystoreFile: File, storePass: String = "android", alias: String = "androiddebugkey"): String? {
    if (!keystoreFile.exists() || keystoreFile.length() == 0L) return null
    return try {
      val ks = try {
        KeyStore.getInstance("PKCS12").apply {
          FileInputStream(keystoreFile).use { load(it, storePass.toCharArray()) }
        }
      } catch (_: Exception) {
        KeyStore.getInstance("JKS").apply {
          FileInputStream(keystoreFile).use { load(it, storePass.toCharArray()) }
        }
      }
      val cert = ks.getCertificate(alias)
        ?: ks.aliases().asSequence().mapNotNull { ks.getCertificate(it) }.firstOrNull()
        ?: return null
      val md = MessageDigest.getInstance("SHA-1")
      val digest = md.digest(cert.encoded)
      digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
      null
    }
  }
}

val restoreDebugKeystore = tasks.register<RestoreDebugKeystoreTask>("restoreDebugKeystore") {
  description = "Automatically restores debug.keystore from debug.keystore.base64 if SHA-1 matches expected value"
  val b64 = File(rootDir, "debug.keystore.base64")
  if (b64.exists()) {
    base64File.set(b64)
  }
  targetKeystoreFile.set(File(rootDir, "debug.keystore"))
  expectedSha1.set("B6:B9:D3:CA:1A:9C:15:BA:84:3E:4F:D3:3E:C9:45:D4:25:6E:68:7B")
}

tasks.named("preBuild").configure {
  dependsOn(restoreDebugKeystore)
}

abstract class VerifyReleaseSigningTask : DefaultTask() {
  @get:Input
  abstract val releaseSigningConfigured: Property<Boolean>

  @get:Input
  abstract val keystorePath: Property<String>

  @TaskAction
  fun verify() {
    if (!releaseSigningConfigured.get()) {
      throw GradleException(
        "Release signing configuration is missing! Provide RELEASE_STORE_PASSWORD, " +
          "RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD, and a valid keystore file in " +
          "local.properties (expected keystore: ${keystorePath.get()})."
      )
    }
  }
}

val verifyReleaseSigning = tasks.register<VerifyReleaseSigningTask>("verifyReleaseSigning") {
  description = "Fails release builds if release signing credentials or keystore file are missing"
  releaseSigningConfigured.set(hasReleaseSigning)
  keystorePath.set(releaseStoreFile.absolutePath)
}

tasks.matching {
  it.name == "preReleaseBuild" ||
    it.name == "packageRelease" ||
    it.name == "packageReleaseBundle" ||
    it.name == "signReleaseBundle"
}.configureEach {
  dependsOn(verifyReleaseSigning)
}

abstract class VerifyReleaseGoogleServicesTask : DefaultTask() {
  @get:Input
  abstract val googleServicesConfigured: Property<Boolean>

  @get:Input
  abstract val googleServicesPath: Property<String>

  @TaskAction
  fun verify() {
    if (!googleServicesConfigured.get()) {
      throw GradleException(
        "google-services.json is missing or empty! Release builds require a valid Firebase " +
          "configuration at ${googleServicesPath.get()} so default_web_client_id is not empty."
      )
    }
  }
}

val googleServicesFile = file("${project.projectDir}/google-services.json")
val verifyReleaseGoogleServices = tasks.register<VerifyReleaseGoogleServicesTask>("verifyReleaseGoogleServices") {
  description = "Fails release builds if google-services.json is missing or empty"
  googleServicesConfigured.set(googleServicesFile.exists() && googleServicesFile.length() > 0L)
  googleServicesPath.set(googleServicesFile.absolutePath)
}

tasks.matching {
  it.name == "preReleaseBuild" ||
    it.name == "processReleaseGoogleServices" ||
    it.name == "packageRelease" ||
    it.name == "packageReleaseBundle" ||
    it.name == "signReleaseBundle"
}.configureEach {
  dependsOn(verifyReleaseGoogleServices)
}
