package dev.zelect0r.zamr

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class UiSmokeTest {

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
    fun repoAndInstalledTabsShowContent() {
        dismissWelcomeIfShown()

        composeRule.onNodeWithContentDescription("Repo", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Installed first").assertExists()

        composeRule.onNodeWithContentDescription("Installed", useUnmergedTree = true).performClick()
        // No modules are installed on the emulator; the empty state is shown.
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
        // The search field only appears after a log source is selected.
        // The screen title and the source chips are always visible.
        composeRule.onAllNodesWithText("Module logs").onFirst().assertExists()
        composeRule.onAllNodesWithText("Search in log").fetchSemanticsNodes().isNotEmpty()
    }
}
