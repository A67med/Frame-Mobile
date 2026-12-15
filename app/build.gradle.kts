import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

val localProperties =
  Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
      localFile.inputStream().use { load(it) }
    }
  }

val keystoreProperties =
  Properties().apply {
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.exists()) {
      keystoreFile.inputStream().use { load(it) }
    }
  }

val releaseKeystorePath =
  keystoreProperties.getProperty("storeFile")
    ?: System.getenv("FRAME_KEYSTORE_PATH")
val releaseKeystorePassword =
  keystoreProperties.getProperty("storePassword")
    ?: System.getenv("FRAME_KEYSTORE_PASSWORD")
val releaseKeyAlias =
  keystoreProperties.getProperty("keyAlias")
    ?: System.getenv("FRAME_KEY_ALIAS")
val releaseKeyPassword =
  keystoreProperties.getProperty("keyPassword")
    ?: System.getenv("FRAME_KEY_PASSWORD")
val hasReleaseSigning =
  !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    rootProject.file(releaseKeystorePath).exists()

val targetAbiProp = project.findProperty("targetAbi")?.toString() ?: localProperties.getProperty("targetAbi")
val enableX86 = project.findProperty("enableX86") != "false"
val x86Abis = if (enableX86) listOf("x86", "x86_64") else emptyList()
val activeAbis =
  if (!targetAbiProp.isNullOrBlank()) {
    targetAbiProp.split(",").map { it.trim() }
  } else {
    listOf("arm64-v8a", "armeabi-v7a") + x86Abis
  }
// AGP cannot build an app bundle while ABI splits produce multiple APKs (issuetracker 402800800).
val isBundleBuild =
  gradle.startParameter.taskNames.any { it.substringAfterLast(':').startsWith("bundle") }
val stableVersionCode = project.findProperty("versionCodeOverride")?.toString()?.toIntOrNull() ?: 13
val stableVersionName = project.findProperty("versionNameOverride")?.toString()?.takeIf { it.isNotBlank() } ?: "0.8.1"

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose.compiler)
  alias(libs.plugins.kotlinx.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room)
  alias(libs.plugins.ktlint)
}


android {
  namespace = "app.gyrolet.mpvrx"
  ndkVersion = "27.3.13750724"
  compileSdk {
    version =
      release(37) {
        minorApiLevel = 2
      }
  }

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.22.1"
    }
  }

  sourceSets.getByName("androidTest").assets.srcDir("schemas")

  defaultConfig {
    applicationId = "com.a67med.frame"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    minSdk = 26
    targetSdk = 36
    versionCode = stableVersionCode
    versionName = stableVersionName

    vectorDrawables {
      useSupportLibrary = true
    }

    buildConfigField("String", "GIT_SHA", "\"${getCommitSha()}\"")
    buildConfigField("int", "GIT_COUNT", getCommitCount())
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = rootProject.file(releaseKeystorePath!!)
        storePassword = releaseKeystorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
  }

  flavorDimensions += "distribution"

  productFlavors {
    create("standard") {
      dimension = "distribution"
      buildConfigField("boolean", "IS_PLAY_STORE_BUILD", "false")
      buildConfigField("boolean", "ENABLE_UPDATE_FEATURE", "true")
      buildConfigField("String", "UPDATE_APK_VARIANT", "\"standard\"")
      buildConfigField("boolean", "SCOPED_STORAGE_ONLY", "true")
      buildConfigField("boolean", "MPV_SUPPORTS_VULKAN", "true")
      buildConfigField("boolean", "MPV_SUPPORTS_MEDIACODEC_VULKAN", "false")
      buildConfigField("boolean", "MPV_SUPPORTS_MOTION_INTERPOLATION", "false")
      buildConfigField("boolean", "MPV_SUPPORTS_DOLBY_VISION_DIRECT", "false")
      buildConfigField("boolean", "MPV_SUPPORTS_IN_PLACE_SURFACE", "false")
    }

    configureEach {
      buildConfigField("boolean", "ENABLE_YTDLP", "false")
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  splits {
    abi {
      isEnable = !isBundleBuild
      reset()
      include(*activeAbis.toTypedArray())
      isUniversalApk = activeAbis.size > 1
    }
  }

  buildTypes {
    named("release") {
      isMinifyEnabled = true
      isShrinkResources = true
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
      )
      ndk {
        debugSymbolLevel = "SYMBOL_TABLE"
      }
    }

    named("debug") {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-dev.${getCommitCount()}"
    }
  }

  compileOptions {
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    viewBinding = true
    buildConfig = true
    resValues = true
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/DEPENDENCIES"
      excludes += "META-INF/LICENSE*"
      excludes += "META-INF/NOTICE*"
      excludes += "META-INF/*.kotlin_module"
      excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
    jniLibs {
      useLegacyPackaging = true
      pickFirsts += "**/libc++_shared.so"
    }
  }

  androidResources {
    localeFilters += "en"
  }

  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
}

kotlin {
  compilerOptions {
    freeCompilerArgs.addAll(
      "-opt-in=com.google.accompanist.permissions.ExperimentalPermissionsApi",
      "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
      "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
    )
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

composeCompiler {
  includeSourceInformation = false
}

room {
  schemaDirectory("$projectDir/schemas")
}

// Ship no ART profiles: AGP otherwise compiles the AndroidX libraries' own profiles into each release.
tasks.configureEach {
  if (name.startsWith("compile") && name.endsWith("ArtProfile")) enabled = false
}

configurations.configureEach {
  // AndroidX pulls ProfileInstaller in only to install those profiles.
  exclude(group = "androidx.profileinstaller", module = "profileinstaller")
}

dependencies {
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.ui)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidsvg)
  implementation(libs.androidx.material3.android)
  implementation(libs.google.material)
  debugImplementation(libs.androidx.ui.tooling)
  implementation(libs.bundles.compose.navigation3)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.kmp.vibrate)
  implementation(libs.androidx.compose.constraintlayout)
  implementation(libs.androidx.constraintlayout)
  implementation(libs.composables.lucide.android)
  implementation(libs.mediasession)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.palette)

  implementation(platform(libs.koin.bom))
  implementation(libs.bundles.koin)

  implementation(libs.seeker)
  implementation(libs.compose.prefs)
  implementation(libs.markdown.renderer.m3)

  implementation(libs.accompanist.permissions)

  implementation(libs.room.runtime)
  ksp(libs.room.compiler)

  implementation(libs.kotlinx.immutable.collections)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.timber)
  implementation(libs.okhttp)
  implementation(libs.jsoup)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.exoplayer.core)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.ui)
  implementation(platform(libs.sora.editor.bom))
  implementation(libs.sora.editor)
  implementation(libs.sora.language.textmate)

  coreLibraryDesugaring(libs.desugar.jdk.libs)

  implementation(libs.truetype.parser)
  implementation(libs.fsaf)
  implementation(libs.mediainfo.lib)

  "standardImplementation"(variantOf(libs.mpvlib.standard) { artifactType("aar") })

  constraints { implementation(libs.guava) }
  implementation(libs.libarchive.android)
  implementation(libs.reorderable)
  implementation(libs.androidx.biometric)
  implementation(libs.haze.blur)
  implementation(libs.kyant.backdrop)
  implementation(libs.kyant.shapes)

  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation("androidx.compose.ui:ui-test-junit4")
  androidTestImplementation(libs.android.test.runner)
  androidTestImplementation(libs.android.test.ext.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}

// ---------------- Git helpers ----------------

fun getCommitCount(): String = runCommand("git rev-list --count HEAD")?.toIntOrNull()?.toString() ?: "0"

fun getCommitSha(): String = runCommand("git rev-parse --short HEAD")?.takeIf { it.matches(Regex("[0-9a-f]{4,40}")) } ?: "unknown"

fun runCommand(command: String): String? =
  try {
    val parts = command.split(' ')
    val process =
      ProcessBuilder(parts)
        .directory(rootProject.projectDir)
        .redirectErrorStream(true)
        .start()

    val output =
      process.inputStream
        .bufferedReader()
        .readText()
        .trim()

    output.takeIf { process.waitFor() == 0 && it.isNotEmpty() }
  } catch (e: Exception) {
    null
  }
