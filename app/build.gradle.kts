import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
  alias(libs.plugins.google.services)
  alias(libs.plugins.firebase.crashlytics)
}

fun localProperty(name: String): String {
  val file = rootProject.file("local.properties")
  if (!file.exists()) return ""
  val properties = Properties()
  file.inputStream().use { properties.load(it) }
  return properties.getProperty(name, "")
}

android {
  namespace = "com.agilepixel.tsundoku"
  compileSdk = 37
  defaultConfig {
    applicationId = "com.agilepixel.tsundoku"
    minSdk = 26
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

// Optional Google Books key for the fallback lookup. Set GOOGLE_BOOKS_API_KEY in
    // local.properties; with none, only Open Library is used. Kept out of string resources so it
    // is never offered for translation.
    buildConfigField("String", "GOOGLE_BOOKS_API_KEY", "\"${localProperty("GOOGLE_BOOKS_API_KEY")}\"")
  }

  androidResources {
    // Builds the list of languages the app offers from the values-xx folders present, so the
    // phone's per-app language setting stays correct as translations are added.
    generateLocaleConfig = true
  }

  // The release key lives outside the repo; local.properties (not committed) says where it is.
  // Without those settings the release build is simply left unsigned.
  val releaseStore = localProperty("RELEASE_STORE_FILE")
  signingConfigs {
    if (releaseStore.isNotEmpty()) {
      create("release") {
        storeFile = file(releaseStore)
        storePassword = localProperty("RELEASE_STORE_PASSWORD")
        keyAlias = localProperty("RELEASE_KEY_ALIAS")
        keyPassword = localProperty("RELEASE_STORE_PASSWORD")
      }
    }
  }

  buildTypes {
    debug {
      // Adds two made-up languages for testing: "English (XA)" stretches and accents every string
      // to show text that is hard-coded or does not fit, and "Arabic (XB)" flips the layout
      // right-to-left. Choose them in the phone's language settings on a debug build.
      isPseudoLocalesEnabled = true
    }
    release {
      isMinifyEnabled = false
      if (releaseStore.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

  testOptions {
    // Lets plain JVM tests hold Android types (such as a Context) they never call.
    unitTests.isReturnDefaultValues = true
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

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)
  androidTestImplementation(libs.androidx.work.testing)

  implementation(project(":core"))

  // Dependency injection
  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

  // Firebase and Google sign-in
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  // Crash reports, so problems readers hit are seen and fixed. Free on the Spark plan.
  implementation(libs.firebase.crashlytics)
  // AI picks of related links (Gemini's free tier), and the console switch that turns them on and off.
  implementation(libs.firebase.ai)
  implementation(libs.firebase.config)
  // App Check: Play Integrity in release builds, a registered debug token in debug builds.
  releaseImplementation(libs.firebase.appcheck.playintegrity)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.google.id)
  implementation(libs.kotlinx.coroutines.play.services)

  // Background work: the optional daily reading reminder
  implementation(libs.androidx.work.runtime)

  // Home screen widgets
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)

  // Barcode scanning
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.camera.mlkit.vision)
  implementation(libs.mlkit.barcode.scanning)

  // Book cover images
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)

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
  implementation(libs.androidx.compose.material.icons.core)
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
  androidTestImplementation(libs.kotlinx.coroutines.test)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
