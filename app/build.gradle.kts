plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.example.notifylog"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.notifylog"
        minSdk = 24
        targetSdk = 36
        versionCode = 19
        versionName = "2.8"
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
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
      buildConfig = false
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

val desktopApkDir = file(System.getProperty("user.home") + "/Desktop").let {
    if (it.exists()) it else rootProject.projectDir.parentFile
}

val debugApkInput = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
val desktopApkFile = File(desktopApkDir, "NotifyLog.apk")
val rootApkFile = File(rootProject.projectDir, "NotifyLog_new.apk")
val wifiServerApkFile = File(rootProject.projectDir, "wifi_server/NotifyLog.apk")

tasks.register("copyDebugApkToDesktop") {
    dependsOn("packageDebug")
    inputs.file(debugApkInput)
    outputs.file(desktopApkFile)
    doLast {
        val src = inputs.files.singleFile
        val dst = outputs.files.singleFile
        if (src.exists()) {
            src.copyTo(dst, overwrite = true)
            println("Copied APK to Desktop: ${dst.absolutePath}")
        }
    }
}

tasks.register("copyDebugApkToRoot") {
    dependsOn("packageDebug")
    inputs.file(debugApkInput)
    outputs.files(rootApkFile, wifiServerApkFile)
    doLast {
        val src = inputs.files.singleFile
        val dstList = outputs.files.toList()
        if (src.exists()) {
            for (dst in dstList) {
                dst.parentFile?.mkdirs()
                src.copyTo(dst, overwrite = true)
                println("Copied APK to: ${dst.absolutePath}")
            }
        }
    }
}

val releaseApkInput = layout.buildDirectory.file("outputs/apk/release/app-release.apk")

tasks.register("copyReleaseApkToDesktop") {
    dependsOn("packageRelease")
    inputs.file(releaseApkInput)
    outputs.file(desktopApkFile)
    doLast {
        val src = inputs.files.singleFile
        val dst = outputs.files.singleFile
        if (src.exists()) {
            src.copyTo(dst, overwrite = true)
            println("Copied Release APK to Desktop: ${dst.absolutePath}")
        }
    }
}

tasks.register("copyReleaseApkToRoot") {
    dependsOn("packageRelease")
    inputs.file(releaseApkInput)
    outputs.files(rootApkFile, wifiServerApkFile)
    doLast {
        val src = inputs.files.singleFile
        val dstList = outputs.files.toList()
        if (src.exists()) {
            for (dst in dstList) {
                dst.parentFile?.mkdirs()
                src.copyTo(dst, overwrite = true)
                println("Copied Release APK to: ${dst.absolutePath}")
            }
        }
    }
}

afterEvaluate {
    tasks.named("assembleDebug").configure {
        finalizedBy("copyDebugApkToDesktop", "copyDebugApkToRoot")
    }
    tasks.named("assembleRelease").configure {
        finalizedBy("copyReleaseApkToDesktop", "copyReleaseApkToRoot")
    }
}
