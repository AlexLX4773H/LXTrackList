import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

val envFile = rootProject.file(".env")
val envProperties = Properties()
if (envFile.exists()) {
  envFile.forEachLine { line ->
    val trimmed = line.trim()
    if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
      val key = trimmed.substringBefore("=").trim()
      val value = trimmed.substringAfter("=").trim()
      envProperties.setProperty(key, value)
    }
  }
}

fun cleanConfigValue(raw: String?): String? =
  raw?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim()?.takeIf { it.isNotBlank() }

fun prop(name: String): String? = cleanConfigValue(envProperties.getProperty(name))
fun env(name: String): String? = cleanConfigValue(System.getenv(name))
fun resolveConfig(vararg keys: String): String {
  for (key in keys) {
    prop(key)?.let { return it }
    env(key)?.let { return it }
  }
  return ""
}

android {
  namespace = "com.lx.tracklist"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.lx.tracklist"
    minSdk = 26
    targetSdk = 36
    versionCode = 1007
    versionName = "1.0.7"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val isPublicRelease = cleanConfigValue(
      prop("PUBLIC_RELEASE") ?: env("PUBLIC_RELEASE") ?: (project.findProperty("PUBLIC_RELEASE") as? String)
    )?.equals("true", ignoreCase = true) == true

    val jikanBaseUrl = resolveConfig("JIKAN_BASE_URL").ifBlank { "https://api.jikan.moe/v4" }
    // For public APK distributions (PUBLIC_RELEASE=true), keep third-party API secrets out of BuildConfig
    // and rely on user-entered keys in Settings -> External Sync Jobs -> API Keys.
    val tmdbReadToken = if (isPublicRelease) "" else resolveConfig("TMDB_READ_ACCESS_TOKEN", "TMDB_API_KEY")
    val malClientId = if (isPublicRelease) "" else resolveConfig("MAL_CLIENT_ID")
    val googleBooksApiKey = if (isPublicRelease) "" else resolveConfig("GOOGLE_BOOKS_API_KEY")
    val igdbClientId = if (isPublicRelease) "" else resolveConfig("IGDB_CLIENT_ID")
    val igdbClientSecret = if (isPublicRelease) "" else resolveConfig("IGDB_CLIENT_SECRET")
    val rawgApiKey = if (isPublicRelease) "" else resolveConfig("RAWG_API_KEY")
    val steamGridDbApiKey = if (isPublicRelease) "" else resolveConfig("STEAMGRIDDB_API_KEY")
    buildConfigField("String", "JIKAN_BASE_URL", "\"$jikanBaseUrl\"")
    buildConfigField("String", "TMDB_READ_ACCESS_TOKEN", "\"$tmdbReadToken\"")
    buildConfigField("String", "MAL_CLIENT_ID", "\"$malClientId\"")
    buildConfigField("String", "GOOGLE_BOOKS_API_KEY", "\"$googleBooksApiKey\"")
    buildConfigField("String", "IGDB_CLIENT_ID", "\"$igdbClientId\"")
    buildConfigField("String", "IGDB_CLIENT_SECRET", "\"$igdbClientSecret\"")
    buildConfigField("String", "RAWG_API_KEY", "\"$rawgApiKey\"")
    buildConfigField("String", "STEAMGRIDDB_API_KEY", "\"$steamGridDbApiKey\"")
  }

  val releaseKeystorePath = cleanConfigValue(
    System.getenv("KEYSTORE_PATH") ?: (project.findProperty("KEYSTORE_PATH") as? String)
  )
  val releaseKeystoreFile = if (releaseKeystorePath != null) {
    val f = file(releaseKeystorePath)
    if (f.exists()) f else rootProject.file(releaseKeystorePath)
  } else {
    val localApp = file("release.jks")
    val localRoot = rootProject.file("release.jks")
    if (localApp.exists()) localApp else if (localRoot.exists()) localRoot else null
  }
  val releaseStorePassword = cleanConfigValue(
    System.getenv("KEYSTORE_PASSWORD") ?: (project.findProperty("KEYSTORE_PASSWORD") as? String)
  )
  val releaseKeyAlias = cleanConfigValue(
    System.getenv("KEY_ALIAS") ?: (project.findProperty("KEY_ALIAS") as? String)
  )
  val releaseKeyPassword = cleanConfigValue(
    System.getenv("KEY_PASSWORD")
      ?: System.getenv("KEYSTORE_PASSWORD")
      ?: (project.findProperty("KEY_PASSWORD") as? String)
      ?: (project.findProperty("KEYSTORE_PASSWORD") as? String)
  )

  val missingSigningItems = buildList {
    if (releaseKeystoreFile == null || !releaseKeystoreFile.exists()) {
      add("KEYSTORE_PATH (or release.jks file)")
    }
    if (releaseStorePassword == null) add("KEYSTORE_PASSWORD")
    if (releaseKeyAlias == null) add("KEY_ALIAS")
    if (releaseKeyPassword == null) add("KEY_PASSWORD")
  }

  signingConfigs {
    create("release") {
      if (missingSigningItems.isEmpty()) {
        storeFile = releaseKeystoreFile
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
        enableV1Signing = true
        enableV2Signing = true
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
  }

  tasks.matching {
    it.name == "assembleRelease" ||
      it.name == "bundleRelease" ||
      it.name.startsWith("packageRelease") ||
      it.name.startsWith("validateSigningRelease") ||
      it.name.startsWith("signRelease")
  }.configureEach {
    doFirst {
      if (missingSigningItems.isNotEmpty()) {
        throw GradleException(
          "Release build aborted: missing signing configuration (${missingSigningItems.joinToString(", ")}). " +
            "Set KEYSTORE_PATH (or provide release.jks), KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD."
        )
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)

  // Room
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // Coil (Image Loading)
  implementation(libs.coil.compose)

  // Gson (JSON Import/Export)
  implementation(libs.gson)

  // OkHttp (Networking & Remote Metadata Sync)
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")

  // Custom Tabs & Security for OAuth
  implementation("androidx.browser:browser:1.8.0")
  implementation("androidx.security:security-crypto:1.1.0-alpha06")

  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
