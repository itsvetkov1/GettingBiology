package com.znam.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.isSpecified
import kotlin.math.ceil
import kotlin.math.max

/** The smallest size is 50 % of the style's size, in 10 steps of 5 %. */
private const val MAX_SHRINK_STEPS = 10
private const val SHRINK_PER_STEP = 0.05f

/**
 * A short label that never splits a word. It is drawn at [style]'s size when every word fits its
 * line, otherwise at the largest size (steps of 5 %, down to 50 %) where none is wider than the
 * line; size and line height shrink together. Lines still wrap between words.
 *
 * It answers intrinsic size queries itself, but a BoxWithConstraints or SubcomposeLayout between it
 * and a parent that asks for them cannot; do not put it there. Row, Column and FlowRow are fine.
 */
@Composable
internal fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val base = style
    val measurer = rememberTextMeasurer()
    val shown = remember { mutableStateOf<TextLayoutResult?>(null) }
    val policy = remember(text, base, measurer) { FitPolicy(text, base, measurer, shown) }
    val annotated = remember(text) { AnnotatedString(text) }
    Layout(
        modifier = modifier
            .semantics {
                this.text = annotated
                getTextLayoutResult { results ->
                    val layout = shown.value
                    if (layout != null) results.add(layout)
                    layout != null
                }
            }
            .drawBehind { shown.value?.let { drawText(it) } },
        measurePolicy = policy
    )
}

private class FitPolicy(
    private val text: String,
    private val style: TextStyle,
    private val measurer: TextMeasurer,
    private val shown: MutableState<TextLayoutResult?>
) : MeasurePolicy {

    /** What is drawn; TalkBack still reads [text]. */
    private val shownText = displayText(text)
    private val words = breakableWords(shownText)

    private fun scaled(step: Int): TextStyle {
        if (step == 0) return style
        val factor = 1f - SHRINK_PER_STEP * step
        return style.copy(
            fontSize = if (style.fontSize.isSpecified) style.fontSize * factor else style.fontSize,
            lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * factor else style.lineHeight
        )
    }

    private fun naturalWidth(content: String, textStyle: TextStyle, density: Density, direction: LayoutDirection) =
        measurer.measure(
            text = content,
            style = textStyle,
            softWrap = false,
            maxLines = 1,
            layoutDirection = direction,
            density = density
        ).size.width

    /** The text laid out at the largest step where no word is wider than [maxWidth]. */
    private fun layoutFitting(maxWidth: Int, density: Density, direction: LayoutDirection): TextLayoutResult {
        var step = 0
        if (maxWidth != Constraints.Infinity) {
            while (step < MAX_SHRINK_STEPS) {
                val candidate = scaled(step)
                if (words.all { naturalWidth(it, candidate, density, direction) <= maxWidth }) break
                step++
            }
        }
        return measurer.measure(
            text = shownText,
            style = scaled(step),
            constraints = Constraints(maxWidth = maxWidth),
            layoutDirection = direction,
            density = density
        )
    }

    private fun widestLine(layout: TextLayoutResult): Int =
        (0 until layout.lineCount).maxOf { ceil(layout.getLineRight(it) - layout.getLineLeft(it)).toInt() }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
        val probe = layoutFitting(maxWidth, this, layoutDirection)
        val probeStyle = probe.layoutInput.style
        val widestWord = words.maxOfOrNull { naturalWidth(it, probeStyle, this, layoutDirection) } ?: 0
        // Never narrower than the widest word (the visual line width can be a pixel less), never
        // wider than the maximum; a minimum width from the parent only makes it wider.
        val upper = if (maxWidth == Constraints.Infinity) Int.MAX_VALUE else maxWidth
        var width = constraints.constrainWidth(minOf(max(widestLine(probe), widestWord), upper))
        // Lay out once more at the final width so that centred text is centred in its box.
        fun relayout(w: Int) = measurer.measure(
            text = shownText,
            style = probeStyle,
            constraints = Constraints.fixedWidth(w),
            layoutDirection = layoutDirection,
            density = this
        )
        var result = relayout(width)
        if (result.lineCount > probe.lineCount) {
            // Never more lines than the probe: fall back to the probe's own width.
            width = constraints.constrainWidth(if (maxWidth == Constraints.Infinity) probe.size.width else maxWidth)
            result = relayout(width)
        }
        shown.value = result
        return layout(width, constraints.constrainHeight(result.size.height)) {}
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val smallest = scaled(MAX_SHRINK_STEPS)
        return words.maxOfOrNull { naturalWidth(it, smallest, this, layoutDirection) } ?: 0
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        naturalWidth(shownText, style, this, layoutDirection)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        layoutFitting(max(0, width), this, layoutDirection).size.height

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        layoutFitting(max(0, width), this, layoutDirection).size.height
}
