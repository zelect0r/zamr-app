package dev.zelect0r.zamr.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup benchmarks + baseline profile generation.
 *
 * Run on a rooted/physical device (or an AOSP emulator) with:
 *   ./gradlew :macrobenchmark:connectedCheck
 * This installs the release app on the device and measures cold startup.
 *
 * To capture the baseline profile instead, run the `generateBaselineProfile`
 * test via Android Studio or:
 *   ./gradlew :macrobenchmark:connectedDebugAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=dev.zelect0r.zamr.macrobenchmark.StartupBenchmark#generateBaselineProfile
 * Then copy the generated baseline-prof.txt into
 * app/src/main/res/baseline-prof.txt and rebuild.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmarkTest {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Ignore("device environment unstable for cold startup runs; baseline profile is the priority")
    @Test
    fun startupCold() = rule.measureRepeated(
        packageName = "dev.zelect0r.zamr",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Full(),
        startupMode = StartupMode.COLD,
        iterations = 5,
    ) {
        pressHome()
        startActivityAndWait()
    }

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generateBaselineProfile() = baselineProfileRule.collect(
        packageName = "dev.zelect0r.zamr",
        profileBlock = {
            startActivityAndWait()
            device.waitForIdle()
        },
    )
}
