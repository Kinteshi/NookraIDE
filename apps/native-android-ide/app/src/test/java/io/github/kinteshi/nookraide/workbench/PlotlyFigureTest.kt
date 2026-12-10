package io.github.kinteshi.nookraide.workbench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Figures from plotly.py 7.2 (`fig.to_json()`), in test resources under `plotly/`. */
class PlotlyFigureTest {
    private fun json(name: String): JsonObject =
        JsonParser.parseString(javaClass.classLoader!!.getResourceAsStream("plotly/$name.json")!!.bufferedReader().readText()).asJsonObject

    private fun figure(name: String): PlotFigure = plotlyFigure(json(name)).also { assertNotNull(name, it) }!!

    @Test
    fun nativeSupportReportsUnsupportedInteractionFeaturesPrecisely() {
        val fixedAxes = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[3,4]}],"layout":{"xaxis":{"fixedrange":true},"yaxis":{"fixedrange":true},"dragmode":"zoom","uirevision":"run-1"}}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(fixedAxes))
        val parsed = plotlyFigure(fixedAxes)!!
        assertTrue(parsed.x.fixedRange && parsed.y.fixedRange)
        assertEquals(PlotInteractionMode.BoxZoom, parsed.interaction.initialMode)

        val scrollZoom = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[3,4]}],"config":{"scrollZoom":true}}""",
        ).asJsonObject
        assertTrue(plotlyFigure(scrollZoom)!!.interaction.scrollZoom)
        val staticPlot = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[3,4]}],"config":{"staticPlot":true}}""",
        ).asJsonObject
        assertFalse(plotlyFigure(staticPlot)!!.interaction.interactive)

        val rangeSlider = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2]}],"layout":{"xaxis":{"rangeslider":{"visible":true}}}}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(rangeSlider))
        val selection = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2]}],"layout":{"dragmode":"select"}}""",
        ).asJsonObject
        assertEquals("This drag mode is not supported.", plotlyNativeSupportReason(selection))
        val staticUnsupported = JsonParser.parseString(
            """{"data":[{"type":"scatter3d","x":[1],"y":[2]}],"config":{"staticPlot":true}}""",
        ).asJsonObject
        assertNotNull(plotlyNativeSupportReason(staticUnsupported))
        assertNull(plotlyNativeSupportReason(json("heatmap")))
        assertTrue(plotlyFigure(json("heatmap"))!!.equalAspect)
        val area = equalAspectArea(Rect(0f, 0f, 200f, 100f), 0.0..4.0, 0.0..4.0)
        assertEquals(Rect(50f, 0f, 150f, 100f), area)
    }

    @Test
    fun rendersExplicitAxisTicksUnitsAndFormatting() {
        val source = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[0.125,0.25]}],"layout":{"xaxis":{"tickmode":"array","tickvals":[1,2],"ticktext":["low","high"],"tickprefix":"[","ticksuffix":"]"},"yaxis":{"tickformat":".1%"}}}""",
        ).asJsonObject
        val parsed = plotlyFigure(source)!!
        assertEquals(listOf(1.0, 2.0), parsed.x.tickValues)
        assertEquals(listOf("[low]", "[high]"), plotTicks(parsed.x, 0.0, 3.0, 300f).map { it.label })
        assertEquals("12.5%", parsed.y.label(0.125))

        val invalid = source.deepCopy().also {
            it.getAsJsonObject("layout").getAsJsonObject("yaxis").addProperty("tickformat", "%Q")
        }
        assertEquals("This axis tick format is not supported for this axis type.", plotlyNativeSupportReason(invalid))
    }

    @Test
    fun appliesSharedColorLimitsToEveryHeatmap() {
        val source = JsonParser.parseString(
            """{"data":[{"type":"heatmap","coloraxis":"coloraxis","z":[[0,10]]},{"type":"heatmap","coloraxis":"coloraxis","z":[[100,200]]}],"layout":{"coloraxis":{"cauto":false,"cmin":0,"cmax":200,"colorscale":[[0,"#000000"],[1,"#ffffff"]],"showscale":false}}}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(source))
        val heatmaps = plotlyFigure(source)!!.traces.filterIsInstance<HeatmapTrace>()
        assertEquals(2, heatmaps.size)
        assertTrue(heatmaps.all { it.zMin == 0.0 && it.zMax == 200.0 && !it.showScale })

        val invalid = source.deepCopy().also {
            it.getAsJsonObject("layout").getAsJsonObject("coloraxis").addProperty("cmax", -1)
        }
        assertEquals("A fixed shared color axis needs an increasing cmin and cmax.", plotlyNativeSupportReason(invalid))

        val automatic = JsonParser.parseString(
            """{"data":[{"type":"heatmap","coloraxis":"coloraxis","z":[[0,10]]},{"type":"heatmap","coloraxis":"coloraxis","z":[[100,200]]}],"layout":{"coloraxis":{"colorscale":"viridis"}}}""",
        ).asJsonObject
        val automaticHeatmaps = plotlyFigure(automatic)!!.traces.filterIsInstance<HeatmapTrace>()
        assertTrue(automaticHeatmaps.all { it.zMin == 0.0 && it.zMax == 200.0 })

        val mixed = JsonParser.parseString(
            """{"data":[{"type":"scatter","mode":"markers","x":[0,1],"y":[1,2],"marker":{"coloraxis":"coloraxis","color":[0,100],"showscale":false}},{"type":"heatmap","coloraxis":"coloraxis","z":[[50,200]]}],"layout":{"coloraxis":{"cauto":false,"cmin":0,"cmax":200,"colorscale":[[0,"#000000"],[1,"#ffffff"]],"showscale":false}}}""",
        ).asJsonObject
        val mapped = plotlyFigure(mixed)!!
        val markerColors = (mapped.traces.first() as LineTrace).pointColors!!
        assertEquals(0xFF000000.toInt(), markerColors[0])
        assertEquals(0xFF7F7F7F.toInt(), markerColors[1])
    }

    @Test
    fun readsMarkerSizingSymbolsOpacityAndErrorBars() {
        val source = JsonParser.parseString(
            """{"data":[{"type":"scatter","mode":"markers","x":[1,2],"y":[3,4],"marker":{"size":[4,9],"sizemode":"area","symbol":["circle","diamond"],"opacity":[0.25,1]},"error_y":{"array":[1,2],"arrayminus":[0.5,1],"symmetric":false}}]}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(source))
        val trace = plotlyFigure(source)!!.traces.single() as LineTrace
        assertEquals(2f, trace.markerSizes!![0], 0f)
        assertEquals(3f, trace.markerSizes[1], 0f)
        assertEquals(listOf(PlotMarkerSymbol.Circle, PlotMarkerSymbol.Diamond), trace.markerSymbols)
        assertEquals(0.25f, trace.markerOpacities!![0], 0f)
        assertEquals(0.5, trace.errorY!!.negative[0], 0.0)
        assertEquals(2.0, trace.errorY.positive[1], 0.0)

        val invalid = source.deepCopy().also {
            it.getAsJsonArray("data").first().asJsonObject.getAsJsonObject("marker").addProperty("opacity", 2)
        }
        assertEquals("Marker opacity must be between 0 and 1 for each point.", plotlyNativeSupportReason(invalid))
    }

    @Test
    fun unsupportedFixedAspectAndTickInputsKeepTheWebViewFallback() {
        val ratio = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[3,4]}],"layout":{"xaxis":{"scaleanchor":"y","scaleratio":2,"constrain":"domain"}}}""",
        ).asJsonObject
        assertEquals("This fixed-aspect axis configuration is not supported.", plotlyNativeSupportReason(ratio))

        val badTicks = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":["a","b"],"y":[1,2]}],"layout":{"xaxis":{"tickmode":"array","tickvals":[1,2]}}}""",
        ).asJsonObject
        assertEquals("Custom tick values do not match this axis type.", plotlyNativeSupportReason(badTicks))
    }

    @Test
    fun chartStatePersistsOnlyWhenUirevisionMatchesAndTracksTraceUids() {
        val first = JsonParser.parseString(
            """{"data":[{"uid":"a","type":"scatter","name":"a","visible":"legendonly","x":[1],"y":[2]},{"uid":"b","type":"scatter","name":"b","x":[2],"y":[3]}],"layout":{"uirevision":"run-1"}}""",
        ).asJsonObject
        val firstFigure = plotlyFigure(first)!!
        val state = PlotlyInteractionState()
        state.updateFigure(first, firstFigure)
        state.hidden = setOf(1)
        state.view = PlotView(1.0..2.0, 3.0..4.0)
        state.applySelection(setOf(PlotPointIdentity("b", 0)))

        val reordered = JsonParser.parseString(
            """{"data":[{"uid":"b","type":"scatter","name":"b","x":[3],"y":[4]},{"uid":"a","type":"scatter","name":"a","visible":"legendonly","x":[1],"y":[2]}],"layout":{"uirevision":"run-1"}}""",
        ).asJsonObject
        state.updateFigure(reordered, plotlyFigure(reordered)!!)
        assertEquals(setOf(0), state.hidden)
        assertEquals(PlotView(1.0..2.0, 3.0..4.0), state.view)
        assertEquals(setOf(PlotPointIdentity("b", 0)), state.selectedPoints)
        assertEquals("b", state.traceKey((plotlyFigure(reordered)!!.traces.first() as LineTrace).sourceIndex))

        val newRevision = reordered.deepCopy().also { it.getAsJsonObject("layout").addProperty("uirevision", "run-2") }
        state.updateFigure(newRevision, plotlyFigure(newRevision)!!)
        assertEquals(setOf(1), state.hidden)
        assertTrue(state.selectedPoints.isEmpty())
        assertNull(state.view)
    }

    @Test
    fun selectsOriginalPointIdentitiesInsideBoxAndLassoRegions() {
        val points = listOf(
            PlotSelectionPoint(PlotPointIdentity("trace-a", 3), Offset(2f, 2f)),
            PlotSelectionPoint(PlotPointIdentity("trace-a", 8), Offset(10f, 2f)),
            PlotSelectionPoint(PlotPointIdentity("trace-b", 1), Offset(3f, 4f)),
            PlotSelectionPoint(PlotPointIdentity("trace-b", 4), Offset(12f, 5f)),
        )
        assertEquals(
            setOf(PlotPointIdentity("trace-a", 3), PlotPointIdentity("trace-a", 8)),
            pointsInRectangle(points, Rect(0f, 0f, 11f, 3f)),
        )
        assertEquals(
            setOf(PlotPointIdentity("trace-a", 3), PlotPointIdentity("trace-b", 1)),
            pointsInLasso(points, listOf(Offset(0f, 0f), Offset(6f, 0f), Offset(3f, 7f))),
        )
        assertEquals(
            PlotPointIdentity("trace-b", 1),
            closestSelectionPoint(points, Offset(3f, 4f), 1f),
        )
        assertNull(closestSelectionPoint(points, Offset(30f, 30f), 1f))
    }

    @Test
    fun selectionCanBeAddedToggledAndCleared() {
        val first = PlotPointIdentity("trace", 2)
        val second = PlotPointIdentity("trace", 5)
        val state = PlotlyInteractionState()
        state.applySelection(setOf(first))
        state.applySelection(setOf(second), add = true)
        assertEquals(setOf(first, second), state.selectedPoints)
        state.applySelection(setOf(first), toggle = true)
        assertEquals(setOf(second), state.selectedPoints)
        state.clearSelection()
        assertTrue(state.selectedPoints.isEmpty())
    }

    @Test
    fun autoscaleCanIgnoreExplicitAxisRanges() {
        val json = JsonParser.parseString(
            """{"data":[{"type":"scatter","mode":"markers","x":[1,2],"y":[3,4]}],"layout":{"xaxis":{"range":[0,10]}}}""",
        ).asJsonObject
        val figure = plotlyFigure(json)!!
        assertEquals(0.0, figure.autoRange(emptySet()).first.start, 0.0)
        assertTrue(figure.autoRange(emptySet(), respectExplicitRange = false).first.endInclusive < 3.0)
    }

    @Test
    fun readsHoverModesAndPerPointTemplateData() {
        val source = JsonParser.parseString(
            """{"data":[{"type":"scatter","name":"series","x":[1,2],"y":[3,4],"hovertext":["first","second"],"customdata":[["a",10],["b",20]],"hoverinfo":"none","hovertemplate":"%{x:.1f} %{text} %{customdata[1]}<extra>%{fullData.name}</extra>"}],"layout":{"hovermode":"x unified"}}""",
        ).asJsonObject

        assertNull(plotlyNativeSupportReason(source))
        val parsed = plotlyFigure(source)!!
        val trace = parsed.traces.single()
        assertEquals(PlotHoverMode.XUnified, parsed.hoverMode)
        assertEquals("none", trace.hover.info)
        assertEquals("first", trace.hover.textAt(0))
        assertEquals(listOf("a", "10"), trace.hover.customDataAt(0))
        assertEquals(listOf("b", "20"), trace.hover.customDataAt(1))
        assertEquals("%{x:.1f} %{text} %{customdata[1]}<extra>%{fullData.name}</extra>", trace.hover.templateAt(0))
    }

    @Test
    fun supportsEachHoverModeAndMapsPieRowsAfterLabelAggregation() {
        val modes = mapOf(
            "closest" to PlotHoverMode.Closest,
            "x" to PlotHoverMode.X,
            "y" to PlotHoverMode.Y,
            "x unified" to PlotHoverMode.XUnified,
            "y unified" to PlotHoverMode.YUnified,
            "false" to PlotHoverMode.Off,
        )
        for ((mode, expected) in modes) {
            val layoutValue = if (mode == "false") "false" else "\"$mode\""
            val source = JsonParser.parseString(
                """{"data":[{"type":"scatter","x":[1],"y":[2]}],"layout":{"hovermode":$layoutValue}}""",
            ).asJsonObject
            assertEquals(expected, plotlyFigure(source)!!.hoverMode)
        }

        val pie = JsonParser.parseString(
            """{"data":[{"type":"pie","labels":["same","same","other"],"values":[1,2,4],"hovertext":["first","second","third"],"customdata":[["a"],["b"],["c"]],"hovertemplate":["%{label} %{customdata[0]}","%{label} %{customdata[0]}","%{label} %{customdata[0]}"]}]}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(pie))
        val trace = plotlyFigure(pie)!!.pie!!
        assertEquals(listOf("same", "other"), trace.labels)
        assertEquals("first", trace.hover.textAt(0))
        assertEquals("third", trace.hover.textAt(1))
        assertEquals(listOf("a"), trace.hover.customDataAt(0))
        assertEquals(listOf("c"), trace.hover.customDataAt(1))
        assertEquals("%{label} %{customdata[0]}", trace.hover.templateAt(1))
    }

    @Test
    fun formatsCommonHoverTemplateValuesAndLeavesMissingDataBlank() {
        val fields = mapOf(
            "x" to PlotHoverValue("1234.5", 1234.5, PlotAxisType.Linear),
            "text" to PlotHoverValue("sample"),
            "name" to PlotHoverValue("series"),
            "fullData.name" to PlotHoverValue("series"),
        )
        assertEquals(
            listOf("x=1,234.50 sample", "series"),
            formatPlotlyHoverTemplate("x=%{x:,.2f} %{text}<extra>%{fullData.name}</extra>", fields, listOf("a")),
        )
        assertEquals(
            listOf("2024-01-01"),
            formatPlotlyHoverTemplate(
                "%{x|%Y-%m-%d}",
                mapOf("x" to PlotHoverValue("2024-01-01", 1_704_067_200_000.0, PlotAxisType.Date)),
                emptyList(),
            ),
        )
        assertEquals(
            listOf("Mon 1"),
            formatPlotlyHoverTemplate(
                "%{x|%a %w}",
                mapOf("x" to PlotHoverValue("2024-01-01", 1_704_067_200_000.0, PlotAxisType.Date)),
                emptyList(),
            ),
        )
        assertEquals(
            listOf("12.5%"),
            formatPlotlyHoverTemplate(
                "%{y:.1%}",
                mapOf("y" to PlotHoverValue("0.125", 0.125, PlotAxisType.Linear)),
                emptyList(),
            ),
        )
        assertEquals(listOf("1234.5"), formatPlotlyHoverTemplate("%{x} %{customdata[2]}", fields, listOf("a")))
    }

    @Test
    fun unsupportedHoverTemplatesAndValuesExplainNativeFallback() {
        val unsupportedField = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2],"hovertemplate":"%{q}"}]}""",
        ).asJsonObject
        assertEquals(
            "Hover-template field 'q' is not supported for 'scatter' traces.",
            plotlyNativeSupportReason(unsupportedField),
        )
        val invalidHoverInfo = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2],"hoverinfo":3}]}""",
        ).asJsonObject
        assertEquals("This hover-info value is not supported.", plotlyNativeSupportReason(invalidHoverInfo))
        val invalidFormatting = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2],"hovertemplate":"%{x|%Q}"}]}""",
        ).asJsonObject
        assertEquals("This hover-template syntax is not supported.", plotlyNativeSupportReason(invalidFormatting))
        val missingCustomData = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2],"hovertemplate":"%{customdata[0]}"}]}""",
        ).asJsonObject
        assertEquals("Hover-template custom data is missing from 'scatter' trace data.", plotlyNativeSupportReason(missingCustomData))
        val scalarCustomData = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1],"y":[2],"customdata":7}]}""",
        ).asJsonObject
        assertEquals("Custom hover data must be an array.", plotlyNativeSupportReason(scalarCustomData))
    }

    @Test
    fun zoomLeavesFixedAxesUnchanged() {
        val json = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":[1,2],"y":[3,4]}],"layout":{"xaxis":{"range":[0,10],"fixedrange":true},"yaxis":{"range":[0,10]}}}""",
        ).asJsonObject
        val figure = plotlyFigure(json)!!
        val state = PlotlyInteractionState()
        state.updateFigure(json, figure)
        state.zoomBy(1.25, figure)
        assertEquals(0.0..10.0, state.view!!.x)
        assertTrue(state.view!!.y.endInclusive - state.view!!.y.start < 10.0)
        state.hidden = setOf(0)
        state.autoscale(figure)
        assertEquals(0.0..10.0, state.view!!.x)
        assertEquals(setOf(0), state.hidden)
        state.resetView()
        assertNull(state.view)
        assertEquals(setOf(0), state.hidden)
    }

    @Test
    fun leavesWhatItCannotDrawToPlotlyJs() {
        for (name in listOf("scatter3d", "animated", "violin")) {
            assertFalse(name, plotlyNativeSupported(json(name)))
            assertNull(name, plotlyFigure(json(name)))
        }
        for (name in listOf("line", "scatter_groups", "bar_category", "bar_group", "bar_stack", "bar_h", "bar_text", "histogram", "histogram_cat", "dates", "box", "pie", "log", "float_f4", "error_bars", "bubble", "heatmap", "annotated", "secondary_y", "multi_axes", "subplots", "facets")) {
            assertTrue("$name: ${plotlyNativeSupportReason(json(name))}", plotlyNativeSupported(json(name)))
        }
    }

    @Test
    fun drawsSecondaryAndFreeAxesOverTheMainPlot() {
        // make_subplots(specs=[[{"secondary_y": True}]]): bars on y, a line on y2 at the right.
        val secondary = figure("secondary_y")
        val (bars, line) = secondary.traces
        assertEquals("y" to "y2", bars.yAxis to line.yAxis)
        val y2 = secondary.axis("y2")
        assertEquals("y", y2.overlaying)
        assertEquals("right", y2.side)
        assertEquals("price", y2.title)
        assertFalse(y2.showGrid)
        assertEquals(0.94, secondary.x.domain.endInclusive, 0.0)
        assertEquals(PlotHoverMode.XUnified, secondary.hoverMode)
        val ranges = secondary.autoRanges(emptySet())
        // Each axis fits its own traces: y from the zero of the bars, y2 around the prices.
        assertEquals(0.0, ranges.getValue("y").start, 0.0)
        assertTrue(ranges.getValue("y").endInclusive >= 150.0)
        assertTrue(ranges.getValue("y2").start > 1.0 && ranges.getValue("y2").endInclusive < 2.0)
        assertEquals(PlotAxisType.Date, secondary.axis(line.xAxis).type)

        // plotly.js's multiple-axes example: free axes at paper positions inside a narrowed x domain.
        val multi = figure("multi_axes")
        assertEquals(listOf("x", "y", "y2", "y3", "y4"), multi.axes.keys.toList())
        assertNull(multi.axis("y2").anchor)
        assertEquals(0.15, multi.axis("y2").position, 0.0)
        assertEquals("x", multi.axis("y3").anchor)
        assertEquals(0.3..0.7, multi.x.domain)
        assertEquals("y", multi.domainAxis("y4").id)
        assertTrue(multi.autoRanges(emptySet()).getValue("y4").start > 300_000.0)

        // Zooming and autoscale reach every axis but the fixed ones.
        val source = json("secondary_y").deepCopy().also {
            it.getAsJsonObject("layout").getAsJsonObject("yaxis2").addProperty("fixedrange", true)
        }
        val fixed = plotlyFigure(source)!!
        val state = PlotlyInteractionState()
        state.zoomBy(2.0, fixed)
        val home = fixed.autoRanges(emptySet())
        val zoomed = state.view!!.ranges
        assertEquals(home.getValue("y2"), zoomed.getValue("y2"))
        val span = { r: ClosedFloatingPointRange<Double> -> r.endInclusive - r.start }
        assertEquals(span(home.getValue("y")) / 2, span(zoomed.getValue("y")), 1e-9)
        assertEquals(PlotView(1.0..2.0, 3.0..4.0).over(home).getValue("y2"), home.getValue("y2"))
    }

    @Test
    fun groupsBarsOnlyWithinOnePairOfAxes() {
        val source = JsonParser.parseString(
            """{"data":[{"type":"bar","x":["a","b"],"y":[1,2]},{"type":"bar","x":["a","b"],"y":[30,40],"yaxis":"y2"}],
              "layout":{"barmode":"group","yaxis2":{"overlaying":"y","side":"right"}}}""",
        ).asJsonObject
        val (first, second) = plotlyFigure(source)!!.traces.map { it as BarTrace }
        // Overlaid bars share the slot, as in plotly.js, rather than sitting side by side.
        assertArrayEquals(first.start, second.start, 0.0)
        assertArrayEquals(first.end, second.end, 0.0)
    }

    @Test
    fun leavesUnsupportedAxisArrangementsToPlotlyJs() {
        fun reason(layout: String, trace: String = """{"type":"scatter","x":[1,2],"y":[3,4]}"""): String? =
            plotlyNativeSupportReason(JsonParser.parseString("""{"data":[$trace],"layout":$layout}""").asJsonObject)
        assertEquals("Axis 'xaxis1' is not supported.", reason("""{"xaxis1":{}}"""))
        assertEquals(
            "A trace refers to an axis the layout does not define.",
            reason("{}", """{"type":"scatter","x":[1,2],"y":[3,4],"yaxis":"y2"}"""),
        )
        assertEquals(
            "An axis cannot overlay an overlaying axis.",
            reason("""{"yaxis2":{"overlaying":"y"},"yaxis3":{"overlaying":"y2"}}"""),
        )
        assertEquals("This axis side is not supported.", reason("""{"yaxis2":{"overlaying":"y","side":"top"}}"""))
        assertEquals("Shifted axes are not supported.", reason("""{"yaxis2":{"overlaying":"y","autoshift":true}}"""))
        assertNull(reason("""{"yaxis2":{"overlaying":"y","side":"right"},"annotations":[{"text":"max","x":2,"y":4,"yref":"y2"}]}"""))
        assertEquals("This axis match is not supported.", reason("""{"xaxis2":{"matches":"y"}}"""))
        // Empty references are refused rather than read past.
        assertEquals("This axis match is not supported.", reason("""{"xaxis2":{"matches":""}}"""))
        assertEquals("This axis overlay is not supported.", reason("""{"yaxis2":{"overlaying":""}}"""))
        assertEquals("This axis anchor is not supported.", reason("""{"yaxis2":{"overlaying":"y","anchor":""}}"""))
        assertEquals("Axis matches must not form a loop.", reason("""{"xaxis":{"matches":"x2"},"xaxis2":{"matches":"x"}}"""))
        assertEquals("Matched overlaying axes are not supported.", reason("""{"yaxis2":{"overlaying":"y","matches":"y"}}"""))
        assertEquals(
            "Matched axes must have the same type.",
            reason("""{"xaxis2":{"anchor":"y2","matches":"x","type":"log"},"yaxis2":{"anchor":"x2"}}"""),
        )
        assertEquals("Axis showticklabels must be boolean.", reason("""{"yaxis":{"showticklabels":"no"}}"""))
    }

    @Test
    fun drawsFacetsWithMatchedAxesAndGroupedLegends() {
        // plotly.py: px.scatter(df, x="x", y="y", color="c", facet_col="col", facet_row="row").
        val figure = plotlyFigure(json("facets"))!!
        assertEquals(8, figure.axes.size)
        assertEquals(listOf("x", "x2", "x3", "x4"), figure.matched("x4"))
        assertEquals(listOf("y", "y2", "y3", "y4"), figure.matched("y"))
        // Matched axes share one autorange over every panel's data, and keep it when zoomed together.
        val auto = figure.autoRanges(emptySet())
        val x = auto.getValue("x")
        assertTrue(x.start < 1.0 && x.endInclusive > 20.0)
        assertTrue(figure.matched("x").all { auto.getValue(it) == x })
        assertTrue(figure.matched("y").all { auto.getValue(it) == auto.getValue("y") })
        assertFalse(figure.axis("y2").showTickLabels)
        assertTrue(figure.axis("y3").showTickLabels)
        assertEquals(0.5..0.98, figure.axis("x2").domain)
        // The row labels are turned a quarter, beside the right-hand column.
        assertEquals(listOf(0f, 0f, 90f, 90f), figure.annotations.map { it.angle })
        // One legend entry per colour switches that colour in every facet.
        val a = figure.traces.indices.filter { figure.traces[it].name == "a" }.toSet()
        assertEquals(4, a.size)
        assertEquals(a, figure.legendMembers(a.first()))
        assertEquals(1, a.count { figure.traces[it].showLegend })
    }

    @Test
    fun matchedCategoryAxesShareTheirCategories() {
        val figure = plotlyFigure(
            JsonParser.parseString(
                """{"data":[{"type":"bar","x":["a","b"],"y":[1,2]},{"type":"bar","x":["c"],"y":[3],"xaxis":"x2","yaxis":"y2"}],
                  "layout":{"xaxis":{"domain":[0,0.45]},"xaxis2":{"anchor":"y2","domain":[0.55,1],"matches":"x"},"yaxis2":{"anchor":"x2"}}}""",
            ).asJsonObject,
        )!!
        assertEquals(listOf("a", "b", "c"), figure.axis("x2").categories)
        assertEquals(listOf("a", "b", "c"), figure.x.categories)
        val second = figure.traces[1] as BarTrace
        assertEquals(2.0, (second.start[0] + second.end[0]) / 2, 1e-9)
        // Separate panels: y2 keeps its own range.
        val ranges = figure.autoRanges(emptySet())
        assertTrue(ranges.getValue("y2").endInclusive > ranges.getValue("y").endInclusive)
    }

    @Test
    fun drawsPlotlyExpressRangeSliderAndSelector() {
        val source = json("range_slider")
        assertNull(plotlyNativeSupportReason(source))
        val figure = plotlyFigure(source)!!
        assertEquals(0.15, figure.x.rangeSlider!!.thickness, 1e-9)
        assertEquals(listOf("1m", "6m", "YTD", "1y", "all"), figure.x.rangeButtons.map { it.label })
        // As in plotly.js, the y axis under a range slider doesn't zoom unless the figure says it may.
        assertTrue(figure.y.fixedRange)
        assertEquals(figure.autoRanges(emptySet(), respectExplicitRange = false).getValue("x"), figure.sliderRange(emptySet()))

        val labels = plotlyFigure(
            JsonParser.parseString(
                """{"data":[{"type":"scatter","x":["2024-01-01","2024-03-01"],"y":[1,2]}],"layout":{"xaxis":{"rangeselector":{"buttons":[
                  {"step":"day","count":3},{"step":"all"},{},{"label":"hidden","visible":false}]}},"yaxis":{"fixedrange":false}}}""",
            ).asJsonObject,
        )!!
        assertEquals(listOf("3d", "all", "1m"), labels.x.rangeButtons.map { it.label })
        assertNull(labels.x.rangeSlider)
        assertFalse(labels.y.fixedRange)
    }

    @Test
    fun rangeButtonsCountBackFromTheEndOfTheView() {
        fun ms(text: String) = java.time.Instant.parse(text).toEpochMilli().toDouble()
        fun start(button: PlotRangeButton, end: String) = button.range(0.0..ms(end))?.start
        val end = "2024-08-15T12:00:00Z"
        assertEquals(ms("2024-07-15T12:00:00Z"), start(PlotRangeButton("1m", "month"), end)!!, 0.0)
        assertEquals(ms("2024-08-12T12:00:00Z"), start(PlotRangeButton("3d", "day", count = 3), end)!!, 0.0)
        // To date: the first whole step after counting back, so one year to date starts on New Year's Day.
        assertEquals(ms("2024-01-01T00:00:00Z"), start(PlotRangeButton("YTD", "year", "todate"), end)!!, 0.0)
        assertEquals(ms("2024-03-01T00:00:00Z"), start(PlotRangeButton("6m", "month", "todate", 6), end)!!, 0.0)
        assertEquals(ms("2023-01-01T00:00:00Z"), start(PlotRangeButton("YTD", "year", "todate"), "2024-01-01T00:00:00Z")!!, 0.0)
        // Past the end of a shorter month, dates roll over as in JavaScript.
        assertEquals(ms("2024-07-01T00:00:00Z"), start(PlotRangeButton("6m", "month", count = 6), "2024-12-31T00:00:00Z")!!, 0.0)
        assertEquals(ms("2023-03-01T00:00:00Z"), start(PlotRangeButton("1y", "year"), "2024-02-29T00:00:00Z")!!, 0.0)
        assertEquals(ms(end), PlotRangeButton("1h", "hour").range(0.0..ms(end))!!.endInclusive, 0.0)
        assertNull(PlotRangeButton("all", "all").range(0.0..ms(end)))
    }

    @Test
    fun rangeSliderCoversTheDataAndTheAxisRange() {
        fun slider(xaxis: String) = plotlyFigure(
            JsonParser.parseString("""{"data":[{"type":"scatter","x":[1,10],"y":[1,2]}],"layout":{"xaxis":$xaxis}}""").asJsonObject,
        )!!.sliderRange(emptySet())!!
        val data = slider("""{"rangeslider":{}}""")
        assertTrue(data.start > 0.0 && data.start <= 1.0 && data.endInclusive >= 10.0 && data.endInclusive < 11.0)
        assertEquals(-5.0..20.0, slider("""{"range":[-5,20],"rangeslider":{"visible":true}}"""))
        // Its own range is widened to the axis range, so the view's window always fits.
        assertEquals(-5.0..20.0, slider("""{"range":[-5,20],"rangeslider":{"range":[2,5]}}"""))
        assertEquals(-5.0..30.0, slider("""{"range":[-5,20],"rangeslider":{"range":[2,30]}}"""))

        val full = 0.0..100.0
        assertEquals(80.0..100.0, slideWindow(60.0..80.0, SliderPart.Window, 30.0, full, 1.0))
        assertEquals(0.0..20.0, slideWindow(10.0..30.0, SliderPart.Window, -30.0, full, 1.0))
        assertEquals(29.0..30.0, slideWindow(10.0..30.0, SliderPart.Start, 50.0, full, 1.0))
        assertEquals(10.0..100.0, slideWindow(10.0..30.0, SliderPart.End, 500.0, full, 1.0))
        assertEquals(0.0..100.0, slideWindow(-10.0..200.0, SliderPart.Window, 5.0, full, 1.0))
    }

    @Test
    fun leavesUnsupportedRangeControlsToPlotlyJs() {
        fun reason(data: String, layout: String) =
            plotlyNativeSupportReason(JsonParser.parseString("""{"data":[$data],"layout":$layout}""").asJsonObject)
        val dates = """{"type":"scatter","x":["2024-01-01","2024-02-01"],"y":[1,2]}"""
        val numbers = """{"type":"scatter","x":[1,2],"y":[1,2]}"""
        assertEquals(
            "Range sliders are only supported on a single x axis.",
            reason("$numbers,{\"type\":\"scatter\",\"x\":[1],\"y\":[1],\"xaxis\":\"x2\"}", """{"xaxis":{"rangeslider":{}},"xaxis2":{"overlaying":"x"}}"""),
        )
        assertEquals("Range sliders need the x axis at the bottom.", reason(numbers, """{"xaxis":{"side":"top","rangeslider":{}}}"""))
        assertEquals("Range sliders can only match the plot's y range.", reason(numbers, """{"xaxis":{"rangeslider":{"yaxis":{"rangemode":"fixed"}}}}"""))
        assertEquals("Range slider property 'font' is not supported.", reason(numbers, """{"xaxis":{"rangeslider":{"font":{}}}}"""))
        assertNull(reason(numbers, """{"xaxis":{"rangeslider":{"visible":false,"font":{}}}}"""))
        assertEquals("Range selectors need a date axis.", reason(numbers, """{"xaxis":{"rangeselector":{"buttons":[{"step":"all"}]}}}"""))
        assertEquals("This range selector step is not supported.", reason(dates, """{"xaxis":{"rangeselector":{"buttons":[{"step":"week"}]}}}"""))
        assertEquals("Range selector counts must be whole numbers.", reason(dates, """{"xaxis":{"rangeselector":{"buttons":[{"count":1.5}]}}}"""))
        assertEquals(
            "Range selectors are only supported on the main x axis.",
            reason("$dates,{\"type\":\"scatter\",\"x\":[\"2024-01-01\"],\"y\":[1],\"yaxis\":\"y2\",\"xaxis\":\"x2\"}",
                """{"xaxis2":{"anchor":"y2","domain":[0.5,1],"rangeselector":{"buttons":[{"step":"all"}]}},"xaxis":{"domain":[0,0.4]},"yaxis2":{"anchor":"x2"}}"""),
        )
    }

    @Test
    fun readsReferenceLinesRegionsAndAnnotations() {
        // What plotly.py's add_hline, add_vrect and add_annotation write.
        val source = JsonParser.parseString(
            """{"data":[{"type":"scatter","x":["2024-01-01","2024-01-03"],"y":[1,2]}],"layout":{
              "shapes":[
                {"type":"line","x0":0,"x1":1,"xref":"x domain","y0":5,"y1":5,"yref":"y","line":{"color":"red","dash":"dash","width":1}},
                {"type":"rect","x0":"2024-01-02","x1":"2024-01-04","xref":"x","y0":0,"y1":1,"yref":"y domain","fillcolor":"green","opacity":0.25,"layer":"below","line":{"width":0}}
              ],
              "annotations":[
                {"showarrow":false,"text":"limit","x":1,"xanchor":"right","xref":"x domain","y":5,"yanchor":"bottom","yref":"y"},
                {"text":"<b>peak</b><br>here","x":"2024-01-03","y":2,"arrowcolor":"blue","font":{"size":14}}
              ]}}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(source))
        val figure = plotlyFigure(source)!!
        val (line, region) = figure.shapes
        assertEquals(PlotRef(PlotRefKind.Domain, "x"), line.xRef)
        assertEquals(PlotRef(PlotRefKind.Data, "y"), line.yRef)
        assertEquals("dash", line.dash)
        assertTrue(region.below)
        assertEquals(parsePlotDate("2024-01-04"), region.x1)
        assertEquals(0.25f, region.opacity)
        val (label, arrow) = figure.annotations
        assertFalse(label.showArrow)
        assertEquals("peak\nhere", arrow.text)
        assertTrue(arrow.showArrow && arrow.arrowHead)
        assertEquals(-30.0, arrow.ay, 0.0)
        assertEquals(14f, arrow.fontSize)
        // The reference line at y = 5 and the region's end stretch autorange to keep them in view.
        val (x, y) = figure.autoRange(emptySet())
        assertTrue(y.endInclusive >= 5.0)
        assertTrue(x.endInclusive >= parsePlotDate("2024-01-04")!!)

        val category = JsonParser.parseString(
            """{"data":[{"type":"bar","x":["a","b","c"],"y":[1,2,3]}],"layout":{"shapes":[{"type":"line","x0":"b","x1":"c","y0":0,"y1":3}]}}""",
        ).asJsonObject
        assertEquals(1.0, plotlyFigure(category)!!.shapes.single().x0, 0.0)
        val donut = JsonParser.parseString(
            """{"data":[{"type":"pie","values":[1,2],"hole":0.5}],"layout":{"annotations":[{"text":"Total","x":0.5,"y":0.5,"showarrow":false}]}}""",
        ).asJsonObject
        assertEquals(PlotRefKind.Paper, plotlyFigure(donut)!!.annotations.single().xRef.kind)

        fun reason(layout: String) = plotlyNativeSupportReason(
            JsonParser.parseString("""{"data":[{"type":"scatter","x":[1,2],"y":[1,2]}],"layout":$layout}""").asJsonObject,
        )
        assertEquals("Shape type 'path' is not supported.", reason("""{"shapes":[{"type":"path","path":"M 0 0 L 1 1"}]}"""))
        assertEquals("Shape property 'label' is not supported.", reason("""{"shapes":[{"type":"line","x0":0,"x1":1,"y0":0,"y1":1,"label":{"text":"a"}}]}"""))
        assertEquals("Shapes and annotations must refer to an axis the chart draws.", reason("""{"annotations":[{"text":"a","x":1,"y":1,"xref":"x2"}]}"""))
        assertEquals("Annotation text can only turn by right angles.", reason("""{"annotations":[{"text":"a","x":1,"y":1,"textangle":45}]}"""))
        assertNull(reason("""{"annotations":[{"text":"a","x":1,"y":1,"textangle":-90}]}"""))
        assertEquals("Shape coordinates must be finite values on their axes.", reason("""{"shapes":[{"type":"line","x0":"nope","x1":1,"y0":0,"y1":1}]}"""))
        assertEquals(
            "Shapes and annotations on log axes are not supported.",
            reason("""{"yaxis":{"type":"log"},"shapes":[{"type":"line","x0":0,"x1":1,"y0":1,"y1":1}]}"""),
        )
        assertEquals(
            "Shapes and annotations must refer to an axis the chart draws.",
            plotlyNativeSupportReason(JsonParser.parseString("""{"data":[{"type":"pie","values":[1]}],"layout":{"shapes":[{"type":"line","xref":"x","x0":0,"x1":1,"y0":0,"y1":1}]}}""").asJsonObject),
        )
    }

    @Test
    fun placesAnnotationBoxesAndArrowsAsPlotlyDoes() {
        val base = PlotAnnotation(
            "a", PlotRef(PlotRefKind.Paper), PlotRef(PlotRefKind.Paper), 0.9, 0.1, showArrow = false, ax = 0.0, ay = 0.0,
            tailInData = false, xAnchor = "auto", yAnchor = "auto", xShift = 0f, yShift = 0f, align = "center",
            fontSize = null, fontColor = null, backgroundColor = null, borderColor = null, borderWidth = 0f,
            borderPad = 0f, arrowColor = null, arrowWidth = 1f, arrowHead = true, opacity = 1f,
        )
        val size = androidx.compose.ui.geometry.Size(20f, 10f)
        // A paper annotation near the bottom right without an arrow keeps to that corner.
        assertEquals(Rect(80f, 90f, 100f, 100f), annotationBox(base, Offset(100f, 100f), size))
        // With an arrow, or in data coordinates, auto anchors centre the box.
        assertEquals(Rect(90f, 95f, 110f, 105f), annotationBox(base.copy(showArrow = true), Offset(100f, 100f), size))
        assertEquals(Rect(90f, 95f, 110f, 105f), annotationBox(base.copy(xRef = PlotRef(PlotRefKind.Data, "x"), yRef = PlotRef(PlotRefKind.Data, "y")), Offset(100f, 100f), size))
        assertEquals(Rect(100f, 90f, 120f, 100f), annotationBox(base.copy(xAnchor = "left", yAnchor = "bottom"), Offset(100f, 100f), size))
        // Arrows start at the edge of the text box.
        assertEquals(Offset(10f, 5f), boxEdgeToward(Rect(-10f, -5f, 10f, 5f), Offset(40f, 20f)))
        assertEquals(Offset(0f, 0f), boxEdgeToward(Rect(-10f, -5f, 10f, 5f), Offset(1f, 1f)))
    }

    @Test
    fun supportsNativeTextForBarsScatterHeatmapsAndPie() {
        val bar = plotlyFigure(json("bar_text"))!!.traces.single() as BarTrace
        assertTrue(bar.text.enabled)
        assertEquals("%{y}", bar.text.templateAt(0))
        assertEquals("auto", bar.text.position)

        val scatterJson = JsonParser.parseString(
            """{"data":[{"type":"scatter","mode":"markers+text","x":[1,2],"y":[3,4],"text":["one","two"],"textposition":"bottom right","textfont":{"size":16,"color":"#fff"}}]}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(scatterJson))
        val scatter = plotlyFigure(scatterJson)!!.traces.single() as LineTrace
        assertTrue(scatter.text.enabled)
        assertEquals("two", scatter.text.valueAt(1))
        assertEquals("bottom right", scatter.text.position)
        assertEquals(16f, scatter.text.fontSize)
        assertEquals(0xFFFFFFFF.toInt(), scatter.text.color)

        val heatmapJson = JsonParser.parseString(
            """{"data":[{"type":"heatmap","z":[[1,2],[3,4]],"text":[["a","b"],["c","d"]],"texttemplate":"%{text}: %{z:.0f}"}],"layout":{"uniformtext":{"mode":"show","minsize":10}}}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(heatmapJson))
        val heatmap = plotlyFigure(heatmapJson)!!
        val heatTrace = heatmap.traces.single() as HeatmapTrace
        assertTrue(heatTrace.text.enabled)
        assertEquals("%{text}: %{z:.0f}", heatTrace.text.templateAt(0))
        assertEquals(PlotTextPolicy("show", 10f), heatmap.textPolicy)

        val pieJson = JsonParser.parseString(
            """{"data":[{"type":"pie","labels":["a","b"],"values":[1,3],"text":["first","second"],"textinfo":"label+percent+text","textposition":"outside"}]}""",
        ).asJsonObject
        assertNull(plotlyNativeSupportReason(pieJson))
        val pie = plotlyFigure(pieJson)!!.pie!!
        assertTrue(pie.text.enabled)
        assertEquals(setOf("label", "percent", "text"), pie.text.info)
        assertEquals("second", pie.text.valueAt(1))
        assertEquals("outside", pie.text.position)
    }

    @Test
    fun visibleTextTemplatesReuseBoundedHoverFormattingAndRejectUnsupportedSemantics() {
        assertEquals(
            "1,234.5",
            formatPlotlyTextTemplate(
                "%{y:,.1f}",
                mapOf("y" to PlotHoverValue("1234.5", 1234.5, PlotAxisType.Linear)),
                emptyList(),
            ),
        )
        val unsupportedPosition = JsonParser.parseString(
            """{"data":[{"type":"bar","x":["a"],"y":[1],"text":["one"],"textposition":"left"}]}""",
        ).asJsonObject
        assertEquals("Text position 'left' is not supported for 'bar' traces.", plotlyNativeSupportReason(unsupportedPosition))
        val missingCustomData = JsonParser.parseString(
            """{"data":[{"type":"scatter","mode":"text","x":[1],"y":[2],"texttemplate":"%{customdata[0]}"}]}""",
        ).asJsonObject
        assertEquals("Text template references missing custom data.", plotlyNativeSupportReason(missingCustomData))
        val unsupportedPolicy = JsonParser.parseString(
            """{"data":[{"type":"bar","x":["a"],"y":[1]}],"layout":{"uniformtext":{"mode":"hide","minsize":12,"family":"serif"}}}""",
        ).asJsonObject
        assertEquals("This uniform-text policy is not supported.", plotlyNativeSupportReason(unsupportedPolicy))
        val invalidText = JsonParser.parseString(
            """{"data":[{"type":"bar","x":["a"],"y":[1],"text":{"label":"one"}}]}""",
        ).asJsonObject
        assertEquals("Text data must be a scalar, an array, or a Plotly typed array.", plotlyNativeSupportReason(invalidText))
    }

    @Test
    fun readsPlotlyPyTypedArraysAndTheTemplateColours() {
        val line = figure("line").traces.single() as LineTrace
        assertArrayEquals(doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0), line.xs, 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 1.0, 4.0, 9.0, 16.0), line.ys, 0.0)
        assertTrue(line.lines && !line.markers && line.sortedX)
        assertEquals(0xFF636EFA.toInt(), line.color)
        assertEquals("x", figure("line").x.title)

        val points = figure("float_f4").traces.single() as LineTrace
        assertArrayEquals(doubleArrayOf(0.5, 1.5), points.xs, 0.0)
        assertArrayEquals(doubleArrayOf(-1.0, 2.0), points.ys, 0.0)
        assertTrue(points.markers && !points.lines)
    }

    @Test
    fun typesAxesAsPlotlyDoes() {
        val dates = figure("dates")
        assertEquals(PlotAxisType.Date, dates.x.type)
        assertEquals(parsePlotDate("2024-01-02"), (dates.traces.single() as LineTrace).xs[1])
        assertEquals(1_704_153_600_000.0, parsePlotDate("2024-01-02T00:00:00.000000")!!, 0.0)

        val bars = figure("bar_h")
        assertEquals(PlotAxisType.Linear, bars.x.type)
        assertEquals(PlotAxisType.Category, bars.y.type)
        assertEquals(listOf("u", "v"), bars.y.categories)

        val log = figure("log")
        assertEquals(PlotAxisType.Log, log.x.type)
        assertArrayEquals(doubleArrayOf(0.0, 1.0, 2.0), (log.traces.single() as LineTrace).xs, 1e-12)
        assertEquals("100", log.x.label(2.0))
    }

    @Test
    fun placesGroupedAndStackedBars() {
        val group = figure("bar_group").traces.map { it as BarTrace }
        // Two traces share the 0.8-wide slot of each category: [-0.4, 0) and [0, 0.4).
        assertEquals(-0.4, group[0].start[0], 1e-9)
        assertEquals(0.0, group[0].end[0], 1e-9)
        assertEquals(0.0, group[1].start[0], 1e-9)
        assertEquals(1.4, group[1].end[1], 1e-9)
        assertEquals(3.0, group[1].high[0], 0.0)

        val stack = figure("bar_stack").traces.map { it as BarTrace }
        assertEquals(1.0, stack[1].low[0], 0.0)
        assertEquals(4.0, stack[1].high[0], 0.0)
        assertEquals(6.0, stack[1].high[1], 0.0)
        assertEquals(-0.4, stack[1].start[0], 1e-9)

        val negative = figure("bar_category").traces.single() as BarTrace
        assertEquals(-1.0, negative.low[2], 0.0)
        assertEquals(0.0, negative.high[2], 0.0)
        val (_, y) = figure("bar_category").autoRange(emptySet())
        assertTrue(y.start < -1 && y.endInclusive > 4)
    }

    @Test
    fun countsHistogramBins() {
        val numeric = figure("histogram").traces.single() as BarTrace
        assertEquals(numeric.values.sum(), 7.0, 0.0)
        assertTrue(numeric.binWidth > 0)
        // Bins touch: no gap unless the layout asks for one.
        assertEquals(numeric.end[0], numeric.start[1], 1e-9)

        val categories = figure("histogram_cat")
        assertEquals(listOf("a", "b", "c"), categories.x.categories)
        assertArrayEquals(doubleArrayOf(3.0, 1.0, 1.0), (categories.traces.single() as BarTrace).values, 0.0)
    }

    @Test
    fun summarisesBoxesWithLinearQuartilesAndFences() {
        val box = (figure("box").traces.single() as BoxTrace).boxes.single()
        // plotly.js's quartiles (index p·n − ½): q3 5.5 puts the upper fence at 11.125, so 10 is a whisker, not an outlier.
        assertEquals(1.75, box.q1, 0.0)
        assertEquals(3.0, box.median, 0.0)
        assertEquals(5.5, box.q3, 0.0)
        assertEquals(1.0, box.min, 0.0)
        assertEquals(10.0, box.max, 0.0)
        assertEquals(0, box.outliers.size)
        assertArrayEquals(doubleArrayOf(30.0), boxStats(0.0, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 30.0)).outliers, 0.0)
    }

    @Test
    fun readsHeatmapsAndPies() {
        val heat = figure("heatmap")
        val trace = heat.traces.single() as HeatmapTrace
        assertEquals(2, trace.z.size)
        assertArrayEquals(doubleArrayOf(3.0, 4.0, 5.0), trace.z[1], 0.0)
        assertArrayEquals(doubleArrayOf(-0.5, 0.5, 1.5, 2.5), trace.xEdges, 0.0)
        assertTrue(heat.y.reversed)
        assertEquals(0xFF0D0887.toInt(), trace.scale.at(0.0))
        assertEquals(0xFFF0F921.toInt(), trace.scale.at(1.0))

        val pie = figure("pie").pie!!
        assertEquals(listOf("a", "b"), pie.labels)
        assertEquals(0.4f, pie.hole, 0f)
        // The larger slice first, counter-clockwise from twelve o'clock.
        val slices = pieSlices(pie, emptySet())
        assertEquals(1, slices[0].first)
        assertEquals(-90f - 270f, slices[0].second, 1e-3f)
        assertEquals(1, pieSlices(pie, setOf(1)).size)
    }

    @Test
    fun keepsLegendAndHiddenTracesOutOfAutorange() {
        val groups = figure("scatter_groups")
        assertTrue(groups.showLegend)
        assertEquals(listOf("x", "y"), groups.traces.map { it.name })
        val all = groups.autoRange(emptySet()).second
        val first = groups.autoRange(setOf(1)).second
        assertTrue(all.start < 1.0 && first.start > 1.0)
    }

    @Test
    fun followsPlotlyWhereTheReviewFoundGaps() {
        // A pie sums the rows of each label.
        val pie = figure("pie_rows").pie!!
        assertEquals(listOf("Sat", "Sun", "Fri"), pie.labels)
        assertArrayEquals(doubleArrayOf(4.0, 2.0, 4.0), pie.values, 0.0)

        // Hiding the lower series re-stacks the one above from zero.
        val stack = figure("bar_stack")
        stack.arrange(setOf(0))
        assertEquals(0.0, (stack.traces[1] as BarTrace).low[0], 0.0)

        // Boxes five years apart are sized to that gap, not to a category's.
        val years = (figure("box_years").traces.single() as BoxTrace)
        assertTrue(years.halfWidth > 1.0)

        // Markers at zero keep a margin below them; bars don't.
        val points = plotlyFigure(JsonParser.parseString("""{"data":[{"type":"scatter","mode":"markers","x":[1,2],"y":[0,5]}]}""").asJsonObject)!!
        assertTrue(points.autoRange(emptySet()).second.start < 0)
        assertEquals(0.0, figure("bar_stack").autoRange(emptySet()).second.start, 0.0)

        // Dates beyond java.time's range label as nothing instead of throwing mid-draw.
        assertEquals("", formatDate(1e20, 86_400_000.0))
        val dates = PlotAxis(PlotAxisType.Date, null, emptyList(), null, false)
        assertTrue(plotTicks(dates, -1e20, 1e20, 400f, 90f).isEmpty())
    }

    @Test
    fun picksTicksAndLabels() {
        val linear = PlotAxis(PlotAxisType.Linear, null, emptyList(), null, false)
        assertEquals(listOf("0", "0.5", "1", "1.5", "2"), plotTicks(linear, 0.0, 2.0, 400f, 90f).map { it.label })
        assertEquals(listOf("0", "20k", "40k"), plotTicks(linear, 0.0, 45_000.0, 300f, 90f).map { it.label })
        val dates = PlotAxis(PlotAxisType.Date, null, emptyList(), null, false)
        val year = plotTicks(dates, parsePlotDate("2024-01-01")!!, parsePlotDate("2024-12-31")!!, 400f, 90f)
        assertTrue(year.size in 2..6 && year.all { it.label.endsWith("2024") })
        val categories = PlotAxis(PlotAxisType.Category, null, (0 until 30).map { "c$it" }, null, false)
        assertTrue(plotTicks(categories, -0.5, 29.5, 300f, 90f).size <= 4)
        assertEquals("3.1416", formatNumber(Math.PI, 0.0))
        assertEquals("1.2M", formatNumber(1_200_000.0, 0.0))
    }

    @Test
    fun parsesCssColours() {
        assertEquals(0xFFFF0000.toInt(), parsePlotColor("#f00"))
        assertEquals(0xFF636EFA.toInt(), parsePlotColor("#636EFA"))
        assertEquals(0x7F102030, parsePlotColor("rgba(16, 32, 48, 0.5)"))
        assertEquals(0xFF4169E1.toInt(), parsePlotColor("RoyalBlue"))
        assertNull(parsePlotColor("not-a-colour"))
        assertEquals("a\nb & c", plainPlotText("<b>a</b><br>b &amp; c"))
    }
}
