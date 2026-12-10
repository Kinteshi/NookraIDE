package io.github.kinteshi.nookraide.workbench

import android.util.Base64
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.gson.JsonObject
import io.github.kinteshi.nookraide.notebook.NotebookCell
import io.github.kinteshi.nookraide.notebook.NotebookDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** A notebook output with an image, a natively supported Plotly figure, or both. */
data class NotebookPlot(
    val cellId: String,
    val outputIndex: Int,
    val mime: String,
    val data: String,
    val executionCount: Int?,
    val figure: JsonObject? = null,
) {
    val extension: String
        get() = when (mime) {
            "image/jpeg" -> "jpg"
            SVG_MIME -> "svg"
            else -> "png"
        }
}

/** Every plot in [cells], in notebook order; an output with both a raster and an SVG counts once (the raster). */
fun notebookPlots(cells: List<NotebookCell>, nativePlotly: Boolean = false): List<NotebookPlot> = cells.flatMap { cell ->
    cell.outputs.mapIndexedNotNull { index, output ->
        val data = output.getAsJsonObject("data") ?: return@mapIndexedNotNull null
        val figure = if (nativePlotly) data.get(PLOTLY_MIME)?.takeIf { it.isJsonObject }?.asJsonObject
            ?.takeIf(::plotlyNativeSupported) else null
        val image = listOf("image/png", "image/jpeg", SVG_MIME).firstOrNull(data::has)
        if (figure == null && image == null) return@mapIndexedNotNull null
        NotebookPlot(cell.id, index, image ?: PLOTLY_MIME, image?.let { NotebookDocument.multiline(data.get(it)) }.orEmpty(), cell.executionCount, figure)
    }
}

/** The bytes saved for [plot]: the decoded image, or the SVG's text. */
internal fun plotBytes(plot: NotebookPlot): ByteArray =
    if (plot.mime == SVG_MIME) plot.data.toByteArray() else Base64.decode(plot.data, Base64.DEFAULT)

/**
 * The plot viewer (VS Code's for the Interactive window, here for notebooks too): one plot at a
 * time, full screen, to zoom and pan (pinch, double tap, Ctrl and the wheel), go through the
 * notebook's plots (arrows, ← and →), save beside the notebook or to Pictures, share or copy.
 */
@Composable
fun PlotViewerDialog(controller: WorkbenchController) {
    val state = controller.plotViewer ?: return
    controller.documentRevision
    val plots = notebookPlots(state.session.notebook.cells, state.nativePlotly)
    if (plots.isEmpty()) {
        controller.closePlotViewer()
        return
    }
    val index = state.index.coerceIn(plots.indices)
    val plot = plots[index]
    val renderFigure = plot.figure.takeUnless { state.imageOnlyIndex == index && plot.mime != PLOTLY_MIME }
    fun go(step: Int) = controller.showPlot((index + step).coerceIn(plots.indices))
    Dialog(
        onDismissRequest = controller::closePlotViewer,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        key(plot.cellId, plot.outputIndex, renderFigure) {
            PlotViewerContent(controller, state, plots, index, plot, renderFigure, ::go)
        }
    }
}

@Composable
private fun PlotViewerContent(
    controller: WorkbenchController,
    state: WorkbenchController.PlotViewerState,
    plots: List<NotebookPlot>,
    index: Int,
    plot: NotebookPlot,
    renderFigure: JsonObject?,
    go: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var exporting by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val read by produceState<Result<PlotFigure?>?>(null, renderFigure) {
        if (renderFigure != null) value = withContext(Dispatchers.Default) { Result.success(plotlyFigure(renderFigure)) }
    }
    val figure = read?.getOrNull()
    val loading = renderFigure != null && read == null
    val canExport = !exporting && !loading && (figure != null || plot.mime != PLOTLY_MIME)
    val interactionState = remember(state.session, plot.cellId, plot.outputIndex) {
        state.session.plotlyInteractionState(plot.cellId, plot.outputIndex)
    }
    fun export(action: (NotebookPlot) -> Unit) {
        if (!canExport) return
        exportError = null
        if (figure == null) {
            action(plot)
            return
        }
        exporting = true
        scope.launch {
            try {
                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                val png = withContext(Dispatchers.Default) {
                    val output = ByteArrayOutputStream()
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException("Could not encode the chart")
                    Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                }
                action(plot.copy(mime = "image/png", data = png, figure = null))
            } catch (error: IOException) {
                exportError = "Chart export failed: ${error.message}"
            } catch (error: IllegalStateException) {
                exportError = "Chart export failed: ${error.message}"
            } finally {
                exporting = false
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surfaceContainerLowest)
            // Below the status bar and a desktop window's caption.
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft, Key.PageUp -> go(-1)
                    Key.DirectionRight, Key.PageDown -> go(1)
                    Key.Escape -> controller.closePlotViewer()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        Surface(color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text("Plot ${index + 1} of ${plots.size}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${state.session.notebook.path.substringAfterLast('/').substringBefore(" · ")} · cell [${plot.executionCount ?: " "}] · ${if (figure != null || loading) "Plotly" else plot.extension.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    exportError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.labelMedium) }
                }
                if (figure != null && figure.pie == null && renderFigure != null) PlotlyChartControls(interactionState, figure)
                Tooltip("Save beside the notebook") { IconButton(enabled = canExport, onClick = { export { controller.savePlotToWorkspace(state.session, it) } }) { Icon(Icons.Outlined.SaveAlt, "Save beside the notebook") } }
                Tooltip("Save to Pictures") { IconButton(enabled = canExport, onClick = { export(controller::savePlotToPictures) }) { Icon(Icons.Outlined.Image, "Save to Pictures") } }
                Tooltip("Copy image") { IconButton(enabled = canExport, onClick = { export(controller::copyPlot) }) { Icon(Icons.Outlined.ContentCopy, "Copy image") } }
                Tooltip("Share") { IconButton(enabled = canExport, onClick = { export(controller::sharePlot) }) { Icon(Icons.Outlined.Share, "Share") } }
                Tooltip("Close (Escape)") { IconButton(onClick = controller::closePlotViewer) { Icon(Icons.Outlined.Close, "Close (Escape)") } }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (figure != null) {
                PlotlyChart(
                    raw = renderFigure!!,
                    figure = figure,
                    height = null,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        .background(colors.surfaceContainerLowest),
                    state = interactionState,
                    expandedViewer = true,
                )
            } else {
                val imageKey = "plot:${plot.cellId}:${plot.outputIndex}:${plot.data.hashCode()}"
                val loaded by produceState<Loaded>(Loaded.Loading, imageKey) {
                    value = withContext(Dispatchers.Default) {
                        if (plot.mime == PLOTLY_MIME) Loaded.Failed("Can't draw this chart in the plot viewer. Try plotly.js in the notebook.")
                        else runCatching {
                            if (plot.mime == SVG_MIME) svgContent(plot.data) else decodeImage(plotBytes(plot), "plot.${plot.extension}")
                        }.getOrElse { Loaded.Failed("Can't draw this plot: ${it.message ?: it.javaClass.simpleName}") }
                    }
                }
                ViewerFrame(controller, imageKey, loaded, Modifier.fillMaxSize())
            }
            if (index > 0) {
                Tooltip("Previous plot (←)") { FilledTonalIconButton(onClick = { go(-1) }, shape = CircleShape, modifier = Modifier.align(Alignment.CenterStart).padding(12.dp).size(48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous plot (←)")
                } }
            }
            if (index < plots.lastIndex) {
                Tooltip("Next plot (→)") { FilledTonalIconButton(onClick = { go(1) }, shape = CircleShape, modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp).size(48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next plot (→)")
                } }
            }
        }
    }
}
