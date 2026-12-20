package com.znam.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.znam.app.R
import kotlin.math.PI
import kotlin.math.sin

private const val PULSE_AMPLITUDE = 0.035
private const val PULSE_PERIOD_SECONDS = 2.4

/**
 * The app logo cropped to a circle, pulsing by 3.5 % with a period of 2.4 s. The pulse reads
 * the shared cell time in a `graphicsLayer` block, so a frame never recomposes anything; it
 * stands still when animations are off.
 */
@Composable
internal fun ZnamLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    @DrawableRes image: Int = R.drawable.logo
) {
    val time = LocalCellTime.current
    Image(
        painter = painterResource(image),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val scale = (1.0 + PULSE_AMPLITUDE * sin(2 * PI * time.value / PULSE_PERIOD_SECONDS)).toFloat()
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
    )
}
