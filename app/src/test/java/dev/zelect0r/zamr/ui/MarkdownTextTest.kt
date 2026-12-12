package dev.zelect0r.zamr.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Render checks for [MarkdownText] on the JVM (Robolectric). The markdown
 * constructs are parsed by commonmark and rendered as Compose text nodes.
 */
@RunWith(RobolectricTestRunner::class)
class MarkdownTextTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<TestHostActivity>()

    @Test
    fun headingsAndParagraphsRender() {
        composeRule.setContent { MarkdownText("# Title\n\nSome paragraph.") }
        composeRule.onNodeWithText("Title").assertExists()
        composeRule.onNodeWithText("Some paragraph.").assertExists()
    }

    @Test
    fun linksRenderInlineWithTheirText() {
        composeRule.setContent { MarkdownText("See [docs](https://example.com/docs).") }
        composeRule.onNodeWithText("See docs.").assertExists()
    }

    @Test
    fun linkInsideEmphasisRenders() {
        composeRule.setContent { MarkdownText("*see [docs](https://example.com/docs)*") }
        composeRule.onNodeWithText("see docs").assertExists()
    }

    @Test
    fun fencedCodeBlockRenders() {
        composeRule.setContent { MarkdownText("```kotlin\nval x = 1\n```") }
        composeRule.onNodeWithText("val x = 1", substring = true).assertExists()
    }

    @Test
    fun bulletListRendersItems() {
        composeRule.setContent { MarkdownText("- one\n- two") }
        composeRule.onNodeWithText("one").assertExists()
        composeRule.onNodeWithText("two").assertExists()
    }

    @Test
    fun orderedListRendersItems() {
        composeRule.setContent { MarkdownText("1. first\n2. second") }
        composeRule.onNodeWithText("first").assertExists()
        composeRule.onNodeWithText("second").assertExists()
    }

    @Test
    fun blockQuoteRendersContent() {
        composeRule.setContent { MarkdownText("> quoted text") }
        composeRule.onNodeWithText("quoted text").assertExists()
    }

    @Test
    fun emphasisAndStrongRender() {
        composeRule.setContent { MarkdownText("**bold** and *italic*") }
        composeRule.onNodeWithText("bold and italic").assertExists()
    }

    @Test
    fun hardBreakKeepsSingleTextNode() {
        composeRule.setContent { MarkdownText("line one  \nline two") }
        composeRule.onNodeWithText("line one\nline two").assertExists()
    }
}
