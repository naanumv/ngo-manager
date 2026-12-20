package mv.mns.ngo

import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.tileColumns
import mv.mns.ngo.ui.tileRows
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTilesTest {
    @Test
    fun everyToolHasItsPlace_oneRowPerLine() {
        // Owner, 2026-12-20: in one tall row, a screen reader passed by the last tools (People with access, History).
        val tools = (1..13).map { ClassicRow.Tile("t$it", "Tool $it", 0, 0) {} }
        val rows = tileRows("tiles", tools, 3)
        assertEquals(5, rows.size)
        assertEquals(tools.map { it.id }, rows.flatMap { r -> r.tiles.map { it.id } })
        assertEquals(listOf("t13"), rows.last().tiles.map { it.id })
        assertEquals(3, rows.last().columns)
    }

    @Test
    fun columnsFollowTheWidthAndTheTextSize() {
        assertEquals(3, tileColumns(390f, 1f))
        assertEquals(2, tileColumns(390f, 1.3f))
        // From 1.75 times the normal size, one tile a line.
        assertEquals(1, tileColumns(390f, 1.8f))
        assertEquals(4, tileColumns(1200f, 1f))
    }
}
