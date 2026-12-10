plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "dev.zelect0r.zamr"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.zelect0r.zamr"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.1.3"

        buildConfigField("String", "REPO_DEFAULT_BASE_URL", "\"https://zelect0r.github.io/zamr/\"")
    }

    signingConfigs {
        // Fixed placeholder keystore so local builds and CI releases share one
        // signature, which lets the in-app updater install downloaded releases.
        // Replace with a private keystore (CI secret) for production.
        create("zamr") {
            storeFile = rootProject.file("keystore/zamr-debug.jks")
            storePassword = "zamrdebug"
            keyAlias = "zamr"
            keyPassword = "zamrdebug"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("zamr")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("zamr")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}
