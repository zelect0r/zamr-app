import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    // AGP 9 ships built-in Kotlin support — no kotlin-android plugin needed.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.zelect0r.zamr"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.zelect0r.zamrm"
        minSdk = 26
        targetSdk = 35
        versionCode = 19
        versionName = "0.1.18"

        buildConfigField("String", "REPO_DEFAULT_BASE_URL", "\"https://zelect0r.github.io/zamr/\"")
    }

    signingConfigs {
        // Fixed placeholder keystore so local debug builds (and release builds
        // without CI secrets) share one signature. The in-app updater relies on
        // matching signatures between the installed app and the downloaded APK.
        create("zamr") {
            storeFile = rootProject.file("keystore/zamr-debug.jks")
            storePassword = "zamrdebug"
            keyAlias = "zamr"
            keyPassword = "zamrdebug"
        }

        // Private release keystore supplied via CI secrets; never committed.
        // Env: ZAMR_KEYSTORE_B64 (base64 of the .jks file), ZAMR_KEYSTORE_PASSWORD,
        // ZAMR_KEY_PASSWORD, ZAMR_KEY_ALIAS (defaults to "zamr").
        val releaseB64 = System.getenv("ZAMR_KEYSTORE_B64")
        if (!releaseB64.isNullOrBlank()) {
            create("zamrRelease") {
                val ksFile = layout.buildDirectory.get().asFile.resolve("keystore/zamr-release.jks")
                ksFile.parentFile.mkdirs()
                ksFile.writeBytes(Base64.getDecoder().decode(releaseB64))
                storeFile = ksFile
                storePassword = System.getenv("ZAMR_KEYSTORE_PASSWORD")
                    ?: error("ZAMR_KEYSTORE_PASSWORD is not set")
                keyAlias = System.getenv("ZAMR_KEY_ALIAS") ?: "zamr"
                // keytool stores the PKCS12 key under the keystore password.
                keyPassword = System.getenv("ZAMR_KEYSTORE_PASSWORD")
                    ?: error("ZAMR_KEYSTORE_PASSWORD is not set")
            }
        }
    }

    buildTypes {
        debug {
            // With CI secrets present (benchmark runs) build a non-debuggable
            // debug APK so measurements reflect release-like performance.
            isDebuggable = System.getenv("ZAMR_KEYSTORE_B64") == null
            signingConfig = if (signingConfigs.findByName("zamrRelease") != null) {
                // Use the private key when CI secrets are present (benchmark
                // instrumentation must match the installed app's signature).
                signingConfigs.getByName("zamrRelease")
            } else {
                signingConfigs.getByName("zamr")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (signingConfigs.findByName("zamrRelease") != null) {
                signingConfigs.getByName("zamrRelease")
            } else {
                signingConfigs.getByName("zamr")
            }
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
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    testOptions {
        unitTests {
            // Robolectric needs Android resources for the Compose UI tests.
            isIncludeAndroidResources = true
        }
    }
}

// AGP 9 built-in Kotlin: configure the Kotlin compiler via the KGP extension.
kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.nanohttpd)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.commonmark)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
}
