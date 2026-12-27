plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "dev.thomasbuilds.spectre"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }

  defaultConfig {
    applicationId = "dev.thomasbuilds.spectre"
    minSdk = 31
    targetSdk = 37
    versionCode = 103999
    versionName = "0.1.3"
    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
      versionNameSuffix = providers.gradleProperty("commit").map { "-debug-$it" }.getOrElse("-debug")
      isMinifyEnabled = providers.gradleProperty("minify").isPresent
    }
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      vcsInfo { include = false }
    }
  }

  androidResources {
    localeFilters += "en"
  }

  lint {
    checkAllWarnings = true
    warningsAsErrors = true
    checkReleaseBuilds = false
    disable += setOf("SyntheticAccessor", "MemberExtensionConflict")
    disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
  }

  dependenciesInfo {
    includeInApk = false
  }

  packaging {
    jniLibs {
      // The libraries come stripped. Where an NDK is installed, stripping them again would change the APK.
      keepDebugSymbols += "**/*.so"
    }
    resources {
      excludes += setOf("DebugProbesKt.bin", "**/*.kotlin_builtins")
    }
  }
}

base {
  archivesName = "spectre"
}

// baseline.prof is not always deterministic, which would break the reproducible build F-Droid needs.
tasks.named { it.contains("ArtProfile") }.configureEach { enabled = false }

// AndroidX brings this library along to install that profile. Without one, it only costs time at every start.
configurations.configureEach { exclude(group = "androidx.profileinstaller") }

kotlin {
  jvmToolchain(25)
  compilerOptions {
    allWarningsAsErrors = providers.environmentVariable("CI").isPresent
    freeCompilerArgs.add("-Xreturn-value-checker=full")
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.viewmodel)
  implementation(libs.androidx.lifecycle.viewmodel.savedstate)
  implementation(libs.kotlinx.coroutines.android)
}
