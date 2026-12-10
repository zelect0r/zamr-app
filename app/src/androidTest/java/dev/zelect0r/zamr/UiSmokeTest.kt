package dev.zelect0r.zamr

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/**
 * Smoke test: the app launches, the tab bar is present and the Settings
 * screen can be opened.
 */
class UiSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun settingsTabOpens() {
        // On first launch a root-selection welcome dialog may be shown; skip it.
        if (composeRule.onAllNodesWithText("Skip for now").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onAllNodesWithText("Skip for now").onFirst().performClick()
        }

        // Open the Settings tab (bottom navigation).
        composeRule.onAllNodesWithText("Settings").onFirst().performClick()

        // Verify a settings element is visible.
        composeRule.onAllNodesWithText("Module logs").onFirst().assertExists()
    }
}
