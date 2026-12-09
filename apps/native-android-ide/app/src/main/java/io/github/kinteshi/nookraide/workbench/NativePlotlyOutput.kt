package io.github.kinteshi.nookraide.workbench

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** The part of the data the chart shows; null fields follow autorange. */
/** The ranges the user has zoomed or panned to, by axis id. */
internal data class PlotView(val ranges: Map<String, ClosedFloatingPointRange<Double>>) {
    constructor(x: ClosedFloatingPointRange<Double>, y: ClosedFloatingPointRange<Double>) : this(mapOf("x" to x, "y" to y))

    val x: ClosedFloatingPointRange<Double> get() = ranges.getValue("x")
    val y: ClosedFloatingPointRange<Double> get() = ranges.getValue("y")

    /** The range of every axis of [auto], taking this view's where it has one. */
    fun over(auto: Map<String, ClosedFloatingPointRange<Double>>): Map<String, ClosedFloatingPointRange<Double>> =
        auto.mapValues { (id, range) -> ranges[id] ?: range }
}

internal data class PlotPointIdentity(val traceKey: String, val pointIndex: Int)

internal data class PlotSelectionPoint(val identity: PlotPointIdentity, val position: Offset)

/** Shared by the inline chart and its expanded viewer for one notebook output. */
internal class PlotlyInteractionState {
    var view by mutableStateOf<PlotView?>(null)
    var hidden by mutableStateOf<Set<Int>>(emptySet())
    var selectedPoints by mutableStateOf<Set<PlotPointIdentity>>(emptySet())
    var mode by mutableStateOf(PlotInteractionMode.Scroll)
    var interactive by mutableStateOf(true)
        private set
    private var revision: String? = null
    private var previousFigure: JsonObject? = null
    private var previousTraceKeys: List<String> = emptyList()
    private var currentTraceKeys: List<String> = emptyList()

    fun updateFigure(raw: JsonObject, figure: PlotFigure) {
        if (previousFigure === raw) return
        val nextRevision = raw.getAsJsonObject("layout")?.get("uirevision")
            ?.takeIf { !it.isJsonNull }?.toString()
        val keys = traceStateKeys(raw)
        if (previousFigure == null || nextRevision == null || nextRevision != revision) {
            view = null
            hidden = figure.traces.indices.filter { figure.traces[it].hidden }.toSet()
            selectedPoints = emptySet()
            mode = figure.interaction.initialMode
        } else {
            val hiddenKeys = previousTraceKeys.filterIndexed { index, _ -> index in hidden }.toSet()
            hidden = figure.traces.indices.filter { index ->
                keys.getOrNull(index) in hiddenKeys ||
                    (keys.getOrNull(index) !in previousTraceKeys && figure.traces[index].hidden)
            }.toSet()
            val pointCounts = figure.traces.filterIsInstance<LineTrace>()
                .associate { keys.getOrNull(it.sourceIndex) to it.xs.size }
            selectedPoints = selectedPoints.filter { point ->
                pointCounts[point.traceKey]?.let { point.pointIndex in 0 until it } == true
            }.toSet()
        }
        interactive = figure.interaction.interactive
        if (mode in setOf(PlotInteractionMode.BoxSelect, PlotInteractionMode.LassoSelect) &&
            figure.traces.none { it is LineTrace && it.markers }
        ) mode = figure.interaction.initialMode
        revision = nextRevision
        previousFigure = raw
        previousTraceKeys = keys
        currentTraceKeys = keys
    }

    fun applySelection(points: Set<PlotPointIdentity>, add: Boolean = false, toggle: Boolean = false) {
        selectedPoints = when {
            add -> selectedPoints + points
            toggle -> points.fold(selectedPoints) { selected, point ->
                if (point in selected) selected - point else selected + point
            }
            else -> points
        }
    }

    fun clearSelection() {
        selectedPoints = emptySet()
    }

    fun traceKey(sourceIndex: Int): String? = currentTraceKeys.getOrNull(sourceIndex)

    fun resetView() {
        view = null
    }

    fun autoscale(figure: PlotFigure) {
        val initial = figure.autoRanges(hidden)
        val data = figure.autoRanges(hidden, respectExplicitRange = false)
        view = PlotView(initial.mapValues { (id, range) -> if (figure.axis(id).fixedRange) range else data.getValue(id) })
    }

    fun zoomBy(factor: Double, figure: PlotFigure) {
        val home = figure.autoRanges(hidden)
        val current = view?.over(home) ?: home
        fun scale(range: ClosedFloatingPointRange<Double>, homeRange: ClosedFloatingPointRange<Double>): ClosedFloatingPointRange<Double> {
            val span = ((range.endInclusive - range.start) / factor)
                .coerceIn((homeRange.endInclusive - homeRange.start).coerceAtLeast(1e-300) * 1e-9, (homeRange.endInclusive - homeRange.start).coerceAtLeast(1e-300) * 1e3)
            val middle = (range.start + range.endInclusive) / 2
            return (middle - span / 2)..(middle + span / 2)
        }
        view = PlotView(current.mapValues { (id, range) -> if (figure.axis(id).fixedRange) range else scale(range, home.getValue(id)) })
    }

    private fun traceStateKeys(raw: JsonObject): List<String> {
        val occurrences = mutableMapOf<String, Int>()
        return raw.getAsJsonArray("data").mapIndexed { index, trace ->
            val item = trace.asJsonObject
            item.get("uid")?.takeIf { it.isJsonPrimitive }?.asString
                ?: buildString {
                    append(item.get("type")?.asString ?: "scatter").append(':')
                    append(item.get("name")?.asString.orEmpty())
                    val base = toString()
                    val occurrence = occurrences.getOrDefault(base, 0)
                    occurrences[base] = occurrence + 1
                    append(':').append(occurrence).append(':').append(index.takeIf { item.get("name") == null })
                }
        }
    }
}

/** What a tap or the mouse points at, drawn as a tooltip. */
private class PlotHover(val at: Offset, val color: Int, val lines: List<String>)

private data class PlotHoverHit(
    val traceIndex: Int,
    val at: Offset,
    val color: Int,
    val distance: Float,
    val x: Double?,
    val y: Double?,
    val lines: List<String>,
)

private data class PlotSelectionGesture(val mode: PlotInteractionMode, val points: List<Offset>)

private const val MAX_LASSO_VERTICES = 512

internal fun pointsInRectangle(points: List<PlotSelectionPoint>, rectangle: Rect): Set<PlotPointIdentity> =
    points.asSequence().filter { rectangle.contains(it.position) }.map { it.identity }.toSet()

internal fun pointsInLasso(points: List<PlotSelectionPoint>, polygon: List<Offset>): Set<PlotPointIdentity> {
    if (polygon.size < 3) return emptySet()
    fun onSegment(point: Offset, start: Offset, end: Offset): Boolean {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) return hypot(point.x - start.x, point.y - start.y) <= 3f
        val t = (((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared).coerceIn(0f, 1f)
        val nearest = Offset(start.x + t * dx, start.y + t * dy)
        return hypot(point.x - nearest.x, point.y - nearest.y) <= 3f
    }
    fun contains(point: Offset): Boolean {
        var inside = false
        for (index in polygon.indices) {
            val start = polygon[index]
            val end = polygon[(index + 1) % polygon.size]
            if (onSegment(point, start, end)) return true
            if ((start.y > point.y) != (end.y > point.y) &&
                point.x < (end.x - start.x) * (point.y - start.y) / (end.y - start.y) + start.x
            ) inside = !inside
        }
        return inside
    }
    return points.asSequence().filter { contains(it.position) }.map { it.identity }.toSet()
}

internal fun closestSelectionPoint(
    points: List<PlotSelectionPoint>,
    position: Offset,
    radius: Float,
): PlotPointIdentity? = points.asSequence()
    .map { it to hypot(it.position.x - position.x, it.position.y - position.y) }
    .filter { (_, distance) -> distance <= radius }
    .minByOrNull { (_, distance) -> distance }
    ?.first?.identity

/** Where the plot area sat at the last draw, for gestures to map pixels back to data. */
private class PlotGeometry {
    var area = Rect.Zero
    var x = 0.0..1.0
    var y = 0.0..1.0
    var xReversed = false
    var yReversed = false
    var xAxis = "x"
    var yAxis = "y"

    fun px(v: Double): Float = (area.left + (if (xReversed) x.endInclusive - v else v - x.start) / (x.endInclusive - x.start) * area.width).toFloat()
    fun py(v: Double): Float = (area.bottom - (if (yReversed) y.endInclusive - v else v - y.start) / (y.endInclusive - y.start) * area.height).toFloat()
    fun dataX(p: Float): Double = (p - area.left) / area.width.toDouble() * (x.endInclusive - x.start).let { if (xReversed) -it else it } + (if (xReversed) x.endInclusive else x.start)
    fun dataY(p: Float): Double = (area.bottom - p) / area.height.toDouble() * (y.endInclusive - y.start).let { if (yReversed) -it else it } + (if (yReversed) y.endInclusive else y.start)
}

/**
 * Where every axis sits on the canvas for the last frame drawn: its pixel span (left to right for x, top to bottom
 * for y) and range, and a [PlotGeometry] for each pair of axes. [main] is the x/y pair, which a pie also uses.
 */
private class PlotPanels {
    val main = PlotGeometry()
    private val spans = HashMap<String, Pair<Float, Float>>()
    private val ranges = HashMap<String, ClosedFloatingPointRange<Double>>()
    private val reversed = HashMap<String, Boolean>()
    private val pairs = HashMap<Pair<String, String>, PlotGeometry>()
    /** The pairs of axes that make up a panel: those traces use and each axis with its anchor. */
    var panelPairs: List<Pair<String, String>> = listOf("x" to "y")
        private set
    /** Where the x range slider was drawn, and the x range it covers; null without one. */
    var slider: Rect? = null
    var sliderRange: ClosedFloatingPointRange<Double>? = null
        private set
    private var sliderBase: ClosedFloatingPointRange<Double>? = null

    /**
     * The slider's range: [base] widened to every view since, as plotly.js keeps it, so it never shrinks under a
     * drag; it starts again from [base] when that changes or when [reset] (the view is back home).
     */
    fun coverSlider(base: ClosedFloatingPointRange<Double>, view: ClosedFloatingPointRange<Double>, reset: Boolean): ClosedFloatingPointRange<Double> {
        val previous = sliderRange?.takeIf { sliderBase == base && !reset } ?: base
        sliderBase = base
        return (min(previous.start, view.start)..max(previous.endInclusive, view.endInclusive)).also { sliderRange = it }
    }

    fun update(
        figure: PlotFigure,
        spans: Map<String, Pair<Float, Float>>,
        ranges: Map<String, ClosedFloatingPointRange<Double>>,
    ) {
        this.spans.clear()
        this.spans.putAll(spans)
        slider = null
        this.ranges.clear()
        this.ranges.putAll(ranges)
        reversed.clear()
        figure.axes.forEach { (id, axis) -> reversed[id] = axis.reversed }
        pairs.clear()
        fill(main, "x", "y")
        panelPairs = buildList {
            add("x" to "y")
            figure.traces.forEach { add(it.xAxis to it.yAxis) }
            figure.axes.values.forEach { axis ->
                val anchor = axis.anchor ?: if (axis.horizontal) "y" else "x"
                add(if (axis.horizontal) axis.id to anchor else anchor to axis.id)
            }
        }.distinct()
    }

    private fun fill(g: PlotGeometry, x: String, y: String) {
        val xs = spans[x] ?: spans["x"] ?: (0f to 1f)
        val ys = spans[y] ?: spans["y"] ?: (0f to 1f)
        g.area = Rect(xs.first, ys.first, xs.second, ys.second)
        g.x = ranges[x] ?: ranges["x"] ?: 0.0..1.0
        g.y = ranges[y] ?: ranges["y"] ?: 0.0..1.0
        g.xReversed = reversed[x] ?: false
        g.yReversed = reversed[y] ?: false
        g.xAxis = x
        g.yAxis = y
    }

    fun pair(x: String, y: String): PlotGeometry =
        if (x == "x" && y == "y") main else pairs.getOrPut(x to y) { PlotGeometry().also { fill(it, x, y) } }

    fun of(trace: PlotTrace): PlotGeometry = pair(trace.xAxis, trace.yAxis)

    /** The panels under [at]: a gesture there moves all of their axes, as plotly.js moves overlaid axes together. */
    fun under(at: Offset): List<PlotGeometry> = panelPairs.map { pair(it.first, it.second) }.filter { it.area.contains(at) }

    fun span(id: String): Pair<Float, Float>? = spans[id]
}

internal fun equalAspectArea(
    area: Rect,
    x: ClosedFloatingPointRange<Double>,
    y: ClosedFloatingPointRange<Double>,
): Rect {
    val xSpan = x.endInclusive - x.start
    val ySpan = y.endInclusive - y.start
    if (!xSpan.isFinite() || !ySpan.isFinite() || xSpan <= 0.0 || ySpan <= 0.0) return area
    val dataRatio = xSpan / ySpan
    val areaRatio = area.width / area.height
    return if (areaRatio > dataRatio) {
        val width = (area.height * dataRatio).toFloat()
        Rect(area.center.x - width / 2f, area.top, area.center.x + width / 2f, area.bottom)
    } else {
        val height = (area.width / dataRatio).toFloat()
        Rect(area.left, area.center.y - height / 2f, area.right, area.center.y + height / 2f)
    }
}

/**
 * A Plotly figure drawn natively when [plotlyFigure] reads it, otherwise by plotly.js ([PlotlyOutput]). Read off the
 * main thread; the space it takes is held meanwhile so the list doesn't jump.
 */
@Composable
internal fun NativePlotlyOutput(
    figure: JsonObject,
    dark: Boolean,
    modifier: Modifier = Modifier,
    state: PlotlyInteractionState,
) {
    val height = figure.getAsJsonObject("layout")?.get("height")?.takeIf { it.isJsonPrimitive }?.asDouble?.toInt()?.coerceIn(200, 1200) ?: 450
    val read by produceState<Result<PlotFigure?>?>(null, figure) { value = withContext(Dispatchers.Default) { runCatching { plotlyFigure(figure) } } }
    when (val result = read) {
        null -> Box(modifier.fillMaxWidth().height(height.dp))
        else -> {
            val plot = result.getOrNull()
            if (plot != null) {
                PlotlyChart(figure, plot, height, modifier, state)
            } else {
                PlotlyOutput(
                    figure,
                    dark,
                    modifier,
                    plotlyNativeSupportReason(figure) ?: "The figure could not be parsed by the native renderer.",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun PlotlyChart(
    raw: JsonObject,
    figure: PlotFigure,
    height: Int?,
    modifier: Modifier,
    state: PlotlyInteractionState,
    expandedViewer: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    // Kept across in-place updates of the same output (display_id), as plotly.js keeps a user's zoom with uirevision.
    val hidden = state.hidden
    val view = state.view
    SideEffect { state.updateFigure(raw, figure) }
    var hover by remember { mutableStateOf<PlotHover?>(null) }
    val panels = remember { PlotPanels() }
    val pie = figure.pie
    val auto = remember(figure, hidden) {
        figure.arrange(hidden)
        figure.autoRanges(hidden)
    }
    val sliderFull = remember(figure, hidden) { figure.sliderRange(hidden) }
    val heatBitmaps = remember(figure) { HashMap<Pair<HeatmapTrace, Pair<Boolean, Boolean>>, ImageBitmap>() }
    val style = TextStyle(fontSize = 11.sp, color = colors.onSurfaceVariant)
    val tooltipStyle = TextStyle(fontSize = 12.sp, color = colors.onSurface)
    val description = remember(figure) {
        buildString {
            append("Chart")
            figure.title?.let { append(": ").append(it) }
            val kinds = figure.traces.map { it::class.simpleName.orEmpty().removeSuffix("Trace").lowercase() }.distinct()
            append(" (").append(kinds.joinToString()).append(")")
            figure.x.title?.let { append(", x: ").append(it) }
            figure.y.title?.let { append(", y: ").append(it) }
        }
    }

    /**
     * Gives every axis of the panels under [at] a new range from [change] (axis, its geometry, current range).
     * Off the plot, such as over tick labels, the main panel moves unless [strict]. Fixed-range axes keep theirs.
     */
    fun moveAxes(
        at: Offset,
        strict: Boolean = false,
        change: (axis: String, horizontal: Boolean, g: PlotGeometry, range: ClosedFloatingPointRange<Double>) -> ClosedFloatingPointRange<Double>,
    ) {
        val targets = panels.under(at).ifEmpty { if (strict) return else listOf(panels.main) }
        val ranges = (state.view?.over(auto) ?: auto).toMutableMap()
        val moved = HashSet<String>()
        for (g in targets) {
            for ((id, horizontal) in listOf(g.xAxis to true, g.yAxis to false)) {
                if (id in moved || figure.axis(id).fixedRange) continue
                val range = change(id, horizontal, g, ranges[id] ?: continue)
                // Matched axes move as one, as in facets.
                for (member in figure.matched(id)) if (moved.add(member) && member in ranges) ranges[member] = range
            }
        }
        state.view = PlotView(ranges)
    }
    /** Shows [range] on the main x axis and the axes matched with it, as the range slider and selector do. */
    fun showX(range: ClosedFloatingPointRange<Double>) {
        val ranges = (state.view?.over(auto) ?: auto).toMutableMap()
        for (id in figure.matched("x")) if (id in ranges) ranges[id] = range
        state.view = PlotView(ranges)
    }
    fun zoomAround(factorX: Double, factorY: Double, centre: Offset) {
        // Held between a billionth and a thousand times the autorange span, so the axes stay finite and drawable.
        moveAxes(centre) { id, horizontal, g, r ->
            val home = auto.getValue(id)
            val c = if (horizontal) g.dataX(centre.x) else g.dataY(centre.y)
            val f = if (horizontal) factorX else factorY
            val homeSpan = (home.endInclusive - home.start).coerceAtLeast(1e-300)
            val span = ((r.endInclusive - r.start) / f).coerceIn(homeSpan * 1e-9, homeSpan * 1e3)
            val ratio = if (r.endInclusive > r.start) (c - r.start) / (r.endInclusive - r.start) else 0.5
            val start = c - span * ratio
            start..(start + span)
        }
    }
    fun panBy(dx: Float, dy: Float, at: Offset) {
        if (state.view == null) return
        moveAxes(at) { _, horizontal, g, r ->
            if (horizontal) {
                val sx = (r.endInclusive - r.start) / g.area.width * (if (g.xReversed) -1 else 1)
                (r.start - dx * sx)..(r.endInclusive - dx * sx)
            } else {
                val sy = (r.endInclusive - r.start) / g.area.height * (if (g.yReversed) -1 else 1)
                (r.start + dy * sy)..(r.endInclusive + dy * sy)
            }
        }
    }

    fun selectablePoints(): List<PlotSelectionPoint> = buildList {
        figure.traces.forEachIndexed { index, trace ->
            if (index in hidden || trace !is LineTrace || !trace.markers) return@forEachIndexed
            val key = state.traceKey(trace.sourceIndex) ?: return@forEachIndexed
            val geometry = panels.of(trace)
            trace.xs.indices.forEach { pointIndex ->
                val x = trace.xs[pointIndex]
                val y = trace.ys[pointIndex]
                if (!x.isFinite() || !y.isFinite()) return@forEach
                val position = Offset(geometry.px(x), geometry.py(y))
                if (geometry.area.contains(position)) {
                    add(PlotSelectionPoint(PlotPointIdentity(key, pointIndex), position))
                }
            }
        }
    }

    val selectionSupported = figure.interaction.interactive &&
        figure.traces.any { it is LineTrace && it.markers }
    val selectionMode = state.mode == PlotInteractionMode.BoxSelect || state.mode == PlotInteractionMode.LassoSelect
    val zoomArea = remember { Any() }
    DisposableEffect(zoomArea) { onDispose { OwnZoomAreas.areas.remove(zoomArea) } }
    Column(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        figure.title?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) }
        if (state.interactive && pie == null && figure.x.rangeButtons.isNotEmpty()) {
            // plotly.js floats the range selector over the top left of the plot; here it takes a row above it.
            val current = (view?.over(auto) ?: auto).getValue("x")
            val all = remember(figure, hidden) { figure.autoRanges(hidden, respectExplicitRange = false).getValue("x") }
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (button in figure.x.rangeButtons) {
                    val target = button.range(current) ?: all
                    val tolerance = (current.endInclusive - current.start).coerceAtLeast(1.0) * 1e-6
                    val active = abs(target.start - current.start) <= tolerance && abs(target.endInclusive - current.endInclusive) <= tolerance
                    Text(
                        button.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        modifier = Modifier
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerHigh, RoundedCornerShape(6.dp))
                            .clickable(onClickLabel = "Show ${button.label}") { showX(target); hover = null }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().then(if (height == null) Modifier.weight(1f) else Modifier.height((height - 60).coerceAtLeast(160).dp))
                .onGloballyPositioned { if (pie == null) OwnZoomAreas.areas[zoomArea] = it.boundsInWindow() },
        ) {
            var selectionGesture by remember { mutableStateOf<PlotSelectionGesture?>(null) }
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(figure, hidden, state.interactive, state.mode, expandedViewer) {
                        val reach = 24.dp.toPx()
                        detectTapGestures(
                            onTap = { at ->
                                if (state.interactive) {
                                    if (expandedViewer && selectionSupported && selectionMode) {
                                        val point = closestSelectionPoint(selectablePoints(), at, reach)
                                        if (point in state.selectedPoints) {
                                            state.applySelection(setOfNotNull(point), toggle = true)
                                        } else {
                                            state.applySelection(point?.let(::setOf).orEmpty())
                                        }
                                    }
                                    hover = hitTest(figure, hidden, panels, at, reach)
                                }
                            },
                            onDoubleTap = { if (state.interactive) { state.resetView(); hover = null } },
                        )
                    }
                    .pointerInput(figure, hidden, auto, state.interactive) {
                        val reach = 24.dp.toPx()
                        // The mouse and hovering pen inspect points; Ctrl-wheel zoom remains optional.
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull() ?: continue
                                when (event.type) {
                                    PointerEventType.Scroll -> if (
                                        state.interactive && pie == null &&
                                        (event.keyboardModifiers.isCtrlPressed || figure.interaction.scrollZoom)
                                    ) {
                                        val delta = event.changes.sumOf { it.scrollDelta.y.toDouble() }
                                        if (delta != 0.0) {
                                            val f = if (delta < 0) 1.25 else 0.8
                                            zoomAround(f, f, change.position)
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                    PointerEventType.Move -> if (state.interactive && (change.type == PointerType.Mouse || change.type == PointerType.Stylus)) {
                                        if (!change.pressed) hover = hitTest(figure, hidden, panels, change.position, reach)
                                    }
                                    PointerEventType.Exit -> if (change.type == PointerType.Mouse || change.type == PointerType.Stylus) hover = null
                                    else -> Unit
                                }
                            }
                        }
                    }
                    .pointerInput(figure, auto, state.interactive, state.mode, expandedViewer) {
                        if (pie != null || !state.interactive) return@pointerInput
                        val mode = if (expandedViewer) state.mode else PlotInteractionMode.Scroll
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val sliderRect = panels.slider
                            val full = panels.sliderRange
                            if (sliderRect != null && full != null && sliderRect.contains(down.position)) {
                                // The range slider: drag the window or its edges, draw a new one, or tap to centre it.
                                down.consume()
                                val reversed = figure.x.reversed
                                val fullSpan = full.endInclusive - full.start
                                fun toData(px: Float): Double {
                                    val f = ((px - sliderRect.left) / sliderRect.width).toDouble().coerceIn(0.0, 1.0)
                                    return full.start + (if (reversed) 1 - f else f) * fullSpan
                                }
                                fun toPx(v: Double): Float =
                                    sliderRect.left + ((v - full.start) / fullSpan).let { if (reversed) 1 - it else it }.toFloat() * sliderRect.width
                                val window = (state.view?.over(auto) ?: auto).getValue("x")
                                val grab = 16.dp.toPx()
                                val minSpan = fullSpan * 12.dp.toPx() / sliderRect.width
                                val toStart = abs(down.position.x - toPx(window.start))
                                val toEnd = abs(down.position.x - toPx(window.endInclusive))
                                val at = toData(down.position.x)
                                val part = when {
                                    min(toStart, toEnd) <= grab -> if (toStart <= toEnd) SliderPart.Start else SliderPart.End
                                    at in window -> SliderPart.Window
                                    else -> null
                                }
                                var horizontal: Boolean? = null
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val moved = change.position - down.position
                                    if (horizontal == null && moved.getDistance() > viewConfiguration.touchSlop) {
                                        horizontal = abs(moved.x) >= abs(moved.y)
                                        // A vertical drag is left to the notebook, to scroll past the chart.
                                        if (horizontal == false) return@awaitEachGesture
                                    }
                                    if (horizontal == true) {
                                        val now = toData(change.position.x)
                                        if (part != null) {
                                            showX(slideWindow(window, part, now - at, full, minSpan))
                                        } else if (abs(now - at) >= minSpan) {
                                            showX(min(at, now)..max(at, now))
                                        }
                                        change.consume()
                                    }
                                } while (event.changes.any { it.pressed })
                                if (horizontal == null) {
                                    showX(slideWindow(window, SliderPart.Window, at - (window.start + window.endInclusive) / 2, full, minSpan))
                                }
                                return@awaitEachGesture
                            }
                            if (selectionSupported && mode in setOf(PlotInteractionMode.BoxSelect, PlotInteractionMode.LassoSelect)) {
                                val points = mutableListOf(down.position)
                                var lastPosition = down.position
                                var dragged = false
                                var modifiersRead = false
                                var add = false
                                var toggle = false
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: continue
                                    if (!modifiersRead) {
                                        add = event.keyboardModifiers.isShiftPressed
                                        toggle = event.keyboardModifiers.isCtrlPressed
                                        modifiersRead = true
                                    }
                                    val position = change.position
                                    if (hypot(position.x - down.position.x, position.y - down.position.y) > viewConfiguration.touchSlop) {
                                        dragged = true
                                        change.consume()
                                    }
                                    if (dragged) {
                                        var previewChanged = false
                                        if (mode == PlotInteractionMode.BoxSelect) {
                                            if (points.size == 1) points += position else points[1] = position
                                            previewChanged = true
                                        } else if (hypot(position.x - lastPosition.x, position.y - lastPosition.y) >= 3f) {
                                            if (points.size < MAX_LASSO_VERTICES) points += position
                                            else points[points.lastIndex] = position
                                            previewChanged = true
                                        }
                                        if (previewChanged) {
                                            selectionGesture = PlotSelectionGesture(mode, points.toList())
                                        }
                                    }
                                    lastPosition = position
                                } while (event.changes.any { it.pressed })
                                if (dragged) {
                                    val candidates = selectablePoints()
                                    val selected = if (mode == PlotInteractionMode.BoxSelect) {
                                        val end = points.last()
                                        pointsInRectangle(
                                            candidates,
                                            Rect(
                                                min(down.position.x, end.x),
                                                min(down.position.y, end.y),
                                                max(down.position.x, end.x),
                                                max(down.position.y, end.y),
                                            ),
                                        )
                                    } else {
                                        pointsInLasso(candidates, points)
                                    }
                                    state.applySelection(selected, add = add, toggle = toggle)
                                }
                                selectionGesture = null
                                return@awaitEachGesture
                            }
                            if (mode == PlotInteractionMode.BoxZoom) {
                                var end = down.position
                                selectionGesture = PlotSelectionGesture(mode, listOf(down.position, end))
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: continue
                                    end = change.position
                                    selectionGesture = PlotSelectionGesture(mode, listOf(down.position, end))
                                    change.consume()
                                } while (event.changes.any { it.pressed })
                                val rect = Rect(
                                    min(down.position.x, end.x),
                                    min(down.position.y, end.y),
                                    max(down.position.x, end.x),
                                    max(down.position.y, end.y),
                                )
                                if (rect.width >= 8f && rect.height >= 8f) {
                                    moveAxes(rect.center, strict = true) { _, horizontal, g, _ ->
                                        if (horizontal) {
                                            val x1 = g.dataX(rect.left.coerceIn(g.area.left, g.area.right))
                                            val x2 = g.dataX(rect.right.coerceIn(g.area.left, g.area.right))
                                            min(x1, x2)..max(x1, x2)
                                        } else {
                                            val y1 = g.dataY(rect.bottom.coerceIn(g.area.top, g.area.bottom))
                                            val y2 = g.dataY(rect.top.coerceIn(g.area.top, g.area.bottom))
                                            min(y1, y2)..max(y1, y2)
                                        }
                                    }
                                }
                                selectionGesture = null
                            } else {
                                do {
                                    val event = awaitPointerEvent()
                                    val fingers = event.changes.count { it.pressed }
                                    if (fingers >= 2) {
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        if (zoom != 1f) zoomAround(zoom.toDouble(), zoom.toDouble(), event.calculateCentroid())
                                        if (pan != Offset.Zero && state.view != null) panBy(pan.x, pan.y, event.calculateCentroid())
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (fingers == 1 && (state.view != null || mode == PlotInteractionMode.Pan)) {
                                        val pan = event.calculatePan()
                                        if (pan != Offset.Zero) {
                                            if (state.view == null) state.view = PlotView(auto)
                                            panBy(pan.x, pan.y, down.position)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                    },
            ) {
                if (pie != null) {
                    panels.slider = null
                    val paper = Rect(8.dp.toPx(), 8.dp.toPx(), size.width - 8.dp.toPx(), size.height - 8.dp.toPx())
                    drawShapes(figure.shapes, below = true, panels, paper, colors.onSurface)
                    drawPie(pie, hidden, panels.main, measurer, style, figure.textPolicy, colors.onSurface)
                    drawShapes(figure.shapes, below = false, panels, paper, colors.onSurface)
                    drawAnnotations(figure.annotations, panels, paper, measurer, style, colors.onSurface)
                } else {
                    drawCartesian(
                        figure, hidden, view?.over(auto) ?: auto, panels, measurer, style,
                        colors.outlineVariant, colors.onSurfaceVariant, colors.onSurface, heatBitmaps,
                        state.selectedPoints, state::traceKey, colors.primary, sliderFull, view == null,
                    )
                }
                hover?.let { drawTooltip(it, measurer, tooltipStyle, colors.surfaceContainerHigh, colors.outline) }
            }
            selectionGesture?.let { gesture ->
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    if (gesture.mode == PlotInteractionMode.BoxSelect || gesture.mode == PlotInteractionMode.BoxZoom) {
                        val start = gesture.points.first()
                        val end = gesture.points.last()
                        val rectangle = Rect(min(start.x, end.x), min(start.y, end.y), max(start.x, end.x), max(start.y, end.y))
                        drawRect(Color(0x334285F4), Offset(rectangle.left, rectangle.top), Size(rectangle.width, rectangle.height))
                        drawRect(Color(0xFF4285F4), Offset(rectangle.left, rectangle.top), Size(rectangle.width, rectangle.height), style = Stroke(width = 1.dp.toPx()))
                    } else if (gesture.points.size > 1) {
                        val path = Path().apply {
                            moveTo(gesture.points.first().x, gesture.points.first().y)
                            gesture.points.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        if (gesture.points.size > 2) drawPath(path, Color(0x334285F4))
                        drawPath(path, Color(0xFF4285F4), style = Stroke(width = 1.dp.toPx()))
                    }
                }
            }
            if (view != null) {
                TextButton(onClick = { state.resetView(); hover = null }, modifier = Modifier.align(Alignment.TopEnd)) { Text("Reset") }
            }
        }
        if (figure.showLegend) {
            val entries: List<Pair<String, Int>> = pie?.let { p -> p.labels.mapIndexed { i, label -> label to p.colors[i] } }
                ?: figure.traces.filter { it.showLegend && it !is HeatmapTrace }.map { it.name to it.color }
            val indexes: List<Int> = if (pie != null) pie.labels.indices.toList() else figure.traces.indices.filter { figure.traces[it].showLegend && figure.traces[it] !is HeatmapTrace }
            // A legend entry switches its whole legend group, such as one colour across facets.
            fun members(index: Int): Set<Int> = if (pie != null) setOf(index) else figure.legendMembers(index)
            val controlled = indexes.flatMap(::members).toSet()
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                entries.forEachIndexed { n, (name, color) ->
                    val index = indexes[n]
                    val off = index in hidden
                    Row(
                        Modifier
                            .then(
                                if (state.interactive) Modifier.combinedClickable(
                                    onClickLabel = if (off) "Show $name" else "Hide $name",
                                    onLongClickLabel = "Show only $name",
                                    onLongClick = { state.hidden = controlled - members(index) },
                                    onClick = { state.hidden = if (off) hidden - members(index) else hidden + members(index) },
                                ) else Modifier,
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(10.dp).background(Color(color).copy(alpha = if (off) 0.25f else 1f), CircleShape))
                        Text(name.ifEmpty { "trace ${index + 1}" }, style = MaterialTheme.typography.labelMedium, color = if (off) colors.onSurfaceVariant.copy(alpha = 0.5f) else colors.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlotlyChartControls(state: PlotlyInteractionState, figure: PlotFigure, modifier: Modifier = Modifier) {
    if (!figure.interaction.interactive || figure.pie != null) return
    val selectionSupported = figure.traces.any { it is LineTrace && it.markers }
    var expanded by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when (state.mode) {
            PlotInteractionMode.Pan -> Text("Pan mode", style = MaterialTheme.typography.labelSmall)
            PlotInteractionMode.BoxZoom -> Text("Box zoom mode", style = MaterialTheme.typography.labelSmall)
            PlotInteractionMode.BoxSelect -> Text("Box select mode", style = MaterialTheme.typography.labelSmall)
            PlotInteractionMode.LassoSelect -> Text("Lasso select mode", style = MaterialTheme.typography.labelSmall)
            PlotInteractionMode.Scroll -> Unit
        }
        Box {
            Tooltip("Chart controls") {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Chart controls")
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("Zoom in") }, onClick = { expanded = false; state.zoomBy(1.25, figure) })
                DropdownMenuItem(text = { Text("Zoom out") }, onClick = { expanded = false; state.zoomBy(0.8, figure) })
                DropdownMenuItem(
                    text = { Text(if (state.mode == PlotInteractionMode.Pan) "Pan mode (selected)" else "Pan mode") },
                    onClick = { expanded = false; state.mode = PlotInteractionMode.Pan },
                )
                DropdownMenuItem(
                    text = { Text(if (state.mode == PlotInteractionMode.BoxZoom) "Box zoom (selected)" else "Box zoom") },
                    onClick = { expanded = false; state.mode = PlotInteractionMode.BoxZoom },
                )
                DropdownMenuItem(
                    text = { Text(if (state.mode == PlotInteractionMode.Scroll) "Scroll mode (selected)" else "Scroll mode") },
                    onClick = { expanded = false; state.mode = PlotInteractionMode.Scroll },
                )
                if (selectionSupported) {
                    DropdownMenuItem(
                        text = { Text(if (state.mode == PlotInteractionMode.BoxSelect) "Box select (selected)" else "Box select") },
                        onClick = { expanded = false; state.mode = PlotInteractionMode.BoxSelect },
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.mode == PlotInteractionMode.LassoSelect) "Lasso select (selected)" else "Lasso select") },
                        onClick = { expanded = false; state.mode = PlotInteractionMode.LassoSelect },
                    )
                    if (state.selectedPoints.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Clear selection") },
                            onClick = { expanded = false; state.clearSelection() },
                        )
                    }
                }
                DropdownMenuItem(text = { Text("Autoscale") }, onClick = { expanded = false; state.autoscale(figure) })
                DropdownMenuItem(text = { Text("Reset view") }, onClick = { expanded = false; state.resetView() })
            }
        }
    }
}

// Drawing ---------------------------------------------------------------------------------------------------------

private fun DrawScope.drawCartesian(
    figure: PlotFigure,
    hidden: Set<Int>,
    ranges: Map<String, ClosedFloatingPointRange<Double>>,
    panels: PlotPanels,
    measurer: TextMeasurer,
    style: TextStyle,
    grid: Color,
    axisText: Color,
    labelText: Color,
    heatBitmaps: HashMap<Pair<HeatmapTrace, Pair<Boolean, Boolean>>, ImageBitmap>,
    selectedPoints: Set<PlotPointIdentity>,
    traceKey: (Int) -> String?,
    selectionColor: Color,
    sliderRange: ClosedFloatingPointRange<Double>?,
    homeView: Boolean,
) {
    val slider = figure.x.rangeSlider?.takeIf { sliderRange != null }
    // The slider's height and the gaps around it, below the x tick labels and above the x title.
    var sliderRoom = 0f
    val colorbar = figure.traces.filterIndexed { index, trace ->
        index !in hidden && trace is HeatmapTrace && trace.showScale
    }.firstOrNull() as? HeatmapTrace
    val axes = figure.axes.values.toList()
    // How far each axis's tick labels and title reach out from its line.
    fun labelReach(axis: PlotAxis): Float = when {
        !axis.showTickLabels -> 0.dp
        axis.horizontal -> if (axis.type == PlotAxisType.Date) 40.dp else 26.dp
        else -> 56.dp
    }.toPx()
    fun thickness(axis: PlotAxis): Float =
        labelReach(axis) + (if (axis.id == "x") sliderRoom else 0f) + (if (axis.title != null) 16.dp.toPx() else 0f)
    // Paper annotations outside the plot, such as facet labels, get room in the margins.
    val paperNotes = figure.annotations.filter { it.xRef.kind == PlotRefKind.Paper && it.yRef.kind == PlotRefKind.Paper }
        .mapNotNull { note -> annotationLayout(note, measurer, style, axisText)?.let { note to annotationSize(note, it) } }
    // Where an axis line sits, as a fraction of the paper from its left or bottom.
    fun lineFraction(axis: PlotAxis): Double {
        val anchor = axis.anchor ?: return axis.position
        val counter = figure.domainAxis(anchor).domain
        val far = if (axis.horizontal) axis.side == "top" else axis.side == "right"
        return if (far) counter.endInclusive else counter.start
    }
    // Margins leave room for labels outside the paper; an axis inside it (a narrowed domain) needs less.
    val colorbarRoom = if (colorbar != null) 52.dp.toPx() else 0f
    var left = 0f
    var right = 0f
    var top = 0f
    var bottom = 0f
    fun fitMargins() {
        left = 8.dp.toPx()
        right = 12.dp.toPx() + colorbarRoom
        top = 8.dp.toPx()
        bottom = 8.dp.toPx()
        repeat(3) {
            val width = size.width - left - right
            val height = size.height - top - bottom
            var l = 8.dp.toPx()
            var r = 12.dp.toPx()
            var t = 8.dp.toPx()
            var b = 8.dp.toPx()
            for (axis in axes) {
                val f = lineFraction(axis)
                val need = thickness(axis)
                when (axis.side) {
                    "left" -> l = max(l, need - (f * width).toFloat())
                    "right" -> r = max(r, need - ((1 - f) * width).toFloat())
                    "top" -> t = max(t, need - ((1 - f) * height).toFloat())
                    else -> b = max(b, need - (f * height).toFloat())
                }
            }
            val room = 4.dp.toPx()
            for ((note, box) in paperNotes) {
                if (note.showArrow) continue
                val at = Offset((left + note.x * width).toFloat(), (top + (1 - note.y) * height).toFloat())
                val rect = annotationBox(note, at, box)
                // At most a quarter of the chart each, so a note far off the paper can't squeeze the plot away.
                l = max(l, min(left - rect.left + room, size.width / 4))
                r = max(r, min(rect.right - (left + width) + room, size.width / 4))
                t = max(t, min(top - rect.top + room, size.height / 4))
                b = max(b, min(rect.bottom - (top + height) + room, size.height / 4))
            }
            left = l
            right = r + colorbarRoom
            top = t
            bottom = b
        }
    }
    sliderRoom = if (slider != null) 8.dp.toPx() else 0f
    fitMargins()
    if (slider != null) {
        // The slider is [thickness] of the plot's final height, which shrinks by as much as the slider takes.
        val plot = (size.height - top - bottom).coerceAtLeast(0f)
        sliderRoom += (slider.thickness * plot / (1 + slider.thickness)).toFloat()
        fitMargins()
    }
    val paper = Rect(left, top, size.width - right, size.height - bottom)
    if (paper.width <= 10 || paper.height <= 10) return
    val spans = HashMap<String, Pair<Float, Float>>()
    for (axis in axes) {
        val domain = figure.domainAxis(axis.id).domain
        spans[axis.id] = if (axis.horizontal) {
            (paper.left + domain.start * paper.width).toFloat() to (paper.left + domain.endInclusive * paper.width).toFloat()
        } else {
            (paper.bottom - domain.endInclusive * paper.height).toFloat() to (paper.bottom - domain.start * paper.height).toFloat()
        }
    }
    val xSpan = spans.getValue("x")
    val ySpan = spans.getValue("y")
    val fullArea = Rect(xSpan.first, ySpan.first, xSpan.second, ySpan.second)
    if (figure.equalAspect) {
        val constrained = equalAspectArea(fullArea, ranges.getValue("x"), ranges.getValue("y"))
        spans["x"] = constrained.left to constrained.right
        spans["y"] = constrained.top to constrained.bottom
    }
    panels.update(figure, spans, ranges)
    val geometry = panels.main
    val area = geometry.area

    // Grid, ticks and titles, each axis on its line.
    val hairline = 1.dp.toPx()
    for (axis in axes) {
        val range = ranges[axis.id] ?: continue
        val span = spans.getValue(axis.id)
        val counter = axis.anchor?.let { spans[figure.domainAxis(it).id] } ?: spans.getValue(if (axis.horizontal) "y" else "x")
        val g = panels.pair(if (axis.horizontal) axis.id else "x", if (axis.horizontal) "y" else axis.id)
        val far = axis.side == "top" || axis.side == "right"
        val line = when {
            axis.anchor != null && axis.horizontal -> if (far) counter.first else counter.second
            axis.anchor != null -> if (far) counter.second else counter.first
            axis.horizontal -> (paper.bottom - axis.position * paper.height).toFloat()
            else -> (paper.left + axis.position * paper.width).toFloat()
        }
        val length = span.second - span.first
        val ticks = plotTicks(axis, range.start, range.endInclusive, length, (if (axis.horizontal) 100.dp else 48.dp).toPx())
        val gap = (if (axis.horizontal) 4.dp else 6.dp).toPx()
        for (tick in ticks) {
            val text = if (axis.showTickLabels) measurer.measure(tick.label, style) else null
            if (axis.horizontal) {
                val x = g.px(tick.value)
                if (axis.showGrid && axis.type != PlotAxisType.Category) drawLine(grid, Offset(x, counter.first), Offset(x, counter.second), hairline)
                text?.let { drawText(it, topLeft = Offset(x - it.size.width / 2f, if (far) line - gap - it.size.height else line + gap)) }
            } else {
                val y = g.py(tick.value)
                if (axis.showGrid) drawLine(grid, Offset(counter.first, y), Offset(counter.second, y), hairline)
                text?.let { drawText(it, topLeft = Offset(if (far) line + gap else line - it.size.width - gap, y - it.size.height / 2f)) }
            }
        }
        if (!axis.horizontal && axis.overlaying == null && range.start < 0 && range.endInclusive > 0 && axis.type == PlotAxisType.Linear) {
            val y = g.py(0.0)
            drawLine(axisText.copy(alpha = 0.6f), Offset(counter.first, y), Offset(counter.second, y), hairline * 1.5f)
        }
        axis.title?.let { title ->
            val text = measurer.measure(title, style.copy(color = axisText))
            val reach = thickness(axis)
            if (axis.horizontal) {
                val centre = (span.first + span.second) / 2f
                val y = if (far) line - reach else line + reach - text.size.height
                drawText(text, topLeft = Offset(centre - text.size.width / 2f, y))
            } else {
                val centre = (span.first + span.second) / 2f
                val x = if (far) line + reach - text.size.height / 2f else line - reach + text.size.height / 2f
                rotate(-90f, Offset(x, centre)) {
                    drawText(text, topLeft = Offset(x - text.size.width / 2f, centre - text.size.height / 2f))
                }
            }
        }
    }

    drawShapes(figure.shapes, below = true, panels, paper, labelText)
    drawTraces(figure, hidden, { panels.of(it) }, measurer, style, labelText, heatBitmaps, selectedPoints, traceKey, selectionColor, labels = true)
    // The colour bar spans every panel's height.
    val ySpans = axes.filter { !it.horizontal }.mapNotNull { spans[it.id] }
    colorbar?.let {
        drawColorBar(it, Rect(area.left, ySpans.minOf { s -> s.first }, size.width - colorbarRoom - 12.dp.toPx(), ySpans.maxOf { s -> s.second }), measurer, style)
    }
    if (slider != null && sliderRange != null) {
        // Widened to the view too, so the window never falls outside.
        val covered = panels.coverSlider(sliderRange, ranges.getValue("x"), reset = homeView)
        val x = figure.x
        val line = x.anchor?.let { spans[figure.domainAxis(it).id]?.second } ?: (paper.bottom - x.position * paper.height).toFloat()
        val top = line + labelReach(x) + 4.dp.toPx()
        val rect = Rect(spans.getValue("x").first, top, spans.getValue("x").second, top + sliderRoom - 8.dp.toPx())
        if (rect.height > 2f && rect.width > 2f && covered.endInclusive > covered.start) {
            panels.slider = rect
            drawRangeSlider(
                figure, hidden, slider, rect, covered, ranges, measurer, style, grid, axisText, labelText, heatBitmaps,
                traceKey, selectionColor,
            )
        }
    }
    drawShapes(figure.shapes, below = false, panels, paper, labelText)
    drawAnnotations(figure.annotations, panels, paper, measurer, style, labelText)
}

/** The x range slider: the traces over the whole [full] range, the view's window clear and the rest shaded. */
private fun DrawScope.drawRangeSlider(
    figure: PlotFigure,
    hidden: Set<Int>,
    slider: PlotRangeSlider,
    rect: Rect,
    full: ClosedFloatingPointRange<Double>,
    ranges: Map<String, ClosedFloatingPointRange<Double>>,
    measurer: TextMeasurer,
    style: TextStyle,
    grid: Color,
    axisText: Color,
    labelText: Color,
    heatBitmaps: HashMap<Pair<HeatmapTrace, Pair<Boolean, Boolean>>, ImageBitmap>,
    traceKey: (Int) -> String?,
    selectionColor: Color,
) {
    slider.background?.let { drawRect(Color(it), rect.topLeft, rect.size) }
    // Each y axis keeps the plot's range ("match"), over the slider's height.
    val geometries = HashMap<String, PlotGeometry>()
    fun geometryOf(trace: PlotTrace): PlotGeometry = geometries.getOrPut(trace.yAxis) {
        PlotGeometry().apply {
            area = rect
            x = full
            y = ranges[trace.yAxis] ?: ranges.getValue("y")
            xReversed = figure.x.reversed
            yReversed = figure.axis(trace.yAxis).reversed
            xAxis = "x"
            yAxis = trace.yAxis
        }
    }
    drawTraces(figure, hidden, ::geometryOf, measurer, style, labelText, heatBitmaps, emptySet(), traceKey, selectionColor, labels = false)
    val window = ranges.getValue("x")
    val g = geometryOf(figure.traces.firstOrNull() ?: return)
    val a = g.px(window.start).coerceIn(rect.left, rect.right)
    val b = g.px(window.endInclusive).coerceIn(rect.left, rect.right)
    val shade = axisText.copy(alpha = 0.22f)
    drawRect(shade, rect.topLeft, Size(min(a, b) - rect.left, rect.height))
    drawRect(shade, Offset(max(a, b), rect.top), Size(rect.right - max(a, b), rect.height))
    drawRect(grid, rect.topLeft, rect.size, style = Stroke(1.dp.toPx()))
    if (slider.borderWidth > 0f) {
        drawRect(Color(slider.border ?: 0xFF444444.toInt()), rect.topLeft, rect.size, style = Stroke(slider.borderWidth.dp.toPx()))
    }
    val handle = Size(4.dp.toPx(), rect.height / 2f)
    for (edge in listOf(a, b)) {
        drawRoundRect(axisText, Offset(edge - handle.width / 2f, rect.center.y - handle.height / 2f), handle, CornerRadius(2.dp.toPx()))
    }
}

/** Every visible trace, each on [geometryOf]'s axes and clipped to them; [labels] off leaves out text labels. */
private fun DrawScope.drawTraces(
    figure: PlotFigure,
    hidden: Set<Int>,
    geometryOf: (PlotTrace) -> PlotGeometry,
    measurer: TextMeasurer,
    style: TextStyle,
    labelText: Color,
    heatBitmaps: HashMap<Pair<HeatmapTrace, Pair<Boolean, Boolean>>, ImageBitmap>,
    selectedPoints: Set<PlotPointIdentity>,
    traceKey: (Int) -> String?,
    selectionColor: Color,
    labels: Boolean,
) {
    // tonexty fills to the trace before on the same axes.
    val previous = HashMap<Pair<String, String>, LineTrace>()
    figure.traces.forEachIndexed { index, trace ->
        if (index in hidden) {
            if (trace is LineTrace) previous[trace.xAxis to trace.yAxis] = trace
            return@forEachIndexed
        }
        val geometry = geometryOf(trace)
        val xAxis = figure.axis(trace.xAxis)
        val yAxis = figure.axis(trace.yAxis)
        clipRect(geometry.area.left, geometry.area.top, geometry.area.right, geometry.area.bottom) {
            when (trace) {
                is HeatmapTrace -> {
                    drawHeatmap(trace, geometry, heatBitmaps)
                    if (labels) drawHeatmapLabels(trace, geometry, measurer, style, figure.textPolicy, xAxis, yAxis, labelText)
                }
                is BarTrace -> {
                    for (i in trace.start.indices) {
                        if (trace.low[i].isNaN()) continue
                        val color = Color(trace.pointColors?.getOrNull(i) ?: trace.color)
                        val rect = if (trace.horizontal) {
                            Rect(geometry.px(trace.low[i]), geometry.py(trace.end[i]), geometry.px(trace.high[i]), geometry.py(trace.start[i]))
                        } else {
                            Rect(geometry.px(trace.start[i]), geometry.py(trace.high[i]), geometry.px(trace.end[i]), geometry.py(trace.low[i]))
                        }
                        val normalized = Rect(min(rect.left, rect.right), min(rect.top, rect.bottom), max(rect.left, rect.right), max(rect.top, rect.bottom))
                        drawRect(color, Offset(normalized.left, normalized.top), Size(normalized.width, normalized.height))
                    }
                    if (labels) drawBarLabels(trace, geometry, measurer, style, figure.textPolicy, xAxis, yAxis, labelText)
                }
                is BoxTrace -> drawBoxes(trace, geometry)
                is LineTrace -> {
                    val key = traceKey(trace.sourceIndex)
                    val selectedIndices = key?.let { traceId ->
                        selectedPoints.asSequence().filter { it.traceKey == traceId }.map { it.pointIndex }.toSet()
                    }.orEmpty()
                    drawLineTrace(
                        trace, previous[trace.xAxis to trace.yAxis], geometry, measurer, style, figure.textPolicy, xAxis, yAxis, labelText,
                        selectedIndices.takeIf { selectedPoints.isNotEmpty() }, selectedPoints.isNotEmpty(), selectionColor, labels,
                    )
                    previous[trace.xAxis to trace.yAxis] = trace
                }
                is PieTrace -> Unit
            }
        }
    }
}

private fun refX(ref: PlotRef, value: Double, g: PlotGeometry, paper: Rect): Float = when (ref.kind) {
    PlotRefKind.Data -> g.px(value)
    PlotRefKind.Domain -> g.area.left + (value * g.area.width).toFloat()
    PlotRefKind.Paper -> paper.left + (value * paper.width).toFloat()
}

private fun refY(ref: PlotRef, value: Double, g: PlotGeometry, paper: Rect): Float = when (ref.kind) {
    PlotRefKind.Data -> g.py(value)
    PlotRefKind.Domain -> g.area.bottom - (value * g.area.height).toFloat()
    PlotRefKind.Paper -> paper.bottom - (value * paper.height).toFloat()
}

/** Plotly's dash patterns, which scale with the line width (at least 3 px). */
internal fun plotDashIntervals(dash: String, width: Float): FloatArray? {
    val unit = max(width, 3f)
    return when (dash) {
        "dot" -> floatArrayOf(unit, unit)
        "dash" -> floatArrayOf(3 * unit, 3 * unit)
        "longdash" -> floatArrayOf(5 * unit, 5 * unit)
        "dashdot" -> floatArrayOf(3 * unit, unit, unit, unit)
        "longdashdot" -> floatArrayOf(5 * unit, 2 * unit, unit, 2 * unit)
        else -> null
    }
}

/** The axes a shape or annotation is placed on: a paper reference takes the main axis in that direction. */
private fun PlotPanels.forRefs(x: PlotRef, y: PlotRef): PlotGeometry =
    pair(if (x.kind == PlotRefKind.Paper) "x" else x.axis, if (y.kind == PlotRefKind.Paper) "y" else y.axis)

private fun DrawScope.drawShapes(shapes: List<PlotShape>, below: Boolean, panels: PlotPanels, paper: Rect, defaultLine: Color) {
    for (shape in shapes) {
        if (shape.below != below) continue
        val g = panels.forRefs(shape.xRef, shape.yRef)
        val x0 = refX(shape.xRef, shape.x0, g, paper)
        val x1 = refX(shape.xRef, shape.x1, g, paper)
        val y0 = refY(shape.yRef, shape.y0, g, paper)
        val y1 = refY(shape.yRef, shape.y1, g, paper)
        if (!x0.isFinite() || !x1.isFinite() || !y0.isFinite() || !y1.isFinite()) continue
        val strokeWidth = shape.lineWidth.dp.toPx()
        val line = (shape.lineColor?.let(::Color) ?: defaultLine).let { it.copy(alpha = it.alpha * shape.opacity) }
        val effect = plotDashIntervals(shape.dash, strokeWidth)?.let { PathEffect.dashPathEffect(it) }
        val draw: DrawScope.() -> Unit = {
            val bounds = Rect(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
            when (shape.type) {
                PlotShapeType.Line -> if (strokeWidth > 0f) {
                    drawLine(line, Offset(x0, y0), Offset(x1, y1), strokeWidth, pathEffect = effect)
                }
                PlotShapeType.Rect, PlotShapeType.Circle -> {
                    shape.fillColor?.let { fill ->
                        val color = Color(fill).let { it.copy(alpha = it.alpha * shape.opacity) }
                        if (shape.type == PlotShapeType.Rect) drawRect(color, bounds.topLeft, bounds.size)
                        else drawOval(color, bounds.topLeft, bounds.size)
                    }
                    if (strokeWidth > 0f) {
                        val stroke = Stroke(strokeWidth, pathEffect = effect)
                        if (shape.type == PlotShapeType.Rect) drawRect(line, bounds.topLeft, bounds.size, style = stroke)
                        else drawOval(line, bounds.topLeft, bounds.size, style = stroke)
                    }
                }
            }
        }
        // Shapes on an axis are clipped to the plot, as plotly.js clips them; paper shapes may reach the margins.
        if (shape.xRef.kind == PlotRefKind.Data || shape.yRef.kind == PlotRefKind.Data) {
            clipRect(g.area.left, g.area.top, g.area.right, g.area.bottom) { draw() }
        } else {
            draw()
        }
    }
}

/**
 * Where an annotation's text box of [size] sits around [at] (its arrow's tail, or its point without an arrow). As
 * plotly.js does, `auto` anchors centre the box, except that a paper or domain annotation without an arrow takes the
 * side nearest its position.
 */
internal fun annotationBox(annotation: PlotAnnotation, at: Offset, size: Size): Rect {
    fun auto(fraction: Double, relative: Boolean): Float = when {
        annotation.showArrow || !relative -> 0.5f
        fraction <= 1.0 / 3 -> 0f
        fraction >= 2.0 / 3 -> 1f
        else -> 0.5f
    }
    val fx = when (annotation.xAnchor) {
        "left" -> 0f
        "right" -> 1f
        "center" -> 0.5f
        else -> auto(annotation.x, annotation.xRef.kind != PlotRefKind.Data)
    }
    val fy = when (annotation.yAnchor) {
        "top" -> 0f
        "bottom" -> 1f
        "middle" -> 0.5f
        else -> 1f - auto(annotation.y, annotation.yRef.kind != PlotRefKind.Data)
    }
    val left = at.x - fx * size.width
    val top = at.y - fy * size.height
    return Rect(left, top, left + size.width, top + size.height)
}

/** Where a line from [box]'s centre toward [target] leaves the box. */
internal fun boxEdgeToward(box: Rect, target: Offset): Offset {
    val centre = box.center
    val dx = target.x - centre.x
    val dy = target.y - centre.y
    if (box.width <= 0f && box.height <= 0f || dx == 0f && dy == 0f || box.contains(target)) return centre
    val tx = if (dx != 0f) box.width / 2f / abs(dx) else Float.POSITIVE_INFINITY
    val ty = if (dy != 0f) box.height / 2f / abs(dy) else Float.POSITIVE_INFINITY
    val t = min(min(tx, ty), 1f)
    return Offset(centre.x + dx * t, centre.y + dy * t)
}

private fun DrawScope.drawAnnotations(
    annotations: List<PlotAnnotation>,
    panels: PlotPanels,
    paper: Rect,
    measurer: TextMeasurer,
    style: TextStyle,
    defaultColor: Color,
) {
    for (annotation in annotations) {
        val g = panels.forRefs(annotation.xRef, annotation.yRef)
        val shiftX = annotation.xShift.dp.toPx()
        val shiftY = -annotation.yShift.dp.toPx()
        val pointX = refX(annotation.xRef, annotation.x, g, paper)
        val pointY = refY(annotation.yRef, annotation.y, g, paper)
        if (!pointX.isFinite() || !pointY.isFinite()) continue
        // plotly.js hides an annotation whose data position has scrolled out of the plot.
        val onAxis = annotation.xRef.kind == PlotRefKind.Data || annotation.yRef.kind == PlotRefKind.Data
        if (onAxis && !g.area.inflate(1f).contains(Offset(pointX, pointY))) continue
        val head = Offset(pointX + shiftX, pointY + shiftY)
        val tail = when {
            !annotation.showArrow -> head
            annotation.tailInData -> Offset(
                refX(annotation.xRef, annotation.ax, g, paper) + shiftX,
                refY(annotation.yRef, annotation.ay, g, paper) + shiftY,
            )
            else -> Offset(head.x + annotation.ax.toFloat().dp.toPx(), head.y + annotation.ay.toFloat().dp.toPx())
        }
        fun faded(color: Color) = color.copy(alpha = color.alpha * annotation.opacity)
        val layout = annotationLayout(annotation, measurer, style, defaultColor)
        val box = annotationBox(annotation, tail, layout?.let { annotationSize(annotation, it) } ?: Size.Zero)
        if (annotation.showArrow) {
            val arrow = faded(annotation.arrowColor?.let(::Color) ?: defaultColor)
            val width = annotation.arrowWidth.dp.toPx()
            val start = boxEdgeToward(box, head)
            drawLine(arrow, start, head, width)
            val length = hypot(head.x - start.x, head.y - start.y)
            if (annotation.arrowHead && length > 0f) {
                val ux = (head.x - start.x) / length
                val uy = (head.y - start.y) / length
                val size = max(6.dp.toPx(), 3 * width)
                val base = Offset(head.x - ux * size, head.y - uy * size)
                drawPath(
                    Path().apply {
                        moveTo(head.x, head.y)
                        lineTo(base.x - uy * size / 2, base.y + ux * size / 2)
                        lineTo(base.x + uy * size / 2, base.y - ux * size / 2)
                        close()
                    },
                    arrow,
                )
            }
        }
        if (layout == null) continue
        annotation.backgroundColor?.let { drawRect(faded(Color(it)), box.topLeft, box.size) }
        annotation.borderColor?.takeIf { annotation.borderWidth > 0f }?.let {
            drawRect(faded(Color(it)), box.topLeft, box.size, style = Stroke(annotation.borderWidth.dp.toPx()))
        }
        val centre = box.center
        rotate(annotation.angle, centre) {
            drawText(layout, topLeft = Offset(centre.x - layout.size.width / 2f, centre.y - layout.size.height / 2f))
        }
    }
}

private fun annotationLayout(annotation: PlotAnnotation, measurer: TextMeasurer, style: TextStyle, defaultColor: Color): TextLayoutResult? =
    annotation.text.takeIf(String::isNotEmpty)?.let { text ->
        val color = annotation.fontColor?.let(::Color) ?: defaultColor
        measurer.measure(
            text,
            style.copy(
                fontSize = (annotation.fontSize ?: 12f).sp,
                color = color.copy(alpha = color.alpha * annotation.opacity),
                textAlign = when (annotation.align) {
                    "left" -> TextAlign.Left
                    "right" -> TextAlign.Right
                    else -> TextAlign.Center
                },
            ),
        )
    }

/** The annotation's box with its padding and border, turned with its text: Plotly anchors the turned box. */
private fun Density.annotationSize(annotation: PlotAnnotation, layout: TextLayoutResult): Size {
    val pad = (annotation.borderPad + annotation.borderWidth).dp.toPx()
    val width = layout.size.width + 2 * pad
    val height = layout.size.height + 2 * pad
    return if (abs(annotation.angle / 90f).roundToInt() % 2 == 1) Size(height, width) else Size(width, height)
}

private fun textStyle(config: PlotTextConfig, policy: PlotTextPolicy, base: TextStyle, color: Color): TextStyle =
    base.copy(
        fontSize = max(config.fontSize ?: base.fontSize.value, policy.minSize).sp,
        color = config.color?.let(::Color) ?: color,
    )

private fun textLabel(
    config: PlotTextConfig,
    index: Int,
    fields: Map<String, PlotHoverValue>,
    customData: List<String?>,
): String? {
    val template = config.templateAt(index)
    val value = if (template != null) formatPlotlyTextTemplate(template, fields, customData) else config.valueAt(index)
    val plain = value?.let(::plainPlotText) ?: return null
    val shortened = if (plain.length > 160) plain.take(157) + "..." else plain
    return shortened.takeIf(String::isNotBlank)
}

private fun plotValue(value: Double, axis: PlotAxis): PlotHoverValue =
    PlotHoverValue(axis.label(value), value, axis.type)

private fun labelFields(
    name: String,
    x: Double,
    y: Double,
    xAxis: PlotAxis,
    yAxis: PlotAxis,
    text: String?,
): Map<String, PlotHoverValue> = buildMap {
    put("x", plotValue(x, xAxis))
    put("y", plotValue(y, yAxis))
    put("name", PlotHoverValue(name))
    put("fullData.name", PlotHoverValue(name))
    text?.let { put("text", PlotHoverValue(it)) }
}

private fun contrastingText(color: Color): Color {
    fun linear(channel: Float): Float =
        if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)
    val luminance = 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
    return if (luminance > 0.179f) Color.Black else Color.White
}

private fun DrawScope.drawLabel(
    layout: androidx.compose.ui.text.TextLayoutResult,
    centre: Offset,
    maxWidth: Float,
    maxHeight: Float,
    policy: PlotTextPolicy,
): Boolean {
    val fits = layout.size.width <= maxWidth && layout.size.height <= maxHeight
    if (!fits && policy.mode == "hide") return false
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
    return true
}

private fun DrawScope.inside(rect: Rect, size: androidx.compose.ui.unit.IntSize, centre: Offset): Boolean =
    centre.x - size.width / 2f >= rect.left && centre.x + size.width / 2f <= rect.right &&
        centre.y - size.height / 2f >= rect.top && centre.y + size.height / 2f <= rect.bottom

private fun DrawScope.drawBarLabels(
    trace: BarTrace,
    g: PlotGeometry,
    measurer: TextMeasurer,
    baseStyle: TextStyle,
    policy: PlotTextPolicy,
    xAxis: PlotAxis,
    yAxis: PlotAxis,
    labelColor: Color,
) {
    val config = trace.text
    if (!config.enabled || config.position == "none") return
    val stride = ((trace.start.size + 599) / 600).coerceAtLeast(1)
    val gap = 4.dp.toPx()
    for (i in trace.start.indices step stride) {
        if (trace.low[i].isNaN()) continue
        val rawRect = if (trace.horizontal) {
            Rect(g.px(trace.low[i]), g.py(trace.end[i]), g.px(trace.high[i]), g.py(trace.start[i]))
        } else {
            Rect(g.px(trace.start[i]), g.py(trace.high[i]), g.px(trace.end[i]), g.py(trace.low[i]))
        }
        val rect = Rect(min(rawRect.left, rawRect.right), min(rawRect.top, rawRect.bottom), max(rawRect.left, rawRect.right), max(rawRect.top, rawRect.bottom))
        val x = if (trace.horizontal) trace.values[i] else trace.positions[i]
        val y = if (trace.horizontal) trace.positions[i] else trace.values[i]
        val value = trace.text.valueAt(i)
        val fields = labelFields(trace.name, x, y, xAxis, yAxis, value)
        val label = textLabel(config, i, fields, trace.hover.customDataAt(i)) ?: continue
        val barColor = Color(trace.pointColors?.getOrNull(i) ?: trace.color)
        val textStyle = textStyle(config, policy, baseStyle, labelColor)
        val measured = measurer.measure(label, textStyle)
        val insideStyle = if (config.color == null) textStyle.copy(color = contrastingText(barColor)) else textStyle
        val insideLabel = if (config.color == null) measurer.measure(label, insideStyle) else measured
        val insideFits = insideLabel.size.width + gap * 2 <= rect.width && insideLabel.size.height + gap * 2 <= rect.height
        val centre = rect.center

        val valueEnd: Float
        val direction: Float
        if (trace.horizontal) {
            val low = g.px(trace.low[i])
            val high = g.px(trace.high[i])
            val positive = trace.values[i] >= 0
            valueEnd = if (positive) high else low
            val delta = if (positive) high - low else low - high
            direction = if (delta < 0) -1f else 1f
        } else {
            val low = g.py(trace.low[i])
            val high = g.py(trace.high[i])
            val positive = trace.values[i] >= 0
            valueEnd = if (positive) high else low
            val delta = if (positive) high - low else low - high
            direction = if (delta < 0) -1f else 1f
        }
        val outsideCentre = if (trace.horizontal) {
            Offset(valueEnd + direction * (measured.size.width / 2f + gap), centre.y)
        } else {
            Offset(centre.x, valueEnd + direction * (measured.size.height / 2f + gap))
        }
        val outsideFits = inside(g.area, measured.size, outsideCentre)
        when (config.position) {
            "inside" -> drawLabel(insideLabel, centre, rect.width - gap * 2, rect.height - gap * 2, policy)
            "outside" -> if (outsideFits || policy.mode == "show") {
                drawLabel(measured, outsideCentre, g.area.width, g.area.height, policy)
            }
            else -> when {
                insideFits -> drawLabel(insideLabel, centre, rect.width - gap * 2, rect.height - gap * 2, policy)
                outsideFits -> drawLabel(measured, outsideCentre, g.area.width, g.area.height, policy)
                policy.mode == "show" -> drawLabel(measured, outsideCentre, g.area.width, g.area.height, policy)
            }
        }
    }
}

private fun DrawScope.drawHeatmapLabels(
    trace: HeatmapTrace,
    g: PlotGeometry,
    measurer: TextMeasurer,
    baseStyle: TextStyle,
    policy: PlotTextPolicy,
    xAxis: PlotAxis,
    yAxis: PlotAxis,
    labelColor: Color,
) {
    val config = trace.text
    if (!config.enabled) return
    val rows = trace.z.size
    val columns = trace.z.firstOrNull()?.size ?: return
    val sampling = kotlin.math.ceil(kotlin.math.sqrt(rows.toDouble() * columns / 1200.0)).toInt().coerceAtLeast(1)
    val span = trace.zMax - trace.zMin
    for (r in 0 until rows step sampling) for (c in 0 until columns step sampling) {
        val z = trace.z[r][c]
        if (!z.isFinite()) continue
        val x = (trace.xEdges[c] + trace.xEdges[c + 1]) / 2
        val y = (trace.yEdges[r] + trace.yEdges[r + 1]) / 2
        val index = r * columns + c
        val rawText = config.valueAt(index)
        val fields = buildMap {
            put("x", plotValue(x, xAxis))
            put("y", plotValue(y, yAxis))
            put("z", PlotHoverValue(formatNumber(z, 0.0), z, PlotAxisType.Linear))
            put("name", PlotHoverValue(trace.name))
            put("fullData.name", PlotHoverValue(trace.name))
            rawText?.let { put("text", PlotHoverValue(it)) }
        }
        val label = textLabel(config, index, fields, trace.hover.customDataAt(index)) ?: continue
        val a = Offset(g.px(trace.xEdges[c]), g.py(trace.yEdges[r]))
        val b = Offset(g.px(trace.xEdges[c + 1]), g.py(trace.yEdges[r + 1]))
        val cell = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
        val colour = Color(trace.scale.at(if (span == 0.0) 0.5 else (z - trace.zMin) / span))
        val foreground = config.color?.let(::Color) ?: contrastingText(colour)
        val layout = measurer.measure(label, textStyle(config, policy, baseStyle, foreground))
        drawLabel(layout, cell.center, cell.width - 4.dp.toPx(), cell.height - 2.dp.toPx(), policy)
    }
}

private fun DrawScope.drawLineTrace(
    trace: LineTrace,
    previous: LineTrace?,
    g: PlotGeometry,
    measurer: TextMeasurer,
    baseStyle: TextStyle,
    policy: PlotTextPolicy,
    xAxis: PlotAxis,
    yAxis: PlotAxis,
    labelColor: Color,
    selectedIndices: Set<Int>?,
    dimUnselected: Boolean,
    selectionColor: Color,
    labels: Boolean = true,
) {
    val n = trace.xs.size
    val color = Color(trace.color)
    if (trace.fill != PlotFill.None) {
        val path = Path()
        var started = false
        for (i in 0 until n) {
            if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) continue
            if (!started) path.moveTo(g.px(trace.xs[i]), g.py(trace.ys[i])) else path.lineTo(g.px(trace.xs[i]), g.py(trace.ys[i]))
            started = true
        }
        if (started) {
            val below = if (trace.fill == PlotFill.ToNextY) previous else null
            if (below != null) {
                for (i in below.xs.indices.reversed()) if (!below.ys[i].isNaN()) path.lineTo(g.px(below.xs[i]), g.py(below.ys[i]))
            } else {
                val lastX = trace.xs.indices.last { !trace.ys[it].isNaN() }
                val firstX = trace.xs.indices.first { !trace.ys[it].isNaN() }
                path.lineTo(g.px(trace.xs[lastX]), g.py(0.0))
                path.lineTo(g.px(trace.xs[firstX]), g.py(0.0))
            }
            path.close()
            drawPath(path, Color(trace.fillColor))
        }
    }
    if (trace.lines && n > 1) {
        val path = linePath(trace, g)
        val effect = if (trace.dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())) else null
        drawPath(path, color, style = Stroke(width = trace.lineWidth.dp.toPx() * 0.75f, pathEffect = effect, cap = StrokeCap.Round))
    }
    if (trace.errorX != null || trace.errorY != null) drawErrorBars(trace, g, xAxis, yAxis)
    if (trace.markers) {
        val colors = trace.pointColors
        val symbols = trace.markerSymbols
        val simpleMarkers = colors == null && symbols?.any { it != PlotMarkerSymbol.Circle } != true &&
            trace.markerOpacities == null && trace.markerSizes == null && !dimUnselected
        if (simpleMarkers) {
            val diameter = trace.markerSize.dp.toPx() * 0.75f
            val radius = diameter / 2
            val points = ArrayList<Offset>(min(n, 20_000))
            for (i in 0 until n) {
                if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) continue
                val p = Offset(g.px(trace.xs[i]), g.py(trace.ys[i]))
                if (p.x in g.area.left - radius..g.area.right + radius && p.y in g.area.top - radius..g.area.bottom + radius) points += p
            }
            drawPoints(points, PointMode.Points, color, strokeWidth = diameter, cap = StrokeCap.Round)
        } else {
            for (i in 0 until n) {
                if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) continue
                val p = Offset(g.px(trace.xs[i]), g.py(trace.ys[i]))
                val diameter = (trace.markerSizes?.getOrNull(i) ?: trace.markerSize).dp.toPx() * 0.75f
                val radius = diameter / 2f
                if (p.x !in g.area.left - radius..g.area.right + radius || p.y !in g.area.top - radius..g.area.bottom + radius) continue
                val pointColor = Color(colors?.getOrNull(i) ?: trace.color).let { markerColor ->
                    val opacity = (trace.markerOpacities?.getOrNull(i) ?: 1f) * if (dimUnselected && i !in selectedIndices.orEmpty()) 0.22f else 1f
                    markerColor.copy(alpha = markerColor.alpha * opacity)
                }
                drawMarker(symbols?.getOrNull(i) ?: symbols?.firstOrNull() ?: PlotMarkerSymbol.Circle, p, radius, pointColor)
                if (selectedIndices?.contains(i) == true) {
                    drawCircle(selectionColor, radius + 2.dp.toPx(), p, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
    val config = trace.text
    if (!config.enabled || !labels) return
    val stride = ((n + 399) / 400).coerceAtLeast(1)
    val labelRadius = if (trace.markers) trace.markerSize.dp.toPx() * 0.375f else 0f
    val gap = 3.dp.toPx()
    for (i in 0 until n step stride) {
        val x = trace.xs[i]
        val y = trace.ys[i]
        if (!x.isFinite() || !y.isFinite()) continue
        val point = Offset(g.px(x), g.py(y))
        if (!g.area.contains(point)) continue
        val rawText = config.valueAt(i)
        val fields = labelFields(trace.name, x, y, xAxis, yAxis, rawText)
        val label = textLabel(config, i, fields, trace.hover.customDataAt(i)) ?: continue
        val markerColor = Color(trace.pointColors?.getOrNull(i) ?: trace.color)
        val position = config.position.split(' ')
        val vertical = position.firstOrNull() ?: "top"
        val horizontal = position.getOrNull(1) ?: "center"
        val textStyle = textStyle(
            config,
            policy,
            baseStyle,
            if (horizontal == "center" && vertical == "middle" && config.color == null) contrastingText(markerColor) else labelColor,
        )
        val layout = measurer.measure(label, textStyle)
        val dx = when (horizontal) {
            "left" -> -(labelRadius + gap + layout.size.width / 2f)
            "right" -> labelRadius + gap + layout.size.width / 2f
            else -> 0f
        }
        val dy = when (vertical) {
            "top" -> -(labelRadius + gap + layout.size.height / 2f)
            "bottom" -> labelRadius + gap + layout.size.height / 2f
            else -> 0f
        }
        val labelCentre = point + Offset(dx, dy)
        if (inside(g.area, layout.size, labelCentre) || policy.mode == "show") {
            drawLabel(layout, labelCentre, g.area.width, g.area.height, policy)
        }
    }
}

private fun DrawScope.drawMarker(symbol: PlotMarkerSymbol, centre: Offset, radius: Float, color: Color) {
    when (symbol) {
        PlotMarkerSymbol.Circle -> drawCircle(color, radius, centre)
        PlotMarkerSymbol.Square -> drawRect(color, Offset(centre.x - radius, centre.y - radius), Size(radius * 2, radius * 2))
        PlotMarkerSymbol.Diamond,
        PlotMarkerSymbol.TriangleUp,
        PlotMarkerSymbol.TriangleDown,
        -> {
            val path = Path()
            val points = when (symbol) {
                PlotMarkerSymbol.Diamond -> listOf(
                    Offset(centre.x, centre.y - radius), Offset(centre.x + radius, centre.y),
                    Offset(centre.x, centre.y + radius), Offset(centre.x - radius, centre.y),
                )
                PlotMarkerSymbol.TriangleUp -> listOf(
                    Offset(centre.x, centre.y - radius), Offset(centre.x + radius, centre.y + radius),
                    Offset(centre.x - radius, centre.y + radius),
                )
                else -> listOf(
                    Offset(centre.x, centre.y + radius), Offset(centre.x + radius, centre.y - radius),
                    Offset(centre.x - radius, centre.y - radius),
                )
            }
            path.moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { path.lineTo(it.x, it.y) }
            path.close()
            drawPath(path, color)
        }
        PlotMarkerSymbol.Cross -> {
            val width = max(1.5f, radius * 0.45f)
            drawLine(color, Offset(centre.x - radius, centre.y), Offset(centre.x + radius, centre.y), width, cap = StrokeCap.Round)
            drawLine(color, Offset(centre.x, centre.y - radius), Offset(centre.x, centre.y + radius), width, cap = StrokeCap.Round)
        }
        PlotMarkerSymbol.X -> {
            val extent = radius * 0.75f
            val width = max(1.5f, radius * 0.45f)
            drawLine(color, Offset(centre.x - extent, centre.y - extent), Offset(centre.x + extent, centre.y + extent), width, cap = StrokeCap.Round)
            drawLine(color, Offset(centre.x - extent, centre.y + extent), Offset(centre.x + extent, centre.y - extent), width, cap = StrokeCap.Round)
        }
    }
}

private fun errorEndpoint(centre: Double, error: Double, axis: PlotAxis, positive: Boolean): Double {
    val sign = if (positive) 1 else -1
    return if (axis.type == PlotAxisType.Log) {
        val raw = 10.0.pow(centre) + sign * error
        if (raw > 0) log10(raw) else Double.NaN
    } else centre + sign * error
}

private fun DrawScope.drawErrorBars(trace: LineTrace, g: PlotGeometry, xAxis: PlotAxis, yAxis: PlotAxis) {
    fun barColor(index: Int, config: PlotErrorBars): Color =
        Color(config.color ?: trace.pointColors?.getOrNull(index) ?: trace.color)

    fun drawX(index: Int, config: PlotErrorBars) {
        val x = trace.xs[index]
        val y = trace.ys[index]
        if (!x.isFinite() || !y.isFinite()) return
        val left = errorEndpoint(x, config.negative[index], xAxis, positive = false)
        val right = errorEndpoint(x, config.positive[index], xAxis, positive = true)
        if (!left.isFinite() || !right.isFinite()) return
        val centreY = g.py(y)
        val x1 = g.px(left)
        val x2 = g.px(right)
        val colour = barColor(index, config)
        val stroke = config.thickness.dp.toPx()
        val cap = config.capWidth.dp.toPx() / 2f
        drawLine(colour, Offset(x1, centreY), Offset(x2, centreY), stroke)
        drawLine(colour, Offset(x1, centreY - cap), Offset(x1, centreY + cap), stroke)
        drawLine(colour, Offset(x2, centreY - cap), Offset(x2, centreY + cap), stroke)
    }

    fun drawY(index: Int, config: PlotErrorBars) {
        val x = trace.xs[index]
        val y = trace.ys[index]
        if (!x.isFinite() || !y.isFinite()) return
        val low = errorEndpoint(y, config.negative[index], yAxis, positive = false)
        val high = errorEndpoint(y, config.positive[index], yAxis, positive = true)
        if (!low.isFinite() || !high.isFinite()) return
        val centreX = g.px(x)
        val y1 = g.py(low)
        val y2 = g.py(high)
        val colour = barColor(index, config)
        val stroke = config.thickness.dp.toPx()
        val cap = config.capWidth.dp.toPx() / 2f
        drawLine(colour, Offset(centreX, y1), Offset(centreX, y2), stroke)
        drawLine(colour, Offset(centreX - cap, y1), Offset(centreX + cap, y1), stroke)
        drawLine(colour, Offset(centreX - cap, y2), Offset(centreX + cap, y2), stroke)
    }

    trace.xs.indices.forEach { index ->
        trace.errorX?.let { drawX(index, it) }
        trace.errorY?.let { drawY(index, it) }
    }
}

/**
 * The line through [trace]'s points; a sorted line with more points than pixels keeps each pixel column's first,
 * lowest, highest and last point, which draws the same.
 */
private fun linePath(trace: LineTrace, g: PlotGeometry): Path {
    val path = Path()
    val n = trace.xs.size
    var pen = false
    fun to(x: Float, y: Float) {
        if (pen) path.lineTo(x, y) else path.moveTo(x, y)
        pen = true
    }
    if (!trace.sortedX || n < g.area.width * 4) {
        for (i in 0 until n) {
            if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) {
                pen = false
                continue
            }
            to(g.px(trace.xs[i]), g.py(trace.ys[i]))
        }
        return path
    }
    var column = Int.MIN_VALUE
    var firstY = 0f
    var lowY = 0f
    var highY = 0f
    var lastY = 0f
    var columnX = 0f
    fun flush() {
        if (column == Int.MIN_VALUE) return
        to(columnX, firstY)
        to(columnX, lowY)
        to(columnX, highY)
        to(columnX, lastY)
    }
    // Only the visible stretch, plus one point either side to carry the line to the edge.
    val from = (lowerBound(trace.xs, g.x.start) - 1).coerceAtLeast(0)
    val to = (lowerBound(trace.xs, g.x.endInclusive) + 1).coerceAtMost(n)
    for (i in from until to) {
        if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) {
            flush()
            column = Int.MIN_VALUE
            pen = false
            continue
        }
        val x = g.px(trace.xs[i])
        val y = g.py(trace.ys[i])
        val c = x.toInt()
        if (c != column) {
            flush()
            column = c
            columnX = x
            firstY = y
            lowY = y
            highY = y
        } else {
            lowY = max(lowY, y)
            highY = min(highY, y)
        }
        lastY = y
    }
    flush()
    return path
}

private fun lowerBound(sorted: DoubleArray, value: Double): Int {
    var lo = 0
    var hi = sorted.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (sorted[mid] < value || sorted[mid].isNaN()) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun DrawScope.drawBoxes(trace: BoxTrace, g: PlotGeometry) {
    val color = Color(trace.color)
    val stroke = 1.5.dp.toPx()
    for (box in trace.boxes) {
        val centre = box.position + trace.offset
        val l = g.px(centre - trace.halfWidth)
        val r = g.px(centre + trace.halfWidth)
        val mid = g.px(centre)
        val top = g.py(box.q3)
        val bottom = g.py(box.q1)
        drawRect(color.copy(alpha = 0.35f), Offset(min(l, r), min(top, bottom)), Size(abs(r - l), abs(bottom - top)))
        drawRect(color, Offset(min(l, r), min(top, bottom)), Size(abs(r - l), abs(bottom - top)), style = Stroke(stroke))
        drawLine(color, Offset(l, g.py(box.median)), Offset(r, g.py(box.median)), stroke * 1.4f)
        val capL = g.px(centre - trace.halfWidth / 2)
        val capR = g.px(centre + trace.halfWidth / 2)
        drawLine(color, Offset(mid, top), Offset(mid, g.py(box.max)), stroke)
        drawLine(color, Offset(mid, bottom), Offset(mid, g.py(box.min)), stroke)
        drawLine(color, Offset(capL, g.py(box.max)), Offset(capR, g.py(box.max)), stroke)
        drawLine(color, Offset(capL, g.py(box.min)), Offset(capR, g.py(box.min)), stroke)
        for (outlier in box.outliers) drawCircle(color, 3.dp.toPx(), Offset(mid, g.py(outlier)), style = Stroke(stroke))
    }
}

private fun DrawScope.drawHeatmap(trace: HeatmapTrace, g: PlotGeometry, cache: HashMap<Pair<HeatmapTrace, Pair<Boolean, Boolean>>, ImageBitmap>) {
    val x0 = g.px(trace.xEdges.first())
    val x1 = g.px(trace.xEdges.last())
    val y0 = g.py(trace.yEdges.first())
    val y1 = g.py(trace.yEdges.last())
    val uniform = uniform(trace.xEdges) && uniform(trace.yEdges)
    if (!uniform) {
        val span = trace.zMax - trace.zMin
        for (r in trace.z.indices) for (c in trace.z[r].indices) {
            val v = trace.z[r][c]
            if (v.isNaN()) continue
            val a = Offset(g.px(trace.xEdges[c]), g.py(trace.yEdges[r]))
            val b = Offset(g.px(trace.xEdges[c + 1]), g.py(trace.yEdges[r + 1]))
            drawRect(Color(trace.scale.at(if (span == 0.0) 0.5 else (v - trace.zMin) / span)), Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(b.x - a.x) + 0.5f, abs(b.y - a.y) + 0.5f))
        }
        return
    }
    // One pixel per cell, scaled up unfiltered: a 1000 x 1000 image is one draw.
    val flipX = x0 > x1
    val flipY = y0 < y1
    // Keyed by trace too: heatmaps sharing a color axis each have their own image.
    val image = cache.getOrPut(trace to (flipX to flipY)) {
        val rows = trace.z.size
        val columns = trace.z.firstOrNull()?.size ?: 0
        val span = trace.zMax - trace.zMin
        val pixels = IntArray(rows * columns) { p ->
            val row = p / columns
            val column = p % columns
            val v = trace.z[if (flipY) rows - 1 - row else row][if (flipX) columns - 1 - column else column]
            if (v.isNaN()) 0 else trace.scale.at(if (span == 0.0) 0.5 else (v - trace.zMin) / span)
        }
        Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    drawImage(
        image,
        dstOffset = IntOffset(min(x0, x1).roundToInt(), min(y0, y1).roundToInt()),
        dstSize = IntSize(abs(x1 - x0).roundToInt().coerceAtLeast(1), abs(y1 - y0).roundToInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.None,
    )
}

private fun uniform(edges: DoubleArray): Boolean {
    if (edges.size < 3) return true
    val step = edges[1] - edges[0]
    return (1 until edges.size).all { abs(edges[it] - edges[it - 1] - step) <= abs(step) * 1e-6 }
}

private fun DrawScope.drawColorBar(trace: HeatmapTrace, area: Rect, measurer: TextMeasurer, style: TextStyle) {
    val barLeft = area.right + 12.dp.toPx()
    val barWidth = 12.dp.toPx()
    val steps = 64
    val h = area.height / steps
    for (i in 0 until steps) drawRect(Color(trace.scale.at(1 - (i + 0.5) / steps)), Offset(barLeft, area.top + i * h), Size(barWidth, h + 0.5f))
    val axis = PlotAxis(PlotAxisType.Linear, null, emptyList(), null, false)
    for (tick in plotTicks(axis, trace.zMin, trace.zMax, area.height, 48.dp.toPx())) {
        val y = area.bottom - ((tick.value - trace.zMin) / (trace.zMax - trace.zMin) * area.height).toFloat()
        val text = measurer.measure(tick.label, style)
        drawText(text, topLeft = Offset(barLeft + barWidth + 4.dp.toPx(), y - text.size.height / 2f))
    }
}

/** Plotly's default pie: largest slice first, counter-clockwise from twelve o'clock. */
internal fun pieSlices(pie: PieTrace, hidden: Set<Int>): List<Triple<Int, Float, Float>> {
    val order = pie.values.indices.filter { it !in hidden && pie.values[it] > 0 }.sortedByDescending { pie.values[it] }
    val total = order.sumOf { pie.values[it] }
    if (total <= 0) return emptyList()
    var angle = -90f
    return order.map { i ->
        val sweep = (pie.values[i] / total * 360).toFloat()
        Triple(i, angle - sweep, sweep).also { angle -= sweep }
    }
}

private fun DrawScope.drawPie(
    pie: PieTrace,
    hidden: Set<Int>,
    g: PlotGeometry,
    measurer: TextMeasurer,
    style: TextStyle,
    policy: PlotTextPolicy,
    labelColor: Color,
) {
    val radius = min(size.width, size.height) / 2 - 8.dp.toPx()
    if (radius <= 0) return
    val centre = Offset(size.width / 2, size.height / 2)
    g.area = Rect(centre.x - radius, centre.y - radius, centre.x + radius, centre.y + radius)
    val total = pie.values.indices.filter { it !in hidden && pie.values[it] > 0 }.sumOf { pie.values[it] }
    val ring = radius * (1 - pie.hole)
    var labelsSeen = 0
    for ((i, start, sweep) in pieSlices(pie, hidden)) {
        val r = radius - ring / 2
        val sliceColor = Color(pie.colors[i])
        drawArc(sliceColor, start, sweep, false, Offset(centre.x - r, centre.y - r), Size(r * 2, r * 2), style = Stroke(ring))
        if (labelsSeen++ >= 400) continue
        val fraction = pie.values[i] / total
        val percent = formatNumber(fraction * 100, 0.1) + "%"
        val config = pie.text
        val rawText = config.valueAt(i)
        val fields = buildMap {
            put("label", PlotHoverValue(pie.labels.getOrElse(i) { "" }))
            put("value", PlotHoverValue(formatNumber(pie.values[i], 0.0), pie.values[i], PlotAxisType.Linear))
            put("percent", PlotHoverValue(percent, fraction))
            put("name", PlotHoverValue(pie.name))
            put("fullData.name", PlotHoverValue(pie.name))
            rawText?.let { put("text", PlotHoverValue(it)) }
        }
        val label = if (config.enabled) {
            if (config.templateAt(i) != null) {
                textLabel(config, i, fields, pie.hover.customDataAt(i))
            } else {
                config.info.mapNotNull { item ->
                    when (item) {
                        "label" -> pie.labels.getOrNull(i)
                        "value" -> formatNumber(pie.values[i], 0.0)
                        "percent" -> percent
                        "text" -> rawText
                        else -> null
                    }
                }.joinToString("\n").takeIf(String::isNotBlank)
            }
        } else if (sweep > 14f) percent else null
        if (label.isNullOrBlank() || (config.enabled && config.position == "none")) continue
        val mid = Math.toRadians((start + sweep / 2).toDouble())
        val chord = 2f * radius * kotlin.math.sin(Math.toRadians(min(sweep, 180f).toDouble() / 2)).toFloat()
        val measureStyle = textStyle(config, policy, style, labelColor)
        val initialLayout = measurer.measure(label, measureStyle)
        val insideFits = initialLayout.size.width + 4.dp.toPx() <= chord &&
            initialLayout.size.height + 2.dp.toPx() <= max(ring, 18.dp.toPx())
        val outside = when (config.position) {
            "inside" -> false
            "outside" -> true
            else -> !insideFits
        }
        val foreground = if (config.color != null) Color(config.color) else if (outside) labelColor else contrastingText(sliceColor)
        val finalStyle = textStyle(config, policy, style, foreground)
        val measured = if (finalStyle == measureStyle) initialLayout else measurer.measure(label, finalStyle)
        val insideAt = Offset(centre.x + (r * kotlin.math.cos(mid)).toFloat(), centre.y + (r * kotlin.math.sin(mid)).toFloat())
        val outsideAt = Offset(
            centre.x + ((radius + 2.dp.toPx() + measured.size.height / 2f) * kotlin.math.cos(mid)).toFloat(),
            centre.y + ((radius + 2.dp.toPx() + measured.size.height / 2f) * kotlin.math.sin(mid)).toFloat(),
        )
        val canvas = Rect(0f, 0f, size.width, size.height)
        if (outside) {
            if (inside(canvas, measured.size, outsideAt) || policy.mode == "show") {
                val edge = Offset(
                    centre.x + (radius * kotlin.math.cos(mid)).toFloat(),
                    centre.y + (radius * kotlin.math.sin(mid)).toFloat(),
                )
                drawLine(sliceColor.copy(alpha = 0.7f), edge, outsideAt, 1.dp.toPx())
                drawLabel(measured, outsideAt, canvas.width, canvas.height, policy)
            }
        } else {
            drawLabel(measured, insideAt, chord, max(ring, 18.dp.toPx()), policy)
        }
    }
}

private fun DrawScope.drawTooltip(hover: PlotHover, measurer: TextMeasurer, style: TextStyle, background: Color, border: Color) {
    val text = measurer.measure(hover.lines.joinToString("\n"), style)
    val pad = 6.dp.toPx()
    val w = text.size.width + pad * 2 + 10.dp.toPx()
    val h = text.size.height + pad * 2
    var x = hover.at.x + 10.dp.toPx()
    var y = hover.at.y - h - 6.dp.toPx()
    if (x + w > size.width) x = hover.at.x - w - 10.dp.toPx()
    if (x < 0) x = 0f
    if (y < 0) y = hover.at.y + 10.dp.toPx()
    drawCircle(Color(hover.color), 4.dp.toPx(), hover.at)
    drawRoundRect(background, Offset(x, y), Size(w, h), CornerRadius(4.dp.toPx()))
    drawRoundRect(border, Offset(x, y), Size(w, h), CornerRadius(4.dp.toPx()), style = Stroke(1.dp.toPx()))
    drawRect(Color(hover.color), Offset(x + pad, y + pad), Size(4.dp.toPx(), text.size.height.toFloat()))
    drawText(text, topLeft = Offset(x + pad + 10.dp.toPx(), y + pad))
}

// Hit testing -----------------------------------------------------------------------------------------------------

private fun hoverValue(axis: PlotAxis, coordinate: Double): PlotHoverValue {
    val number = when (axis.type) {
        PlotAxisType.Category -> null
        PlotAxisType.Log -> 10.0.pow(coordinate)
        else -> coordinate
    }
    return PlotHoverValue(axis.label(coordinate), number, axis.type)
}

private fun hoverLines(
    figure: PlotFigure,
    trace: PlotTrace,
    index: Int,
    x: Double?,
    y: Double?,
    z: Double? = null,
    text: String? = null,
    extras: Map<String, PlotHoverValue> = emptyMap(),
    pointIndex: Int = index,
    unifiedMode: PlotHoverMode? = null,
): List<String> {
    val hover = trace.hover
    val fields = mutableMapOf<String, PlotHoverValue>()
    x?.let { fields["x"] = hoverValue(figure.axis(trace.xAxis), it) }
    y?.let { fields["y"] = hoverValue(figure.axis(trace.yAxis), it) }
    z?.let { fields["z"] = PlotHoverValue(formatNumber(it, 0.0), it) }
    (trace as? LineTrace)?.markerSizeValues?.getOrNull(pointIndex)?.let { size ->
        fields["marker.size"] = PlotHoverValue(formatNumber(size, 0.0), size, PlotAxisType.Linear)
    }
    text?.let { PlotHoverValue(plainPlotText(it)) }?.also {
        fields["text"] = it
        fields["hovertext"] = it
    }
    fields["name"] = PlotHoverValue(trace.name)
    fields["fullData.name"] = PlotHoverValue(trace.name)
    fields.putAll(extras)
    val customData = hover.customDataAt(pointIndex)
    hover.templateAt(pointIndex)?.let { template ->
        return formatPlotlyHoverTemplate(template, fields, customData).orEmpty()
    }
    val info = hover.info ?: "all"
    if (info == "none" || info == "skip") return emptyList()
    val selected = if (info == "all") setOf("x", "y", "z", "text", "name", "label", "value", "percent") else info.split('+').toSet()
    val lines = mutableListOf<String>()
    val coordinates = listOfNotNull(
        fields["x"]?.takeIf { "x" in selected && unifiedMode != PlotHoverMode.XUnified }?.label,
        fields["y"]?.takeIf { "y" in selected && unifiedMode != PlotHoverMode.YUnified }?.label,
    )
    if (coordinates.isNotEmpty()) lines += coordinates.joinToString(", ")
    if ("z" in selected) fields["z"]?.label?.let(lines::add)
    if ("text" in selected) fields["text"]?.label?.let(lines::add)
    if ("label" in selected) fields["label"]?.label?.let(lines::add)
    if ("value" in selected) fields["value"]?.label?.let(lines::add)
    if ("percent" in selected) fields["percent"]?.label?.let(lines::add)
    if ("name" in selected && trace.name.isNotEmpty() && figure.traces.size > 1) lines.add(0, trace.name)
    return lines
}

private fun hitTest(figure: PlotFigure, hidden: Set<Int>, panels: PlotPanels, at: Offset, radius: Float): PlotHover? {
    if (figure.hoverMode == PlotHoverMode.Off) return null
    figure.pie?.let { pie ->
        val g = panels.main
        val centre = g.area.center
        val r = g.area.width / 2
        val d = hypot(at.x - centre.x, at.y - centre.y)
        if (d > r || d < r * pie.hole) return null
        var angle = Math.toDegrees(atan2((at.y - centre.y).toDouble(), (at.x - centre.x).toDouble())).toFloat()
        val total = pie.values.indices.filter { it !in hidden && pie.values[it] > 0 }.sumOf { pie.values[it] }
        for ((i, start, sweep) in pieSlices(pie, hidden)) {
            // Slices run from start to start + sweep; bring the angle into that turn.
            while (angle < start) angle += 360
            while (angle > start + 360) angle -= 360
            if (angle <= start + sweep) {
                val value = pie.values[i]
                val ratio = value / total
                val percent = ratio * 100
                val extras = mapOf(
                    "label" to PlotHoverValue(pie.labels[i]),
                    "value" to PlotHoverValue(formatNumber(value, 0.0), value),
                    "percent" to PlotHoverValue(formatNumber(percent, 0.1) + "%", ratio),
                )
                val lines = hoverLines(figure, pie, i, null, null, text = pie.hover.textAt(i), extras = extras, pointIndex = i)
                return lines.takeIf { it.isNotEmpty() }?.let { PlotHover(at, pie.colors[i], it) }
            }
        }
        return null
    }
    val hits = mutableListOf<PlotHoverHit>()
    fun canImprove(traceIndex: Int, distance: Float): Boolean = if (figure.hoverMode == PlotHoverMode.Closest) {
        hits.firstOrNull()?.distance?.let { distance < it } ?: true
    } else {
        hits.firstOrNull { it.traceIndex == traceIndex }?.let { distance < it.distance } ?: true
    }
    fun addHit(traceIndex: Int, p: Offset, color: Int, distance: Float, x: Double?, y: Double?, lines: () -> List<String>) {
        val existing = hits.indexOfFirst { it.traceIndex == traceIndex }
        val previous = hits.getOrNull(existing)
        if (figure.hoverMode == PlotHoverMode.Closest) {
            if (previous != null && previous.distance <= distance) return
            if (hits.firstOrNull()?.distance?.let { it <= distance } == true) return
            hits.clear()
        } else {
            if (previous != null && previous.distance <= distance) return
            if (previous != null) hits.removeAt(existing)
        }
        val rendered = lines()
        if (rendered.isNotEmpty()) hits += PlotHoverHit(traceIndex, p, color, distance, x, y, rendered)
    }
    figure.traces.forEachIndexed { index, trace ->
        if (index in hidden) return@forEachIndexed
        // Only the panel under the pointer answers, as plotly.js hovers one subplot at a time.
        val g = panels.of(trace)
        if (!g.area.contains(at)) return@forEachIndexed
        when (trace) {
            is LineTrace -> for (i in trace.xs.indices) {
                if (trace.ys[i].isNaN() || trace.xs[i].isNaN()) continue
                val p = Offset(g.px(trace.xs[i]), g.py(trace.ys[i]))
                val mode = figure.hoverMode
                val d = when (mode) {
                    PlotHoverMode.X, PlotHoverMode.XUnified -> abs(p.x - at.x)
                    PlotHoverMode.Y, PlotHoverMode.YUnified -> abs(p.y - at.y)
                    else -> if (trace.lines && !trace.markers) abs(p.x - at.x) + abs(p.y - at.y) * 0.25f else hypot(p.x - at.x, p.y - at.y)
                }
                if (d < radius * 2 && canImprove(index, d)) addHit(
                    index, p, trace.pointColors?.getOrNull(i) ?: trace.color, d, trace.xs[i], trace.ys[i],
                ) {
                    hoverLines(
                        figure, trace, i, trace.xs[i], trace.ys[i], text = trace.hoverText?.getOrNull(i),
                        pointIndex = i, unifiedMode = figure.hoverMode,
                    )
                }
            }
            is BarTrace -> for (i in trace.start.indices) {
                if (trace.low[i].isNaN()) continue
                val rect = if (trace.horizontal) Rect(g.px(trace.low[i]), g.py(trace.end[i]), g.px(trace.high[i]), g.py(trace.start[i]))
                else Rect(g.px(trace.start[i]), g.py(trace.high[i]), g.px(trace.end[i]), g.py(trace.low[i]))
                val normal = Rect(min(rect.left, rect.right), min(rect.top, rect.bottom), max(rect.left, rect.right), max(rect.top, rect.bottom))
                val x = if (trace.horizontal) trace.values[i] else trace.positions[i]
                val y = if (trace.horizontal) trace.positions[i] else trace.values[i]
                val sharedDistance = when (figure.hoverMode) {
                    PlotHoverMode.X, PlotHoverMode.XUnified -> abs(g.px(x) - at.x)
                    PlotHoverMode.Y, PlotHoverMode.YUnified -> abs(g.py(y) - at.y)
                    else -> Float.MAX_VALUE
                }
                val inside = normal.inflate(2f).contains(at)
                val distance = if (figure.hoverMode == PlotHoverMode.Closest) 0f else sharedDistance
                if ((inside || sharedDistance < radius * 2) && canImprove(index, distance)) {
                    val p = Offset(normal.center.x, if (trace.horizontal) normal.center.y else normal.top)
                    addHit(index, p, trace.pointColors?.getOrNull(i) ?: trace.color, distance, x, y) {
                        hoverLines(
                            figure, trace, i, x, y, text = trace.hoverText?.getOrNull(i),
                            pointIndex = i, unifiedMode = figure.hoverMode,
                        )
                    }
                }
            }
            is BoxTrace -> for (box in trace.boxes) {
                val centre = g.px(box.position + trace.offset)
                val half = abs(g.px(box.position + trace.offset + trace.halfWidth) - centre)
                if (abs(at.x - centre) <= half) {
                    val x = box.position + trace.offset
                    if (canImprove(index, 0f)) addHit(index, Offset(centre, g.py(box.median)), trace.color, 0f, x, box.median) {
                        if (trace.hover.templateAt(index) == null && trace.hover.info in setOf(null, "all")) {
                            val axis = figure.axis(trace.yAxis)
                            listOf("max ${axis.label(box.max)}", "q3 ${axis.label(box.q3)}", "median ${axis.label(box.median)}", "q1 ${axis.label(box.q1)}", "min ${axis.label(box.min)}", "n = ${box.count}")
                                .let { if (trace.name.isNotEmpty() && figure.traces.size > 1) listOf(trace.name) + it else it }
                        } else hoverLines(figure, trace, index, x, box.median)
                    }
                }
            }
            is HeatmapTrace -> {
                val x = g.dataX(at.x)
                val y = g.dataY(at.y)
                val c = (0 until trace.xEdges.size - 1).firstOrNull { x in min(trace.xEdges[it], trace.xEdges[it + 1])..max(trace.xEdges[it], trace.xEdges[it + 1]) }
                val r = (0 until trace.yEdges.size - 1).firstOrNull { y in min(trace.yEdges[it], trace.yEdges[it + 1])..max(trace.yEdges[it], trace.yEdges[it + 1]) }
                if (c != null && r != null) {
                    val cx = (trace.xEdges[c] + trace.xEdges[c + 1]) / 2
                    val cy = (trace.yEdges[r] + trace.yEdges[r + 1]) / 2
                    val z = trace.z[r][c]
                    if (canImprove(index, 0f)) {
                        addHit(index, at, if (z.isNaN()) trace.color else trace.scale.at((z - trace.zMin) / (trace.zMax - trace.zMin).takeIf { it != 0.0 }.let { it ?: 1.0 }),
                            0f, cx, cy) {
                            hoverLines(
                                figure, trace, index, cx, cy, z, text = trace.hover.textAt(r * trace.z[r].size + c),
                                pointIndex = r * trace.z[r].size + c,
                            )
                        }
                    }
                }
            }
            is PieTrace -> Unit
        }
    }
    if (hits.isEmpty()) return null
    if (figure.hoverMode == PlotHoverMode.Closest) {
        val hit = hits.minBy { it.distance }
        return PlotHover(hit.at, hit.color, hit.lines)
    }
    val xMode = figure.hoverMode == PlotHoverMode.X || figure.hoverMode == PlotHoverMode.XUnified
    val selected = hits.sortedBy { it.traceIndex }
    if (selected.isEmpty()) return null
    val first = figure.traces[selected.first().traceIndex]
    val axis = figure.axis(if (xMode) first.xAxis else first.yAxis)
    val g = panels.of(first)
    val target = if (xMode) g.dataX(at.x) else g.dataY(at.y)
    val unified = figure.hoverMode == PlotHoverMode.XUnified || figure.hoverMode == PlotHoverMode.YUnified
    val lines = if (unified) {
        val axisValue = selected.first().let { if (xMode) it.x else it.y } ?: target
        listOf(axis.label(axisValue)) + selected.flatMap { it.lines }
    } else selected.flatMap { it.lines }
    val anchor = selected.minBy { it.distance }
    return PlotHover(anchor.at, anchor.color, lines)
}

