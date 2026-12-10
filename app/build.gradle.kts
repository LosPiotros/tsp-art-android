import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.chaquopy)
}

val localProps = Properties().apply {
  val f = rootProject.file("local.properties")
  if (f.isFile) f.inputStream().use { load(it) }
}

// The engine is the desktop TSP tool's Python code. It is never copied by hand: this task
// copies only the engine packages at build time (no tests, no desktop window, no exe builds):
// engine/, styles/, and from gui/ only the package marker and the Polish texts (gui/i18n.py is
// kept out of the engine's git; without it Polish uses the app's own table alone). Not the face
// model in engine/models: it needs OpenCV 5, and the phone's OpenCV 4.5.1 uses its built-in
// face finder instead.
val engineDir = rootProject.file(providers.gradleProperty("engineDir").get())
val engineHead = providers.exec {
  commandLine("git", "-C", engineDir.absolutePath, "rev-parse", "HEAD")
  isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }
val syncEngine = tasks.register<Sync>("syncEngine") {
  from(engineDir) {
    include("engine/**", "styles/**", "gui/__init__.py", "gui/i18n.py")
    exclude("**/__pycache__/**", "**/*.pyc", "engine/models/**")
  }
  into(layout.buildDirectory.dir("engine"))
  val wanted = providers.gradleProperty("engineCommit").orNull
  val actual = engineHead
  doFirst {
    check(engineDir.resolve("engine/export.py").isFile) {
      "Engine not found at $engineDir (set engineDir in gradle.properties)"
    }
    val head = runCatching { actual.get() }.getOrDefault("")
    if (wanted != null && head != wanted) {
      logger.warn("Engine at $engineDir is at ${head.ifBlank { "an unknown commit" }}, but this app was " +
        "tested with $wanted (engineCommit in gradle.properties).")
    }
  }
}

// Release tasks build the phone-only (arm64) app; everything else also includes the emulator ABI.
val releaseBuild = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
// An App Bundle (.aab, what Google Play takes) keeps both ABIs: Play gives each phone only its
// own part, so the download stays about half the size of the debug APK.
val bundleBuild = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
// -PemulatorRelease=true: a release build (shrunk by R8) that also runs on the emulator, signed
// with the debug key. Only for checking the shrunk app; never for publishing.
val emulatorRelease = providers.gradleProperty("emulatorRelease").orNull == "true"
// -PtestRelease=true: a phone release (arm64) signed with the debug key, for test downloads
// (e.g. a GitHub pre-release) until the real upload key exists. Never for Google Play.
val testRelease = providers.gradleProperty("testRelease").orNull == "true"

android {
  namespace = "com.lospiotros.tspart"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  defaultConfig {
    applicationId = "com.lospiotros.tspart"
    minSdk = 26
    targetSdk = 37
    versionCode = 5
    versionName = "0.6"
    // the engine commit this build bundles, for About and error reports
    val engine = runCatching { engineHead.get() }.getOrDefault("").ifBlank {
      providers.gradleProperty("engineCommit").orNull ?: "unknown"
    }
    buildConfigField("String", "ENGINE_COMMIT", "\"$engine\"")
    ndk {
      // arm64-v8a = phones; x86_64 = the emulator on this PC (debug builds only)
      abiFilters += if (releaseBuild && !emulatorRelease && !bundleBuild) listOf("arm64-v8a") else listOf("arm64-v8a", "x86_64")
    }
  }

  // The signing key never lives in this repo. keystore.properties (storeFile, storePassword,
  // keyAlias, keyPassword) is read from TSP_SIGNING (a path) or ~/.tsp-unbroken/keystore.properties.
  // Without it the release is built unsigned.
  val signingProps = Properties().apply {
    val f = file(System.getenv("TSP_SIGNING") ?: "${System.getProperty("user.home")}/.tsp-unbroken/keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
  }
  signingConfigs {
    if (signingProps.getProperty("storeFile") != null) create("upload") {
      storeFile = file(signingProps.getProperty("storeFile"))
      storePassword = signingProps.getProperty("storePassword")
      keyAlias = signingProps.getProperty("keyAlias")
      keyPassword = signingProps.getProperty("keyPassword")
    }
  }
  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = if (emulatorRelease || testRelease) signingConfigs.getByName("debug") else signingConfigs.findByName("upload")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
}

kotlin {
  jvmToolchain(17)
}

chaquopy {
  defaultConfig {
    version = "3.10"
    localProps.getProperty("chaquopy.buildPython")?.let { buildPython(it) }
    pip {
      install("numpy<1.25")
      install("scipy==1.8.1")
      install("opencv-python==4.5.1.48")
      install("pillow==11.0.0")
    }
  }
  sourceSets {
    getByName("main") {
      srcDir(layout.buildDirectory.dir("engine"))
    }
  }
}

// Every Chaquopy step that reads Python sources must run after the engine copy.
tasks.matching { it.name.startsWith("merge") && it.name.contains("PythonSources") }
  .configureEach { dependsOn(syncEngine) }
tasks.named("preBuild") { dependsOn(syncEngine) }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  // PC unit tests (app/src/test): the real org.json instead of Android's empty stand-in
  testImplementation(libs.junit)
  testImplementation(libs.json)
}
