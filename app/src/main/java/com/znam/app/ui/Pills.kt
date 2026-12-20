package com.znam.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily

/** The three pill looks of the app. */
internal enum class PillStyle { Primary, Card, Quiet }

private val PillShape = RoundedCornerShape(27.dp)

private class PillLook(
    val fill: Color,
    val pressed: Color,
    val edge: Color,
    val text: TextStyle,
    val horizontalPadding: Dp
)

private fun lookOf(style: PillStyle): PillLook = when (style) {
    PillStyle.Primary -> PillLook(
        fill = ZnamColors.pillFill,
        pressed = ZnamColors.pillPressed,
        edge = ZnamColors.pillEdge,
        text = pillText(17f, FontWeight.Bold, ZnamColors.text),
        horizontalPadding = 20.dp
    )
    PillStyle.Card -> PillLook(
        fill = ZnamColors.cardFill,
        pressed = ZnamColors.cardPressed,
        edge = ZnamColors.cardEdge,
        text = pillText(14.5f, FontWeight.Bold, ZnamColors.text),
        horizontalPadding = 14.dp
    )
    PillStyle.Quiet -> PillLook(
        fill = ZnamColors.fadedFill,
        pressed = ZnamColors.cardPressed,
        edge = ZnamColors.fadedEdge,
        text = pillText(15f, FontWeight.Normal, ZnamColors.label),
        horizontalPadding = 20.dp
    )
}

private fun pillText(size: Float, weight: FontWeight, color: Color) = TextStyle(
    fontFamily = ZnamFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.2f).sp,
    color = color,
    textAlign = TextAlign.Center
)

/**
 * A fully round button. The height grows with the text; [minHeight] is only a minimum.
 * With [touchable] false the pill takes no touches and lets them through to what lies below it.
 * [icon], when given, stands before the text in [iconTint].
 */
@Composable
internal fun ZnamPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Primary,
    enabled: Boolean = true,
    touchable: Boolean = true,
    minHeight: Dp = 54.dp,
    icon: ImageVector? = null,
    iconTint: Color = ZnamColors.arc
) {
    val look = lookOf(style)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = if (pressed && enabled) look.pressed else look.fill,
        animationSpec = tween(200, easing = LinearEasing),
        label = "pillFill"
    )

    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .background(fill, PillShape)
            .border(1.dp, look.edge, PillShape)
            .then(
                // No clickable at all when not touchable: even a disabled clickable takes the
                // touch from a sibling lying below it.
                if (touchable) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else Modifier
            )
            .padding(horizontal = look.horizontalPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        FitText(
            text = text,
            style = look.text,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
