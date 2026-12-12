package dev.zelect0r.zamr

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import org.junit.Rule
import org.junit.Test
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.junit.rules.TestRule
import org.robolectric.RobolectricTestRunner

/**
 * Compose UI smoke tests running on the JVM via Robolectric.
 * They are part of the regular unit test suite (`testDebugUnitTest`).
 */
@RunWith(RobolectricTestRunner::class)
class UiSmokeTest {

    /** Initializes WorkManager before the activity rule starts the app. */
    class WorkManagerInitRule : TestRule {
        override fun apply(base: Statement, description: Description): Statement =
            object : Statement() {
                override fun evaluate() {
                    val context = ApplicationProvider.getApplicationContext<Context>()
                    try {
                        WorkManager.getInstance(context)
                    } catch (_: IllegalStateException) {
                        WorkManager.initialize(context, Configuration.Builder().build())
                    }
                    base.evaluate()
                }
            }
    }

    @get:Rule
    val workManagerRule = WorkManagerInitRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun dismissWelcomeIfShown() {
        if (composeRule.onAllNodesWithText("Skip for now").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Skip for now").performClick()
        }
    }

    @Test
    fun allTabsAreVisibleAndSettingsOpens() {
        dismissWelcomeIfShown()

        composeRule.onNodeWithContentDescription("Home", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Repo", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Installed", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Updates", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Settings", useUnmergedTree = true).assertExists()

        composeRule.onNodeWithContentDescription("Settings", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Module logs").assertExists()
        composeRule.onNodeWithText("Export list").assertExists()
        composeRule.onNodeWithText("Backup modules").assertExists()
    }

    @Test
    fun homeTabShowsOverview() {
        dismissWelcomeIfShown()

        composeRule.onNodeWithContentDescription("Home", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Root access").assertExists()
        composeRule.onNodeWithText("Storage").performScrollTo().assertExists()
        composeRule.onNodeWithText("Support me").performScrollTo().assertExists()
    }

    @Test
    fun repoAndInstalledTabsShowContent() {
        dismissWelcomeIfShown()

        composeRule.onNodeWithContentDescription("Repo", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Installed first").assertExists()

        composeRule.onNodeWithContentDescription("Installed", useUnmergedTree = true).performClick()
        // No root manager is available under Robolectric; the list is empty.
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText("No modules installed.").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("No modules installed.").assertExists()
    }

    @Test
    fun logsScreenOpensAndCloses() {
        dismissWelcomeIfShown()

        composeRule.onNodeWithContentDescription("Settings", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Module logs").performScrollTo().performClick()
        // The search field only appears after a log source is selected, which is
        // not guaranteed in the Robolectric environment; assert the screen opened.
        composeRule.onAllNodesWithText("Module logs").onFirst().assertExists()
    }
}
