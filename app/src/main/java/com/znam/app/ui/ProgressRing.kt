package com.znam.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.znam.app.ui.theme.ZnamColors

/** A change of the ring's fraction takes half a second, linear. */
private const val RING_MS = 500
private const val BAR_MS = 800

/**
 * A ring that starts at 12 o'clock and runs clockwise with butt ends. Every change of
 * [fraction] animates; with [fromZero] the first value animates from 0 as well. [content] sits
 * in the middle.
 */
@Composable
internal fun ProgressRing(
    fraction: Float,
    size: Dp,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
    arcColor: Color = ZnamColors.arc,
    fromZero: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val target = fraction.coerceIn(0f, 1f)
    val shown = remember { Animatable(if (fromZero) 0f else target) }
    LaunchedEffect(target) {
        shown.animateTo(target, tween(RING_MS, easing = LinearEasing))
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = ZnamColors.track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
            drawArc(
                color = arcColor,
                startAngle = -90f,
                sweepAngle = shown.value * 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
        }
        content()
    }
}

/** A flat bar: [color] on the track colour, filling [fraction] of the width with an animation. */
@Composable
internal fun ZnamBar(
    fraction: Float,
    height: Dp,
    modifier: Modifier = Modifier,
    color: Color = ZnamColors.arc
) {
    val shown by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(BAR_MS, easing = LinearEasing),
        label = "bar"
    )
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(ZnamColors.track)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(shown)
                .background(color)
        )
    }
}
