package com.znam.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.znam.app.ui.theme.ZnamColors

/** Which mark a disc carries. */
internal enum class MarkKind { Tick, Cross }

private const val MARK_BOX = 46f
private const val MARK_STROKE = 6f

/**
 * A white disc with a tick or a cross in [ink], drawn in a 46-unit box and scaled to [size].
 * Decoration only; the card that holds it speaks for it.
 */
@Composable
internal fun AnswerMark(
    kind: MarkKind,
    ink: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(size)) {
        scale(scale = this.size.width / MARK_BOX, pivot = Offset.Zero) {
            drawCircle(color = ZnamColors.text, radius = MARK_BOX / 2, center = Offset(MARK_BOX / 2, MARK_BOX / 2))
            val style = Stroke(width = MARK_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val path = Path().apply {
                when (kind) {
                    MarkKind.Tick -> {
                        moveTo(12f, 24f)
                        lineTo(20f, 32f)
                        lineTo(35f, 14f)
                    }
                    MarkKind.Cross -> {
                        moveTo(15f, 15f)
                        lineTo(31f, 31f)
                        moveTo(31f, 15f)
                        lineTo(15f, 31f)
                    }
                }
            }
            drawPath(path = path, color = ink, style = style)
        }
    }
}
