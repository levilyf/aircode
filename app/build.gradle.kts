import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.util.Properties
import java.util.zip.ZipInputStream

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }
  ndkVersion = "27.2.12479018"

  defaultConfig {
    applicationId = "com.aistudio.aircode.qkrmvz"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // ABI selection is configured by splits below. Do not also set ndk.abiFilters here.
    externalNativeBuild {
      cmake {
        arguments("-DANDROID_STL=c++_shared")
      }
    }

    val dotEnv = Properties().apply {
      val envFile = rootProject.file(".env")
      if (envFile.isFile) envFile.inputStream().use(::load)
    }
    fun publicOAuthConfig(key: String): String {
      val raw = (dotEnv.getProperty(key) ?: System.getenv(key) ?: "").trim().trim('"')
      val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"")
      return "\"$escaped\""
    }
    buildConfigField("String", "AIRCODE_GITHUB_OAUTH_CLIENT_ID", publicOAuthConfig("AIRCODE_GITHUB_OAUTH_CLIENT_ID"))
    buildConfigField("String", "AIRCODE_SLACK_OAUTH_CLIENT_ID", publicOAuthConfig("AIRCODE_SLACK_OAUTH_CLIENT_ID"))
    buildConfigField("String", "AIRCODE_GOOGLE_OAUTH_CLIENT_ID", publicOAuthConfig("AIRCODE_GOOGLE_OAUTH_CLIENT_ID"))
    buildConfigField("String", "AIRCODE_CIMD_BASE_URL", publicOAuthConfig("AIRCODE_CIMD_BASE_URL"))
    buildConfigField("String", "AIRCODE_OAUTH_BROKER_URL", publicOAuthConfig("AIRCODE_OAUTH_BROKER_URL"))
  }

  splits {
    abi {
      isEnable = true
      reset()
      include("armeabi-v7a", "arm64-v8a", "x86_64")
      isUniversalApk = true
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.22.1"
    }
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
      pickFirsts += listOf("**/libnode.so", "**/libc++_shared.so")
    }
    resources {
      excludes += listOf(
        "META-INF/DEPENDENCIES",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "plugin.properties"
      )
    }
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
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
  ignoreList.add("AIRCODE_GITHUB_OAUTH_CLIENT_ID")
  ignoreList.add("AIRCODE_SLACK_OAUTH_CLIENT_ID")
  ignoreList.add("AIRCODE_GOOGLE_OAUTH_CLIENT_ID")
  ignoreList.add("AIRCODE_CIMD_BASE_URL")
  ignoreList.add("AIRCODE_OAUTH_BROKER_URL")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.browser)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.markdown.renderer)
  implementation(libs.markdown.renderer.code)
  implementation(libs.eclipse.jgit)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

abstract class CopyPreviewApkTask : DefaultTask() {
  @get:InputFile abstract val sourceApk: RegularFileProperty
  @get:OutputFile abstract val targetApk: RegularFileProperty

  @TaskAction
  fun copyApk() {
    sourceApk.get().asFile.copyTo(targetApk.get().asFile, overwrite = true)
  }
}

val syncPreviewDebugApk by tasks.registering(CopyPreviewApkTask::class) {
  sourceApk.set(layout.buildDirectory.file("outputs/apk/debug/app-universal-debug.apk"))
  targetApk.set(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
  mustRunAfter("packageDebug", "createDebugApkListingFileRedirect")
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
  finalizedBy(syncPreviewDebugApk)
}

abstract class EnsureNodeNativeLibsTask : DefaultTask() {
  @get:Internal abstract val jniLibsDir: DirectoryProperty
  @get:Internal abstract val nodeIncludeDir: DirectoryProperty
  @get:Internal abstract val cacheArchiveFile: RegularFileProperty

  @TaskAction
  fun ensureNativeLibs() {
    val abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")
    val jniRoot = jniLibsDir.get().asFile
    val includeRoot = nodeIncludeDir.get().asFile
    val hasAllLibs = abis.all { abi ->
      val lib = File(jniRoot, "$abi/libnode.so")
      lib.isFile && lib.length() > 0L
    }
    val versionHeader = File(includeRoot, "node_version.h")
    val versionHeaderText = if (versionHeader.isFile) versionHeader.readText() else ""
    val hasHeaders = versionHeader.isFile &&
      versionHeader.length() > 0L &&
      versionHeaderText.contains("NODE_MAJOR_VERSION 24") &&
      versionHeaderText.contains("NODE_MINOR_VERSION 22") &&
      versionHeaderText.contains("NODE_PATCH_VERSION 1")
    if (hasAllLibs && hasHeaders) return

    if (!hasHeaders && includeRoot.exists()) {
      includeRoot.deleteRecursively()
    }

    val expectedSha256 = "d6fd9f610fe5d81fede8f0d400c5a62723247725a19831835f15abf4f0604250"
    val archiveUrl = "https://github.com/fogtape/nodejs-mobile/releases/download/v24.22.1-0/nodejs-mobile-android-24.22.1-0.zip"
    val archiveFile = cacheArchiveFile.get().asFile
    archiveFile.parentFile?.mkdirs()

    fun sha256Hex(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
          val read = input.read(buf)
          if (read <= 0) break
          digest.update(buf, 0, read)
        }
      }
      return digest.digest().joinToString("") { "%02x".format(it) }
    }

    if (!archiveFile.isFile || sha256Hex(archiveFile) != expectedSha256) {
      val tmpDownload = File(archiveFile.parentFile, "${archiveFile.name}.part")
      tmpDownload.delete()
      logger.lifecycle("Downloading pinned Node.js 24.22.1-0 Android runtime...")
      val client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(30))
        .build()
      val request = HttpRequest.newBuilder(URI.create(archiveUrl))
        .timeout(Duration.ofMinutes(5))
        .GET()
        .build()
      val response = client.send(request, HttpResponse.BodyHandlers.ofFile(tmpDownload.toPath()))
      if (response.statusCode() !in 200..299) {
        tmpDownload.delete()
        error("Failed to download Node.js Android runtime (HTTP ${response.statusCode()}): $archiveUrl")
      }
      val actualSha256 = sha256Hex(tmpDownload)
      if (actualSha256 != expectedSha256) {
        tmpDownload.delete()
        error("SHA-256 mismatch for nodejs-mobile-android-24.22.1-0.zip: expected $expectedSha256, got $actualSha256")
      }
      if (!tmpDownload.renameTo(archiveFile)) {
        tmpDownload.copyTo(archiveFile, overwrite = true)
        tmpDownload.delete()
      }
    }

    val buffer = ByteArray(64 * 1024)
    val extractedAbis = mutableSetOf<String>()
    ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val normalized = entry.name.replace('\\', '/')
          val matchedAbi = abis.firstOrNull { abi ->
            normalized == "$abi/libnode.so" || normalized.endsWith("/$abi/libnode.so")
          }
          if (matchedAbi != null) {
            val outFile = File(jniRoot, "$matchedAbi/libnode.so")
            if (!outFile.isFile || outFile.length() == 0L) {
              outFile.parentFile?.mkdirs()
              val tmpOut = File(outFile.parentFile, "libnode.so.part")
              tmpOut.outputStream().use { fos ->
                var len = zis.read(buffer)
                while (len > 0) {
                  fos.write(buffer, 0, len)
                  len = zis.read(buffer)
                }
              }
              if (!tmpOut.renameTo(outFile)) {
                tmpOut.copyTo(outFile, overwrite = true)
                tmpOut.delete()
              }
            }
            extractedAbis += matchedAbi
          } else if (!hasHeaders) {
            val marker = "/include/node/"
            val idx = normalized.indexOf(marker)
            val relHeader = when {
              idx >= 0 -> normalized.substring(idx + marker.length)
              normalized.startsWith("include/node/") -> normalized.removePrefix("include/node/")
              else -> null
            }
            if (!relHeader.isNullOrBlank() && !relHeader.contains("..")) {
              val headerOut = File(includeRoot, relHeader)
              headerOut.parentFile?.mkdirs()
              headerOut.outputStream().use { fos ->
                var len = zis.read(buffer)
                while (len > 0) {
                  fos.write(buffer, 0, len)
                  len = zis.read(buffer)
                }
              }
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val missing = abis.filterNot { abi -> File(jniRoot, "$abi/libnode.so").isFile }
    if (missing.isNotEmpty()) {
      error("Missing libnode.so for ABIs $missing after extracting $archiveFile (found $extractedAbis)")
    }
    val updatedVersionHeader = File(includeRoot, "node_version.h").let { if (it.isFile) it.readText() else "" }
    if (!updatedVersionHeader.contains("NODE_MAJOR_VERSION 24") || !updatedVersionHeader.contains("NODE_MINOR_VERSION 22")) {
      error("Bundled Node.js headers do not match Node 24.22.1 after extraction.")
    }
  }
}

val ensureNodeNativeLibs by tasks.registering(EnsureNodeNativeLibsTask::class) {
  jniLibsDir.set(layout.projectDirectory.dir("src/main/jniLibs"))
  nodeIncludeDir.set(layout.projectDirectory.dir("src/main/cpp/include/node"))
  cacheArchiveFile.set(layout.buildDirectory.file("tmp/nodejs-mobile-android-24.22.1-0.zip"))
}

tasks.matching {
  it.name == "preBuild" ||
    it.name.startsWith("configureCMake") ||
    it.name.startsWith("buildCMake") ||
    (it.name.startsWith("merge") && it.name.contains("JniLib"))
}.configureEach {
  dependsOn(ensureNodeNativeLibs)
}
