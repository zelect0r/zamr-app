package dev.zelect0r.zamr.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import dev.zelect0r.zamr.data.CertPinner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.net.HttpURLConnection
import java.net.URL

/**
 * Renders a Markdown string into a column of Material 3 text elements.
 * Supports headings, paragraphs, inline emphasis (bold/italic/code/links),
 * fenced and indented code blocks, bullet/ordered lists, block quotes and
 * thematic breaks. Unsupported constructs fall back to rendering their children.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier, baseUrl: String? = null) {
    val parser = remember { Parser.builder().build() }
    val document = remember(markdown) { parser.parse(markdown) }
    val codeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val linkColor = MaterialTheme.colorScheme.secondary

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        renderBlocks(document, codeColor, codeBackground, linkColor, baseUrl)
    }
}

@Composable
@Suppress("DEPRECATION") // commonmark's startNumber is deprecated but has no replacement yet
private fun renderBlocks(
    node: Node,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
    baseUrl: String?,
) {
    when (node) {
        is Document -> node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor, baseUrl) }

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

        is Paragraph -> renderParagraph(node, codeColor, linkColor, baseUrl)

        is FencedCodeBlock -> CodeBlock(node.literal ?: "", codeColor, codeBackground)
        is IndentedCodeBlock -> CodeBlock(node.literal ?: "", codeColor, codeBackground)

        is BulletList -> node.childNodes().forEach { renderListItem(it, "\u2022  ", codeColor, codeBackground, linkColor, baseUrl) }

        is OrderedList -> {
            var number = node.startNumber
            node.childNodes().forEach {
                renderListItem(it, "$number. ", codeColor, codeBackground, linkColor, baseUrl)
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
                node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor, baseUrl) }
            }
        }

        is ThematicBreak -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        else -> node.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor, baseUrl) }
    }
}

@Composable
private fun renderParagraph(
    node: Node,
    codeColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
    baseUrl: String?,
) {
    // One recursive emitter for all paragraphs: it preserves formatting
    // (bold, italic, code, links) and also places images inline in the
    // original order, no matter how deeply the elements are nested.
    var buffer = AnnotatedString.Builder()
    val links = mutableListOf<LinkRange>()

    @Composable
    fun flush() {
        if (buffer.toAnnotatedString().isNotEmpty()) {
            ClickableLinks(buffer.toAnnotatedString(), links.toList())
            buffer = AnnotatedString.Builder()
            links.clear()
        }
    }

    @Composable
    fun emit(child: Node, style: SpanStyle? = null) {
        when (child) {
            is Image -> {
                flush()
                MarkdownImage(child.destination, baseUrl)
            }
            is Text -> {
                if (style != null) buffer.withStyle(style) { append(child.literal) }
                else buffer.append(child.literal)
            }
            is Emphasis -> child.childNodes().forEach {
                emit(it, (style ?: SpanStyle()).merge(SpanStyle(fontStyle = FontStyle.Italic)))
            }
            is StrongEmphasis -> child.childNodes().forEach {
                emit(it, (style ?: SpanStyle()).merge(SpanStyle(fontWeight = FontWeight.Bold)))
            }
            is Code -> {
                val codeStyle = (style ?: SpanStyle()).merge(
                    SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor),
                )
                buffer.withStyle(codeStyle) { append(child.literal) }
            }
            is Link -> {
                val start = buffer.length
                val linkStyle = (style ?: SpanStyle()).merge(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                )
                child.childNodes().forEach { emit(it, linkStyle) }
                child.destination?.let { links.add(LinkRange(start, buffer.length, it)) }
            }
            is SoftLineBreak, is HardLineBreak -> buffer.append("\n")
            else -> child.childNodes().forEach { emit(it, style) }
        }
    }

    node.childNodes().forEach { emit(it) }
    flush()
}

@Composable
private fun ClickableLinks(
    annotated: AnnotatedString,
    links: List<LinkRange>,
) {
    val ctx = LocalContext.current
    ClickableText(
        text = annotated,
        onClick = { offset ->
            links.firstOrNull { offset in it.start until it.end }?.let { link ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                    ctx.startActivity(Intent.createChooser(intent, null))
                }
            }
        },
    )
}

@Composable
private fun MarkdownImage(url: String?, baseUrl: String?, modifier: Modifier = Modifier) {
    if (url.isNullOrBlank()) return
    val absUrl = remember(url, baseUrl) {
        runCatching {
            if (url.startsWith("http://") || url.startsWith("https://")) url
            else if (baseUrl != null) java.net.URI(baseUrl).resolve(url).toString()
            else null
        }.getOrNull()
    }
    if (absUrl == null) return
    val context = LocalContext.current
    val imageLoader = remember(context) {
        coil.ImageLoader.Builder(context)
            .components { add(coil.decode.SvgDecoder.Factory()) }
            .build()
    }
    val imageRequest = remember(absUrl) {
        coil.request.ImageRequest.Builder(context)
            .data(absUrl)
            .crossfade(true)
            .size(coil.size.Size(1200, 1200))
            .build()
    }
    val painter = coil.compose.rememberAsyncImagePainter(imageRequest, imageLoader)
    when (val state = painter.state) {
        is coil.compose.AsyncImagePainter.State.Success -> {
            val intrinsic = painter.intrinsicSize
            // Badges and small inline SVGs have a very flat aspect ratio; keep
            // them at their natural size instead of stretching them full width.
            val isBadge = intrinsic.width > 0f && intrinsic.height / intrinsic.width < 0.25f
            Box(
                modifier = modifier.fillMaxWidth(),
                contentAlignment = if (isBadge) Alignment.CenterStart else Alignment.Center,
            ) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = if (isBadge) {
                        Modifier.widthIn(max = 320.dp).heightIn(max = 80.dp)
                    } else {
                        Modifier.fillMaxWidth().heightIn(max = 1200.dp)
                    },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        is coil.compose.AsyncImagePainter.State.Loading -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp,
                )
            }
        }
        else -> {
            // Error or Empty: keep the image accessible by opening it externally
            // (e.g. relative paths that only exist on the remote side).
            val ctx = LocalContext.current
            Text(
                "[image]",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.Underline,
                modifier = modifier.clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(absUrl)))
                    }
                },
            )
        }
    }
}

@Composable
private fun renderListItem(
    item: Node,
    prefix: String,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
    baseUrl: String?,
) {
    Row(Modifier.fillMaxWidth()) {
        Text(prefix, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            item.childNodes().forEach { renderBlocks(it, codeColor, codeBackground, linkColor, baseUrl) }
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

private data class LinkRange(val start: Int, val end: Int, val url: String)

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
    links: MutableList<LinkRange> = mutableListOf(),
) {
    when (node) {
        is Text -> append(node.literal)
        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            node.childNodes().forEach { appendInline(it, codeColor, linkColor, links) }
        }
        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            node.childNodes().forEach { appendInline(it, codeColor, linkColor, links) }
        }
        is Code -> withStyle(
            SpanStyle(
                fontFamily = FontFamily.Monospace,
                color = codeColor,
            ),
        ) {
            append(node.literal)
        }
        is Link -> {
            val start = length
            withStyle(
                SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                ),
            ) {
                node.childNodes().forEach { appendInline(it, codeColor, linkColor, links) }
            }
            node.destination?.let { links.add(LinkRange(start, length, it)) }
        }
        is Image -> Unit // nested images are rendered by the paragraph flattener
        is SoftLineBreak, is HardLineBreak -> append("\n")
        else -> node.childNodes().forEach { appendInline(it, codeColor, linkColor, links) }
    }
}
