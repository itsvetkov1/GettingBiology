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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.znam.app.ui.theme.ZnamColors

/** Corner of every card. */
internal val CardShape = RoundedCornerShape(10.dp)

/** Cross-fade of a card's colours, in milliseconds. */
private const val CARD_FADE_MS = 250

/** What a choice card looks like. */
internal enum class CardState { Idle, Right, Wrong, Faded }

/** The animated colours a card hands to its content. */
internal class CardPalette(
    val text: Color,
    val badgeFill: Color,
    val badgeEdge: Color
)

private class CardTarget(
    val fill: Color,
    val edge: Color,
    val text: Color,
    val badgeFill: Color,
    val badgeEdge: Color
)

private fun targetFor(state: CardState, pressed: Boolean): CardTarget = when (state) {
    CardState.Idle -> if (pressed) {
        CardTarget(ZnamColors.cardPressed, ZnamColors.badgeEdge, ZnamColors.text, ZnamColors.badgeFill, ZnamColors.badgeEdge)
    } else {
        CardTarget(ZnamColors.cardFill, ZnamColors.cardEdge, ZnamColors.text, ZnamColors.badgeFill, ZnamColors.badgeEdge)
    }
    CardState.Right ->
        CardTarget(ZnamColors.rightFill, ZnamColors.rightEdge, ZnamColors.text, ZnamColors.badgeFill, ZnamColors.badgeEdge)
    CardState.Wrong ->
        CardTarget(ZnamColors.wrongFill, ZnamColors.wrongEdge, ZnamColors.text, ZnamColors.wrongBadge, ZnamColors.wrongEdge)
    CardState.Faded ->
        CardTarget(ZnamColors.fadedFill, ZnamColors.fadedEdge, ZnamColors.dim, ZnamColors.fadedBadge, ZnamColors.fadedEdge)
}

/** A static card for statistics, results and rewards. */
@Composable
internal fun ZnamPanel(
    modifier: Modifier = Modifier,
    fill: Color = ZnamColors.cardFill,
    edge: Color = ZnamColors.fadedEdge,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(fill, CardShape)
            .border(1.dp, edge, CardShape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * A card that is one tap: answers in the quiz and the class buttons. Colours cross-fade over
 * 0.25 s when [state] changes. [description] replaces what TalkBack reads for the whole card.
 */
@Composable
internal fun ZnamChoiceCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: CardState = CardState.Idle,
    enabled: Boolean = true,
    minHeight: Dp = 52.dp,
    description: String? = null,
    content: @Composable RowScope.(CardPalette) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val target = targetFor(state, pressed && enabled)
    val spec = tween<Color>(CARD_FADE_MS, easing = LinearEasing)
    val fill by animateColorAsState(target.fill, spec, label = "cardFill")
    val edge by animateColorAsState(target.edge, spec, label = "cardEdge")
    val text by animateColorAsState(target.text, spec, label = "cardText")
    val badgeFill by animateColorAsState(target.badgeFill, spec, label = "badgeFill")
    val badgeEdge by animateColorAsState(target.badgeEdge, spec, label = "badgeEdge")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .background(fill, CardShape)
            .border(1.dp, edge, CardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                if (description != null) contentDescription = description
            }
            .padding(1.dp)
            .padding(start = 10.dp, top = 9.dp, end = 12.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content(CardPalette(text, badgeFill, badgeEdge))
    }
}

/** The 28 dp round badge at the start of a choice card. */
@Composable
internal fun CardBadge(
    palette: CardPalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(28.dp)
            .background(palette.badgeFill, CircleShape)
            .border(1.dp, palette.badgeEdge, CircleShape),
        contentAlignment = Alignment.Center,
        content = content
    )
}
