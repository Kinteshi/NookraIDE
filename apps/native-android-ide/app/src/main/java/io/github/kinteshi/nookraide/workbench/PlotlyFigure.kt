package io.github.kinteshi.nookraide.workbench

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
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
 * scatter, bar, histogram, box and heatmap traces, or one pie. Anything else (subplots, 3D, maps, annotations,
 * animations, error bars and unsupported text semantics) is left to plotly.js: [plotlyFigure] returns null for it.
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
) {
    fun label(value: Double, step: Double = 0.0): String = when (type) {
        PlotAxisType.Category -> categories.getOrNull(value.roundToLong().toInt()) ?: ""
        PlotAxisType.Date -> formatDate(value, step)
        PlotAxisType.Log -> formatNumber(10.0.pow(value), 0.0)
        PlotAxisType.Linear -> formatNumber(value, step)
    }
}

sealed class PlotTrace {
    abstract val name: String
    abstract val color: Int
    abstract val showLegend: Boolean
    /** `visible: "legendonly"`: in the legend, switched off. */
    abstract val hidden: Boolean
    var hover: PlotHoverConfig = PlotHoverConfig()
    var text: PlotTextConfig = PlotTextConfig()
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
) : PlotTrace() {
    /** Ascending x lets long lines be thinned to a minimum and maximum per pixel column. */
    val sortedX: Boolean = (1 until xs.size).all { xs[it].isNaN() || xs[it - 1].isNaN() || xs[it] >= xs[it - 1] }
}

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
) {
    /**
     * Places bars and boxes among the traces not [hidden], as Plotly leaves legend-only traces out of stacks and
     * groups. Writes the traces' geometry; call on the thread that draws them.
     */
    fun arrange(hidden: Set<Int>) {
        val shown = traces.filterIndexed { index, _ -> index !in hidden }
        layoutBars(shown.filterIsInstance<BarTrace>(), layout)
        layoutBoxes(shown.filterIsInstance<BoxTrace>(), layout, categoryX)
    }

    val pie: PieTrace? get() = traces.singleOrNull() as? PieTrace
    val heatmap: HeatmapTrace? get() = traces.firstOrNull { it is HeatmapTrace } as? HeatmapTrace

    /** What autorange shows with [hidden] traces switched off: x then y, padded as Plotly pads them. */
    fun autoRange(
        hidden: Set<Int>,
        respectExplicitRange: Boolean = true,
    ): Pair<ClosedFloatingPointRange<Double>, ClosedFloatingPointRange<Double>> {
        val xr = Extent()
        val yr = Extent()
        var padX = false
        var padY = false
        // Bars and fills start at zero, so there's no margin past it.
        var zeroX = false
        var zeroY = false
        traces.forEachIndexed { index, trace ->
            if (index in hidden) return@forEachIndexed
            when (trace) {
                is LineTrace -> {
                    for (i in trace.xs.indices) if (!trace.ys[i].isNaN()) {
                        xr += trace.xs[i]
                        yr += trace.ys[i]
                    }
                    if (trace.fill != PlotFill.None) {
                        yr += 0.0
                        zeroY = true
                    }
                    padX = padX || trace.markers
                    padY = true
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
                        padX = true
                        zeroX = true
                    } else {
                        padY = true
                        zeroY = true
                    }
                }
                is BoxTrace -> for (box in trace.boxes) {
                    xr += box.position + trace.offset - trace.halfWidth
                    xr += box.position + trace.offset + trace.halfWidth
                    yr += box.min
                    yr += box.max
                    box.outliers.forEach { yr += it }
                    padY = true
                }
                is HeatmapTrace -> {
                    trace.xEdges.forEach { xr += it }
                    trace.yEdges.forEach { yr += it }
                }
                is PieTrace -> Unit
            }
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
        val xRange = x.range.takeIf { respectExplicitRange } ?: xr.range().padded(padX, zeroX, x.type)
        val yRange = y.range.takeIf { respectExplicitRange } ?: yr.range().padded(padY, zeroY, y.type)
        return xRange to yRange
    }

    private class Extent {
        var min = Double.POSITIVE_INFINITY
        var max = Double.NEGATIVE_INFINITY
        operator fun plusAssign(value: Double) {
            if (value.isNaN() || value.isInfinite()) return
            if (value < min) min = value
            if (value > max) max = value
        }
        fun range(): ClosedFloatingPointRange<Double> = if (min > max) 0.0..1.0 else min..max
    }
}

enum class PlotInteractionMode { Scroll, Pan, BoxZoom }

data class PlotInteractionConfig(
    val interactive: Boolean = true,
    val initialMode: PlotInteractionMode = PlotInteractionMode.Scroll,
    val scrollZoom: Boolean = false,
)

// Support ---------------------------------------------------------------------------------------------------------

private val NATIVE_TYPES = setOf("scatter", "scattergl", "bar", "histogram", "box", "heatmap", "pie")
private val UNSUPPORTED_LAYOUT = listOf(
    "annotations", "shapes", "images", "updatemenus", "sliders", "geo", "mapbox", "map", "scene", "polar",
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

private fun validHoverToken(token: String): Boolean {
    val split = token.indexOfFirst { it == ':' || it == '|' }
    val field = if (split < 0) token else token.substring(0, split)
    val format = if (split < 0) null else token.substring(split + 1)
    if (!Regex("""[a-zA-Z][a-zA-Z0-9.]*(?:\[\d+])?""").matches(field)) return false
    return when (token.getOrNull(split)) {
        null -> true
        ':' -> field in setOf("x", "y", "z", "value", "percent") && format?.let(::validHoverNumberFormat) == true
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
    val layout = figure.obj("layout") ?: JsonObject()
    val hoverMode = hoverMode(layout) ?: return "This hover mode is not supported."
    if (textPolicy(layout) == null) return "This uniform-text policy is not supported."
    if (nonEmpty(layout.get("hoverlabel"))) return "Custom hover-label styling is not supported."
    if (figure.get("frames")?.let { it.isJsonArray && it.asJsonArray.size() > 0 } == true) return "Animation frames are not supported."
    UNSUPPORTED_LAYOUT.firstOrNull { nonEmpty(layout.get(it)) }?.let { return "Layout '$it' is not supported." }
    if (layout.keySet().any { Regex("""[xy]axis\d+""").matches(it) }) return "Multiple axes are not supported."
    val dragmode = layout.str("dragmode")
    if (layout.has("dragmode") && !layout.get("dragmode").isJsonNull &&
        (dragmode == null || dragmode !in setOf("zoom", "pan"))
    ) return "This drag mode is not supported."
    for (axisName in listOf("xaxis", "yaxis")) {
        val axis = layout.obj(axisName) ?: continue
        if (nonEmpty(axis.get("matches")) || nonEmpty(axis.get("scaleanchor"))) return "Linked and fixed-aspect axes are not supported."
        if (nonEmpty(axis.get("rangeselector")) || nonEmpty(axis.get("rangeslider"))) return "Axis range controls are not supported."
        if (nonEmpty(axis.get("uirevision"))) return "Independent axis revisions are not supported."
    }
    if (nonEmpty(layout.obj("legend")?.get("uirevision"))) return "Independent legend state revisions are not supported."
    val traces = data.mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject }
    if (traces.size != data.size()) return "A trace is not a Plotly object."
    if (traces.isEmpty()) return "The figure has no traces."
    val types = traces.map { it.str("type") ?: "scatter" }
    types.firstOrNull { it !in NATIVE_TYPES }?.let { return "Trace type '$it' is not supported." }
    if ("pie" in types && traces.size != 1) return "Pie charts cannot be combined with other traces."
    if ("pie" in types && hoverMode !in setOf(PlotHoverMode.Closest, PlotHoverMode.Off)) return "Shared hover modes are not supported for pie charts."
    if (hoverMode != PlotHoverMode.Closest && hoverMode != PlotHoverMode.Off && types.any { it == "box" || it == "heatmap" }) {
        return "Shared hover modes are not supported for box or heatmap traces."
    }
    val barOrientations = mutableSetOf<String>()
    for ((trace, type) in traces.zip(types)) {
        if ((trace.str("xaxis") ?: "x") != "x" || (trace.str("yaxis") ?: "y") != "y") return "Additional trace axes are not supported."
        if (listOf("error_x", "error_y").any { trace.obj(it)?.let { e -> e.get("visible")?.asBooleanOrNull() != false && (e.has("array") || e.has("value")) } == true }) return "Error bars are not supported."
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
            "scatter", "scattergl" -> setOf("x", "y", "text", "hovertext", "name", "fullData.name", "customdata")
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
                if (trace.obj("marker")?.get("size")?.let { !it.isJsonPrimitive } == true) return "Per-point marker sizes are not supported."
            }
            "bar" -> {
                if (trace.has("base") || trace.has("width") || trace.has("offset")) return "Custom bar geometry is not supported."
                barOrientations += trace.str("orientation") ?: "v"
            }
            "histogram" -> {
                if (trace.has("x") == trace.has("y")) return "This histogram input is not supported."
                if (listOf("histfunc", "histnorm").any { trace.str(it).orEmpty() !in setOf("", "count") }) return "This histogram aggregation is not supported."
                if (trace.obj("cumulative")?.get("enabled")?.asBooleanOrNull() == true) return "Cumulative histograms are not supported."
                if (trace.has("hovertext") || trace.has("text") || trace.has("customdata")) return "Per-sample histogram hover data cannot be mapped to aggregated bins."
                barOrientations += if (trace.has("y")) "h" else "v"
            }
            "box" -> {
                if ((trace.str("orientation") ?: "v") != "v" || !trace.has("y")) return "Only vertical box plots are supported."
                if (trace.has("q1") || trace.get("notched")?.asBooleanOrNull() == true) return "Precomputed or notched box plots are not supported."
                if (trace.str("boxpoints") in setOf("all", "suspectedoutliers")) return "Individual box-plot points are not supported."
                if (trace.has("hovertext") || trace.has("text")) return "Per-sample box-plot hover text is not supported."
            }
            "heatmap" -> if (!trace.has("z")) return "Heatmap traces need z values."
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
        )
    }

    // Which axis holds positions (categories, dates) for each trace, to type the axes over every trace's values.
    fun horizontal(trace: JsonObject): Boolean {
        val type = trace.str("type") ?: "scatter"
        return (type == "bar" && trace.str("orientation") == "h") || (type == "histogram" && trace.has("y") && !trace.has("x"))
    }
    val xRaw = mutableListOf<Values>()
    val yRaw = mutableListOf<Values>()
    for (trace in traces) {
        trace.get("x")?.let { xRaw += Values.of(it) }
        trace.get("y")?.let { yRaw += Values.of(it) }
        // A box with no x sits at its name (or x0) on a category axis.
        if ((trace.str("type") == "box") && !trace.has("x")) xRaw += Values.ofStrings(listOf(boxName(trace, traces.indexOf(trace))))
    }
    val xLayout = layout.obj("xaxis") ?: JsonObject()
    val yLayout = layout.obj("yaxis") ?: JsonObject()
    val xType = axisType(xLayout, xRaw)
    val yType = axisType(yLayout, yRaw)
    val xCategories = if (xType == PlotAxisType.Category) categories(xLayout, xRaw) else emptyList()
    val yCategories = if (yType == PlotAxisType.Category) categories(yLayout, yRaw) else emptyList()
    fun coordinates(values: Values, type: PlotAxisType, categories: List<String>): DoubleArray {
        val index = if (type == PlotAxisType.Category) categories.withIndex().associate { it.value to it.index.toDouble() } else emptyMap()
        return DoubleArray(values.size) { i -> coordinate(values, i, type, index) }
    }
    fun xs(trace: JsonObject, count: Int): DoubleArray = trace.get("x")?.let { coordinates(Values.of(it), xType, xCategories) }
        ?: DoubleArray(count) { (trace.get("x0")?.asDoubleOrNull() ?: 0.0) + it * (trace.get("dx")?.asDoubleOrNull() ?: 1.0) }
    fun ys(trace: JsonObject, count: Int): DoubleArray = trace.get("y")?.let { coordinates(Values.of(it), yType, yCategories) }
        ?: DoubleArray(count) { (trace.get("y0")?.asDoubleOrNull() ?: 0.0) + it * (trace.get("dy")?.asDoubleOrNull() ?: 1.0) }

    val sequential = template?.obj("layout")?.obj("colorscale")?.get("sequential")?.let(::colorScaleOf) ?: PlotColorScale.PLASMA
    val read = mutableListOf<PlotTrace>()
    traces.forEachIndexed { index, trace ->
        val type = trace.str("type") ?: "scatter"
        val name = plainPlotText(trace.str("name") ?: "trace $index")
        val legend = trace.get("showlegend")?.asBooleanOrNull() ?: true
        val hidden = trace.str("visible") == "legendonly"
        if (trace.get("visible")?.asBooleanOrNull() == false) return@forEachIndexed
        val marker = trace.obj("marker")
        val line = trace.obj("line")
        val base = marker?.get("color")?.asStringOrNull()?.let(::parsePlotColor)
            ?: line?.get("color")?.asStringOrNull()?.let(::parsePlotColor)
            ?: colorway[read.size % colorway.size]
        val scale = (marker?.get("colorscale")?.let(::colorScaleOf)
            ?: marker?.str("coloraxis")?.let { layout.obj(it)?.get("colorscale")?.let(::colorScaleOf) }) ?: sequential
        val pointColors = marker?.get("color")?.takeIf { !it.isJsonPrimitive }?.let { pointColors(Values.of(it), scale) }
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
                read += LineTrace(
                    name, base, legend, hidden, x.copyOf(n), y.copyOf(n),
                    lines = "lines" in mode, markers = "markers" in mode,
                    lineWidth = (line?.get("width")?.asDoubleOrNull() ?: 2.0).toFloat(),
                    dashed = line?.str("dash").let { it != null && it != "solid" },
                    markerSize = (marker?.get("size")?.asDoubleOrNull() ?: 6.0).toFloat(),
                    pointColors = pointColors?.takeIf { it.size >= n },
                    fill = fill,
                    fillColor = trace.str("fillcolor")?.let(::parsePlotColor) ?: withAlpha(base, 0.5f),
                    hoverText = hoverText,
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
                val axisType = if (horizontal) yType else xType
                val raw = if (horizontal) ys(trace, 0) else xs(trace, 0)
                val (positions, counts, width) = histogram(raw, axisType, trace)
                read += BarTrace(name, base, legend, hidden, horizontal, positions, counts, null, null, binWidth = width)
                    .also { it.hover = hoverConfig(trace) }
            }
            "box" -> {
                val y = ys(trace, 0)
                val x = if (trace.has("x")) xs(trace, y.size) else DoubleArray(y.size) { xCategories.indexOf(boxName(trace, index)).toDouble() }
                val groups = (0 until min(x.size, y.size)).filter { !y[it].isNaN() && !x[it].isNaN() }.groupBy { x[it] }
                val boxes = groups.map { (position, rows) -> boxStats(position, DoubleArray(rows.size) { y[rows[it]] }) }
                read += BoxTrace(name, base, legend, hidden, boxes).also { it.hover = hoverConfig(trace) }
            }
            "heatmap" -> {
                val zValues = Values.of(trace.get("z"))
                val (rows, columns) = zValues.shape ?: return null
                val z = Array(rows) { r -> DoubleArray(columns) { c -> zValues.number(r * columns + c) ?: Double.NaN } }
                val heatScale = trace.get("colorscale")?.let(::colorScaleOf)
                    ?: trace.str("coloraxis")?.let { layout.obj(it)?.get("colorscale")?.let(::colorScaleOf) }
                    ?: template?.obj("data")?.getAsJsonArray("heatmap")?.firstOrNull()?.asJsonObject?.get("colorscale")?.let(::colorScaleOf)
                    ?: sequential
                val finite = z.flatMap { row -> row.filter { it.isFinite() } }
                val coloraxis = trace.str("coloraxis")?.let { layout.obj(it) }
                val zMin = trace.get("zmin")?.asDoubleOrNull() ?: coloraxis?.get("cmin")?.asDoubleOrNull() ?: finite.minOrNull() ?: 0.0
                val zMax = trace.get("zmax")?.asDoubleOrNull() ?: coloraxis?.get("cmax")?.asDoubleOrNull() ?: finite.maxOrNull() ?: 1.0
                read += HeatmapTrace(
                    name, false, hidden,
                    edges(if (trace.has("x")) xs(trace, columns) else DoubleArray(columns) { it.toDouble() }, columns),
                    edges(if (trace.has("y")) ys(trace, rows) else DoubleArray(rows) { it.toDouble() }, rows),
                    z, heatScale, zMin, zMax,
                ).also {
                    it.hover = hoverConfig(trace, hoverText)
                    it.text = plotTextConfig(trace, type, visibleText)
                }
            }
        }
    }
    if (read.isEmpty()) return null

    fun axis(json: JsonObject, type: PlotAxisType, categories: List<String>): PlotAxis {
        val reversed = json.str("autorange") == "reversed"
        val range = json.get("range")?.takeIf(JsonElement::isJsonArray)?.asJsonArray?.takeIf { it.size() == 2 && json.get("autorange")?.asBooleanOrNull() != true }
            ?.let { r ->
                val values = Values.of(r)
                val index = categories.withIndex().associate { it.value to it.index.toDouble() }
                val a = coordinate(values, 0, if (type == PlotAxisType.Log) PlotAxisType.Linear else type, index)
                val b = coordinate(values, 1, if (type == PlotAxisType.Log) PlotAxisType.Linear else type, index)
                if (a.isNaN() || b.isNaN()) null else if (a <= b) a..b else b..a
            }
        val axisTitle = json.get("title")?.let { if (it.isJsonObject) it.asJsonObject.str("text") else it.asStringOrNull() }?.let(::plainPlotText)
        return PlotAxis(type, axisTitle, categories, range, reversed, json.get("fixedrange")?.asBooleanOrNull() == true)
    }
    val legendTraces = read.count { it.showLegend && it !is HeatmapTrace }
    return PlotFigure(
        title,
        axis(xLayout, xType, xCategories),
        axis(yLayout, yType, yCategories),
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
    if (element.isJsonPrimitive) return when (element.asString.lowercase().removeSuffix("_r")) {
        "viridis" -> PlotColorScale.VIRIDIS
        "plasma" -> PlotColorScale.PLASMA
        else -> null
    }
    if (!element.isJsonArray) return null
    val stops = element.asJsonArray.mapNotNull { stop ->
        val pair = stop.takeIf(JsonElement::isJsonArray)?.asJsonArray?.takeIf { it.size() == 2 } ?: return@mapNotNull null
        val color = parsePlotColor(pair[1].asStringOrNull()) ?: return@mapNotNull null
        pair[0].asDouble to color
    }
    return if (stops.size >= 2) PlotColorScale(stops) else null
}

private fun pointColors(values: Values, scale: PlotColorScale): IntArray? {
    if (values.size == 0) return null
    if (values.numeric) {
        val finite = (0 until values.size).mapNotNull(values::number)
        val lo = finite.minOrNull() ?: return null
        val hi = finite.maxOrNull() ?: return null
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

