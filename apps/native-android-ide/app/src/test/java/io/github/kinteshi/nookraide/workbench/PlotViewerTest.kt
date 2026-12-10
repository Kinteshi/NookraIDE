package io.github.kinteshi.nookraide.workbench

import io.github.kinteshi.nookraide.notebook.CellType
import io.github.kinteshi.nookraide.notebook.NotebookCell
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlotViewerTest {
    private fun output(json: String) = JsonParser.parseString(json).asJsonObject

    @Test
    fun plotsAreListedInNotebookOrder() {
        val cells = listOf(
            NotebookCell("a", CellType.Code, "plot()", listOf(
                output("""{"output_type": "stream", "name": "stdout", "text": "hi"}"""),
                output("""{"output_type": "display_data", "data": {"image/png": "iVBO", "text/plain": "<Figure>"}}"""),
            ), executionCount = 3),
            NotebookCell("b", CellType.Markdown, "# Notes"),
            NotebookCell("c", CellType.Code, "svg()", listOf(
                output("""{"output_type": "display_data", "data": {"image/svg+xml": ["<svg ", "/>"], "image/png": "AAAA"}}"""),
                output("""{"output_type": "execute_result", "data": {"image/svg+xml": "<svg/>"}}"""),
            )),
        )
        val plots = notebookPlots(cells)
        assertEquals(listOf("a" to 1, "c" to 0, "c" to 1), plots.map { it.cellId to it.outputIndex })
        assertEquals(listOf("png", "png", "svg"), plots.map { it.extension })
        assertEquals("<svg/>", plots[2].data)
        assertEquals(3, plots[0].executionCount)
    }

    @Test
    fun viewerIncludesNativePlotlyWithoutDuplicatingItsImageFallback() {
        val chart = """{"data":[{"type":"scatter","x":[1,2],"y":[2,3]}]}"""
        val cells = listOf(NotebookCell("a", CellType.Code, "", listOf(
            output("""{"data":{"$PLOTLY_MIME":$chart}}"""),
            output("""{"data":{"$PLOTLY_MIME":$chart,"image/png":"AAAA"}}"""),
            output("""{"data":{"$PLOTLY_MIME":{"data":[{"type":"scatter3d"}]}}}"""),
            output("""{"data":{"$PLOTLY_MIME":{"data":[{"type":"scatter3d"}]},"image/png":"BBBB"}}"""),
        )))

        val native = notebookPlots(cells, nativePlotly = true)
        assertEquals(listOf(0, 1, 3), native.map { it.outputIndex })
        assertNotNull(native[0].figure)
        assertNotNull(native[1].figure)
        assertEquals("AAAA", native[1].data)
        assertNull(native[2].figure)
        assertEquals(listOf(1, 3), notebookPlots(cells).map { it.outputIndex })
    }
}
