plugins {
    // No versions here: AGP is already on the build classpath from the app
    // module; requesting a version for com.android.test clashes with it.
    id("com.android.test")
    // AGP 9 ships built-in Kotlin support — no kotlin-android plugin needed.
}

import java.util.Base64

android {
    namespace = "dev.zelect0r.zamr.macrobenchmark"
    compileSdk = 35

    // Self-instrumenting test module: the benchmarks run inside the app
    // under test (default would require a separate instrumentation target).
    experimentalProperties["android.experimental.self-instrumenting"] = true

    // The app under test for macrobenchmarks.
    targetProjectPath = ":app"

    defaultConfig {
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The instrumentation APK must be signed like the app under test
    // (private release key in CI, placeholder locally), otherwise Android
    // denies the instrumentation (signature mismatch).
    signingConfigs {
        val releaseB64 = System.getenv("ZAMR_KEYSTORE_B64")
        if (!releaseB64.isNullOrBlank()) {
            create("zamr") {
                val ksFile = layout.buildDirectory.get().asFile.resolve("keystore/zamr-release.jks")
                ksFile.parentFile.mkdirs()
                ksFile.writeBytes(Base64.getDecoder().decode(releaseB64))
                storeFile = ksFile
                storePassword = System.getenv("ZAMR_KEYSTORE_PASSWORD")
                    ?: error("ZAMR_KEYSTORE_PASSWORD is not set")
                keyAlias = System.getenv("ZAMR_KEY_ALIAS") ?: "zamr"
                keyPassword = System.getenv("ZAMR_KEYSTORE_PASSWORD")
                    ?: error("ZAMR_KEYSTORE_PASSWORD is not set")
            }
        } else {
            create("zamr") {
                storeFile = rootProject.file("keystore/zamr-debug.jks")
                storePassword = "zamrdebug"
                keyAlias = "zamr"
                keyPassword = "zamrdebug"
            }
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("zamr")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// AGP 9 built-in Kotlin: configure the Kotlin compiler via the KGP extension.
kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.benchmark.macro)
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
}

// Only run benchmarks against the release build: R8 + shrink + baseline profiles.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enable = true }
}
