plugins {
    // No versions here: AGP is already on the build classpath from the app
    // module; requesting a version for com.android.test clashes with it.
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.zelect0r.zamr.macrobenchmark"
    compileSdk = 35

    // The app under test for macrobenchmarks.
    targetProjectPath = ":app"

    defaultConfig {
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
}

// Only run benchmarks against the release build: R8 + shrink + baseline profiles.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enable = true }
}
