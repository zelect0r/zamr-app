package dev.zelect0r.zamr

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Accessibility audit: every actionable node must expose an accessible name
 * (text, content description or state description). Runs on the JVM via
 * Robolectric as part of `testDebugUnitTest`.
 */
@RunWith(RobolectricTestRunner::class)
class AccessibilityAuditTest {

    @get:Rule
    val workManagerRule = UiSmokeTest.WorkManagerInitRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun dismissWelcomeIfShown() {
        if (composeRule.onAllNodesWithText("Skip for now").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Skip for now").performClick()
        }
    }

    private fun clickableNodesWithoutName(): List<String> {
        val clickable = SemanticsMatcher("actionable") { node ->
            node.config.contains(SemanticsActions.OnClick) ||
                node.config.contains(SemanticsActions.OnLongClick)
        }
        val unnamed = SemanticsMatcher("unnamed") { node ->
            !node.config.contains(SemanticsProperties.Text) &&
                !node.config.contains(SemanticsProperties.ContentDescription) &&
                !node.config.contains(SemanticsProperties.StateDescription)
        }
        return composeRule.onAllNodes(clickable and unnamed)
            .fetchSemanticsNodes()
            .map { "actionable node without accessible name" }
    }

    @Test
    fun allActionableNodesHaveAccessibleNamesAcrossTabs() {
        dismissWelcomeIfShown()
        composeRule.waitForIdle()

        val findings = mutableListOf<String>()
        val check = { label: String ->
            val violations = clickableNodesWithoutName()
            if (violations.isNotEmpty()) findings += "$label: ${violations.size} node(s) without accessible name"
        }

        check("repo")

        composeRule.onNodeWithContentDescription("Installed", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        check("installed")

        composeRule.onNodeWithContentDescription("Settings", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        check("settings")

        assertTrue("Accessibility violations:\n" + findings.joinToString("\n"), findings.isEmpty())
    }
}
