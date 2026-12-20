package com.znam.app.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.znam.app.ui.theme.ZnamColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Reel redraws about 30 times a second; so does the background. */
private const val FRAME_STEP_NANOS = 33_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000.0

/** Time shown while the system animations are off: the cells stand still, the logo does not pulse. */
private const val STILL_TIME = 0.0

private object ConstantTime : State<Double> {
    override val value: Double = STILL_TIME
}

/**
 * Time in seconds of the device frame clock, shared by every activity of the process.
 * Read it only in a draw phase or a `graphicsLayer` block.
 */
internal val LocalCellTime = staticCompositionLocalOf<State<Double>> { ConstantTime }

/** False when the system animator duration scale is 0 ("remove animations"). */
internal fun animationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

private fun nowSeconds(): Double = System.nanoTime() / NANOS_PER_SECOND

@Composable
private fun rememberCellTime(): State<Double> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val time = remember {
        mutableDoubleStateOf(if (animationsEnabled(context)) nowSeconds() else STILL_TIME)
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (animationsEnabled(context)) {
                var last = 0L
                while (true) {
                    withFrameNanos { nanos ->
                        if (nanos - last >= FRAME_STEP_NANOS) {
                            last = nanos
                            time.doubleValue = nanos / NANOS_PER_SECOND
                        }
                    }
                }
            } else {
                time.doubleValue = STILL_TIME
            }
        }
    }
    return time
}

/**
 * The gradient and the 16 floating cells behind [content]. Fills the whole window; the content
 * decides about the insets.
 */
@Composable
fun ZnamBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val time = rememberCellTime()
    val density = LocalDensity.current.density
    val bitmaps by produceState<List<ImageBitmap>?>(CellBitmaps.peek(density), density) {
        if (value == null) value = withContext(Dispatchers.Default) { CellBitmaps.get(density) }
    }

    CompositionLocalProvider(LocalCellTime provides time) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(ZnamColors.bgTop, ZnamColors.bgBottom)))
                    val images = bitmaps ?: return@drawBehind
                    val t = time.value
                    val widthDp = (size.width / density).toDouble()
                    val heightDp = (size.height / density).toDouble()
                    Cells.forEachIndexed { i, cell ->
                        val half = cell.size / 2
                        val left = (cellCenterX(cell, t, widthDp) - half) * density
                        val top = (cellCenterY(cell, t, heightDp) - half) * density
                        drawImage(images[i], Offset(left.toFloat(), top.toFloat()))
                    }
                }
        ) {
            content()
        }
    }
}
