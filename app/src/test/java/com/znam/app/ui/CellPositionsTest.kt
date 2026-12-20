package com.znam.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CellPositionsTest {

    private val width = 360.0
    private val height = 800.0

    @Test
    fun thereAre16CellsWithinTheRangesOfTheSpec() {
        assertEquals(16, Cells.size)
        Cells.forEach { cell ->
            assertTrue(cell.radius in 15.3..63.3)
            assertTrue(cell.x0 in 0.0..1.0 && cell.y0 in 0.0..1.0)
            assertTrue(cell.vx in -11.3..11.3)
            assertTrue(cell.vy in -17.3..-7.3)
            assertTrue(cell.sway in 4.0..11.3)
            assertTrue(cell.period in 4.5..9.0)
            assertTrue(cell.nucleusRadius in 0.22 * cell.radius..0.34 * cell.radius)
            assertTrue(abs(cell.nucleusDx) <= 0.25 * cell.radius && abs(cell.nucleusDy) <= 0.25 * cell.radius)
        }
    }

    @Test
    fun aCellThatMovesMoreThanTwoDpInOneStepIsOutsideTheWindowBeforeAndAfter() {
        val step = 1.0 / 30
        var jumps = 0
        Cells.forEach { cell ->
            var x = cellCenterX(cell, 0.0, width)
            var y = cellCenterY(cell, 0.0, height)
            for (i in 1..(600 * 30)) {
                val t = i * step
                val nextX = cellCenterX(cell, t, width)
                val nextY = cellCenterY(cell, t, height)
                if (abs(nextX - x) > 2 || abs(nextY - y) > 2) {
                    jumps++
                    assertTrue("before the jump, t=$t", isOutside(cell, x, y))
                    assertTrue("after the jump, t=$t", isOutside(cell, nextX, nextY))
                }
                x = nextX
                y = nextY
            }
        }
        assertTrue("the test should see wrap-arounds", jumps > 0)
    }

    /** The visible disc of the cell, not its transparent margin, lies wholly beside the window. */
    private fun isOutside(cell: Cell, x: Double, y: Double): Boolean =
        x + cell.radius <= 0 || x - cell.radius >= width || y + cell.radius <= 0 || y - cell.radius >= height
}
