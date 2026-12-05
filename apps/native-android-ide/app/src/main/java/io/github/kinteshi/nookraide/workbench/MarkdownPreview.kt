package io.github.kinteshi.nookraide.workbench

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.kinteshi.nookraide.document.DocumentSession
import com.google.gson.Gson
import java.io.ByteArrayInputStream
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.Block
import org.commonmark.node.Document
import org.commonmark.node.Image
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.AttributeProvider
import org.commonmark.renderer.html.HtmlRenderer
import kotlin.math.roundToInt

/**
 * Markdown as VS Code's preview renders it: CommonMark with GitHub's tables, strikethrough, task
 * lists and autolinks. Block elements carry their first source line (`data-line`), so the
 * preview can scroll to the line the editor shows. Raw HTML passes through, as in VS Code; the
 * page's content security policy keeps any script in it from running.
 */
internal object MarkdownRenderer {
    private val extensions = listOf(
        TablesExtension.create(),
        StrikethroughExtension.create(),
        TaskListItemsExtension.create(),
        AutolinkExtension.create(),
    )
    private val parser = Parser.builder().extensions(extensions).includeSourceSpans(IncludeSourceSpans.BLOCKS).build()
    private val renderer = HtmlRenderer.builder()
        .extensions(extensions)
        .sanitizeUrls(true)
        .attributeProviderFactory {
            AttributeProvider { node, _, attributes ->
                if (node is Block && node !is Document) {
                    node.sourceSpans.firstOrNull()?.let { attributes["data-line"] = it.lineIndex.toString() }
                }
            }
        }
        .build()

    fun render(markdown: String): String = render(parse(markdown))

    fun render(document: Node): String = renderer.render(document)

    fun parse(markdown: String): org.commonmark.node.Node = parser.parse(markdown)
}

internal fun nativeMarkdownPreviewBlocks(text: String, document: Node): List<Node>? {
    if (hasRawHtml(document) || protectMath(text).math.isNotEmpty()) return null
    // The native renderer displays standalone images; keep inline images in the HTML preview.
    fun hasInlineImage(parent: Node): Boolean =
        generateSequence(parent.firstChild) { it.next }.any { child ->
            if (child is Image) parent !is Paragraph || child.previous != null || child.next != null
            else hasInlineImage(child)
        }
    if (hasInlineImage(document)) return null
    return generateSequence(document.firstChild) { it.next }.toList()
}

private sealed interface MarkdownPreviewContent {
    data class Native(val blocks: List<Node>) : MarkdownPreviewContent
    data class Web(val html: String) : MarkdownPreviewContent
}

internal fun Color.css(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/**
 * The base URL for a Markdown file in [directory] (guest `/...`, device folder `tree:/...`, or
 * device file `device:`), with each path segment encoded once so percent-encoded SAF roots
 * (`%3A`, `%2F`) and spaces survive URL resolution intact.
 */
internal fun markdownBaseUrl(directory: String): String {
    val clean = directory.trimEnd('/')
    if (clean.isEmpty()) return "https://$MARKDOWN_BASE_HOST/"
    val encoded = clean.split('/').filter { it.isNotEmpty() }.joinToString("/") { segment ->
        java.net.URLEncoder.encode(segment, "UTF-8")
            .replace("+", "%20")
            .replace("%3A", ":")
    }
    return "https://$MARKDOWN_BASE_HOST/$encoded/"
}

/**
 * Maps a resolved `https://markdown.avf/...` URL back to its workspace/guest/device path
 * (`/home/...`, `tree:/...`, or `device:/...`), or null when [url] is not on [MARKDOWN_BASE_HOST].
 */
internal fun markdownUrlPath(url: String): String? {
    val parsed = runCatching { java.net.URI(url) }.getOrNull() ?: return null
    if (parsed.host != MARKDOWN_BASE_HOST) return null
    val path = parsed.path?.takeIf { it.isNotEmpty() } ?: return null
    return if (path.startsWith("/tree:/") || path.startsWith("/device:/")) path.removePrefix("/") else path
}

/** The preview's look in the app's colours (shared with notebook Markdown cells drawn as pages). */
internal fun markdownStyles(colors: ColorScheme): String = """
    html,body{margin:0;background:transparent;color:${colors.onSurface.css()};font:15px/1.6 sans-serif;word-wrap:break-word}
    h1,h2{border-bottom:1px solid ${colors.outlineVariant.css()};padding-bottom:.3em}
    h1,h2,h3,h4,h5,h6{line-height:1.25;margin:1.2em 0 .6em}
    a{color:${colors.primary.css()};text-decoration:none}
    code,pre{font-family:monospace;font-size:13px;background:${colors.surfaceContainerHigh.css()};border-radius:6px}
    code{padding:.15em .35em}
    pre{padding:12px;overflow-x:auto}
    pre code{padding:0;background:none}
    blockquote{margin:0;padding:0 1em;color:${colors.onSurfaceVariant.css()};border-left:4px solid ${colors.outlineVariant.css()}}
    table{border-collapse:collapse;display:block;overflow-x:auto}
    th,td{border:1px solid ${colors.outlineVariant.css()};padding:6px 12px}
    img{max-width:100%}
    hr{border:0;border-top:1px solid ${colors.outlineVariant.css()}}
    li>input[type=checkbox]{margin-right:.4em}
""".trimIndent()

/** The page around the rendered Markdown, in the app's colours; only its own nonce'd script runs. */
internal fun markdownPage(body: String, colors: ColorScheme, nonce: String): String = """
    <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: data:; style-src 'unsafe-inline'; script-src 'nonce-$nonce'">
    <style>
    ${markdownStyles(colors)}
    main{padding:12px 20px 40vh;max-width:880px}
    </style></head><body><main id="content">$body</main>
    <script nonce="$nonce">
    function setContent(html) { document.getElementById('content').innerHTML = html; }
    // Scrolls to source line [line]: between the blocks around it, in proportion.
    function scrollToLine(line) {
      var blocks = document.querySelectorAll('[data-line]'), before = null, after = null;
      for (var i = 0; i < blocks.length; i++) {
        if (+blocks[i].getAttribute('data-line') <= line) before = blocks[i]; else { after = blocks[i]; break; }
      }
      if (!before) { window.scrollTo(0, 0); return; }
      var top = before.getBoundingClientRect().top + window.scrollY, from = +before.getAttribute('data-line');
      if (after) {
        var to = +after.getAttribute('data-line'), next = after.getBoundingClientRect().top + window.scrollY;
        top += (next - top) * Math.min(1, (line - from) / Math.max(1, to - from));
      }
      window.scrollTo(0, Math.max(0, top - 8));
    }
    </script></body></html>
""".trimIndent()

private val gson = Gson()
private val random = SecureRandom()

/**
 * The preview of [document], following its edits. Relative links and images resolve against
 * its folder ([MARKDOWN_BASE_HOST]); images come from the guest, links go through
 * [WorkbenchController.openMarkdownLink]. With [followEditor] it scrolls with the editor.
 */
@Composable
internal fun MarkdownPreview(controller: WorkbenchController, document: DocumentSession, followEditor: Boolean, modifier: Modifier = Modifier) {
    controller.editRevision
    controller.documentRevision
    val text = document.text
    val path = document.path
    key(path) { MarkdownPreviewContent(controller, path, text, followEditor, modifier) }
}

@Composable
private fun MarkdownPreviewContent(controller: WorkbenchController, path: String, text: String, followEditor: Boolean, modifier: Modifier) {
    val content by produceState<MarkdownPreviewContent?>(null, text) {
        if (value != null) delay(150)
        value = withContext(Dispatchers.Default) {
            val parsed = MarkdownRenderer.parse(text)
            nativeMarkdownPreviewBlocks(text, parsed)?.let { MarkdownPreviewContent.Native(it) }
                ?: MarkdownPreviewContent.Web(MarkdownRenderer.render(parsed))
        }
    }
    when (val preview = content) {
        is MarkdownPreviewContent.Native -> {
            val source = remember(controller, path) { controller.markdownSource(path, null) }
            val context = markdownContext(controller, source)
            val list = rememberLazyListState()
            if (followEditor) {
                val sourceLines = remember(preview) {
                    var line = 0
                    preview.blocks.map { block -> (block.sourceSpans.firstOrNull()?.lineIndex ?: line).also { line = it } }
                }
                LaunchedEffect(controller.editorViewportTick, preview) {
                    if (sourceLines.isEmpty()) return@LaunchedEffect
                    val first = controller.editorSurface?.visibleLines?.first ?: return@LaunchedEffect
                    val match = sourceLines.binarySearch(first)
                    val index = if (match >= 0) match else (-match - 2).coerceAtLeast(0)
                    if (list.firstVisibleItemIndex != index) list.scrollToItem(index)
                    val last = preview.blocks[index].sourceSpans.lastOrNull()?.lineIndex ?: sourceLines[index]
                    val lines = last - sourceLines[index] + 1
                    val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                    if (item != null && lines > 0) {
                        val fraction = (first - sourceLines[index]).coerceIn(0, lines - 1).toFloat() / lines
                        val offset = (fraction * item.size).roundToInt()
                        if (list.firstVisibleItemScrollOffset != offset) list.scrollToItem(index, offset)
                    }
                }
            }
            Box(modifier) {
                SelectionContainer {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
                        state = list,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(preview.blocks) { block -> MarkdownBlock(block, context, 0) }
                        if (followEditor) item { Spacer(Modifier.fillParentMaxHeight(0.4f)) }
                    }
                }
            }
        }
        is MarkdownPreviewContent.Web -> MarkdownWebPreview(controller, path, preview.html, followEditor, modifier)
        null -> Spacer(modifier)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MarkdownWebPreview(controller: WorkbenchController, path: String, html: String, followEditor: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val nonce = remember { ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) } }
    val directory = path.substringBeforeLast('/', "")
    val baseUrl = markdownBaseUrl(directory)
    val holder = remember { arrayOfNulls<WebView>(1) }
    // What the page should show; an edit before the page finished loading is applied then.
    val latest = remember { arrayOfNulls<String>(1) }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                holder[0] = this
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        latest[0]?.let { view.evaluateJavascript("setContent(${gson.toJson(it)})", null) }
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url
                        // Anchors within the page scroll as usual.
                        if (url.host == MARKDOWN_BASE_HOST && url.path == android.net.Uri.parse(baseUrl).path && url.fragment != null) return false
                        controller.post { controller.openMarkdownLink(url.toString()) }
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val url = request.url
                        if (url.host != MARKDOWN_BASE_HOST) return null
                        val bytes = markdownUrlPath(url.toString())?.let(controller::readPreviewImage)
                            ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        val type = android.webkit.MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(url.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty())
                            ?: "application/octet-stream"
                        return WebResourceResponse(type, null, ByteArrayInputStream(bytes))
                    }
                }
            }
        },
        update = { view ->
            // A new theme or folder loads the page again; edits only replace its content, so
            // the scroll position stays.
            val pageKey = "$baseUrl|${colors.onSurface.toArgb()}|${colors.primary.toArgb()}|${colors.surfaceContainerHigh.toArgb()}"
            latest[0] = html
            if (view.tag != pageKey) {
                view.tag = pageKey
                view.loadDataWithBaseURL(baseUrl, markdownPage(html, colors, nonce), "text/html", "utf-8", null)
            } else {
                view.evaluateJavascript("setContent(${gson.toJson(html)})", null)
            }
        },
        onRelease = { view ->
            holder[0] = null
            view.destroy()
        },
        modifier = modifier,
    )
    if (followEditor) {
        LaunchedEffect(controller.editorViewportTick, html) {
            val first = controller.editorSurface?.visibleLines?.first ?: return@LaunchedEffect
            holder[0]?.evaluateJavascript("scrollToLine($first)", null)
        }
    }
}
