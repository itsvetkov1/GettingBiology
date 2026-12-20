package com.znam.app.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin

/** Transparent margin around a cell disc in its bitmap, in dp, so the blur is not cut. */
private const val CELL_MARGIN_DP = 6.0
private const val CELL_COUNT = 16
private const val CELL_SEED = 124

private const val BODY_ALPHA = 0.102f
private const val EDGE_ALPHA = 0.322f
private const val NUCLEUS_ALPHA = 0.173f
private const val EDGE_WIDTH_DP = 1.67f
private const val BLUR_DP = 0.53f

private val CELL_TINTS = listOf(
    intArrayOf(60, 180, 170),
    intArrayOf(90, 200, 140),
    intArrayOf(70, 150, 200),
    intArrayOf(110, 190, 190)
)

/** One floating cell: all numbers are fixed by the seed, in dp, seconds and fractions. */
internal class Cell(
    val radius: Double,
    val tint: IntArray,
    val x0: Double,
    val y0: Double,
    val vx: Double,
    val vy: Double,
    val sway: Double,
    val period: Double,
    val phase: Double,
    val nucleusRadius: Double,
    val nucleusDx: Double,
    val nucleusDy: Double
) {
    /** Side of the cell's bitmap in dp. */
    val size: Double get() = 2 * radius + 2 * CELL_MARGIN_DP
}

/** The 16 cells, identical in every screen and process. */
internal val Cells: List<Cell> by lazy { createCells() }

private fun createCells(): List<Cell> {
    var seed = CELL_SEED
    fun next(): Double {
        seed += 0x6D2B79F5
        var t = (seed xor (seed ushr 15)) * (1 or seed)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
    }

    fun between(a: Double, b: Double) = a + (b - a) * next()

    return List(CELL_COUNT) {
        val r = between(15.3, 63.3)
        val tint = CELL_TINTS[(next() * CELL_TINTS.size).toInt()]
        val x = next()
        val y = next()
        val vx = between(-11.3, 11.3)
        val vy = -between(7.3, 17.3)
        val sway = between(4.0, 11.3)
        val period = between(4.5, 9.0)
        val phase = between(0.0, 6.28)
        val nucleus = r * between(0.22, 0.34)
        val dx = between(-0.25, 0.25) * r
        val dy = between(-0.25, 0.25) * r
        Cell(r, tint, x, y, vx, vy, sway, period, phase, nucleus, dx, dy)
    }
}

private fun floorMod(a: Double, n: Double): Double = ((a % n) + n) % n

/** Horizontal centre of [cell] in dp at time [t] seconds in a window [widthDp] wide. */
internal fun cellCenterX(cell: Cell, t: Double, widthDp: Double): Double {
    val span = widthDp + cell.size + 2 * cell.sway
    return floorMod(cell.x0 * span + cell.vx * t, span) - cell.size / 2 - cell.sway +
        cell.sway * sin(2 * PI * t / cell.period + cell.phase)
}

/** Vertical centre of [cell] in dp at time [t] seconds in a window [heightDp] high. */
internal fun cellCenterY(cell: Cell, t: Double, heightDp: Double): Double {
    val span = heightDp + cell.size
    return floorMod(cell.y0 * span + cell.vy * t, span) - cell.size / 2
}

/** Renders each cell once per density and keeps the bitmaps for the life of the process. */
internal object CellBitmaps {
    private val cache = HashMap<Float, List<ImageBitmap>>()

    @Synchronized
    fun peek(density: Float): List<ImageBitmap>? = cache[density]

    @Synchronized
    fun get(density: Float): List<ImageBitmap> =
        cache.getOrPut(density) { Cells.map { render(it, density) } }

    private fun render(cell: Cell, density: Float): ImageBitmap {
        val side = max(1, ceil(cell.size * density).toInt())
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val mid = side / 2f
        val r = (cell.radius * density).toFloat()
        val edge = EDGE_WIDTH_DP * density
        val blur = BlurMaskFilter(BLUR_DP * density, BlurMaskFilter.Blur.NORMAL)

        fun paint(alpha: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                (alpha * 255f + 0.5f).toInt(), cell.tint[0], cell.tint[1], cell.tint[2]
            )
            maskFilter = blur
        }

        canvas.drawCircle(mid, mid, r - edge, paint(BODY_ALPHA).apply { style = Paint.Style.FILL })
        canvas.drawCircle(
            mid, mid, r - edge / 2,
            paint(EDGE_ALPHA).apply {
                style = Paint.Style.STROKE
                strokeWidth = edge
            }
        )

        val nx = mid + (cell.nucleusDx * density).toFloat()
        val ny = mid + (cell.nucleusDy * density).toFloat()
        val nr = (cell.nucleusRadius * density).toFloat()
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            maskFilter = blur
        }
        canvas.drawCircle(nx, ny, nr, clear)
        canvas.drawCircle(nx, ny, nr, paint(NUCLEUS_ALPHA).apply { style = Paint.Style.FILL })
        return bitmap.asImageBitmap()
    }
}
