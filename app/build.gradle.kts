import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

val uploadKeyFile = rootProject.file("keystore.properties")
val uploadKey = Properties().apply {
  if (uploadKeyFile.exists()) uploadKeyFile.inputStream().use { load(it) }
}

// Google Play's Android TV track only accepts a bundle that requires a TV, and the phone track only one that
// doesn't. Same code, two bundles: add -PtvOnly for the TV one. Version codes: phone odd, TV the next even one.
val tvOnly = providers.gradleProperty("tvOnly").isPresent

// LumaNight Plus, the edition on GitHub with deeper controls: one APK for phones and TVs, next to the Play one.
val plus = providers.gradleProperty("plus").isPresent

android {
  namespace = "com.lumanight.tv"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.lumanight.tv"
    minSdk = 28
    targetSdk = 36
    versionCode = if (tvOnly) 20 else 19
    manifestPlaceholders["requiresTv"] = tvOnly
    versionName = "1.8.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      if (uploadKeyFile.exists()) {
        storeFile = rootProject.file(uploadKey.getProperty("KEYSTORE_FILE"))
        storePassword = uploadKey.getProperty("KEYSTORE_PASSWORD")
        keyAlias = uploadKey.getProperty("KEY_ALIAS")
        keyPassword = uploadKey.getProperty("KEY_PASSWORD")
      }
    }
  }

  if (plus) defaultConfig.applicationId = "com.lumanight.tv.plus"

  buildTypes {
    release {
      signingConfig = signingConfigs.getByName("release")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  sourceSets {
    getByName("main").kotlin.directories.add(if (plus) "src/plus/kotlin" else "src/play/kotlin")
    if (plus) {
      listOf("debug", "release").forEach {
        getByName(it).manifest.srcFile("src/plus/AndroidManifest.xml")
        getByName(it).res.directories.add("src/plus/res")
      }
      getByName("main").assets.directories.add("src/tvOnly/assets")
      getByName("test").kotlin.directories.add("src/plusTest/kotlin")
    }
  }

  // The phone remote needs network access, which only the TV bundle asks for.
  if (tvOnly) {
    sourceSets {
      listOf("debug", "release").forEach { getByName(it).manifest.srcFile("src/tvOnly/AndroidManifest.xml") }
      getByName("main").assets.directories.add("src/tvOnly/assets")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

// Never silently produce an unsigned release when upload credentials are absent.
tasks.matching { it.name == "validateSigningRelease" }.configureEach {
  val credentialsFile = uploadKeyFile
  doFirst { check(credentialsFile.exists()) { "Release signing requires local keystore.properties" } }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.activity.compose)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.tv.material)
  implementation(libs.androidx.datastore.preferences)

  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
}
