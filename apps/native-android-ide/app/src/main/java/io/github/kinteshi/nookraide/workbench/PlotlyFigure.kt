package io.github.kinteshi.nookraide.workbench

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/*
 * A Plotly figure (`application/vnd.plotly.v1+json`) read into what the native chart draws: one cartesian plot of
 * scatter, bar, histogram, box and heatmap traces, on one or more panels (subplots and facets, with overlaying and
 * matched axes, and an x range slider and selector), or one pie, with line/rect/circle shapes and annotations.
 * Anything else (3D, maps, animations and unsupported text semantics) is left to plotly.js: [plotlyFigure] returns
 * null for it.
 */

enum class PlotAxisType { Linear, Log, Date, Category }

/** One axis, in data coordinates: dates as epoch milliseconds, categories by index, a log axis in log10. */
class PlotAxis(
    val type: PlotAxisType,
    val title: String?,
    val categories: List<String>,
    val range: ClosedFloatingPointRange<Double>?,
    val reversed: Boolean,
    val fixedRange: Boolean = false,
    val tickValues: List<Double>? = null,
    val tickText: List<String?>? = null,
    val tickFormat: String? = null,
    val tickPrefix: String = "",
    val tickSuffix: String = "",
    /** Plotly's axis id: x, y, x2, y3, ... */
    val id: String = "x",
    /** Where the axis spans the paper, as a fraction; an overlaying axis takes the domain of the axis it overlays. */
    val domain: ClosedFloatingPointRange<Double> = 0.0..1.0,
    /** bottom or top for an x axis, left or right for a y axis. */
    val side: String = if (id.startsWith("x")) "bottom" else "left",
    val overlaying: String? = null,
    /** The counter axis the axis line sits on, or null for `free` at [position] on the paper. */
    val anchor: String? = if (id.startsWith("x")) "y" else "x",
    val position: Double = 0.0,
    val showGrid: Boolean = overlaying == null,
    /** The axis this one shares its range with through `matches` (the end of the chain), or null. */
    val matches: String? = null,
    val showTickLabels: Boolean = true,
    val rangeSlider: PlotRangeSlider? = null,
    /** Range-selector buttons, shown above the chart; only on the main x axis when it holds dates. */
    val rangeButtons: List<PlotRangeButton> = emptyList(),
) {
    val horizontal: Boolean get() = id.startsWith("x")

    fun decorateTick(label: String): String = tickPrefix + label + tickSuffix

    fun label(value: Double, step: Double = 0.0): String {
        val label = when (type) {
            PlotAxisType.Category -> categories.getOrNull(value.roundToLong().toInt()) ?: ""
            PlotAxisType.Date -> tickFormat?.let { formatPlotlyHoverDate(value, it) } ?: formatDate(value, step)
            PlotAxisType.Log -> {
                val number = 10.0.pow(value)
                tickFormat?.let { formatPlotlyHoverNumber(number, it) } ?: formatNumber(number, 0.0)
            }
            PlotAxisType.Linear -> tickFormat?.let { formatPlotlyHoverNumber(value, it) } ?: formatNumber(value, step)
        }
        return decorateTick(label)
    }
}

/** A range slider: an overview of the traces under the x axis, [thickness] of the plot high, marking the view. */
data class PlotRangeSlider(
    val thickness: Double = 0.15,
    /** The x range it covers, or null for all the data and the axis range. */
    val range: ClosedFloatingPointRange<Double>? = null,
    val background: Int? = null,
    val border: Int? = null,
    val borderWidth: Float = 0f,
)

/**
 * A range-selector button: [count] [step]s back from the end of the view ("backward"), or from the first whole
 * step after that ("todate", such as year to date), or, for the `all` step, the full autorange.
 */
data class PlotRangeButton(val label: String, val step: String, val stepMode: String = "backward", val count: Int = 1) {
    /** The x range in epoch milliseconds the button shows from [current], or null for autorange. */
    fun range(current: ClosedFloatingPointRange<Double>): ClosedFloatingPointRange<Double>? {
        val unit = when (step) {
            "year" -> ChronoUnit.YEARS
            "month" -> ChronoUnit.MONTHS
            "day" -> ChronoUnit.DAYS
            "hour" -> ChronoUnit.HOURS
            "minute" -> ChronoUnit.MINUTES
            "second" -> ChronoUnit.SECONDS
            else -> return null
        }
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(floor(current.endInclusive).toLong()), ZoneOffset.UTC)
        // Months and years roll over as JavaScript dates do (May 31 less a month is May 1), not to the month's end.
        fun monthsBack(months: Long) =
            YearMonth.from(end).minusMonths(months).atDay(1).atTime(end.toLocalTime()).plusDays(end.dayOfMonth - 1L)
        val back = when (unit) {
            ChronoUnit.MONTHS -> monthsBack(count.toLong())
            ChronoUnit.YEARS -> monthsBack(12L * count)
            else -> end.minus(count.toLong(), unit)
        }
        val start = if (stepMode == "todate") {
            // The first whole step at or after `back`, as d3's utc interval ceil.
            val floored = when (unit) {
                ChronoUnit.YEARS -> back.withDayOfYear(1).truncatedTo(ChronoUnit.DAYS)
                ChronoUnit.MONTHS -> back.withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS)
                else -> back.truncatedTo(unit)
            }
            if (floored < back) floored.plus(1, unit) else floored
        } else back
        return start.toInstant(ZoneOffset.UTC).toEpochMilli().toDouble()..current.endInclusive
    }
}

/** What a drag on the range slider moves: the window's start or end edge, or the whole window. */
internal enum class SliderPart { Start, End, Window }

/**
 * The x view after dragging [part] of the slider window [from] by [delta] data units: held inside [full], and at
 * least [minSpan] wide when an edge moves.
 */
internal fun slideWindow(
    from: ClosedFloatingPointRange<Double>,
    part: SliderPart,
    delta: Double,
    full: ClosedFloatingPointRange<Double>,
    minSpan: Double,
): ClosedFloatingPointRange<Double> = when (part) {
    SliderPart.Window -> {
        val span = min(from.endInclusive - from.start, full.endInclusive - full.start)
        val start = (from.start + delta).coerceIn(full.start, full.endInclusive - span)
        start..(start + span)
    }
    SliderPart.Start -> (from.start + delta).coerceIn(full.start, max(full.start, from.endInclusive - minSpan))..from.endInclusive
    SliderPart.End -> from.start..(from.endInclusive + delta).coerceIn(min(full.endInclusive, from.start + minSpan), full.endInclusive)
}

sealed class PlotTrace {
    abstract val name: String
    abstract val color: Int
    abstract val showLegend: Boolean
    /** `visible: "legendonly"`: in the legend, switched off. */
    abstract val hidden: Boolean
    var hover: PlotHoverConfig = PlotHoverConfig()
    var text: PlotTextConfig = PlotTextConfig()
    /** The axes the trace is drawn on: x, x2, ... and y, y2, ... */
    var xAxis: String = "x"
    var yAxis: String = "y"
    /** Traces in one legend group are shown and hidden together, as plotly.js toggles a facet's colour. */
    var legendGroup: String? = null
}

enum class PlotHoverMode { Closest, X, Y, XUnified, YUnified, Off }

data class PlotHoverConfig(
    val info: String? = null,
    val templates: List<String?>? = null,
    val text: List<String?>? = null,
    val customData: List<List<String?>>? = null,
) {
    fun templateAt(index: Int): String? = templates?.getOrNull(index) ?: templates?.singleOrNull()
    fun textAt(index: Int): String? = text?.getOrNull(index) ?: text?.singleOrNull()
    fun customDataAt(index: Int): List<String?> = customData?.getOrNull(index) ?: customData?.singleOrNull().orEmpty()
}

data class PlotTextConfig(
    val enabled: Boolean = false,
    val templates: List<String?>? = null,
    val values: List<String?>? = null,
    val position: String = "auto",
    val info: Set<String> = emptySet(),
    val fontSize: Float? = null,
    val color: Int? = null,
) {
    fun templateAt(index: Int): String? = templates?.getOrNull(index) ?: templates?.singleOrNull()
    fun valueAt(index: Int): String? = values?.getOrNull(index) ?: values?.singleOrNull()
}

data class PlotTextPolicy(val mode: String = "hide", val minSize: Float = 0f)

class LineTrace(
    override val name: String,
    override val color: Int,
    override val showLegend: Boolean,
    override val hidden: Boolean,
    val sourceIndex: Int = 0,
    val xs: DoubleArray,
    val ys: DoubleArray,
    val lines: Boolean,
    val markers: Boolean,
    val lineWidth: Float,
    val dashed: Boolean,
    val markerSize: Float,
    /** Per point, when the marker's colour is an array (named, or numbers through a colour scale). */
    val pointColors: IntArray?,
    val fill: PlotFill,
    val fillColor: Int,
    val hoverText: List<String?>?,
    val markerSizes: FloatArray? = null,
    val markerSizeValues: DoubleArray? = null,
    val markerSymbols: List<PlotMarkerSymbol>? = null,
    val markerOpacities: FloatArray? = null,
    val errorX: PlotErrorBars? = null,
    val errorY: PlotErrorBars? = null,
) : PlotTrace() {
    /** Ascending x lets long lines be thinned to a minimum and maximum per pixel column. */
    val sortedX: Boolean = (1 until xs.size).all { xs[it].isNaN() || xs[it - 1].isNaN() || xs[it] >= xs[it - 1] }
}

enum class PlotMarkerSymbol { Circle, Square, Diamond, Cross, X, TriangleUp, TriangleDown }

data class PlotErrorBars(
    val positive: DoubleArray,
    val negative: DoubleArray,
    val color: Int?,
    val thickness: Float,
    val capWidth: Float,
)

enum class PlotFill { None, ToZeroY, ToNextY }

/** Bars, each from [start] to [end] along its position axis and from [low] to [high] along its value axis. */
class BarTrace(
    override val name: String,
    override val color: Int,
    override val showLegend: Boolean,
    override val hidden: Boolean,
    val horizontal: Boolean,
    val positions: DoubleArray,
    val values: DoubleArray,
    val pointColors: IntArray?,
    val hoverText: List<String?>?,
    /** A histogram's bin width (positions are bin centres); 0 for plain bars. */
    val binWidth: Double = 0.0,
    /** Set by the figure's bar layout. */
    var start: DoubleArray = DoubleArray(0),
    var end: DoubleArray = DoubleArray(0),
    var low: DoubleArray = DoubleArray(0),
    var high: DoubleArray = DoubleArray(0),
) : PlotTrace()

class BoxStats(val position: Double, val min: Double, val q1: Double, val median: Double, val q3: Double, val max: Double, val outliers: DoubleArray, val count: Int)

class BoxTrace(
    override val name: String,
    override val color: Int,
    override val showLegend: Boolean,
    override val hidden: Boolean,
    val boxes: List<BoxStats>,
    var halfWidth: Double = 0.3,
    var offset: Double = 0.0,
) : PlotTrace()

class HeatmapTrace(
    override val name: String,
    override val showLegend: Boolean,
    override val hidden: Boolean,
    /** Cell edges: one more than the columns (rows). */
    val xEdges: DoubleArray,
    val yEdges: DoubleArray,
    val z: Array<DoubleArray>,
    val scale: PlotColorScale,
    val zMin: Double,
    val zMax: Double,
    val showScale: Boolean = true,
) : PlotTrace() {
    override val color: Int get() = scale.at(0.5)
}

class PieTrace(
    override val name: String,
    override val showLegend: Boolean,
    override val hidden: Boolean,
    val labels: List<String>,
    val values: DoubleArray,
    val colors: IntArray,
    val hole: Float,
) : PlotTrace() {
    override val color: Int get() = colors.firstOrNull() ?: DEFAULT_COLORWAY[0]
}

class PlotFigure(
    val title: String?,
    val x: PlotAxis,
    val y: PlotAxis,
    val traces: List<PlotTrace>,
    val showLegend: Boolean,
    /** The figure's own height in CSS pixels (dp here), when it sets one. */
    val height: Int?,
    private val layout: JsonObject = JsonObject(),
    private val categoryX: Boolean = false,
    val interaction: PlotInteractionConfig = PlotInteractionConfig(),
    val hoverMode: PlotHoverMode = PlotHoverMode.Closest,
    val textPolicy: PlotTextPolicy = PlotTextPolicy(),
    val equalAspect: Boolean = false,
    val shapes: List<PlotShape> = emptyList(),
    val annotations: List<PlotAnnotation> = emptyList(),
    extraAxes: List<PlotAxis> = emptyList(),
) {
    /** Every axis by id, the main x and y first. */
    val axes: Map<String, PlotAxis> = LinkedHashMap<String, PlotAxis>().apply {
        put("x", x)
        put("y", y)
        extraAxes.forEach { put(it.id, it) }
    }

    fun axis(id: String): PlotAxis = axes[id] ?: if (id.startsWith("x")) x else y

    /** The axis whose domain [id] takes: itself, or the axis it overlays. */
    fun domainAxis(id: String): PlotAxis = axis(id).let { axis -> axis.overlaying?.let(::axis) ?: axis }

    /** The axes sharing [id]'s range through `matches`, [id] included. */
    fun matched(id: String): List<String> {
        val root = axis(id).matches ?: id
        return axes.values.filter { (it.matches ?: it.id) == root }.map(PlotAxis::id).ifEmpty { listOf(id) }
    }

    /**
     * What the x range slider covers: its own range or all the data, widened to the axis range as plotly.js does;
     * null without one.
     */
    fun sliderRange(hidden: Set<Int>): ClosedFloatingPointRange<Double>? {
        val slider = x.rangeSlider ?: return null
        val data = slider.range ?: autoRanges(hidden, respectExplicitRange = false).getValue("x")
        val set = x.range ?: return data
        return min(data.start, set.start)..max(data.endInclusive, set.endInclusive)
    }

    /** The traces a legend entry for trace [index] shows and hides: its legend group, or itself. */
    fun legendMembers(index: Int): Set<Int> {
        val group = traces.getOrNull(index)?.legendGroup ?: return setOf(index)
        return traces.indices.filter { traces[it].legendGroup == group }.toSet()
    }

    /**
     * Places bars and boxes among the traces not [hidden], as Plotly leaves legend-only traces out of stacks and
     * groups. Writes the traces' geometry; call on the thread that draws them.
     */
    fun arrange(hidden: Set<Int>) {
        val shown = traces.filterIndexed { index, _ -> index !in hidden }
        // As plotly.js does, bars and boxes are grouped within one pair of axes, so overlaid axes don't share slots.
        shown.filterIsInstance<BarTrace>().groupBy { it.xAxis to it.yAxis }.values.forEach { layoutBars(it, layout) }
        shown.filterIsInstance<BoxTrace>().groupBy { it.xAxis to it.yAxis }.forEach { (pair, boxes) ->
            layoutBoxes(boxes, layout, if (pair.first == "x") categoryX else axis(pair.first).type == PlotAxisType.Category)
        }
    }

    val pie: PieTrace? get() = traces.singleOrNull() as? PieTrace
    val heatmap: HeatmapTrace? get() = traces.firstOrNull { it is HeatmapTrace } as? HeatmapTrace

    /** What autorange shows on the main x and y axes with [hidden] traces switched off. */
    fun autoRange(
        hidden: Set<Int>,
        respectExplicitRange: Boolean = true,
    ): Pair<ClosedFloatingPointRange<Double>, ClosedFloatingPointRange<Double>> =
        autoRanges(hidden, respectExplicitRange).let { it.getValue("x") to it.getValue("y") }

    /** What autorange shows on every axis with [hidden] traces switched off, padded as Plotly pads them. */
    fun autoRanges(
        hidden: Set<Int>,
        respectExplicitRange: Boolean = true,
    ): Map<String, ClosedFloatingPointRange<Double>> {
        class Fit {
            val extent = Extent()
            var pad = false
            // Bars and fills start at zero, so there's no margin past it.
            var zero = false
        }
        val fits = axes.keys.associateWith { Fit() }
        fun fit(id: String): Fit = fits[id] ?: fits.getValue(if (id.startsWith("x")) "x" else "y")
        traces.forEachIndexed { index, trace ->
            if (index in hidden) return@forEachIndexed
            val fx = fit(trace.xAxis)
            val fy = fit(trace.yAxis)
            val xr = fx.extent
            val yr = fy.extent
            when (trace) {
                is LineTrace -> {
                    for (i in trace.xs.indices) if (!trace.ys[i].isNaN()) {
                        xr += trace.xs[i]
                        yr += trace.ys[i]
                    }
                    if (trace.fill != PlotFill.None) {
                        yr += 0.0
                        fy.zero = true
                    }
                    fx.pad = fx.pad || trace.markers
                    fy.pad = true
                }
                is BarTrace -> {
                    val (position, value) = if (trace.horizontal) yr to xr else xr to yr
                    for (i in trace.start.indices) {
                        if (trace.values[i].isNaN()) continue
                        position += trace.start[i]
                        position += trace.end[i]
                        value += trace.low[i]
                        value += trace.high[i]
                    }
                    if (trace.horizontal) {
                        fx.pad = true
                        fx.zero = true
                    } else {
                        fy.pad = true
                        fy.zero = true
                    }
                }
                is BoxTrace -> for (box in trace.boxes) {
                    xr += box.position + trace.offset - trace.halfWidth
                    xr += box.position + trace.offset + trace.halfWidth
                    yr += box.min
                    yr += box.max
                    box.outliers.forEach { yr += it }
                    fy.pad = true
                }
                is HeatmapTrace -> {
                    trace.xEdges.forEach { xr += it }
                    trace.yEdges.forEach { yr += it }
                }
                is PieTrace -> Unit
            }
        }
        // As plotly.js does, shapes and annotations in data coordinates stretch autorange to stay in view.
        for (shape in shapes) {
            if (shape.xRef.kind == PlotRefKind.Data) fit(shape.xRef.axis).extent.let { it += shape.x0; it += shape.x1 }
            if (shape.yRef.kind == PlotRefKind.Data) fit(shape.yRef.axis).extent.let { it += shape.y0; it += shape.y1 }
        }
        for (annotation in annotations) {
            if (annotation.xRef.kind == PlotRefKind.Data) fit(annotation.xRef.axis).extent += annotation.x
            if (annotation.yRef.kind == PlotRefKind.Data) fit(annotation.yRef.axis).extent += annotation.y
        }
        fun ClosedFloatingPointRange<Double>.padded(pad: Boolean, zero: Boolean, type: PlotAxisType): ClosedFloatingPointRange<Double> {
            if (start == endInclusive) {
                val half = if (type == PlotAxisType.Date) 86_400_000.0 else if (start == 0.0) 1.0 else abs(start) * 0.1
                return (start - half)..(endInclusive + half)
            }
            if (!pad) return this
            val margin = (endInclusive - start) * 0.05
            val low = if (zero && start == 0.0) 0.0 else start - margin
            val high = if (zero && endInclusive == 0.0) 0.0 else endInclusive + margin
            return low..high
        }
        // Matched axes autorange over all their data together and take the first explicit range among them.
        return axes.mapValues { (id, axis) ->
            val group = matched(id)
            val f = Fit()
            for (member in group) fits[member]?.let { m ->
                f.extent += m.extent
                f.pad = f.pad || m.pad
                f.zero = f.zero || m.zero
            }
            val explicit = group.firstNotNullOfOrNull { axis(it).range }
            explicit.takeIf { respectExplicitRange } ?: f.extent.range().padded(f.pad, f.zero, axis.type)
        }
    }

    private class Extent {
        var min = Double.POSITIVE_INFINITY
        var max = Double.NEGATIVE_INFINITY
        operator fun plusAssign(value: Double) {
            if (value.isNaN() || value.isInfinite()) return
            if (value < min) min = value
            if (value > max) max = value
        }
        operator fun plusAssign(other: Extent) {
            if (other.min > other.max) return
            this += other.min
            this += other.max
        }
        fun range(): ClosedFloatingPointRange<Double> = if (min > max) 0.0..1.0 else min..max
    }
}

enum class PlotInteractionMode { Scroll, Pan, BoxZoom, BoxSelect, LassoSelect }

data class PlotInteractionConfig(
    val interactive: Boolean = true,
    val initialMode: PlotInteractionMode = PlotInteractionMode.Scroll,
    val scrollZoom: Boolean = false,
)

enum class PlotRefKind { Data, Domain, Paper }

/** What a shape or annotation coordinate is measured against: an axis's data, an axis's domain, or the paper. */
data class PlotRef(val kind: PlotRefKind, val axis: String = "") {
    companion object {
        fun parse(text: String?, letter: Char): PlotRef? {
            val value = text ?: return PlotRef(PlotRefKind.Data, "$letter")
            if (value == "paper") return PlotRef(PlotRefKind.Paper)
            val match = Regex("""($letter(?:[2-9]|[1-9]\d+)?)( domain)?""").matchEntire(value) ?: return null
            return PlotRef(if (match.groupValues[2].isEmpty()) PlotRefKind.Data else PlotRefKind.Domain, match.groupValues[1])
        }
    }
}

enum class PlotShapeType { Line, Rect, Circle }

/** A layout shape; data coordinates are already in axis coordinates (dates in ms, categories by index). */
data class PlotShape(
    val type: PlotShapeType,
    val xRef: PlotRef,
    val yRef: PlotRef,
    val x0: Double,
    val x1: Double,
    val y0: Double,
    val y1: Double,
    val lineColor: Int?,
    val lineWidth: Float,
    val dash: String,
    val fillColor: Int?,
    val opacity: Float,
    val below: Boolean,
)

/** A layout annotation; [ax]/[ay] are pixels unless [tailInData]. */
data class PlotAnnotation(
    val text: String,
    val xRef: PlotRef,
    val yRef: PlotRef,
    val x: Double,
    val y: Double,
    val showArrow: Boolean,
    val ax: Double,
    val ay: Double,
    val tailInData: Boolean,
    val xAnchor: String,
    val yAnchor: String,
    val xShift: Float,
    val yShift: Float,
    val align: String,
    val fontSize: Float?,
    val fontColor: Int?,
    val backgroundColor: Int?,
    val borderColor: Int?,
    val borderWidth: Float,
    val borderPad: Float,
    val arrowColor: Int?,
    val arrowWidth: Float,
    val arrowHead: Boolean,
    val opacity: Float,
    /** Clockwise rotation in degrees, a quarter turn at a time. */
    val angle: Float = 0f,
)

/** Shapes and annotations, read against the axes they refer to. */
internal class PlotDecorations(val shapes: List<PlotShape>, val annotations: List<PlotAnnotation>)

/** An axis as shapes and annotations see it: its type and category order. */
internal class PlotRefAxis(val type: PlotAxisType, val categories: List<String>)

private val SHAPE_KEYS = setOf(
    "type", "x0", "x1", "y0", "y1", "xref", "yref", "line", "fillcolor", "opacity", "layer", "visible", "name",
    "editable", "showlegend", "templateitemname", "xsizemode", "ysizemode", "fillrule",
)
private val ANNOTATION_KEYS = setOf(
    "text", "x", "y", "xref", "yref", "showarrow", "ax", "ay", "axref", "ayref", "xanchor", "yanchor", "xshift",
    "yshift", "align", "valign", "font", "bgcolor", "bordercolor", "borderwidth", "borderpad", "arrowcolor",
    "arrowwidth", "arrowhead", "arrowsize", "arrowside", "standoff", "startstandoff", "opacity", "visible", "name",
    "templateitemname", "textangle", "captureevents", "clicktoshow", "startarrowhead",
)
private const val MAX_DECORATIONS = 500

/** A shape or annotation coordinate on [axis]: numbers as they are, dates parsed, categories by name or index. */
private fun refCoordinate(element: JsonElement?, axis: PlotRefAxis?): Double? {
    if (element == null || element.isJsonNull || !element.isJsonPrimitive) return null
    val primitive = element.asJsonPrimitive
    val value = when (axis?.type) {
        null, PlotAxisType.Linear -> if (primitive.isNumber) primitive.asDouble else primitive.asString.trim().toDoubleOrNull()
        PlotAxisType.Date -> if (primitive.isNumber) primitive.asDouble else parsePlotDate(primitive.asString)
        PlotAxisType.Category -> if (primitive.isNumber) {
            primitive.asDouble
        } else {
            axis.categories.indexOf(primitive.asString).takeIf { it >= 0 }?.toDouble()
        }
        PlotAxisType.Log -> null
    }
    return value?.takeIf(Double::isFinite)
}

/**
 * Reads `layout.shapes` and `layout.annotations` against [axes] (by axis id, such as `x` or `y2`); `null` axes mean
 * there is no cartesian plot, so only paper coordinates work. Returns a reason when a shape or annotation would not be
 * drawn faithfully, otherwise the decorations.
 */
internal fun readPlotDecorations(layout: JsonObject, axes: Map<String, PlotRefAxis>?): Pair<String?, PlotDecorations?> {
    fun list(key: String): List<JsonObject>? {
        val element = layout.get(key) ?: return emptyList()
        if (element.isJsonNull) return emptyList()
        if (!element.isJsonArray) return null
        return element.asJsonArray.map { item -> item.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return null }
    }
    val shapeItems = list("shapes") ?: return "Layout shapes must be objects." to null
    val annotationItems = list("annotations") ?: return "Layout annotations must be objects." to null
    if (shapeItems.size + annotationItems.size > MAX_DECORATIONS) return "Too many shapes or annotations to draw natively." to null

    fun ref(json: JsonObject, key: String, letter: Char): Pair<String?, PlotRef?> {
        val element = json.get(key)
        if (element != null && !element.isJsonNull && element.asStringOrNull() == null) return "Shape and annotation references must be strings." to null
        // Without a cartesian plot, plotly.js has no axis to default to and uses the paper.
        val text = element?.asStringOrNull() ?: if (axes == null) "paper" else null
        val ref = PlotRef.parse(text, letter) ?: return "Reference '$text' is not supported." to null
        if (ref.kind != PlotRefKind.Paper) {
            val axis = axes?.get(ref.axis) ?: return "Shapes and annotations must refer to an axis the chart draws." to null
            if (ref.kind == PlotRefKind.Data && axis.type == PlotAxisType.Log) {
                return "Shapes and annotations on log axes are not supported." to null
            }
        }
        return null to ref
    }
    fun coordinate(json: JsonObject, key: String, ref: PlotRef, default: Double? = null): Double? {
        val element = json.get(key)
        if (element == null || element.isJsonNull) return default
        return if (ref.kind == PlotRefKind.Data) refCoordinate(element, axes?.get(ref.axis)) else refCoordinate(element, null)
    }
    fun color(element: JsonElement?): Pair<Boolean, Int?> {
        if (element == null || element.isJsonNull) return true to null
        val parsed = element.asStringOrNull()?.let(::parsePlotColor) ?: return false to null
        return true to parsed
    }
    fun number(json: JsonObject, key: String, default: Double): Double? {
        val element = json.get(key) ?: return default
        if (element.isJsonNull) return default
        return element.asDoubleOrNull()?.takeIf(Double::isFinite)
    }

    val shapes = mutableListOf<PlotShape>()
    for (shape in shapeItems) {
        val shapeType = shape.str("type") ?: "rect"
        if (shapeType !in setOf("line", "rect", "circle")) return "Shape type '$shapeType' is not supported." to null
        shape.keySet().firstOrNull { it !in SHAPE_KEYS }?.let { return "Shape property '$it' is not supported." to null }
        val visible = shape.get("visible")
        if (visible != null && !visible.isJsonNull && visible.asBooleanOrNull() == null) return "Shape visibility must be boolean." to null
        if (visible?.asBooleanOrNull() == false) continue
        val type = when (shapeType) {
            "line" -> PlotShapeType.Line
            "circle" -> PlotShapeType.Circle
            else -> PlotShapeType.Rect
        }
        for (key in listOf("xsizemode", "ysizemode")) {
            if (shape.str(key) !in setOf(null, "scaled")) return "Pixel-sized shapes are not supported." to null
        }
        if (shape.str("layer") !in setOf(null, "above", "below", "between")) return "This shape layer is not supported." to null
        val (xReason, xRef) = ref(shape, "xref", 'x')
        xReason?.let { return it to null }
        val (yReason, yRef) = ref(shape, "yref", 'y')
        yReason?.let { return it to null }
        val x0 = coordinate(shape, "x0", xRef!!) ?: return "Shape coordinates must be finite values on their axes." to null
        val x1 = coordinate(shape, "x1", xRef) ?: return "Shape coordinates must be finite values on their axes." to null
        val y0 = coordinate(shape, "y0", yRef!!) ?: return "Shape coordinates must be finite values on their axes." to null
        val y1 = coordinate(shape, "y1", yRef) ?: return "Shape coordinates must be finite values on their axes." to null
        val line = shape.get("line")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Shape lines must be objects." to null
        }
        line?.keySet()?.firstOrNull { it !in setOf("color", "width", "dash") }?.let { return "Shape line property '$it' is not supported." to null }
        val (lineColorValid, lineColor) = color(line?.get("color"))
        if (!lineColorValid) return "This shape line color is not supported." to null
        val lineWidth = line?.let { number(it, "width", 2.0) } ?: if (line == null) 2.0 else return "Shape line width must be numeric." to null
        if (lineWidth < 0) return "Shape line width must not be negative." to null
        val dash = line?.get("dash")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.asStringOrNull()?.takeIf { dash -> dash in PLOT_DASHES } ?: return "This shape line dash is not supported." to null
        } ?: "solid"
        val (fillValid, fillColor) = color(shape.get("fillcolor"))
        if (!fillValid) return "This shape fill color is not supported." to null
        val opacity = number(shape, "opacity", 1.0)?.takeIf { it in 0.0..1.0 } ?: return "Shape opacity must be between 0 and 1." to null
        shapes += PlotShape(
            type, xRef, yRef, x0, x1, y0, y1, lineColor, lineWidth.toFloat(), dash, fillColor, opacity.toFloat(),
            below = shape.str("layer") == "below" || shape.str("layer") == "between",
        )
    }

    val annotations = mutableListOf<PlotAnnotation>()
    for (annotation in annotationItems) {
        annotation.keySet().firstOrNull { it !in ANNOTATION_KEYS }?.let { return "Annotation property '$it' is not supported." to null }
        val visible = annotation.get("visible")
        if (visible != null && !visible.isJsonNull && visible.asBooleanOrNull() == null) return "Annotation visibility must be boolean." to null
        if (visible?.asBooleanOrNull() == false) continue
        val angle = annotation.get("textangle")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.asDoubleOrNull()?.takeIf { a -> a.isFinite() && a % 90.0 == 0.0 } ?: return "Annotation text can only turn by right angles." to null
        } ?: 0.0
        if (annotation.get("clicktoshow")?.let { !it.isJsonNull && it.asBooleanOrNull() != false } == true) {
            return "Click-to-show annotations are not supported." to null
        }
        if (annotation.get("captureevents")?.asBooleanOrNull() == true) return "Annotation events are not supported." to null
        if (annotation.str("arrowside") !in setOf(null, "end")) return "Annotation arrows must point at their target." to null
        val (xReason, xRef) = ref(annotation, "xref", 'x')
        xReason?.let { return it to null }
        val (yReason, yRef) = ref(annotation, "yref", 'y')
        yReason?.let { return it to null }
        val x = coordinate(annotation, "x", xRef!!, 0.5) ?: return "Annotation coordinates must be finite values on their axes." to null
        val y = coordinate(annotation, "y", yRef!!, 0.5) ?: return "Annotation coordinates must be finite values on their axes." to null
        val showArrowElement = annotation.get("showarrow")
        if (showArrowElement != null && !showArrowElement.isJsonNull && showArrowElement.asBooleanOrNull() == null) {
            return "Annotation showarrow must be boolean." to null
        }
        val showArrow = showArrowElement?.asBooleanOrNull() ?: true
        val axRef = annotation.str("axref") ?: "pixel"
        val ayRef = annotation.str("ayref") ?: "pixel"
        val tailInData = when {
            axRef == "pixel" && ayRef == "pixel" -> false
            axRef == xRef.axis && ayRef == yRef.axis && xRef.kind == PlotRefKind.Data && yRef.kind == PlotRefKind.Data -> true
            else -> return "Annotation arrow tails must be in pixels or the annotation's data axes." to null
        }
        val ax = if (tailInData) coordinate(annotation, "ax", xRef, x) else number(annotation, "ax", -10.0)
        val ay = if (tailInData) coordinate(annotation, "ay", yRef, y) else number(annotation, "ay", -30.0)
        if (ax == null || ay == null) return "Annotation arrow offsets must be finite." to null
        val xAnchor = annotation.str("xanchor") ?: "auto"
        val yAnchor = annotation.str("yanchor") ?: "auto"
        if (xAnchor !in setOf("auto", "left", "center", "right") || yAnchor !in setOf("auto", "top", "middle", "bottom")) {
            return "This annotation anchor is not supported." to null
        }
        val align = annotation.str("align") ?: "center"
        if (align !in setOf("left", "center", "right")) return "This annotation alignment is not supported." to null
        val font = annotation.get("font")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Annotation fonts must be objects." to null
        }
        font?.keySet()?.firstOrNull { it !in setOf("size", "color", "family") }?.let { return "Annotation font property '$it' is not supported." to null }
        val fontSize = font?.get("size")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.asDoubleOrNull()?.takeIf { size -> size > 0 && size.isFinite() } ?: return "Annotation font size must be positive." to null
        }
        val (fontColorValid, fontColor) = color(font?.get("color"))
        val (backgroundValid, background) = color(annotation.get("bgcolor"))
        val (borderValid, border) = color(annotation.get("bordercolor"))
        val (arrowValid, arrowColor) = color(annotation.get("arrowcolor"))
        if (!fontColorValid || !backgroundValid || !borderValid || !arrowValid) return "This annotation color is not supported." to null
        val numbers = listOf("xshift" to 0.0, "yshift" to 0.0, "borderwidth" to 1.0, "borderpad" to 1.0, "arrowwidth" to 1.0, "opacity" to 1.0)
            .associate { (key, default) -> key to (number(annotation, key, default) ?: return "Annotation '$key' must be numeric." to null) }
        if (numbers.getValue("opacity") !in 0.0..1.0) return "Annotation opacity must be between 0 and 1." to null
        val arrowHead = annotation.get("arrowhead")?.takeUnless(JsonElement::isJsonNull)?.let {
            it.asDoubleOrNull()?.takeIf { head -> head in 0.0..8.0 } ?: return "Annotation arrowhead must be 0 to 8." to null
        } ?: 1.0
        annotations += PlotAnnotation(
            text = annotation.str("text")?.let(::plainPlotText).orEmpty(),
            xRef = xRef, yRef = yRef, x = x, y = y,
            showArrow = showArrow, ax = ax, ay = ay, tailInData = tailInData,
            xAnchor = xAnchor, yAnchor = yAnchor,
            xShift = numbers.getValue("xshift").toFloat(),
            yShift = numbers.getValue("yshift").toFloat(),
            align = align,
            fontSize = fontSize?.toFloat(),
            fontColor = fontColor,
            backgroundColor = background,
            borderColor = border,
            borderWidth = numbers.getValue("borderwidth").toFloat().coerceAtLeast(0f),
            borderPad = numbers.getValue("borderpad").toFloat().coerceAtLeast(0f),
            arrowColor = arrowColor,
            arrowWidth = numbers.getValue("arrowwidth").toFloat().coerceAtLeast(0.1f),
            arrowHead = arrowHead > 0.0,
            opacity = numbers.getValue("opacity").toFloat(),
            angle = angle.toFloat(),
        )
    }
    return null to PlotDecorations(shapes, annotations)
}

/** Plotly's named dash patterns. */
val PLOT_DASHES = setOf("solid", "dot", "dash", "longdash", "dashdot", "longdashdot")

// Support ---------------------------------------------------------------------------------------------------------

private val NATIVE_TYPES = setOf("scatter", "scattergl", "bar", "histogram", "box", "heatmap", "pie")
private val UNSUPPORTED_LAYOUT = listOf(
    "images", "updatemenus", "sliders", "geo", "mapbox", "map", "scene", "polar",
    "ternary", "smith", "grid",
)

private fun nonEmpty(element: JsonElement?): Boolean = element != null && !element.isJsonNull &&
    !(element.isJsonArray && element.asJsonArray.isEmpty)

private fun hoverMode(layout: JsonObject): PlotHoverMode? {
    val value = layout.get("hovermode") ?: return PlotHoverMode.Closest
    if (value.isJsonNull) return PlotHoverMode.Closest
    if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) return if (value.asBoolean) PlotHoverMode.Closest else PlotHoverMode.Off
    return when (value.asStringOrNull()?.lowercase()) {
        "closest" -> PlotHoverMode.Closest
        "x" -> PlotHoverMode.X
        "y" -> PlotHoverMode.Y
        "x unified" -> PlotHoverMode.XUnified
        "y unified" -> PlotHoverMode.YUnified
        else -> null
    }
}

private fun hoverTemplates(element: JsonElement?): List<String?>? = when {
    element == null || element.isJsonNull -> null
    element.isJsonPrimitive && element.asJsonPrimitive.isString -> listOf(element.asString)
    element.isJsonArray && element.asJsonArray.all { it.isJsonPrimitive && it.asJsonPrimitive.isString } ->
        element.asJsonArray.map { it.asString }
    else -> null
}

private fun validHoverInfo(info: String): Boolean =
    info in setOf("all", "none", "skip") ||
        info.split('+').all { it in setOf("x", "y", "z", "text", "name", "label", "value", "percent") }

private fun validHoverNumberFormat(spec: String): Boolean =
    Regex("""^\$?,?(?:\.\d{1,2})?[fFeEgG%sS]?$""").matches(spec) &&
        !(spec.contains(',') && spec.lastOrNull()?.lowercaseChar() !in setOf(null, 'f', '%'))

private fun validHoverDateFormat(spec: String): Boolean {
    val supported = setOf('%', 'Y', 'y', 'm', 'd', 'H', 'I', 'M', 'S', 'f', 'L', 'b', 'B', 'a', 'A', 'j', 'w', 'p')
    var index = 0
    while (index < spec.length) {
        if (spec[index] == '%') {
            if (spec.getOrNull(index + 1) !in supported) return false
            index += 2
        } else index++
    }
    return true
}

private fun validAxisTicks(axis: JsonObject, type: PlotAxisType, categoryLabels: List<String>): String? {
    val modeElement = axis.get("tickmode")
    if (modeElement != null && !modeElement.isJsonNull && modeElement.asStringOrNull() == null) {
        return "Axis tick mode must be a string."
    }
    val mode = axis.str("tickmode")
    if (mode != null && mode !in setOf("auto", "array")) return "Custom tick intervals are not supported."
    val tickValues = axis.get("tickvals")
    val tickText = axis.get("ticktext")
    if (mode == "array" && (tickValues == null || tickValues.isJsonNull)) {
        return "Array tick mode needs custom tick values."
    }
    if (tickValues != null && !tickValues.isJsonNull) {
        if (!tickValues.isJsonArray || mode == "linear") return "Custom tick values must use array tick mode."
        val values = tickValues.asJsonArray
        if (values.any { it.isJsonNull || !it.isJsonPrimitive }) return "Custom tick values must be primitive values."
        if (values.size() > 200) return "At most 200 custom axis ticks are supported."
        val parsed = Values.of(tickValues)
        val validValues = (0 until parsed.size).all { index ->
            when (type) {
                PlotAxisType.Category -> parsed.string(index) in categoryLabels
                PlotAxisType.Date -> parsed.number(index) != null || parsed.string(index)?.let(::parsePlotDate) != null
                PlotAxisType.Linear -> parsed.number(index) != null || parsed.string(index)?.toDoubleOrNull()?.isFinite() == true
                PlotAxisType.Log -> (parsed.number(index) ?: parsed.string(index)?.toDoubleOrNull())?.let { it.isFinite() && it > 0.0 } == true
            }
        }
        if (!validValues) return "Custom tick values do not match this axis type."
        if (tickText != null && !tickText.isJsonNull &&
            (!tickText.isJsonArray || tickText.asJsonArray.size() != values.size() ||
                tickText.asJsonArray.any { !it.isJsonPrimitive || !it.asJsonPrimitive.isString || it.asString.length > 128 })
        ) return "Custom tick labels must match the tick values."
    } else if (tickText != null && !tickText.isJsonNull) {
        return "Custom tick labels need custom tick values."
    }
    val formatElement = axis.get("tickformat")
    if (formatElement != null && !formatElement.isJsonNull && formatElement.asStringOrNull() == null) {
        return "Axis tick format must be a string."
    }
    val format = axis.str("tickformat")
    if (format != null) {
        val valid = when (type) {
            PlotAxisType.Date -> validHoverDateFormat(format)
            PlotAxisType.Category -> false
            PlotAxisType.Linear, PlotAxisType.Log -> validHoverNumberFormat(format)
        }
        if (!valid) return "This axis tick format is not supported for this axis type."
    }
    for (key in listOf("tickprefix", "ticksuffix")) {
        val value = axis.get(key)
        if (value != null && !value.isJsonNull &&
            (!value.isJsonPrimitive || !value.asJsonPrimitive.isString || value.asString.length > 64)
        ) return "Axis tick prefixes and suffixes must be short strings."
    }
    if (axis.has("tick0") || axis.has("dtick")) return "Custom tick intervals are not supported."
    return null
}

/** The layout key of axis [id]: xaxis for x, yaxis2 for y2. */
internal fun axisLayoutKey(id: String): String = id.take(1) + "axis" + id.drop(1)

private val AXIS_SIDES = mapOf('x' to setOf("bottom", "top"), 'y' to setOf("left", "right"))

/**
 * Why the axes' arrangement can't be drawn natively, or null. Every axis but the main x and y must overlay one of
 * them for now; separate subplot panels fall back.
 */
private fun axisStructureReason(layout: JsonObject, ids: List<String>): String? {
    for (id in ids) {
        val axis = layout.obj(axisLayoutKey(id)) ?: continue
        val letter = id[0]
        val counter = if (letter == 'x') 'y' else 'x'
        val overlayingElement = axis.get("overlaying")?.takeUnless(JsonElement::isJsonNull)
        if (overlayingElement != null) {
            val target = overlayingElement.asStringOrNull()
            if (id == "x" || id == "y" || target == null || target == id || !target.startsWith(letter) || target !in ids) {
                return "This axis overlay is not supported."
            }
            if (layout.obj(axisLayoutKey(target))?.get("overlaying")?.let(::nonEmpty) == true) {
                return "An axis cannot overlay an overlaying axis."
            }
        }
        axis.get("side")?.takeUnless(JsonElement::isJsonNull)?.let { side ->
            if (side.asStringOrNull() !in AXIS_SIDES.getValue(letter)) return "This axis side is not supported."
        }
        axis.get("anchor")?.takeUnless(JsonElement::isJsonNull)?.let { anchor ->
            val value = anchor.asStringOrNull()
            if (value != "free" && (value == null || !value.startsWith(counter) || value !in ids)) return "This axis anchor is not supported."
        }
        axis.get("position")?.takeUnless(JsonElement::isJsonNull)?.let { position ->
            if (position.asDoubleOrNull()?.let { it in 0.0..1.0 } != true) return "Axis positions must be between 0 and 1."
        }
        axis.get("domain")?.takeUnless(JsonElement::isJsonNull)?.let { domain ->
            val values = domain.takeIf(JsonElement::isJsonArray)?.asJsonArray?.map { it.asDoubleOrNull() }
            if (values == null || values.size != 2 || values.any { it == null || it !in 0.0..1.0 } || values[0]!! >= values[1]!!) {
                return "Axis domains must be two increasing fractions."
            }
        }
        if (axis.has("showgrid") && axis.get("showgrid")?.asBooleanOrNull() == null) return "Axis showgrid must be boolean."
        if (axis.has("showticklabels") && axis.get("showticklabels")?.asBooleanOrNull() == null) return "Axis showticklabels must be boolean."
        if (axis.get("autoshift")?.asBooleanOrNull() == true || axis.get("shift")?.asDoubleOrNull()?.let { it != 0.0 } == true) {
            return "Shifted axes are not supported."
        }
        if (id != "x" && id != "y" && (nonEmpty(axis.get("scaleanchor")) || nonEmpty(axis.get("constrain")))) {
            return "Fixed-aspect extra axes are not supported."
        }
    }
    return null
}

private val RANGE_SLIDER_KEYS = setOf("visible", "thickness", "range", "autorange", "bgcolor", "bordercolor", "borderwidth")
private val RANGE_SELECTOR_KEYS = setOf(
    "visible", "buttons", "x", "y", "xanchor", "yanchor", "bgcolor", "activecolor", "bordercolor", "borderwidth", "font",
)
private val RANGE_BUTTON_KEYS = setOf("visible", "step", "stepmode", "count", "label", "name", "templateitemname")
private val RANGE_STEPS = setOf("month", "year", "day", "hour", "minute", "second", "all")

private fun rangeSliderVisible(axis: JsonObject): Boolean {
    val slider = axis.get("rangeslider")?.takeUnless(JsonElement::isJsonNull) ?: return false
    return slider.isJsonObject && slider.asJsonObject.get("visible")?.takeUnless(JsonElement::isJsonNull)?.asBooleanOrNull() != false
}

private fun visibleRangeButtons(axis: JsonObject): List<JsonObject> {
    val selector = axis.obj("rangeselector") ?: return emptyList()
    val buttons = selector.get("buttons")?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject }
        .orEmpty()
    if (selector.get("visible")?.asBooleanOrNull() == false) return emptyList()
    return buttons.filter { it.get("visible")?.asBooleanOrNull() != false }
}

/** Why the axis's range slider or selector can't be drawn natively, or null. */
private fun rangeControlReason(id: String, axis: JsonObject, type: PlotAxisType, ids: List<String>): String? {
    axis.get("rangeslider")?.takeUnless(JsonElement::isJsonNull)?.let { element ->
        val slider = element.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Range sliders must be objects."
        if (slider.has("visible") && !slider.get("visible").isJsonNull && slider.get("visible").asBooleanOrNull() == null) {
            return "Range slider visibility must be boolean."
        }
        if (!rangeSliderVisible(axis)) return@let
        if (id != "x" || ids.any { it != "x" && it.startsWith('x') }) return "Range sliders are only supported on a single x axis."
        if (axis.str("side") == "top") return "Range sliders need the x axis at the bottom."
        for (key in slider.keySet()) {
            if (key in RANGE_SLIDER_KEYS) continue
            if (!Regex("""yaxis\d*""").matches(key)) return "Range slider property '$key' is not supported."
            val y = slider.get(key)?.takeUnless(JsonElement::isJsonNull)?.let {
                it.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Range slider y settings must be objects."
            } ?: continue
            if (y.keySet().any { it != "rangemode" && it != "range" } || y.str("rangemode") !in setOf(null, "match")) {
                return "Range sliders can only match the plot's y range."
            }
        }
        slider.get("thickness")?.takeUnless(JsonElement::isJsonNull)?.let {
            if (it.asDoubleOrNull()?.let { t -> t > 0.0 && t <= 1.0 } != true) return "Range slider thickness must be above 0 and at most 1."
        }
        slider.get("borderwidth")?.takeUnless(JsonElement::isJsonNull)?.let {
            if (it.asDoubleOrNull()?.let { w -> w >= 0.0 && w.isFinite() } != true) return "Range slider border width must not be negative."
        }
        if (slider.has("autorange") && !slider.get("autorange").isJsonNull && slider.get("autorange").asBooleanOrNull() == null) {
            return "Range slider autorange must be boolean."
        }
        slider.get("range")?.takeUnless(JsonElement::isJsonNull)?.let {
            if (!it.isJsonArray || it.asJsonArray.size() != 2) return "A range slider range must have two values."
        }
        for (key in listOf("bgcolor", "bordercolor")) {
            slider.get(key)?.takeUnless(JsonElement::isJsonNull)?.let { if (parsePlotColor(it.asStringOrNull()) == null) return "This range slider color is not supported." }
        }
    }
    axis.get("rangeselector")?.takeUnless(JsonElement::isJsonNull)?.let { element ->
        val selector = element.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Range selectors must be objects."
        selector.keySet().firstOrNull { it !in RANGE_SELECTOR_KEYS }?.let { return "Range selector property '$it' is not supported." }
        val buttons = selector.get("buttons")?.takeUnless(JsonElement::isJsonNull)?.let { list ->
            list.takeIf(JsonElement::isJsonArray)?.asJsonArray?.map { it.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return "Range selector buttons must be objects." }
                ?: return "Range selector buttons must be a list."
        }.orEmpty()
        for (button in buttons) {
            button.keySet().firstOrNull { it !in RANGE_BUTTON_KEYS }?.let { return "Range selector button property '$it' is not supported." }
            if ((button.str("step") ?: "month") !in RANGE_STEPS) return "This range selector step is not supported."
            if ((button.str("stepmode") ?: "backward") !in setOf("backward", "todate")) return "This range selector step mode is not supported."
            button.get("count")?.takeUnless(JsonElement::isJsonNull)?.let {
                if (it.asDoubleOrNull()?.let { c -> c >= 0 && c == floor(c) && c < 10_000 } != true) return "Range selector counts must be whole numbers."
            }
        }
        if (visibleRangeButtons(axis).isEmpty()) return@let
        if (id != "x") return "Range selectors are only supported on the main x axis."
        if (type != PlotAxisType.Date) return "Range selectors need a date axis."
    }
    return null
}

/**
 * Follows each axis's `matches` to the axis at the end of the chain, which the matched axes share a range with, or
 * gives a reason plotly.js should draw them instead.
 */
internal fun matchRoots(layout: JsonObject, ids: List<String>): Pair<String?, Map<String, String>> {
    val direct = HashMap<String, String>()
    for (id in ids) {
        val axis = layout.obj(axisLayoutKey(id)) ?: continue
        val element = axis.get("matches")?.takeUnless(JsonElement::isJsonNull) ?: continue
        val target = element.asStringOrNull()
        if (target == null || target == id || !target.startsWith(id[0]) || target !in ids) return "This axis match is not supported." to emptyMap()
        if (nonEmpty(axis.get("overlaying")) || nonEmpty(layout.obj(axisLayoutKey(target))?.get("overlaying"))) {
            return "Matched overlaying axes are not supported." to emptyMap()
        }
        direct[id] = target
    }
    val roots = HashMap<String, String>()
    for (id in ids) {
        var at = id
        val seen = HashSet<String>()
        while (true) {
            if (!seen.add(at)) return "Axis matches must not form a loop." to emptyMap()
            at = direct[at] ?: break
        }
        roots[id] = at
    }
    return null to roots
}

private fun supportedEqualAspect(layout: JsonObject): Boolean? {
    val x = layout.obj("xaxis") ?: JsonObject()
    val y = layout.obj("yaxis") ?: JsonObject()
    if (listOf(x, y).any { axis ->
            (axis.has("scaleanchor") && !axis.get("scaleanchor").isJsonNull && axis.str("scaleanchor") == null) ||
                (axis.has("scaleratio") && axis.get("scaleratio")?.asDoubleOrNull() == null)
        }
    ) return null
    val xAnchor = x.str("scaleanchor")
    val yAnchor = y.str("scaleanchor")
    if (xAnchor == null && yAnchor == null) {
        if (x.has("constrain") || y.has("constrain")) return null
        return false
    }
    val anchored = when {
        xAnchor == "y" && yAnchor == null -> x
        yAnchor == "x" && xAnchor == null -> y
        else -> return null
    }
    if (anchored.str("constrain") != "domain") return null
    if (listOf(x, y).any { it.has("constrain") && it.str("constrain") != "domain" }) return null
    if (listOf(x, y).any { it !== anchored && it.has("scaleratio") }) return null
    if (anchored.has("constraintoward")) return null
    val ratio = anchored.get("scaleratio")?.asDoubleOrNull() ?: 1.0
    if (ratio != 1.0) return null
    if (x.str("type") !in setOf(null, "linear") || y.str("type") !in setOf(null, "linear")) return null
    for (axis in listOf(x, y)) {
        val domainElement = axis.get("domain")?.takeUnless(JsonElement::isJsonNull) ?: continue
        val domain = domainElement.takeIf(JsonElement::isJsonArray)?.asJsonArray ?: return null
        if (domain.size() != 2 || domain[0].asDoubleOrNull() != 0.0 || domain[1].asDoubleOrNull() != 1.0) return null
    }
    return true
}

private fun tracePointCount(trace: JsonObject): Int {
    val x = Values.size(trace.get("x"))
    val y = Values.size(trace.get("y"))
    return when {
        x > 0 && y > 0 -> min(x, y)
        else -> max(x, y)
    }
}

private fun markerReason(trace: JsonObject): String? {
    val marker = trace.obj("marker") ?: return null
    val count = tracePointCount(trace)
    if (marker.has("coloraxis") && !marker.get("coloraxis").isJsonNull && marker.str("coloraxis") == null) {
        return "Marker coloraxis must be a string."
    }
    val sizes = marker.get("size")
    if (sizes != null && !sizes.isJsonNull) {
        val values = Values.of(sizes)
        if (!values.numeric || values.shape != null || values.size !in setOf(1, count) ||
            (0 until values.size).any { values.number(it)?.let { n -> n.isFinite() && n >= 0.0 && n <= 200.0 } != true }
        ) return "Marker sizes must be non-negative numeric values for each point."
        val modeElement = marker.get("sizemode")
        if (modeElement != null && !modeElement.isJsonNull && modeElement.asStringOrNull() == null) {
            return "This marker size mode is not supported."
        }
        val mode = marker.str("sizemode")
            ?: if (sizes.isJsonArray || sizes.isJsonObject) "area" else "diameter"
        if (mode !in setOf("area", "diameter")) return "This marker size mode is not supported."
        val sizeRef = marker.get("sizeref")?.asDoubleOrNull()
        val sizeMin = marker.get("sizemin")?.asDoubleOrNull()
        if (!(sizes.isJsonArray || sizes.isJsonObject) &&
            (marker.has("sizemode") || marker.has("sizeref") || marker.has("sizemin"))
        ) return "Per-point marker sizing options need an array of marker sizes."
        if (marker.has("sizeref") && sizeRef == null || marker.has("sizemin") && sizeMin == null) {
            return "Marker sizing limits must be numeric."
        }
        if (sizeRef != null && (!sizeRef.isFinite() || sizeRef <= 0.0)) return "Marker sizeref must be positive."
        if (sizeMin != null && (!sizeMin.isFinite() || sizeMin < 0.0 || sizeMin > 200.0)) return "Marker sizemin is out of range."
        val ref = sizeRef ?: 1.0
        val minSize = sizeMin ?: 0.0
        if ((0 until values.size).any { index ->
                val value = values.number(index) ?: 0.0
                val rendered = (if (mode == "area") kotlin.math.sqrt(value / ref) else value / ref).coerceAtLeast(minSize)
                !rendered.isFinite() || rendered > 200.0
            }
        ) return "Rendered marker sizes must not exceed 200 px."
    } else if (marker.has("sizemode") || marker.has("sizeref") || marker.has("sizemin")) {
        return "Marker sizing options need explicit marker sizes."
    }

    val symbols = marker.get("symbol")
    if (symbols != null && !symbols.isJsonNull) {
        val values = Values.of(symbols)
        val supported = setOf("circle", "square", "diamond", "cross", "x", "triangle-up", "triangle-down")
        if (values.shape != null || values.size !in setOf(1, count) || (0 until values.size).any { values.string(it) !in supported }) {
            return "This marker symbol is not supported."
        }
    }
    if (marker.has("showscale") && marker.get("showscale")?.asBooleanOrNull() == null) {
        return "Marker showscale must be boolean."
    }
    val colorscale = marker.get("colorscale")
    if (colorscale != null && !colorscale.isJsonNull && colorScaleOf(colorscale) == null) {
        return "This marker color scale is not supported."
    }
    val markerColors = marker.get("color")
    if (markerColors != null && !markerColors.isJsonNull && !markerColors.isJsonPrimitive) {
        val values = Values.of(markerColors)
        if (values.shape != null || values.size !in setOf(1, count)) return "Marker colors must have one value per point."
        val numeric = values.size > 0 && (0 until values.size).all { values.number(it) != null }
        if (!numeric && (0 until values.size).any { parsePlotColor(values.string(it)) == null }) {
            return "Per-point marker colors must be valid colors or numeric values."
        }
    }
    val opacity = marker.get("opacity")
    if (opacity != null && !opacity.isJsonNull) {
        val values = Values.of(opacity)
        if (!values.numeric || values.shape != null || values.size !in setOf(1, count) ||
            (0 until values.size).any { values.number(it)?.let { n -> n.isFinite() && n in 0.0..1.0 } != true }
        ) return "Marker opacity must be between 0 and 1 for each point."
    }
    val cauto = marker.get("cauto")?.asBooleanOrNull() ?: true
    val cmin = marker.get("cmin")?.asDoubleOrNull()
    val cmax = marker.get("cmax")?.asDoubleOrNull()
    if (marker.has("cauto") && marker.get("cauto")?.asBooleanOrNull() == null) return "Marker cauto must be boolean."
    if (marker.has("cmin") && cmin == null || marker.has("cmax") && cmax == null) {
        return "Marker color limits must be numeric."
    }
    if ((!cauto && (cmin == null || cmax == null || !cmin.isFinite() || !cmax.isFinite() || cmax <= cmin)) ||
        (cauto && (cmin != null || cmax != null))
    ) return "Fixed marker color limits need cauto=false and an increasing cmin and cmax."
    if (marker.has("cmid")) return "Marker color midpoints are not supported."
    if (marker.has("reversescale") && marker.get("reversescale")?.asBooleanOrNull() != false) {
        return "Reversed marker color scales are not supported."
    }
    if (nonEmpty(marker.get("line"))) return "Marker outline styling is not supported."
    return null
}

private fun errorBarReason(error: JsonObject?, key: String, traceType: String, count: Int): String? {
    val visible = error?.get("visible")
    if (visible != null && !visible.isJsonNull && visible.asBooleanOrNull() == null) {
        return "$key error-bar visibility must be boolean."
    }
    if (error == null || error.get("visible")?.asBooleanOrNull() == false) return null
    if (traceType !in setOf("scatter", "scattergl")) return "Error bars are only supported on scatter traces."
    val allowed = setOf("visible", "type", "symmetric", "array", "arrayminus", "value", "color", "thickness", "width", "copy_ystyle")
    if (error.keySet().any { it !in allowed }) return "This $key error-bar configuration is not supported."
    if (error.has("type") && !error.get("type").isJsonNull && error.str("type") == null) {
        return "$key error-bar type must be a string."
    }
    if (error.str("type") !in setOf(null, "data")) return "Only data-unit $key error bars are supported."
    if (error.has("copy_ystyle") && error.get("copy_ystyle")?.asBooleanOrNull() == null) {
        return "$key copy_ystyle must be boolean."
    }
    if (error.get("copy_ystyle")?.asBooleanOrNull() == true) return "Copied error-bar styles are not supported."
    val symmetric = error.get("symmetric")?.asBooleanOrNull() ?: true
    if (error.has("symmetric") && error.get("symmetric")?.asBooleanOrNull() == null) {
        return "$key error-bar symmetry must be boolean."
    }
    if (symmetric && error.has("arrayminus")) return "Asymmetric error bars need symmetric=false."
    val array = error.get("array")
    val minus = error.get("arrayminus")
    val value = error.get("value")
    if ((array != null || minus != null) && value != null) return "Specify either $key error arrays or a scalar value."
    if (minus != null && array == null) return "Asymmetric $key errors need positive and negative arrays."
    if (!symmetric && value != null) return "Asymmetric $key errors need positive and negative arrays."
    fun validErrorValues(element: JsonElement): Boolean {
        if (element.isJsonPrimitive && element.asJsonPrimitive.isNumber) {
            return element.asDouble.isFinite() && element.asDouble >= 0.0
        }
        val values = Values.of(element)
        return values.numeric && values.shape == null && values.size in setOf(1, count) &&
            (0 until values.size).all { values.number(it)?.let { n -> n.isFinite() && n >= 0.0 } == true }
    }
    if (array != null && !validErrorValues(array)) return "$key error arrays must contain non-negative numbers for each point."
    if (minus != null && !validErrorValues(minus)) return "$key arrayminus values must contain non-negative numbers for each point."
    if (value != null && !validErrorValues(value)) return "$key error value must be a non-negative number."
    val color = error.get("color")
    if (color != null && !color.isJsonNull &&
        (!color.isJsonPrimitive || !color.asJsonPrimitive.isString || parsePlotColor(color.asString) == null)
    ) return "$key error-bar color is not supported."
    for (field in listOf("thickness", "width")) {
        val number = error.get(field)?.asDoubleOrNull()
        if (error.has(field) && number == null) return "$key error-bar $field must be numeric."
        if (number != null && (!number.isFinite() || number < 0.0 || number > 20.0)) return "$key error-bar $field is out of range."
    }
    return null
}

private fun validHoverToken(token: String): Boolean {
    val split = token.indexOfFirst { it == ':' || it == '|' }
    val field = if (split < 0) token else token.substring(0, split)
    val format = if (split < 0) null else token.substring(split + 1)
    if (!Regex("""[a-zA-Z][a-zA-Z0-9.]*(?:\[\d+])?""").matches(field)) return false
    return when (token.getOrNull(split)) {
        null -> true
        ':' -> field in setOf("x", "y", "z", "value", "percent", "marker.size") && format?.let(::validHoverNumberFormat) == true
        '|' -> field in setOf("x", "y") && format?.let(::validHoverDateFormat) == true
        else -> false
    }
}

private fun validHoverTemplate(template: String): Boolean {
    val tokens = Regex("""%\{([^{}]*)}""").findAll(template).toList()
    if (template.contains("%{") && tokens.isEmpty()) return false
    val openingExtras = Regex("""(?i)<extra>""").findAll(template).count()
    val closingExtras = Regex("""(?i)</extra>""").findAll(template).count()
    val extraMentions = Regex("""(?i)</?extra""").findAll(template).count()
    return openingExtras <= 1 && openingExtras == closingExtras && extraMentions == openingExtras + closingExtras &&
        tokens.all { validHoverToken(it.groupValues[1]) }
}

private fun hoverTemplateFields(template: String): List<String> =
    Regex("""%\{([^{}]*)}""").findAll(template).map { match ->
        match.groupValues[1].substringBefore(':').substringBefore('|')
    }.toList()

private fun hoverTextValues(element: JsonElement?): List<String?>? {
    if (element == null || element.isJsonNull) return null
    val values = Values.of(element)
    return List(values.size) { values.string(it) }
}

private fun hoverCustomData(element: JsonElement?): List<List<String?>>? {
    if (element == null || element.isJsonNull) return null
    val values = Values.of(element)
    val (rows, columns) = values.shape ?: (values.size to 1)
    return List(rows) { row -> List(columns) { column -> values.string(row * columns + column) } }
}

private fun hoverConfig(trace: JsonObject, textValues: List<String?>? = null): PlotHoverConfig {
    val hoverText = trace.get("hovertext")?.takeUnless(JsonElement::isJsonNull)
    return PlotHoverConfig(
        info = trace.str("hoverinfo"),
        templates = hoverTemplates(trace.get("hovertemplate")),
        text = textValues ?: hoverTextValues(hoverText ?: trace.get("text")),
        customData = hoverCustomData(trace.get("customdata")),
    )
}

private fun textPolicy(layout: JsonObject): PlotTextPolicy? {
    val uniform = layout.obj("uniformtext") ?: return if (layout.has("uniformtext") && nonEmpty(layout.get("uniformtext"))) null else PlotTextPolicy()
    if (uniform.keySet().any { it !in setOf("mode", "minsize") }) return null
    val modeValue = uniform.get("mode")
    if (modeValue != null && !modeValue.isJsonNull &&
        (!modeValue.isJsonPrimitive || !modeValue.asJsonPrimitive.isString)
    ) return null
    val mode = uniform.str("mode") ?: "hide"
    if (mode !in setOf("hide", "show")) return null
    val sizeValue = uniform.get("minsize")
    if (sizeValue != null && !sizeValue.isJsonNull && sizeValue.asDoubleOrNull() == null) return null
    val minSize = sizeValue?.asDoubleOrNull()?.toFloat() ?: 12f
    if (!minSize.isFinite() || minSize !in 1f..72f) return null
    return PlotTextPolicy(mode, minSize)
}

private fun validTextData(element: JsonElement?): Boolean = when {
    element == null || element.isJsonNull || element.isJsonPrimitive -> true
    element.isJsonArray -> element.asJsonArray.all(::validTextData)
    element.isJsonObject -> element.asJsonObject.has("dtype") && element.asJsonObject.has("bdata")
    else -> false
}

private fun plotTextConfigReason(trace: JsonObject, type: String): String? {
    if (trace.has("text") && !validTextData(trace.get("text"))) return "Text data must be a scalar, an array, or a Plotly typed array."
    val templates = hoverTemplates(trace.get("texttemplate"))
    if (trace.has("texttemplate") && templates == null) return "This text-template value is not supported."
    if (templates?.any { it != null && !validHoverTemplate(it) } == true) return "This text-template syntax is not supported."
    if (templates?.filterNotNull()?.any { Regex("""(?i)</?extra""").containsMatchIn(it) } == true) {
        return "Hover-only extra sections are not supported in visible text templates."
    }
    val fields = when (type) {
        "scatter", "scattergl", "bar" -> setOf("x", "y", "text", "name", "fullData.name", "customdata")
        "heatmap" -> setOf("x", "y", "z", "text", "name", "fullData.name", "customdata")
        "pie" -> setOf("label", "value", "percent", "text", "name", "fullData.name", "customdata")
        else -> emptySet()
    }
    val referenced = templates.orEmpty().filterNotNull().flatMap(::hoverTemplateFields)
    referenced.firstOrNull { field ->
        val base = if (field.startsWith("customdata[")) "customdata" else field
        base !in fields
    }?.let { return "Text-template field '$it' is not supported for '$type' traces." }
    if (referenced.any { it == "text" } && trace.get("text")?.isJsonNull != false) {
        return "Text template references missing text data."
    }
    if (referenced.any { it == "customdata" || it.startsWith("customdata[") } &&
        trace.get("customdata")?.isJsonNull != false
    ) return "Text template references missing custom data."

    val position = trace.get("textposition")
    if (position != null && !position.isJsonNull) {
        if (!position.isJsonPrimitive || !position.asJsonPrimitive.isString) return "Per-point text positions are not supported."
        val valid = when (type) {
            "scatter", "scattergl" -> setOf(
                "top left", "top center", "top right", "middle left", "middle center", "middle right",
                "bottom left", "bottom center", "bottom right",
            )
            "bar" -> setOf("inside", "outside", "auto", "none")
            "pie" -> setOf("inside", "outside", "auto", "none")
            "heatmap" -> setOf("middle center")
            else -> emptySet()
        }
        if (position.asString !in valid) return "Text position '${position.asString}' is not supported for '$type' traces."
    }
    val textInfo = trace.str("textinfo")
    if (type == "pie" && textInfo != null) {
        val allowed = setOf("label", "value", "percent", "text", "none")
        val tokens = textInfo.split('+')
        if (tokens.isEmpty() || tokens.any { it !in allowed } || ("none" in tokens && tokens.size > 1)) {
            return "Pie text info '$textInfo' is not supported."
        }
    } else if (trace.has("textinfo") && type != "pie") {
        return "Text info is only supported for pie traces."
    }
    val textFont = trace.obj("textfont")
    if (trace.has("textfont") && textFont == null && nonEmpty(trace.get("textfont"))) return "This text-font value is not supported."
    if (textFont != null) {
        if (textFont.keySet().any { it !in setOf("color", "size") }) return "Text-font styling beyond color and size is not supported."
        val color = textFont.get("color")
        if (color != null && !color.isJsonNull &&
            (!color.isJsonPrimitive || !color.asJsonPrimitive.isString || parsePlotColor(color.asString) == null)
        ) return "Per-point or unsupported text-font colors are not supported."
        val size = textFont.get("size")?.asDoubleOrNull()
        if (textFont.has("size") && (size == null || !size.isFinite() || size !in 6.0..48.0)) {
            return "Text-font size must be between 6 and 48."
        }
    }
    if (trace.has("textangle") && trace.get("textangle")?.asDoubleOrNull() != 0.0) return "Rotated text labels are not supported."
    if (listOf("insidetextanchor", "outsidetextfont").any { nonEmpty(trace.get(it)) }) {
        return "Custom text-label anchoring or outside styling is not supported."
    }
    return null
}

private fun plotTextConfig(trace: JsonObject, type: String, values: List<String?>? = hoverTextValues(trace.get("text"))): PlotTextConfig {
    val mode = trace.str("mode") ?: ""
    val enabled = when (type) {
        "scatter", "scattergl" -> "text" in mode
        "heatmap" -> trace.has("text") || trace.has("texttemplate")
        "pie" -> trace.has("text") || trace.has("texttemplate") || trace.has("textinfo") || trace.has("textposition")
        else -> trace.has("text") || trace.has("texttemplate")
    }
    val textFont = trace.obj("textfont")
    return PlotTextConfig(
        enabled = enabled,
        templates = hoverTemplates(trace.get("texttemplate")),
        values = values,
        position = trace.str("textposition") ?: when (type) {
            "scatter", "scattergl" -> "top center"
            "bar", "pie" -> "auto"
            else -> "middle center"
        },
        info = trace.str("textinfo")?.split('+')?.toSet() ?: if (type == "pie") setOf("percent") else emptySet(),
        fontSize = textFont?.get("size")?.asDoubleOrNull()?.toFloat(),
        color = textFont?.get("color")?.asStringOrNull()?.let(::parsePlotColor),
    )
}

/**
 * Returns a user-readable reason when native rendering would ignore a meaningful layout/configuration feature.
 * This is intentionally a targeted capability check, not a blanket rejection of unknown Plotly attributes.
 */
fun plotlyNativeSupportReason(figure: JsonObject): String? {
    val data = figure.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
        ?: return "The figure has no Plotly data array."
    val traces = data.mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject }
    if (traces.size != data.size()) return "A trace is not a Plotly object."
    val layout = figure.obj("layout") ?: JsonObject()
    val hoverMode = hoverMode(layout) ?: return "This hover mode is not supported."
    if (textPolicy(layout) == null) return "This uniform-text policy is not supported."
    if (nonEmpty(layout.get("hoverlabel"))) return "Custom hover-label styling is not supported."
    if (figure.get("frames")?.let { it.isJsonArray && it.asJsonArray.size() > 0 } == true) return "Animation frames are not supported."
    UNSUPPORTED_LAYOUT.firstOrNull { nonEmpty(layout.get(it)) }?.let { return "Layout '$it' is not supported." }
    val axisIds = mutableListOf("x", "y")
    for (key in layout.keySet()) {
        val match = Regex("""([xy])axis(\d+)""").matchEntire(key) ?: continue
        if (!Regex("""[2-9]|[1-9]\d+""").matches(match.groupValues[2])) return "Axis '$key' is not supported."
        if (layout.get(key)?.isJsonObject != true) return "Axis '$key' must be an object."
        axisIds += match.groupValues[1] + match.groupValues[2]
    }
    for (trace in traces) {
        for (letter in listOf("x", "y")) {
            val element = trace.get("${letter}axis")?.takeUnless(JsonElement::isJsonNull) ?: continue
            val id = element.asStringOrNull()?.takeIf { it.startsWith(letter) } ?: return "Trace axis references must be axis ids."
            if (id !in axisIds) return "A trace refers to an axis the layout does not define."
        }
    }
    axisStructureReason(layout, axisIds)?.let { return it }
    val dragmode = layout.str("dragmode")
    if (layout.has("dragmode") && !layout.get("dragmode").isJsonNull &&
        (dragmode == null || dragmode !in setOf("zoom", "pan"))
    ) return "This drag mode is not supported."
    fun axisData(id: String): List<Values> = traces.mapNotNull { trace ->
        val letter = id.take(1)
        if ((trace.str("${letter}axis") ?: letter) != id) return@mapNotNull null
        trace.get(letter)?.let(Values::of)
            ?: if (letter == "x" && trace.str("type") == "box" && !trace.has("x")) {
                Values.ofStrings(listOf(boxName(trace, traces.indexOf(trace))))
            } else null
    }
    val (matchReason, roots) = matchRoots(layout, axisIds)
    matchReason?.let { return it }
    // Matched axes are typed and given categories over all their data, as one axis.
    val ownValues = axisIds.associateWith(::axisData)
    val axisValues = axisIds.associateWith { id -> axisIds.filter { roots[it] == roots[id] }.flatMap(ownValues::getValue) }
    val axisTypes = axisIds.associateWith { id -> axisType(layout.obj(axisLayoutKey(id)) ?: JsonObject(), axisValues.getValue(id)) }
    if (axisIds.any { id -> axisTypes[roots[id]] != axisTypes[id] }) return "Matched axes must have the same type."
    val xTypeForAspect = axisTypes.getValue("x")
    val yTypeForAspect = axisTypes.getValue("y")
    if (supportedEqualAspect(layout) == null) return "This fixed-aspect axis configuration is not supported."
    if (supportedEqualAspect(layout) == true &&
        (xTypeForAspect != PlotAxisType.Linear || yTypeForAspect != PlotAxisType.Linear || axisIds.size > 2)
    ) return "Fixed-aspect axes need linear numeric data on one pair of axes."
    for (id in axisIds) {
        val axis = layout.obj(axisLayoutKey(id)) ?: continue
        if (axis.has("fixedrange") && axis.get("fixedrange")?.asBooleanOrNull() == null) {
            return "Axis fixedrange must be boolean."
        }
        val type = axisTypes.getValue(id)
        val axisLabels = categories(axis, axisValues.getValue(id))
        validAxisTicks(axis, type, axisLabels)?.let { return it }
        rangeControlReason(id, axis, type, axisIds)?.let { return it }
        if (nonEmpty(axis.get("uirevision"))) return "Independent axis revisions are not supported."
    }
    if (nonEmpty(layout.obj("legend")?.get("uirevision"))) return "Independent legend state revisions are not supported."
    if (traces.isEmpty()) return "The figure has no traces."
    val types = traces.map { it.str("type") ?: "scatter" }
    types.firstOrNull { it !in NATIVE_TYPES }?.let { return "Trace type '$it' is not supported." }
    if ("pie" in types && traces.size != 1) return "Pie charts cannot be combined with other traces."
    for ((trace, type) in traces.zip(types)) {
        if (trace.str("coloraxis") != null && type != "heatmap") {
            return "Only heatmap traces use a trace-level color axis."
        }
        if (trace.obj("marker")?.str("coloraxis") != null && type !in setOf("scatter", "scattergl", "bar")) {
            return "Marker color axes are not supported for '$type' traces."
        }
    }
    if (layout.keySet().any { Regex("""coloraxis\d+""").matches(it) }) return "Multiple color axes are not supported."
    val colorAxisRefs = traces.flatMap { trace ->
        listOfNotNull(trace.str("coloraxis"), trace.obj("marker")?.str("coloraxis")).distinct()
    }.distinct()
    if (colorAxisRefs.size > 1) return "Multiple color axes are not supported."
    val sharedColorAxis = colorAxisRefs.singleOrNull()
    if (sharedColorAxis != null) {
        val colorAxis = layout.obj(sharedColorAxis)
            ?: layout.obj("template")?.obj("layout")?.obj(sharedColorAxis)
            ?: return "The shared color axis is missing from the layout."
        val auto = colorAxis.get("cauto")?.asBooleanOrNull() ?: true
        val cmin = colorAxis.get("cmin")?.asDoubleOrNull()
        val cmax = colorAxis.get("cmax")?.asDoubleOrNull()
        if (colorAxis.has("cauto") && colorAxis.get("cauto")?.asBooleanOrNull() == null) {
            return "Shared color-axis cauto must be boolean."
        }
        if (colorAxis.has("cmin") && cmin == null || colorAxis.has("cmax") && cmax == null) {
            return "Shared color-axis limits must be numeric."
        }
        if (!auto && (cmin == null || cmax == null || !cmin.isFinite() || !cmax.isFinite() || cmax <= cmin)) {
            return "A fixed shared color axis needs an increasing cmin and cmax."
        }
        if (nonEmpty(colorAxis.get("cmid"))) return "A shared color midpoint is not supported."
        if (colorAxis.has("reversescale") && colorAxis.get("reversescale")?.asBooleanOrNull() != false) {
            return "Reversed shared color scales are not supported."
        }
        if (nonEmpty(colorAxis.get("colorbar"))) return "Custom color-bar styling is not supported."
        if (colorAxis.has("showscale") && colorAxis.get("showscale")?.asBooleanOrNull() == null) {
            return "Shared color-axis showscale must be boolean."
        }
        val colorscale = colorAxis.get("colorscale")
        if (colorscale != null && !colorscale.isJsonNull && colorScaleOf(colorscale) == null) {
            return "This shared color scale is not supported."
        }
    }
    val heatmapTraces = traces.filter { (it.str("type") ?: "scatter") == "heatmap" }
    if (heatmapTraces.size > 1 && (sharedColorAxis == null || heatmapTraces.any { it.str("coloraxis") != sharedColorAxis })) {
        return "Multiple heatmaps need one shared color axis."
    }
    if ("pie" in types && axisIds.size > 2) return "Pie charts cannot be combined with extra axes."
    val decorationAxes = if ("pie" in types) null else axisIds.associateWith { id ->
        val type = axisTypes.getValue(id)
        PlotRefAxis(type, if (type == PlotAxisType.Category) categories(layout.obj(axisLayoutKey(id)) ?: JsonObject(), axisValues.getValue(id)) else emptyList())
    }
    readPlotDecorations(layout, decorationAxes).first?.let { return it }
    if ("pie" in types && hoverMode !in setOf(PlotHoverMode.Closest, PlotHoverMode.Off)) return "Shared hover modes are not supported for pie charts."
    if (hoverMode != PlotHoverMode.Closest && hoverMode != PlotHoverMode.Off && types.any { it == "box" || it == "heatmap" }) {
        return "Shared hover modes are not supported for box or heatmap traces."
    }
    val barOrientations = mutableSetOf<String>()
    for ((trace, type) in traces.zip(types)) {
        if (trace.has("coloraxis") && !trace.get("coloraxis").isJsonNull && trace.str("coloraxis") == null) {
            return "Trace coloraxis must be a string."
        }
        if (nonEmpty(trace.get("opacity"))) return "Trace-wide opacity is not supported for '$type' traces."
        for (key in listOf("error_x", "error_y")) {
            errorBarReason(trace.obj(key), key, type, tracePointCount(trace))?.let { return it }
            val axisType = axisTypes.getValue(if (key == "error_x") trace.str("xaxis") ?: "x" else trace.str("yaxis") ?: "y")
            if (axisType == PlotAxisType.Category && trace.obj(key)?.get("visible")?.asBooleanOrNull() != false &&
                trace.obj(key)?.let(::nonEmpty) == true
            ) return "Error bars cannot use category axes."
        }
        if (nonEmpty(trace.get("hoverlabel"))) return "Custom hover-label styling is not supported."
        val hoverInfoElement = trace.get("hoverinfo")
        if (hoverInfoElement != null && !hoverInfoElement.isJsonNull &&
            (!hoverInfoElement.isJsonPrimitive || !hoverInfoElement.asJsonPrimitive.isString)
        ) return "This hover-info value is not supported."
        val hoverInfo = trace.str("hoverinfo")
        hoverInfo?.takeUnless(::validHoverInfo)?.let { return "Hover info '$it' is not supported." }
        val hoverInfoFields = when (type) {
            "scatter", "scattergl", "histogram", "box", "bar" -> setOf("x", "y", "text", "name")
            "heatmap" -> setOf("x", "y", "z", "text", "name")
            "pie" -> setOf("label", "value", "percent", "text", "name")
            else -> emptySet()
        }
        hoverInfo?.takeUnless { it in setOf("all", "none", "skip") }?.split('+')
            ?.firstOrNull { it !in hoverInfoFields }
            ?.let { return "Hover info '$it' is not supported for '$type' traces." }
        val templates = hoverTemplates(trace.get("hovertemplate"))
        if (trace.has("hovertemplate") && templates == null) return "This hover-template value is not supported."
        if (templates?.any { it != null && !validHoverTemplate(it) } == true) return "This hover-template syntax is not supported."
        if (type in setOf("histogram", "box") && (templates?.size ?: 0) > 1) return "Per-point hover templates cannot be mapped to aggregated '$type' traces."
        val referencedFields = templates.orEmpty().filterNotNull().flatMap(::hoverTemplateFields).toSet()
        val templateFields = when (type) {
            "scatter", "scattergl" -> setOf("x", "y", "text", "hovertext", "marker.size", "name", "fullData.name", "customdata")
            "bar" -> setOf("x", "y", "text", "hovertext", "name", "fullData.name", "customdata")
            "histogram" -> setOf("x", "y", "name", "fullData.name")
            "box" -> setOf("x", "y", "name", "fullData.name")
            "heatmap" -> setOf("x", "y", "z", "text", "hovertext", "name", "fullData.name", "customdata")
            "pie" -> setOf("label", "value", "percent", "text", "hovertext", "name", "fullData.name", "customdata")
            else -> emptySet()
        }
        referencedFields.firstOrNull { field ->
            val baseField = if (field.startsWith("customdata[")) "customdata" else field
            baseField !in templateFields
        }?.let { return "Hover-template field '$it' is not supported for '$type' traces." }
        val hasHoverText = listOf("hovertext", "text").any { key -> trace.get(key)?.isJsonNull == false }
        val hasCustomData = trace.get("customdata")?.isJsonNull == false
        if (hoverInfo?.split('+')?.contains("text") == true && !hasHoverText) {
            return "Hover info text is missing from '$type' trace data."
        }
        if (referencedFields.any { it == "text" || it == "hovertext" } && !hasHoverText) {
            return "Hover-template text is missing from '$type' trace data."
        }
        if (referencedFields.any { it == "customdata" || it.startsWith("customdata[") } && !hasCustomData) {
            return "Hover-template custom data is missing from '$type' trace data."
        }
        val marker = trace.obj("marker")
        val markerColor = marker?.get("color")?.takeIf { !it.isJsonPrimitive }?.let(Values::of)
        val numericColor = markerColor?.let { values ->
            values.size > 0 && (0 until values.size).all { values.number(it) != null }
        } == true
        val markerAxisName = marker?.str("coloraxis")
        val heatmapSharesScale = markerAxisName != null &&
            heatmapTraces.any { it.str("coloraxis") == markerAxisName }
        val showsScale = marker?.get("showscale")?.asBooleanOrNull()
            ?: sharedColorAxis?.let { name ->
                (layout.obj(name) ?: layout.obj("template")?.obj("layout")?.obj(name))
                    ?.get("showscale")?.asBooleanOrNull()
            }
            ?: true
        val heatmapBarVisible = heatmapSharesScale &&
            heatmapTraces.any { it.get("showscale")?.asBooleanOrNull() != false } &&
            sharedColorAxis?.let { name ->
                (layout.obj(name) ?: layout.obj("template")?.obj("layout")?.obj(name))
                    ?.get("showscale")?.asBooleanOrNull() != false
            } != false
        if (numericColor && showsScale && !heatmapBarVisible) {
            return "Numeric marker colors need a color bar, which is not supported without a shared heatmap scale."
        }
        if (trace.has("customdata") && type !in setOf("scatter", "scattergl", "bar", "heatmap", "pie")) {
            return "Custom hover data is not supported for '$type' traces."
        }
        val customDataElement = trace.get("customdata")
        if (customDataElement != null && !customDataElement.isJsonNull && !customDataElement.isJsonArray &&
            !(customDataElement.isJsonObject && customDataElement.asJsonObject.has("dtype") && customDataElement.asJsonObject.has("bdata"))
        ) return "Custom hover data must be an array."
        plotTextConfigReason(trace, type)?.let { return it }
        when (type) {
            "scatter", "scattergl" -> {
                if (trace.str("fill") !in setOf(null, "none", "tozeroy", "tonexty")) return "This scatter fill mode is not supported."
                if (trace.has("stackgroup")) return "Stacked scatter traces are not supported."
                if (trace.obj("line")?.str("shape") !in setOf(null, "linear")) return "This scatter line shape is not supported."
                markerReason(trace)?.let { return it }
                val marker = trace.obj("marker")
                if (marker?.get("colorbar")?.let(::nonEmpty) == true) return "Custom marker color bars are not supported."
                if (marker?.has("coloraxis") == true && marker.has("colorscale")) {
                    return "A shared marker color axis cannot be combined with a local color scale."
                }
                if (marker?.str("coloraxis") != null && (marker.has("cmin") || marker.has("cmax"))) {
                    return "A shared marker color axis cannot be combined with local color bounds."
                }
            }
            "bar" -> {
                if (trace.has("base") || trace.has("width") || trace.has("offset")) return "Custom bar geometry is not supported."
                markerReason(trace)?.let { return it }
                if (trace.obj("marker")?.has("opacity") == true) {
                    return "Per-point marker opacity is not supported on bars."
                }
                barOrientations += trace.str("orientation") ?: "v"
            }
            "histogram" -> {
                if (trace.has("x") == trace.has("y")) return "This histogram input is not supported."
                if (listOf("histfunc", "histnorm").any { trace.str(it).orEmpty() !in setOf("", "count") }) return "This histogram aggregation is not supported."
                if (trace.obj("cumulative")?.get("enabled")?.asBooleanOrNull() == true) return "Cumulative histograms are not supported."
                if (trace.has("hovertext") || trace.has("text") || trace.has("customdata")) return "Per-sample histogram hover data cannot be mapped to aggregated bins."
                if (marker?.get("color")?.let { !it.isJsonPrimitive } == true || marker?.has("opacity") == true) {
                    return "Per-point histogram marker styling is not supported."
                }
                barOrientations += if (trace.has("y")) "h" else "v"
            }
            "box" -> {
                if ((trace.str("orientation") ?: "v") != "v" || !trace.has("y")) return "Only vertical box plots are supported."
                if (trace.has("q1") || trace.get("notched")?.asBooleanOrNull() == true) return "Precomputed or notched box plots are not supported."
                if (trace.str("boxpoints") in setOf("all", "suspectedoutliers")) return "Individual box-plot points are not supported."
                if (trace.has("hovertext") || trace.has("text")) return "Per-sample box-plot hover text is not supported."
            }
            "heatmap" -> {
                if (!trace.has("z")) return "Heatmap traces need z values."
                if (trace.obj("colorbar")?.let(::nonEmpty) == true) return "Custom heatmap color bars are not supported."
                if (trace.has("zmid")) return "Heatmap color midpoints are not supported."
                if (trace.has("coloraxis") && (trace.has("zmin") || trace.has("zmax"))) {
                    return "Shared color axes cannot be combined with per-trace heatmap bounds."
                }
                if (trace.has("coloraxis") && trace.has("colorscale")) {
                    return "A shared heatmap color axis cannot be combined with a local color scale."
                }
                if (trace.has("reversescale") && trace.get("reversescale")?.asBooleanOrNull() != false) {
                    return "Reversed heatmap color scales are not supported."
                }
                val colorscale = trace.get("colorscale")
                if (colorscale != null && !colorscale.isJsonNull && colorScaleOf(colorscale) == null) {
                    return "This heatmap color scale is not supported."
                }
                if (trace.has("zmin") || trace.has("zmax")) {
                    val low = trace.get("zmin")?.asDoubleOrNull()
                    val high = trace.get("zmax")?.asDoubleOrNull()
                    if (trace.has("zmin") && low == null || trace.has("zmax") && high == null) {
                        return "Heatmap color bounds must be numeric."
                    }
                    if ((low != null && !low.isFinite()) || (high != null && !high.isFinite()) ||
                        (low != null && high != null && high <= low)
                    ) return "Heatmap color bounds must be finite and increasing."
                    val z = Values.of(trace.get("z"))
                    val finite = (0 until z.size).mapNotNull(z::number).filter(Double::isFinite)
                    val effectiveLow = low ?: finite.minOrNull()
                    val effectiveHigh = high ?: finite.maxOrNull()
                    if (effectiveLow != null && effectiveHigh != null && effectiveHigh < effectiveLow) {
                        return "Heatmap color bounds do not contain a valid range."
                    }
                }
                if (trace.has("showscale") && trace.get("showscale")?.asBooleanOrNull() == null) {
                    return "Heatmap showscale must be boolean."
                }
            }
            "pie" -> if (!trace.has("values")) return "Pie traces need values."
        }
    }
    return if (barOrientations.size > 1) "Mixed horizontal and vertical bars are not supported." else null
}

/**
 * Whether [figure] is one the native chart draws faithfully; a structural check, cheap enough for every output.
 * When false, plotly.js draws it.
 */
fun plotlyNativeSupported(figure: JsonObject): Boolean = plotlyNativeSupportReason(figure) == null

// Reading ----------------------------------------------------------------------------------------------------------

/** [figure] read for the native chart, or null when plotly.js should draw it. */
fun plotlyFigure(figure: JsonObject): PlotFigure? = runCatching { readFigure(figure) }.getOrNull()

private fun readMarkerSizes(marker: JsonObject?, count: Int): Pair<Float, FloatArray?> {
    val size = marker?.get("size") ?: return 6f to null
    val values = Values.of(size)
    if (size.isJsonPrimitive) return (values.number(0) ?: 6.0).toFloat() to null
    val mode = marker.str("sizemode") ?: "area"
    val sizeRef = marker.get("sizeref")?.asDoubleOrNull() ?: 1.0
    val minSize = marker.get("sizemin")?.asDoubleOrNull() ?: 0.0
    val sizes = FloatArray(count) { index ->
        val value = values.number(index) ?: values.number(0) ?: 0.0
        val diameter = if (mode == "area") kotlin.math.sqrt(value / sizeRef) else value / sizeRef
        max(diameter, minSize).toFloat()
    }
    return 6f to sizes
}

private fun readMarkerSizeValues(marker: JsonObject?, count: Int): DoubleArray? {
    val size = marker?.get("size")?.takeUnless(JsonElement::isJsonNull) ?: return null
    val values = Values.of(size)
    return DoubleArray(count) { values.number(it) ?: values.number(0) ?: 6.0 }
}

private fun readMarkerSymbols(marker: JsonObject?, count: Int): List<PlotMarkerSymbol>? {
    val element = marker?.get("symbol")?.takeUnless(JsonElement::isJsonNull) ?: return null
    val values = Values.of(element)
    val source = if (element.isJsonPrimitive) 1 else count
    val symbols = List(source) { values.string(it) ?: values.string(0).orEmpty() }
    return symbols.map { symbol ->
        when (symbol) {
            "circle" -> PlotMarkerSymbol.Circle
            "square" -> PlotMarkerSymbol.Square
            "diamond" -> PlotMarkerSymbol.Diamond
            "cross" -> PlotMarkerSymbol.Cross
            "x" -> PlotMarkerSymbol.X
            "triangle-up" -> PlotMarkerSymbol.TriangleUp
            else -> PlotMarkerSymbol.TriangleDown
        }
    }
}

private fun readMarkerOpacities(marker: JsonObject?, count: Int): FloatArray? {
    val element = marker?.get("opacity")?.takeUnless(JsonElement::isJsonNull) ?: return null
    val values = Values.of(element)
    return FloatArray(count) { (values.number(it) ?: values.number(0) ?: 1.0).toFloat() }
}

private fun readErrorBars(error: JsonObject?, count: Int): PlotErrorBars? {
    if (error == null || error.get("visible")?.asBooleanOrNull() == false) return null
    fun values(key: String, fallback: JsonElement? = null): DoubleArray {
        val element = error.get(key) ?: fallback
        if (element == null) return DoubleArray(count)
        if (element.isJsonPrimitive && element.asJsonPrimitive.isNumber) {
            return DoubleArray(count) { element.asDouble }
        }
        val array = Values.of(element)
        return DoubleArray(count) { index -> array.number(index) ?: array.number(0) ?: 0.0 }
    }
    val symmetric = error.get("symmetric")?.asBooleanOrNull() ?: true
    val plus = values("array", error.get("value"))
    val minus = if (symmetric) plus.copyOf() else values("arrayminus")
    return PlotErrorBars(
        positive = plus,
        negative = minus,
        color = error.get("color")?.asStringOrNull()?.let(::parsePlotColor),
        thickness = (error.get("thickness")?.asDoubleOrNull() ?: 1.5).toFloat(),
        capWidth = (error.get("width")?.asDoubleOrNull() ?: 8.0).toFloat(),
    )
}

private fun readFigure(figure: JsonObject): PlotFigure? {
    if (!plotlyNativeSupported(figure)) return null
    val layout = figure.obj("layout") ?: JsonObject()
    val textPolicy = textPolicy(layout) ?: return null
    val template = layout.obj("template")
    val colorway = (layout.get("colorway") ?: template?.obj("layout")?.get("colorway"))
        ?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.mapNotNull { parsePlotColor(it.asStringOrNull()) }
        ?.takeIf { it.isNotEmpty() } ?: DEFAULT_COLORWAY
    val traces = figure.getAsJsonArray("data").map { it.asJsonObject }
    val title = layout.get("title")?.let { if (it.isJsonObject) it.asJsonObject.str("text") else it.asStringOrNull() }?.let(::plainPlotText)
    val showLegendSetting = layout.get("showlegend")?.asBooleanOrNull()

    if (traces.size == 1 && traces[0].str("type") == "pie") {
        val pieDecorations = readPlotDecorations(layout, null).second ?: return null
        val trace = traces.single()
        val rows = Values.of(trace.get("values")).let { v -> DoubleArray(v.size) { v.number(it) ?: Double.NaN } }
        val rowLabels = trace.get("labels")?.let(Values::of)?.let { v -> List(rows.size) { v.string(it) ?: "$it" } }
            ?: List(rows.size) { "$it" }
        // plotly.js sums the rows of each label into one slice (px.pie passes a row per record).
        val sums = LinkedHashMap<String, Double>()
        val firstRow = HashMap<String, Int>()
        rowLabels.forEachIndexed { i, label ->
            firstRow.putIfAbsent(label, i)
            if (rows[i].isFinite()) sums[label] = (sums[label] ?: 0.0) + rows[i] else sums.putIfAbsent(label, 0.0)
        }
        val labels = sums.keys.toList()
        val values = sums.values.toDoubleArray()
        val explicit = trace.obj("marker")?.get("colors")?.let(Values::of)
        val colors = IntArray(labels.size) { i -> explicit?.string(firstRow.getValue(labels[i]))?.let(::parsePlotColor) ?: colorway[i % colorway.size] }
        val sourceTextValues = hoverTextValues(trace.get("text"))
        val sourceHoverText = trace.get("hovertext")?.takeUnless(JsonElement::isJsonNull)?.let(::hoverTextValues) ?: sourceTextValues
        val sourceHover = hoverConfig(trace, sourceHoverText)
        val sourceText = plotTextConfig(trace, "pie", sourceTextValues)
        fun perSliceText(items: List<String?>?): List<String?>? = items?.let { source ->
            if (source.size <= 1) source else labels.map { label -> source.getOrNull(firstRow.getValue(label)) }
        }
        return PlotFigure(
            title,
            PlotAxis(PlotAxisType.Linear, null, emptyList(), null, false),
            PlotAxis(PlotAxisType.Linear, null, emptyList(), null, false),
            listOf(PieTrace(plainPlotText(trace.str("name").orEmpty()), true, trace.str("visible") == "legendonly", labels, values, colors, (trace.get("hole")?.asDoubleOrNull() ?: 0.0).toFloat())
                .also {
                    it.text = sourceText.copy(
                        templates = perSliceText(sourceText.templates),
                        values = perSliceText(sourceText.values),
                    )
                    it.hover = sourceHover.copy(
                        templates = perSliceText(sourceHover.templates),
                        text = perSliceText(sourceHover.text),
                        customData = sourceHover.customData?.let { source ->
                            if (source.size <= 1) source else labels.map { label -> source.getOrNull(firstRow.getValue(label)).orEmpty() }
                        },
                    )
                }),
            showLegendSetting ?: true,
            layout.get("height")?.asDoubleOrNull()?.toInt(),
            hoverMode = hoverMode(layout) ?: PlotHoverMode.Closest,
            textPolicy = textPolicy,
            shapes = pieDecorations.shapes,
            annotations = pieDecorations.annotations,
        )
    }

    // Which axis holds positions (categories, dates) for each trace, to type the axes over every trace's values.
    fun horizontal(trace: JsonObject): Boolean {
        val type = trace.str("type") ?: "scatter"
        return (type == "bar" && trace.str("orientation") == "h") || (type == "histogram" && trace.has("y") && !trace.has("x"))
    }
    fun xAxisOf(trace: JsonObject): String = trace.str("xaxis") ?: "x"
    fun yAxisOf(trace: JsonObject): String = trace.str("yaxis") ?: "y"
    val axisIds = listOf("x", "y") + layout.keySet().mapNotNull { key ->
        Regex("""([xy])axis(\d+)""").matchEntire(key)?.let { it.groupValues[1] + it.groupValues[2] }
    }
    val raw = axisIds.associateWith { mutableListOf<Values>() }
    for (trace in traces) {
        trace.get("x")?.let { raw.getValue(xAxisOf(trace)) += Values.of(it) }
        trace.get("y")?.let { raw.getValue(yAxisOf(trace)) += Values.of(it) }
        // A box with no x sits at its name (or x0) on a category axis.
        if ((trace.str("type") == "box") && !trace.has("x")) raw.getValue(xAxisOf(trace)) += Values.ofStrings(listOf(boxName(trace, traces.indexOf(trace))))
    }
    val axisLayouts = axisIds.associateWith { layout.obj(axisLayoutKey(it)) ?: JsonObject() }
    val roots = matchRoots(layout, axisIds).second
    fun root(id: String): String = roots[id] ?: id
    // Matched axes share a type and categories, found over all their traces.
    val groupRaw = axisIds.associateWith { id -> axisIds.filter { root(it) == root(id) }.flatMap(raw::getValue) }
    val axisTypes = axisIds.associateWith { axisType(axisLayouts.getValue(it), groupRaw.getValue(it)) }
    val axisCategories = axisIds.associateWith { id ->
        val json = axisLayouts.getValue(id).takeIf { it.has("categoryorder") || it.has("categoryarray") } ?: axisLayouts.getValue(root(id))
        if (axisTypes.getValue(id) == PlotAxisType.Category) categories(json, groupRaw.getValue(id)) else emptyList()
    }
    val xType = axisTypes.getValue("x")
    fun coordinates(values: Values, id: String): DoubleArray {
        val type = axisTypes.getValue(id)
        val index = if (type == PlotAxisType.Category) axisCategories.getValue(id).withIndex().associate { it.value to it.index.toDouble() } else emptyMap()
        return DoubleArray(values.size) { i -> coordinate(values, i, type, index) }
    }
    fun xs(trace: JsonObject, count: Int): DoubleArray = trace.get("x")?.let { coordinates(Values.of(it), xAxisOf(trace)) }
        ?: DoubleArray(count) { (trace.get("x0")?.asDoubleOrNull() ?: 0.0) + it * (trace.get("dx")?.asDoubleOrNull() ?: 1.0) }
    fun ys(trace: JsonObject, count: Int): DoubleArray = trace.get("y")?.let { coordinates(Values.of(it), yAxisOf(trace)) }
        ?: DoubleArray(count) { (trace.get("y0")?.asDoubleOrNull() ?: 0.0) + it * (trace.get("dy")?.asDoubleOrNull() ?: 1.0) }

    val sequential = template?.obj("layout")?.obj("colorscale")?.get("sequential")?.let(::colorScaleOf) ?: PlotColorScale.PLASMA
    val read = mutableListOf<PlotTrace>()
    val sharedColorAxisName = traces.asSequence().mapNotNull { trace ->
        trace.str("coloraxis") ?: trace.obj("marker")?.str("coloraxis")
    }.distinct().singleOrNull()
    val sharedColorAxis = sharedColorAxisName?.let { layout.obj(it) ?: template?.obj("layout")?.obj(it) }
    val sharedColorRange = sharedColorAxis?.let { colorAxis ->
        val auto = colorAxis.get("cauto")?.asBooleanOrNull() ?: true
        if (!auto) {
            (colorAxis.get("cmin")?.asDoubleOrNull() ?: return null) to
                (colorAxis.get("cmax")?.asDoubleOrNull() ?: return null)
        } else {
            val values = traces.filter { trace ->
                (trace.str("coloraxis") ?: trace.obj("marker")?.str("coloraxis")) == sharedColorAxisName
            }.flatMap { trace ->
                val type = trace.str("type") ?: "scatter"
                val element = if (type == "heatmap") trace.get("z") else trace.obj("marker")?.get("color")
                val array = Values.of(element)
                (0 until array.size).mapNotNull(array::number).filter(Double::isFinite)
            }
            val low = values.minOrNull()
            val high = values.maxOrNull()
            if (low != null && high != null) low to high else null
        }
    }
    traces.forEachIndexed { index, trace ->
        val type = trace.str("type") ?: "scatter"
        val name = plainPlotText(trace.str("name") ?: "trace $index")
        val legend = trace.get("showlegend")?.asBooleanOrNull() ?: true
        val hidden = trace.str("visible") == "legendonly"
        if (trace.get("visible")?.asBooleanOrNull() == false) return@forEachIndexed
        val before = read.size
        val marker = trace.obj("marker")
        val line = trace.obj("line")
        val markerColorValues = marker?.get("color")?.takeIf { !it.isJsonPrimitive }?.let(Values::of)
        val markerColorNumbers = markerColorValues?.takeIf { values ->
            values.size > 0 && (0 until values.size).all { values.number(it) != null }
        }
        val markerColorAxis = marker?.str("coloraxis")?.let { layout.obj(it) ?: template?.obj("layout")?.obj(it) }
        val base = marker?.get("color")?.asStringOrNull()?.let(::parsePlotColor)
            ?: line?.get("color")?.asStringOrNull()?.let(::parsePlotColor)
            ?: colorway[read.size % colorway.size]
        val scale = (marker?.get("colorscale")?.let(::colorScaleOf)
            ?: markerColorAxis?.get("colorscale")?.let(::colorScaleOf)) ?: sequential
        val markerBounds = when {
            markerColorAxis != null -> sharedColorRange
            marker?.get("cauto")?.asBooleanOrNull() == false ->
                (marker.get("cmin")?.asDoubleOrNull() ?: 0.0) to (marker.get("cmax")?.asDoubleOrNull() ?: 1.0)
            markerColorNumbers != null -> {
                val nums = (0 until markerColorNumbers.size).mapNotNull(markerColorNumbers::number)
                (nums.minOrNull() ?: 0.0) to (nums.maxOrNull() ?: 1.0)
            }
            else -> null
        }
        val pointColors = markerColorValues?.let { values ->
            pointColors(values, scale, markerBounds)?.let { colors ->
                if (colors.size == 1 && tracePointCount(trace) > 1) IntArray(tracePointCount(trace)) { colors[0] } else colors
            }
        }
        val hoverText = (trace.get("hovertext")?.takeUnless(JsonElement::isJsonNull) ?: trace.get("text"))?.let(Values::of)
            ?.let { v -> List(v.size) { v.string(it) } }
        val visibleText = if (trace.get("hovertext")?.takeUnless(JsonElement::isJsonNull) != null) {
            hoverTextValues(trace.get("text"))
        } else {
            hoverText
        }
        when (type) {
            "scatter", "scattergl" -> {
                val count = Values.size(trace.get("y") ?: trace.get("x"))
                val y = ys(trace, count)
                val x = xs(trace, y.size)
                val n = min(x.size, y.size)
                val mode = trace.str("mode") ?: if (n <= 20) "lines+markers" else "lines"
                val fill = when (trace.str("fill")) {
                    "tozeroy" -> PlotFill.ToZeroY
                    "tonexty" -> PlotFill.ToNextY
                    else -> PlotFill.None
                }
                val (markerSize, markerSizes) = readMarkerSizes(marker, n)
                read += LineTrace(
                    name, base, legend, hidden, sourceIndex = index, xs = x.copyOf(n), ys = y.copyOf(n),
                    lines = "lines" in mode, markers = "markers" in mode,
                    lineWidth = (line?.get("width")?.asDoubleOrNull() ?: 2.0).toFloat(),
                    dashed = line?.str("dash").let { it != null && it != "solid" },
                    markerSize = markerSize,
                    pointColors = pointColors?.takeIf { it.size >= n },
                    fill = fill,
                    fillColor = trace.str("fillcolor")?.let(::parsePlotColor) ?: withAlpha(base, 0.5f),
                    hoverText = hoverText,
                    markerSizes = markerSizes,
                    markerSizeValues = readMarkerSizeValues(marker, n),
                    markerSymbols = readMarkerSymbols(marker, n),
                    markerOpacities = readMarkerOpacities(marker, n),
                    errorX = readErrorBars(trace.obj("error_x"), n),
                    errorY = readErrorBars(trace.obj("error_y"), n),
                ).also {
                    it.hover = hoverConfig(trace, hoverText)
                    it.text = plotTextConfig(trace, type, visibleText)
                }
            }
            "bar" -> {
                val horizontal = trace.str("orientation") == "h"
                val count = Values.size(trace.get(if (horizontal) "x" else "y"))
                val position = if (horizontal) ys(trace, count) else xs(trace, count)
                val value = if (horizontal) xs(trace, count) else ys(trace, count)
                val n = min(position.size, value.size)
                read += BarTrace(name, base, legend, hidden, horizontal, position.copyOf(n), value.copyOf(n), pointColors, hoverText)
                    .also {
                        it.hover = hoverConfig(trace, hoverText)
                        it.text = plotTextConfig(trace, type, visibleText)
                    }
            }
            "histogram" -> {
                val horizontal = trace.has("y")
                val axisType = axisTypes.getValue(if (horizontal) yAxisOf(trace) else xAxisOf(trace))
                val raw = if (horizontal) ys(trace, 0) else xs(trace, 0)
                val (positions, counts, width) = histogram(raw, axisType, trace)
                read += BarTrace(name, base, legend, hidden, horizontal, positions, counts, null, null, binWidth = width)
                    .also { it.hover = hoverConfig(trace) }
            }
            "box" -> {
                val y = ys(trace, 0)
                val x = if (trace.has("x")) xs(trace, y.size) else DoubleArray(y.size) { axisCategories.getValue(xAxisOf(trace)).indexOf(boxName(trace, index)).toDouble() }
                val groups = (0 until min(x.size, y.size)).filter { !y[it].isNaN() && !x[it].isNaN() }.groupBy { x[it] }
                val boxes = groups.map { (position, rows) -> boxStats(position, DoubleArray(rows.size) { y[rows[it]] }) }
                read += BoxTrace(name, base, legend, hidden, boxes).also { it.hover = hoverConfig(trace) }
            }
            "heatmap" -> {
                val zValues = Values.of(trace.get("z"))
                val (rows, columns) = zValues.shape ?: return null
                val z = Array(rows) { r -> DoubleArray(columns) { c -> zValues.number(r * columns + c) ?: Double.NaN } }
                val heatScale = trace.get("colorscale")?.let(::colorScaleOf)
                    ?: trace.str("coloraxis")?.let { (layout.obj(it) ?: template?.obj("layout")?.obj(it))?.get("colorscale")?.let(::colorScaleOf) }
                    ?: template?.obj("data")?.getAsJsonArray("heatmap")?.firstOrNull()?.asJsonObject?.get("colorscale")?.let(::colorScaleOf)
                    ?: sequential
                val finite = z.flatMap { row -> row.filter { it.isFinite() } }
                val coloraxis = trace.str("coloraxis")?.let { layout.obj(it) ?: template?.obj("layout")?.obj(it) }
                val bounds = if (coloraxis != null) sharedColorRange else null
                val zMin = bounds?.first ?: trace.get("zmin")?.asDoubleOrNull() ?: finite.minOrNull() ?: 0.0
                val zMax = bounds?.second ?: trace.get("zmax")?.asDoubleOrNull() ?: finite.maxOrNull() ?: 1.0
                read += HeatmapTrace(
                    name, false, hidden,
                    edges(if (trace.has("x")) xs(trace, columns) else DoubleArray(columns) { it.toDouble() }, columns),
                    edges(if (trace.has("y")) ys(trace, rows) else DoubleArray(rows) { it.toDouble() }, rows),
                    z, heatScale, zMin, zMax,
                    showScale = trace.get("showscale")?.asBooleanOrNull()
                        ?: coloraxis?.get("showscale")?.asBooleanOrNull()
                        ?: true,
                ).also {
                    it.hover = hoverConfig(trace, hoverText)
                    it.text = plotTextConfig(trace, type, visibleText)
                }
            }
        }
        read.lastOrNull()?.takeIf { read.size > before }?.let {
            it.xAxis = xAxisOf(trace)
            it.yAxis = yAxisOf(trace)
            it.legendGroup = trace.str("legendgroup")?.takeIf(String::isNotEmpty)
        }
    }
    if (read.isEmpty()) return null

    fun axis(id: String): PlotAxis {
        val json = axisLayouts.getValue(id)
        val type = axisTypes.getValue(id)
        val categories = axisCategories.getValue(id)
        val reversed = json.str("autorange") == "reversed"
        fun rangeOf(owner: JsonObject): ClosedFloatingPointRange<Double>? =
            owner.get("range")?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.takeIf { it.size() == 2 && owner.get("autorange")?.asBooleanOrNull() != true }
                ?.let { r ->
                    val values = Values.of(r)
                    val index = categories.withIndex().associate { it.value to it.index.toDouble() }
                    val a = coordinate(values, 0, if (type == PlotAxisType.Log) PlotAxisType.Linear else type, index)
                    val b = coordinate(values, 1, if (type == PlotAxisType.Log) PlotAxisType.Linear else type, index)
                    if (a.isNaN() || b.isNaN()) null else if (a <= b) a..b else b..a
                }
        val range = rangeOf(json)
        val rangeSlider = json.obj("rangeslider")?.takeIf { id == "x" && rangeSliderVisible(json) }?.let { slider ->
            PlotRangeSlider(
                thickness = slider.get("thickness")?.asDoubleOrNull() ?: 0.15,
                range = rangeOf(slider),
                background = parsePlotColor(slider.str("bgcolor")),
                border = parsePlotColor(slider.str("bordercolor")) ?: 0xFF444444.toInt(),
                borderWidth = slider.get("borderwidth")?.asDoubleOrNull()?.toFloat() ?: 0f,
            )
        }
        val rangeButtons = if (id == "x" && type == PlotAxisType.Date) {
            visibleRangeButtons(json).map { button ->
                val step = button.str("step") ?: "month"
                val count = button.get("count")?.asDoubleOrNull()?.toInt() ?: 1
                PlotRangeButton(
                    label = button.str("label")?.takeIf(String::isNotEmpty)?.let(::plainPlotText) ?: if (step == "all") "all" else "$count${step.first()}",
                    step = step,
                    stepMode = button.str("stepmode") ?: "backward",
                    count = count,
                )
            }
        } else emptyList()
        val axisTitle = json.get("title")?.let { if (it.isJsonObject) it.asJsonObject.str("text") else it.asStringOrNull() }?.let(::plainPlotText)
        val index = categories.withIndex().associate { it.value to it.index.toDouble() }
        val tickValues = json.get("tickvals")?.takeIf(JsonElement::isJsonArray)?.let { element ->
            val values = Values.of(element)
            List(values.size) { i -> coordinate(values, i, type, index) }.takeIf { valuesList -> valuesList.all(Double::isFinite) }
        }
        val tickText = json.get("ticktext")?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.map { it.asStringOrNull() }
        return PlotAxis(
            type, axisTitle, categories, range, reversed,
            // As in plotly.js, y axes on an x axis with a range slider are fixed unless set otherwise.
            json.get("fixedrange")?.asBooleanOrNull()
                ?: (!id.startsWith("x") && rangeSliderVisible(axisLayouts.getValue("x")) && (json.str("anchor") ?: "x") == "x"),
            tickValues,
            tickText,
            json.str("tickformat"),
            json.str("tickprefix").orEmpty(),
            json.str("ticksuffix").orEmpty(),
            id = id,
            domain = json.get("domain")?.takeIf(JsonElement::isJsonArray)?.asJsonArray
                ?.let { (it[0].asDoubleOrNull() ?: 0.0)..(it[1].asDoubleOrNull() ?: 1.0) } ?: 0.0..1.0,
            side = json.str("side") ?: if (id.startsWith("x")) "bottom" else "left",
            overlaying = json.str("overlaying"),
            anchor = json.str("anchor").let { anchor ->
                when (anchor) {
                    "free" -> null
                    null -> if (id.startsWith("x")) "y" else "x"
                    else -> anchor
                }
            },
            position = json.get("position")?.asDoubleOrNull() ?: 0.0,
            showGrid = json.get("showgrid")?.asBooleanOrNull() ?: (json.str("overlaying") == null),
            matches = root(id).takeIf { it != id },
            showTickLabels = json.get("showticklabels")?.asBooleanOrNull() ?: true,
            rangeSlider = rangeSlider,
            rangeButtons = rangeButtons,
        )
    }
    val legendTraces = read.count { it.showLegend && it !is HeatmapTrace }
    val decorations = readPlotDecorations(
        layout,
        axisIds.associateWith { PlotRefAxis(axisTypes.getValue(it), axisCategories.getValue(it)) },
    ).second ?: return null
    return PlotFigure(
        title,
        axis("x"),
        axis("y"),
        read,
        showLegendSetting ?: (legendTraces > 1),
        layout.get("height")?.asDoubleOrNull()?.toInt(),
        layout,
        xType == PlotAxisType.Category,
        PlotInteractionConfig(
            interactive = figure.obj("config")?.get("staticPlot")?.asBooleanOrNull() != true,
            initialMode = when (layout.str("dragmode")) {
                "pan" -> PlotInteractionMode.Pan
                "zoom" -> PlotInteractionMode.BoxZoom
                else -> PlotInteractionMode.Scroll
            },
            scrollZoom = figure.obj("config")?.get("scrollZoom")?.asBooleanOrNull() == true,
        ),
        hoverMode = hoverMode(layout) ?: PlotHoverMode.Closest,
        textPolicy = textPolicy,
        equalAspect = supportedEqualAspect(layout) == true,
        shapes = decorations.shapes,
        annotations = decorations.annotations,
        extraAxes = axisIds.drop(2).map(::axis),
    ).also { plot -> plot.arrange(plot.traces.indices.filter { plot.traces[it].hidden }.toSet()) }
}

private fun boxName(trace: JsonObject, index: Int): String =
    trace.str("name")?.takeIf { it.isNotEmpty() } ?: trace.get("x0")?.asStringOrNull() ?: "trace $index"

/** Plotly's axis autotype: numbers make a linear axis, dates a date axis, anything else categories. */
private fun axisType(json: JsonObject, values: List<Values>): PlotAxisType {
    when (json.str("type")) {
        "linear" -> return PlotAxisType.Linear
        "log" -> return PlotAxisType.Log
        "date" -> return PlotAxisType.Date
        "category", "multicategory" -> return PlotAxisType.Category
    }
    var numbers = 0
    var dates = 0
    var others = 0
    for (v in values) {
        if (v.numeric) {
            numbers += v.size
            continue
        }
        // A sample is enough, as Plotly's autotype samples too.
        val step = max(1, v.size / 1000)
        var i = 0
        while (i < v.size) {
            val s = v.string(i)
            when {
                s == null -> Unit
                s.toDoubleOrNull() != null && v.raw(i) !is String -> numbers++
                s.trim().toDoubleOrNull() != null -> numbers++
                parsePlotDate(s) != null -> dates++
                else -> others++
            }
            i += step
        }
    }
    return when {
        others > 0 -> PlotAxisType.Category
        dates > numbers -> PlotAxisType.Date
        numbers == 0 && dates == 0 -> PlotAxisType.Linear
        dates > 0 && numbers > 0 -> PlotAxisType.Category
        else -> PlotAxisType.Linear
    }
}

private fun categories(json: JsonObject, values: List<Values>): List<String> {
    val order = json.str("categoryorder")
    val explicit = json.get("categoryarray")?.takeIf { order == "array" || order == null }?.let(Values::of)
    val seen = LinkedHashSet<String>()
    explicit?.let { for (i in 0 until it.size) it.string(i)?.let(seen::add) }
    for (v in values) for (i in 0 until v.size) v.string(i)?.let(seen::add)
    return when (order) {
        "category ascending" -> seen.sorted()
        "category descending" -> seen.sortedDescending()
        else -> seen.toList()
    }
}

private fun coordinate(values: Values, i: Int, type: PlotAxisType, categories: Map<String, Double>): Double = when (type) {
    PlotAxisType.Category -> values.string(i)?.let(categories::get) ?: Double.NaN
    PlotAxisType.Date -> values.number(i) ?: values.string(i)?.let(::parsePlotDate) ?: Double.NaN
    PlotAxisType.Log -> (values.number(i) ?: values.string(i)?.trim()?.toDoubleOrNull())?.takeIf { it > 0 }?.let(::log10) ?: Double.NaN
    PlotAxisType.Linear -> values.number(i) ?: values.string(i)?.trim()?.toDoubleOrNull() ?: Double.NaN
}

/** Cell edges from centres: halfway between neighbours, as Plotly places heatmap cells. */
private fun edges(centres: DoubleArray, count: Int): DoubleArray {
    val c = if (centres.size >= count) centres.copyOf(count) else DoubleArray(count) { it.toDouble() }
    if (count == 1) return doubleArrayOf(c[0] - 0.5, c[0] + 0.5)
    return DoubleArray(count + 1) { i ->
        when (i) {
            0 -> c[0] - (c[1] - c[0]) / 2
            count -> c[count - 1] + (c[count - 1] - c[count - 2]) / 2
            else -> (c[i - 1] + c[i]) / 2
        }
    }
}

/** Counts per bin: categories as they are, numbers in `nbinsx`/`xbins` or Plotly-like round bins. Returns centres, counts and the bin width. */
internal fun histogram(values: DoubleArray, type: PlotAxisType, trace: JsonObject): Triple<DoubleArray, DoubleArray, Double> {
    val finite = values.filter { it.isFinite() }
    if (finite.isEmpty()) return Triple(DoubleArray(0), DoubleArray(0), 0.0)
    if (type == PlotAxisType.Category) {
        val counts = finite.groupingBy { it }.eachCount().toSortedMap()
        return Triple(counts.keys.toDoubleArray(), counts.values.map(Int::toDouble).toDoubleArray(), 0.0)
    }
    val horizontal = trace.has("y")
    val bins = trace.obj(if (horizontal) "ybins" else "xbins")
    val lo = finite.min()
    val hi = finite.max()
    val wanted = trace.get(if (horizontal) "nbinsy" else "nbinsx")?.asDoubleOrNull()?.toInt()?.takeIf { it > 0 }
        ?: ceil(min(max(5.0, 2.0 * finite.size.toDouble().pow(1.0 / 3)), 100.0)).toInt()
    val size = bins?.get("size")?.asDoubleOrNull()?.takeIf { it > 0 }
        ?: if (hi == lo) 1.0 else niceStep((hi - lo) / wanted)
    val start = bins?.get("start")?.asDoubleOrNull() ?: (floor(lo / size) * size)
    val end = bins?.get("end")?.asDoubleOrNull() ?: hi
    val count = max(1, floor((end - start) / size).toInt() + 1)
    val counts = DoubleArray(count)
    for (v in finite) {
        val bin = floor((v - start) / size).toInt()
        if (bin in 0 until count) counts[bin]++
    }
    // Trailing empty bins after the data aren't drawn.
    val used = counts.indexOfLast { it > 0 } + 1
    return Triple(DoubleArray(used) { start + size * it + size / 2 }, counts.copyOf(used), size)
}

/** Places the bars: groups side by side, stacks, overlays (`layout.barmode`, `bargap`, `bargroupgap`). */
private fun layoutBars(bars: List<BarTrace>, layout: JsonObject) {
    if (bars.isEmpty()) return
    val mode = layout.str("barmode") ?: "group"
    val gap = layout.get("bargap")?.asDoubleOrNull() ?: 0.2
    val groupGap = layout.get("bargroupgap")?.asDoubleOrNull() ?: 0.0
    // The slot is the smallest distance between positions (1 on a category axis), as Plotly sizes bars.
    val positions = bars.filter { it.binWidth == 0.0 }.flatMap { it.positions.filter(Double::isFinite) }.distinct().sorted()
    val slot = positions.zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull() ?: 1.0
    val grouped = mode == "group" && bars.size > 1
    val visible = bars.size
    val stackUp = HashMap<Double, Double>()
    val stackDown = HashMap<Double, Double>()
    bars.forEachIndexed { index, bar ->
        val n = bar.positions.size
        // Histogram bins touch unless the layout sets a gap.
        val width = if (bar.binWidth > 0) bar.binWidth * (1 - (if (layout.has("bargap")) gap else 0.0)) else slot * (1 - gap)
        val each = if (grouped) width / visible else width
        val start = DoubleArray(n)
        val end = DoubleArray(n)
        val low = DoubleArray(n)
        val high = DoubleArray(n)
        for (i in 0 until n) {
            val centre = bar.positions[i] + if (grouped) -width / 2 + each * (index + 0.5) else 0.0
            val half = each * (1 - (if (grouped) groupGap else 0.0)) / 2
            start[i] = centre - half
            end[i] = centre + half
            val value = bar.values[i]
            if (value.isNaN()) {
                low[i] = Double.NaN
                high[i] = Double.NaN
                continue
            }
            when (mode) {
                "stack", "relative" -> {
                    val key = bar.positions[i]
                    val stack = if (value >= 0 || mode == "stack") stackUp else stackDown
                    val from = stack[key] ?: 0.0
                    low[i] = from
                    high[i] = from + value
                    stack[key] = from + value
                }
                else -> {
                    low[i] = 0.0
                    high[i] = value
                }
            }
        }
        bar.start = start
        bar.end = end
        bar.low = DoubleArray(n) { min(low[it], high[it]) }
        bar.high = DoubleArray(n) { max(low[it], high[it]) }
    }
}

/** Box widths as plotly.js sizes them: half the smallest gap between positions (1 on categories), less `boxgap` and `boxgroupgap`. */
private fun layoutBoxes(boxes: List<BoxTrace>, layout: JsonObject, category: Boolean) {
    if (boxes.isEmpty()) return
    val grouped = (layout.str("boxmode") ?: "overlay") == "group" && boxes.size > 1
    // Grouped boxes share a slot only when they share positions (px.box with a colour).
    val shared = grouped && boxes.map { b -> b.boxes.map { it.position }.toSet() }.zipWithNext { a, b -> a.intersect(b).isNotEmpty() }.any { it }
    val slot = if (category) 1.0 else boxes.flatMap { b -> b.boxes.map { it.position } }.distinct().sorted()
        .zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull() ?: 1.0
    val gap = layout.get("boxgap")?.asDoubleOrNull() ?: 0.3
    val groupGap = layout.get("boxgroupgap")?.asDoubleOrNull() ?: 0.3
    val width = slot * (1 - gap)
    boxes.forEachIndexed { index, box ->
        if (shared) {
            box.halfWidth = width / boxes.size * (1 - groupGap) / 2
            box.offset = -width / 2 + width / boxes.size * (index + 0.5)
        } else {
            box.halfWidth = width * (1 - groupGap) / 2
            box.offset = 0.0
        }
    }
}

/** Plotly's default box: linear quartiles, whiskers to the furthest points within 1.5 IQR, the rest outliers. */
internal fun boxStats(position: Double, values: DoubleArray): BoxStats {
    val sorted = values.sortedArray()
    fun quantile(p: Double): Double {
        // plotly.js's Lib.interp: index p·n − ½, held to the ends.
        val h = p * sorted.size - 0.5
        if (h <= 0) return sorted[0]
        if (h >= sorted.size - 1) return sorted[sorted.size - 1]
        val lo = floor(h).toInt()
        val hi = ceil(h).toInt()
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (h - lo)
    }
    val q1 = quantile(0.25)
    val median = quantile(0.5)
    val q3 = quantile(0.75)
    val iqr = q3 - q1
    val lowFence = q1 - 1.5 * iqr
    val highFence = q3 + 1.5 * iqr
    val inside = sorted.filter { it in lowFence..highFence }
    return BoxStats(
        position, inside.firstOrNull() ?: q1, q1, median, q3, inside.lastOrNull() ?: q3,
        sorted.filter { it < lowFence || it > highFence }.toDoubleArray(), sorted.size,
    )
}

// Values ----------------------------------------------------------------------------------------------------------

/**
 * A data array as Plotly JSON carries it: a JSON list, or plotly.py 6's typed array
 * (`{"dtype": "f8", "bdata": "<base64, little-endian>", "shape": "2, 3"}`).
 */
internal class Values private constructor(
    private val numbers: DoubleArray?,
    private val items: List<Any?>?,
    val shape: Pair<Int, Int>?,
) {
    val size: Int get() = numbers?.size ?: items!!.size
    val numeric: Boolean get() = numbers != null

    fun raw(i: Int): Any? = numbers?.getOrNull(i) ?: items?.getOrNull(i)
    fun number(i: Int): Double? = when (val v = raw(i)) {
        is Double -> v.takeIf { !it.isNaN() }
        else -> null
    }
    fun string(i: Int): String? = when (val v = raw(i)) {
        null -> null
        is Double -> if (v.isNaN()) null else formatNumber(v, 0.0)
        else -> v.toString()
    }

    companion object {
        fun ofStrings(strings: List<String>) = Values(null, strings, null)

        fun size(element: JsonElement?): Int = element?.let { of(it).size } ?: 0

        fun of(element: JsonElement?): Values {
            if (element == null || element.isJsonNull) return Values(DoubleArray(0), null, null)
            if (element.isJsonObject) return typed(element.asJsonObject)
            if (!element.isJsonArray) return Values(null, listOf(element.asStringOrNull()), null)
            val array = element.asJsonArray
            // A list of lists: rows (a heatmap's z).
            if (array.size() > 0 && array.all { it.isJsonArray || it.isJsonObject }) {
                val rows = array.map(::of)
                val columns = rows.maxOf { it.size }
                val flat = ArrayList<Any?>(rows.size * columns)
                for (row in rows) for (c in 0 until columns) flat += row.raw(c)
                return Values(null, flat, rows.size to columns)
            }
            var allNumbers = true
            val items = ArrayList<Any?>(array.size())
            for (item in array) {
                val value: Any? = when {
                    item.isJsonNull -> null
                    item.isJsonPrimitive && item.asJsonPrimitive.isNumber -> item.asDouble
                    item.isJsonPrimitive && item.asJsonPrimitive.isBoolean -> item.asBoolean.toString()
                    item.isJsonPrimitive -> item.asString
                    else -> item.toString()
                }
                if (value != null && value !is Double) allNumbers = false
                items += value
            }
            return if (allNumbers) Values(DoubleArray(items.size) { (items[it] as Double?) ?: Double.NaN }, null, null)
            else Values(null, items, null)
        }

        private fun typed(json: JsonObject): Values {
            val dtype = json.str("dtype") ?: return Values(DoubleArray(0), null, null)
            val bytes = Base64.getDecoder().decode(json.str("bdata").orEmpty())
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val numbers = when (dtype) {
                "i1" -> DoubleArray(bytes.size) { bytes[it].toDouble() }
                "u1" -> DoubleArray(bytes.size) { (bytes[it].toInt() and 0xff).toDouble() }
                "i2" -> DoubleArray(bytes.size / 2) { buffer.getShort(it * 2).toDouble() }
                "u2" -> DoubleArray(bytes.size / 2) { (buffer.getShort(it * 2).toInt() and 0xffff).toDouble() }
                "i4" -> DoubleArray(bytes.size / 4) { buffer.getInt(it * 4).toDouble() }
                "u4" -> DoubleArray(bytes.size / 4) { (buffer.getInt(it * 4).toLong() and 0xffffffffL).toDouble() }
                "i8" -> DoubleArray(bytes.size / 8) { buffer.getLong(it * 8).toDouble() }
                "f4" -> DoubleArray(bytes.size / 4) { buffer.getFloat(it * 4).toDouble() }
                "f8" -> DoubleArray(bytes.size / 8) { buffer.getDouble(it * 8) }
                else -> throw IllegalArgumentException("dtype $dtype")
            }
            val shape = json.get("shape")?.let { s ->
                val dims = (if (s.isJsonArray) s.asJsonArray.map { it.asInt } else s.asString.split(',').map { it.trim().toInt() })
                if (dims.size == 2) dims[0] to dims[1] else null
            }
            return Values(numbers, null, shape)
        }
    }
}

// Colours ---------------------------------------------------------------------------------------------------------

/** plotly.py's default template colours. */
val DEFAULT_COLORWAY = listOf(0xFF636EFA, 0xFFEF553B, 0xFF00CC96, 0xFFAB63FA, 0xFFFFA15A, 0xFF19D3F3, 0xFFFF6692, 0xFFB6E880, 0xFFFF97FF, 0xFFFECB52).map { it.toInt() }

class PlotColorScale(private val stops: List<Pair<Double, Int>>) {
    /** The colour at [t] in 0..1. */
    fun at(t: Double): Int {
        if (t.isNaN()) return 0
        val x = t.coerceIn(0.0, 1.0)
        val upper = stops.indexOfFirst { it.first >= x }.let { if (it <= 0) return stops[max(it, 0)].second else it }
        val (p0, c0) = stops[upper - 1]
        val (p1, c1) = stops[upper]
        val f = if (p1 == p0) 0.0 else (x - p0) / (p1 - p0)
        return mix(c0, c1, f)
    }

    fun reversed(): PlotColorScale = PlotColorScale(stops.map { (position, color) -> (1.0 - position) to color }.reversed())

    companion object {
        val PLASMA = PlotColorScale(
            listOf("#0d0887", "#46039f", "#7201a8", "#9c179e", "#bd3786", "#d8576b", "#ed7953", "#fb9f3a", "#fdca26", "#f0f921")
                .mapIndexed { i, c -> i / 9.0 to parsePlotColor(c)!! },
        )
        val VIRIDIS = PlotColorScale(
            listOf("#440154", "#482878", "#3e4989", "#31688e", "#26828e", "#1f9e89", "#35b779", "#6ece58", "#b5de2b", "#fde725")
                .mapIndexed { i, c -> i / 9.0 to parsePlotColor(c)!! },
        )
    }
}

private fun colorScaleOf(element: JsonElement): PlotColorScale? {
    if (element.isJsonPrimitive) {
        val name = element.asString.lowercase()
        val reversed = name.endsWith("_r")
        val scale = when (name.removeSuffix("_r")) {
            "viridis" -> PlotColorScale.VIRIDIS
            "plasma" -> PlotColorScale.PLASMA
            else -> return null
        }
        return if (reversed) scale.reversed() else scale
    }
    if (!element.isJsonArray) return null
    val stops = element.asJsonArray.map { stop ->
        val pair = stop.takeIf(JsonElement::isJsonArray)?.asJsonArray?.takeIf { it.size() == 2 } ?: return null
        val position = pair[0].asDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
        val color = parsePlotColor(pair[1].asStringOrNull()) ?: return null
        position to color
    }
    if (stops.size < 2 || stops.zipWithNext().any { (a, b) -> b.first < a.first }) return null
    return PlotColorScale(stops)
}

private fun pointColors(
    values: Values,
    scale: PlotColorScale,
    bounds: Pair<Double, Double>? = null,
): IntArray? {
    if (values.size == 0) return null
    if (values.numeric) {
        val finite = (0 until values.size).mapNotNull(values::number)
        val lo = bounds?.first ?: finite.minOrNull() ?: return null
        val hi = bounds?.second ?: finite.maxOrNull() ?: return null
        return IntArray(values.size) { i -> values.number(i)?.let { scale.at(if (hi == lo) 0.5 else (it - lo) / (hi - lo)) } ?: 0 }
    }
    return IntArray(values.size) { parsePlotColor(values.string(it)) ?: 0 }
}

private val NAMED_COLORS = mapOf(
    "black" to 0x000000, "white" to 0xFFFFFF, "red" to 0xFF0000, "green" to 0x008000, "blue" to 0x0000FF,
    "yellow" to 0xFFFF00, "orange" to 0xFFA500, "purple" to 0x800080, "pink" to 0xFFC0CB, "brown" to 0xA52A2A,
    "gray" to 0x808080, "grey" to 0x808080, "cyan" to 0x00FFFF, "magenta" to 0xFF00FF, "lime" to 0x00FF00,
    "navy" to 0x000080, "teal" to 0x008080, "olive" to 0x808000, "maroon" to 0x800000, "silver" to 0xC0C0C0,
    "gold" to 0xFFD700, "crimson" to 0xDC143C, "tomato" to 0xFF6347, "coral" to 0xFF7F50, "salmon" to 0xFA8072,
    "indigo" to 0x4B0082, "violet" to 0xEE82EE, "royalblue" to 0x4169E1, "steelblue" to 0x4682B4,
    "skyblue" to 0x87CEEB, "lightblue" to 0xADD8E6, "darkblue" to 0x00008B, "darkgreen" to 0x006400,
    "darkred" to 0x8B0000, "lightgray" to 0xD3D3D3, "lightgrey" to 0xD3D3D3, "darkgray" to 0xA9A9A9,
    "darkgrey" to 0xA9A9A9, "firebrick" to 0xB22222, "seagreen" to 0x2E8B57, "forestgreen" to 0x228B22,
    "darkorange" to 0xFF8C00, "tan" to 0xD2B48C, "khaki" to 0xF0E68C, "turquoise" to 0x40E0D0,
)

/** A CSS colour as Plotly accepts it (`#rgb`, `#rrggbb`, `rgb()`, `rgba()`, common names) as ARGB; null otherwise. */
fun parsePlotColor(text: String?): Int? {
    val s = text?.trim()?.lowercase() ?: return null
    if (s.startsWith("#")) {
        val hex = s.substring(1)
        return when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("").toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
            6 -> hex.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
            8 -> hex.toLongOrNull(16)?.let { ((it and 0xFF) shl 24 or (it ushr 8)).toInt() }
            else -> null
        }
    }
    if (s.startsWith("rgb")) {
        val parts = s.substringAfter('(').substringBefore(')').split(',').map { it.trim() }
        if (parts.size < 3) return null
        val (r, g, b) = parts.take(3).map { it.removeSuffix("%").toDoubleOrNull()?.toInt()?.coerceIn(0, 255) ?: return null }
        val a = parts.getOrNull(3)?.toDoubleOrNull()?.coerceIn(0.0, 1.0) ?: 1.0
        return ((a * 255).toInt() shl 24) or (r shl 16) or (g shl 8) or b
    }
    if (s == "transparent") return 0
    return NAMED_COLORS[s]?.let { (0xFF000000 or it.toLong()).toInt() }
}

fun withAlpha(color: Int, alpha: Float): Int = ((((color ushr 24) and 0xFF) * alpha).toInt() shl 24) or (color and 0xFFFFFF)

private fun mix(a: Int, b: Int, f: Double): Int {
    fun channel(shift: Int) = (((a shr shift) and 0xFF) + (((b shr shift) and 0xFF) - ((a shr shift) and 0xFF)) * f).toInt()
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

// Ticks and labels ------------------------------------------------------------------------------------------------

class PlotTick(val value: Double, val label: String)

/** A 1, 2 or 5 times a power of ten near [raw]. */
internal fun niceStep(raw: Double): Double {
    if (raw <= 0 || !raw.isFinite()) return 1.0
    val power = 10.0.pow(floor(log10(raw)))
    val fraction = raw / power
    return power * when {
        fraction <= 1 -> 1.0
        fraction <= 2 -> 2.0
        fraction <= 5 -> 5.0
        else -> 10.0
    }
}

/** Ticks for [axis] between [from] and [to], about one per [spacingPx] over [lengthPx]. */
fun plotTicks(axis: PlotAxis, from: Double, to: Double, lengthPx: Float, spacingPx: Float = 90f): List<PlotTick> {
    val lo = min(from, to)
    val hi = max(from, to)
    if (!(hi > lo) || lengthPx <= 0) return emptyList()
    axis.tickValues?.let { values ->
        return values.mapIndexedNotNull { index, value ->
            if (value !in lo..hi) return@mapIndexedNotNull null
            val label = axis.tickText?.getOrNull(index) ?: axis.label(value)
            PlotTick(value, if (axis.tickText != null) axis.decorateTick(label) else label)
        }.take(200)
    }
    val target = max(2, (lengthPx / spacingPx).toInt())
    return when (axis.type) {
        PlotAxisType.Category -> {
            val first = max(0, ceil(lo).toInt())
            val last = min(axis.categories.size - 1, floor(hi).toInt())
            if (last < first) return emptyList()
            val every = max(1, ceil((last - first + 1).toDouble() / target).toInt())
            (first..last step every).map { PlotTick(it.toDouble(), axis.categories[it]) }
        }
        PlotAxisType.Date -> dateTicks(lo, hi, target)
        PlotAxisType.Log -> {
            val decades = hi - lo
            if (decades < 1.5) return linearTicks(10.0.pow(lo), 10.0.pow(hi), target).mapNotNull { t ->
                t.value.takeIf { it > 0 }?.let { PlotTick(log10(it), t.label) }
            }
            val every = max(1, ceil(decades / target).toInt())
            (ceil(lo).toInt()..floor(hi).toInt() step every).map { PlotTick(it.toDouble(), formatNumber(10.0.pow(it), 0.0)) }
        }
        PlotAxisType.Linear -> linearTicks(lo, hi, target)
    }
}

private fun linearTicks(lo: Double, hi: Double, target: Int): List<PlotTick> {
    val step = niceStep((hi - lo) / target)
    val first = ceil(lo / step) * step
    val ticks = mutableListOf<PlotTick>()
    var i = 0
    while (true) {
        val value = first + step * i++
        if (value > hi + step * 1e-9 || ticks.size > 200) break
        val clean = if (abs(value) < step * 1e-9) 0.0 else value
        ticks += PlotTick(clean, formatNumber(clean, step))
    }
    return ticks
}

private val DATE_STEPS = listOf(
    1_000L, 5_000L, 15_000L, 30_000L, 60_000L, 300_000L, 900_000L, 1_800_000L, 3_600_000L, 3 * 3_600_000L,
    6 * 3_600_000L, 12 * 3_600_000L, 86_400_000L, 2 * 86_400_000L, 7 * 86_400_000L, 14 * 86_400_000L,
)

private fun dateTicks(lo: Double, hi: Double, target: Int): List<PlotTick> = runCatching { dateTicksOrThrow(lo, hi, target) }.getOrDefault(emptyList())

private fun dateTicksOrThrow(lo: Double, hi: Double, target: Int): List<PlotTick> {
    val span = hi - lo
    val raw = span / target
    val fixed = DATE_STEPS.firstOrNull { it >= raw }
    if (fixed != null) {
        val first = ceil(lo / fixed) * fixed
        return generateSequence(first) { it + fixed }.takeWhile { it <= hi }.take(200)
            .map { PlotTick(it, formatDate(it, fixed.toDouble())) }.toList()
    }
    // Months or years, on their first day.
    val months = listOf(1, 2, 3, 6, 12, 24, 60, 120, 240, 600).firstOrNull { it * 30.4 * 86_400_000.0 >= raw } ?: 1200
    val start = LocalDateTime.ofEpochSecond(floor(lo / 1000).toLong(), 0, ZoneOffset.UTC).toLocalDate().withDayOfMonth(1)
    var date = if (months >= 12) start.withDayOfYear(1) else start
    val ticks = mutableListOf<PlotTick>()
    while (ticks.size < 200) {
        val ms = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000.0
        if (ms > hi) break
        if (ms >= lo && (months < 12 || date.year % (months / 12) == 0)) ticks += PlotTick(ms, formatDate(ms, months * 30.4 * 86_400_000.0))
        date = date.plusMonths(if (months >= 12) 12 else months.toLong())
    }
    return ticks
}

/** A date for a tick [step] apart (0 for a hover label): times for short steps, months or years for long. */
fun formatDate(ms: Double, step: Double): String = runCatching { formatDateOrThrow(ms, step) }.getOrDefault("")

private fun formatDateOrThrow(ms: Double, step: Double): String {
    if (!ms.isFinite()) return ""
    val time = LocalDateTime.ofEpochSecond(floor(ms / 1000).toLong(), ((ms - floor(ms / 1000) * 1000) * 1_000_000).toInt().coerceIn(0, 999_999_999), ZoneOffset.UTC)
    val pattern = when {
        step == 0.0 -> if (time.toLocalTime().toSecondOfDay() == 0) "MMM d, yyyy" else "MMM d, yyyy, HH:mm:ss"
        step < 60_000 -> "HH:mm:ss"
        step < 86_400_000 -> "HH:mm\nMMM d"
        step < 28 * 86_400_000.0 -> "MMM d\nyyyy"
        step < 365 * 86_400_000.0 -> "MMM\nyyyy"
        else -> "yyyy"
    }
    return time.format(DateTimeFormatter.ofPattern(pattern, java.util.Locale.US))
}

private val DATE_PATTERNS = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss][.SSSSSS][.SSS]"),
)

/** Plotly's date strings (`2024-01-31`, `2024-01-31 12:00`, ISO with `T`, a zone or offset dropped) as epoch ms. */
fun parsePlotDate(text: String): Double? {
    val s = text.trim()
    if (s.length < 7 || !s[0].isDigit() || s[4] != '-') return null
    runCatching { return LocalDate.parse(s).atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000.0 }
    if (s.length == 7) runCatching { return LocalDate.parse("$s-01").atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000.0 }
    val local = s.removeSuffix("Z").replace(Regex("""[+-]\d\d:\d\d$"""), "")
    for (pattern in DATE_PATTERNS) {
        runCatching {
            val t = LocalDateTime.parse(local, pattern)
            return t.toEpochSecond(ZoneOffset.UTC) * 1000.0 + t.nano / 1_000_000.0
        }
    }
    return null
}

/** A number as an axis shows it: as many decimals as [step] needs, thousands as k, M, G (Plotly's `B` style). */
fun formatNumber(value: Double, step: Double): String {
    if (!value.isFinite()) return value.toString()
    val magnitude = abs(value)
    val ref = if (step > 0) step else magnitude
    if (magnitude >= 1e4 && (step == 0.0 || step >= 1000)) {
        val (divisor, suffix) = when {
            magnitude >= 1e12 -> 1e12 to "T"
            magnitude >= 1e9 -> 1e9 to "G"
            magnitude >= 1e6 -> 1e6 to "M"
            else -> 1e3 to "k"
        }
        return trimDecimals(value / divisor, if (step > 0) decimalsFor(step / divisor) else 3) + suffix
    }
    if (step == 0.0 && magnitude != 0.0 && magnitude < 1e-4) return String.format(java.util.Locale.US, "%.3g", value)
    return trimDecimals(value, if (step > 0) decimalsFor(ref) else 4)
}

internal data class PlotHoverValue(val label: String, val number: Double? = null, val axisType: PlotAxisType? = null)

/** Formats the bounded hover-template subset accepted by [plotlyNativeSupportReason]. */
internal fun formatPlotlyHoverTemplate(
    template: String,
    fields: Map<String, PlotHoverValue>,
    customData: List<String?>,
): List<String>? {
    val extra = Regex("""(?is)<extra>(.*?)</extra>""").find(template)
    val body = template.replace(Regex("""(?is)<extra>.*?</extra>"""), "")
    fun format(source: String): String? {
        val token = Regex("""%\{([a-zA-Z][a-zA-Z0-9.]*(?:\[\d+])?)(?::([^{}]*)|\|([^{}]*))?}""")
        val output = StringBuilder()
        var cursor = 0
        for (match in token.findAll(source)) {
            output.append(source, cursor, match.range.first)
            val field = match.groupValues[1]
            val numberSpec = match.groupValues[2].takeIf { it.isNotEmpty() }
            val dateSpec = match.groupValues[3].takeIf { it.isNotEmpty() }
            val customIndex = Regex("""customdata\[(\d+)]""").matchEntire(field)?.groupValues?.get(1)?.toIntOrNull()
            val value = if (field == "customdata") {
                PlotHoverValue(customData.firstOrNull().orEmpty())
            } else if (customIndex != null) {
                PlotHoverValue(customData.getOrNull(customIndex).orEmpty())
            } else fields[field]
            if (value == null) {
                cursor = match.range.last + 1
                continue
            }
            val rendered = when {
                numberSpec == null && dateSpec == null -> value.label
                dateSpec != null && value.axisType == PlotAxisType.Date && value.number != null -> formatPlotlyHoverDate(value.number, dateSpec)
                dateSpec != null -> value.label
                value.axisType == PlotAxisType.Category -> value.label
                numberSpec != null && value.number != null -> formatPlotlyHoverNumber(value.number, numberSpec)
                else -> null
            } ?: ""
            output.append(rendered)
            cursor = match.range.last + 1
        }
        output.append(source, cursor, source.length)
        return output.toString()
    }

    val renderedBody = format(body) ?: return null
    val renderedExtra = extra?.groupValues?.get(1)?.let(::format) ?: if (extra == null) null else return null
    val rendered = buildList {
        add(renderedBody)
        if (!renderedExtra.isNullOrBlank()) add(renderedExtra)
    }.joinToString("\n")
    return plainPlotText(rendered).split('\n').map(String::trim).filter(String::isNotEmpty)
}

internal fun formatPlotlyTextTemplate(
    template: String,
    fields: Map<String, PlotHoverValue>,
    customData: List<String?>,
): String? = formatPlotlyHoverTemplate(template, fields, customData)
    ?.joinToString("\n")
    ?.take(512)

private fun formatPlotlyHoverNumber(value: Double, spec: String): String? {
    val match = Regex("""^\$?(,?)(?:\.(\d{1,2}))?([fFeEgG%sS]?)$""").matchEntire(spec) ?: return null
    val currency = spec.startsWith("$")
    val grouped = match.groupValues[1] == ","
    val precision = match.groupValues[2].toIntOrNull()
    val type = match.groupValues[3].ifEmpty { "g" }
    if (!value.isFinite()) return value.toString()
    if (type == "s" || type == "S") {
        val suffixes = listOf(-24 to "y", -21 to "z", -18 to "a", -15 to "f", -12 to "p", -9 to "n", -6 to "µ", -3 to "m", 0 to "", 3 to "k", 6 to "M", 9 to "G", 12 to "T", 15 to "P", 18 to "E", 21 to "Z", 24 to "Y")
        val exponent = if (value == 0.0) 0 else (floor(log10(abs(value)) / 3).toInt() * 3).coerceIn(-24, 24)
        val scaled = value / 10.0.pow(exponent)
        return trimDecimals(scaled, precision ?: 3) + suffixes.first { it.first == exponent }.second
    }
    val number = if (type == "%") value * 100 else value
    val decimals = precision ?: when (type.firstOrNull()?.lowercaseChar()) {
        'f' -> if (currency) 2 else 6
        '%' -> 2
        else -> 6
    }
    val formatType = when (type) {
        "f", "F", "%" -> "f"
        "e", "E" -> "e"
        "g", "G" -> "g"
        else -> return null
    }
    val grouping = if (grouped && formatType == "f") "," else ""
    val formatted = String.format(Locale.US, "%$grouping.${decimals}$formatType", number)
    val withSuffix = if (type == "%") "$formatted%" else formatted
    return if (currency) {
        if (withSuffix.startsWith("-")) "-\$${withSuffix.drop(1)}" else "\$$withSuffix"
    } else withSuffix
}

private fun formatPlotlyHoverDate(value: Double, spec: String): String? {
    val directives = mapOf(
        'Y' to "uuuu", 'y' to "yy", 'm' to "MM", 'd' to "dd", 'H' to "HH", 'I' to "hh",
        'M' to "mm", 'S' to "ss", 'f' to "SSSSSS", 'L' to "SSS", 'b' to "MMM",
        'B' to "MMMM", 'a' to "EEE", 'A' to "EEEE", 'j' to "DDD", 'p' to "a",
    )
    val pattern = StringBuilder()
    var i = 0
    while (i < spec.length) {
        val c = spec[i++]
        if (c != '%') {
            if (c.isLetter() || c == '\'') pattern.append('\'').append(c).append('\'') else pattern.append(c)
            continue
        }
        if (i >= spec.length) return null
        val directive = spec[i++]
        when (directive) {
            '%' -> pattern.append("'").append('%').append("'")
            'w' -> pattern.append("'").append('\u0001').append("'")
            else -> pattern.append(directives[directive] ?: return null)
        }
    }
    val seconds = floor(value / 1000.0).toLong()
    val nanos = (((value - seconds * 1000.0) * 1_000_000.0).toLong()).coerceIn(0L, 999_999_999L).toInt()
    return runCatching {
        val date = LocalDateTime.ofEpochSecond(seconds, nanos, ZoneOffset.UTC)
        DateTimeFormatter.ofPattern(pattern.toString(), Locale.US).format(date)
            .replace("\u0001", (date.dayOfWeek.value % 7).toString())
    }.getOrNull()
}

private fun decimalsFor(step: Double): Int = if (step >= 1) 0 else min(10, ceil(-log10(step) - 1e-9).toInt())

private fun trimDecimals(value: Double, decimals: Int): String {
    val text = String.format(java.util.Locale.US, "%.${decimals}f", value)
    val trimmed = if ('.' in text) text.trimEnd('0').trimEnd('.') else text
    return if (trimmed == "-0") "0" else trimmed
}

/** Plotly's titles and names may carry a little HTML (`<b>`, `<br>`); shown as plain text. */
fun plainPlotText(text: String): String =
    text.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n").replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")

// JSON helpers ----------------------------------------------------------------------------------------------------

private fun JsonObject.obj(key: String): JsonObject? = get(key)?.takeIf(JsonElement::isJsonObject)?.asJsonObject
private fun JsonObject.str(key: String): String? = get(key)?.asStringOrNull()
private fun JsonElement.asStringOrNull(): String? = takeIf { it.isJsonPrimitive }?.asString
private fun JsonElement.asDoubleOrNull(): Double? = takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
private fun JsonElement.asBooleanOrNull(): Boolean? = takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean

