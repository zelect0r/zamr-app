package dev.zelect0r.zamr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Document
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * Renders a Markdown string into a column of Material 3 text elements.
 * Supports headings, paragraphs, inline emphasis (bold/italic/code/links),
 * fenced and indented code blocks, bullet/ordered lists, block quotes and
 * thematic breaks. Unsupported constructs fall back to rendering their children.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val parser = remember { Parser.builder().build() }
    val document = remember(markdown) { parser.parse(markdown) }
    val codeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val linkColor = MaterialTheme.colorScheme.secondary

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        renderBlocks(document, codeColor, codeBackground, linkColor)
    }
}

@Composable
@Suppress("DEPRECATION") // commonmark's startNumber is deprecated but has no replacement yet
private fun renderBlocks(
    node: Node,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
) {
    when (node) {
        is Document -> node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor) }

        is Heading -> {
            Spacer(Modifier.height(4.dp))
            Text(
                inlineText(node, codeColor, linkColor),
                fontSize = when (node.level) {
                    1 -> 21.sp
                    2 -> 18.sp
                    3 -> 16.sp
                    else -> 14.sp
                },
                fontWeight = FontWeight.Bold,
            )
        }

        is Paragraph -> Text(inlineText(node, codeColor, linkColor))

        is FencedCodeBlock -> CodeBlock(node.literal ?: "", codeColor, codeBackground)
        is IndentedCodeBlock -> CodeBlock(node.literal ?: "", codeColor, codeBackground)

        is BulletList -> node.childNodes().forEach { renderListItem(it, "\u2022  ", codeColor, codeBackground, linkColor) }

        is OrderedList -> {
            var number = node.startNumber
            node.childNodes().forEach {
                renderListItem(it, "$number. ", codeColor, codeBackground, linkColor)
                number++
            }
        }

        is BlockQuote -> {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(codeBackground)
                    .padding(10.dp),
            ) {
                node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor) }
            }
        }

        is ThematicBreak -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        else -> node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor) }
    }
}

@Composable
private fun renderListItem(
    item: Node,
    prefix: String,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
) {
    Row(Modifier.fillMaxWidth()) {
        Text(prefix, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            item.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor) }
        }
    }
}

@Composable
private fun CodeBlock(
    code: String,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
) {
    Text(
        code,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        color = codeColor,
        modifier = Modifier
            .fillMaxWidth()
            .background(codeBackground)
            .padding(10.dp),
    )
}

private fun Node.childNodes(): List<Node> {
    val out = mutableListOf<Node>()
    var child = firstChild
    while (child != null) {
        out.add(child)
        child = child.next
    }
    return out
}

private fun inlineText(
    node: Node,
    codeColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    appendInline(node, codeColor, linkColor)
}

private fun AnnotatedString.Builder.appendInline(
    node: Node,
    codeColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
) {
    when (node) {
        is Text -> append(node.literal)
        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            node.childNodes().forEach { appendInline(it, codeColor, linkColor) }
        }
        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            node.childNodes().forEach { appendInline(it, codeColor, linkColor) }
        }
        is Code -> withStyle(
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                color = codeColor,
            ),
        ) {
            append(node.literal)
        }
        is Link -> withStyle(
            SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
            ),
        ) {
            node.childNodes().forEach { appendInline(it, codeColor, linkColor) }
        }
        is Image -> append("[image]")
        is SoftLineBreak, is HardLineBreak -> append("\n")
        else -> node.childNodes().forEach { appendInline(it, codeColor, linkColor) }
    }
}
