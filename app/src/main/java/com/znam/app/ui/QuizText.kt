package com.znam.app.ui

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily
import kotlin.math.max

/** Text sizes of one question, in sp: the question, the answers and the notes under them. */
internal class TextStep(val question: Float, val answer: Float, val note: Float)

/** From large to small; the whole question uses one step. */
internal val TextSteps = listOf(
    TextStep(28f, 18.7f, 16.7f),
    TextStep(25.3f, 17.3f, 15.3f),
    TextStep(23.3f, 16.7f, 14.7f),
    TextStep(21.3f, 16f, 14.7f),
    TextStep(20f, 15.3f, 14f),
    TextStep(18.7f, 14.7f, 14f)
)

private const val MAX_QUESTION_LINES = 3
private const val MAX_ANSWER_LINES = 5
private const val SHORT_HYPHEN_WORD_LENGTH = 20
private val NON_BREAKING_HYPHEN = 0x2011.toChar()

private fun quizStyle(size: Float, weight: FontWeight, lineHeight: Float) = TextStyle(
    fontFamily = ZnamFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * lineHeight).sp,
    color = ZnamColors.text
)

internal fun questionStyle(step: TextStep): TextStyle = quizStyle(step.question, FontWeight.Bold, 1.2f)

internal fun answerStyle(step: TextStep): TextStyle = quizStyle(step.answer, FontWeight.Normal, 1.2f)

internal fun noteStyle(step: TextStep): TextStyle = quizStyle(step.note, FontWeight.Normal, 1.3f)

/**
 * The text as shown: a short word with a hyphen ("най-малката", up to 20 characters, no spaces)
 * gets the non-breaking hyphen so it is not split at the hyphen. Only the shown text changes.
 */
internal fun displayText(text: String): String {
    if (!text.contains('-')) return text
    return WORD.replace(text) { match ->
        val word = match.value
        if (word.length > SHORT_HYPHEN_WORD_LENGTH) {
            word
        } else {
            buildString(word.length) {
                word.forEachIndexed { i, c ->
                    append(if (c == '-' && i > 0 && i < word.lastIndex) NON_BREAKING_HYPHEN else c)
                }
            }
        }
    }
}

private val WORD = Regex("\\S+")

/** The pieces a line break may not cut: words, and the parts of long hyphenated words. */
internal fun breakableWords(text: String): List<String> {
    val words = ArrayList<String>()
    for (token in WORD.findAll(text).map { it.value }) {
        var start = 0
        token.forEachIndexed { i, c ->
            if (c == '-') {
                words.add(token.substring(start, i + 1))
                start = i + 1
            }
        }
        if (start < token.length) words.add(token.substring(start))
    }
    return words
}

/**
 * Picks the size step of one question: the first step where, with the explanation counted in
 * from the start, everything fits [heightPx] without scrolling, the question has at most 3
 * lines, every answer at most 5 and no single word is wider than its line. Otherwise the last
 * step; the body then scrolls. [question] and [options] are the shown texts.
 */
internal fun chooseTextStep(
    question: String,
    options: List<String>,
    explanation: String?,
    widthPx: Int,
    heightPx: Int,
    measurer: TextMeasurer,
    density: Density,
    layoutDirection: LayoutDirection
): TextStep {
    fun px(dp: Float) = dp * density.density

    fun layout(text: String, style: TextStyle, width: Float) = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = max(0, width.toInt())),
        layoutDirection = layoutDirection,
        density = density
    )

    fun tooWide(text: String, style: TextStyle, width: Float) = breakableWords(text).any { word ->
        val natural: TextLayoutResult = measurer.measure(
            text = word,
            style = style,
            softWrap = false,
            maxLines = 1,
            layoutDirection = layoutDirection,
            density = density
        )
        natural.size.width > width
    }

    val contentWidth = widthPx - px(2 * QuizDims.BodySide)
    val answerWidth = contentWidth - px(QuizDims.AnswerTextInset)
    val noteWidth = contentWidth - px(QuizDims.NoteInset)

    fun fits(step: TextStep): Boolean {
        val qStyle = questionStyle(step)
        val q = layout(question, qStyle, contentWidth)
        if (q.lineCount > MAX_QUESTION_LINES || tooWide(question, qStyle, contentWidth)) return false

        var total = px(QuizDims.BodyTop + QuizDims.BodyBottom + QuizDims.QuestionGap) + q.size.height
        val aStyle = answerStyle(step)
        options.forEachIndexed { i, option ->
            val a = layout(option, aStyle, answerWidth)
            if (a.lineCount > MAX_ANSWER_LINES || tooWide(option, aStyle, answerWidth)) return false
            val inner = max(px(QuizDims.BadgeSize), a.size.height.toFloat()) + px(QuizDims.CardVerticalChrome)
            total += max(px(QuizDims.CardMinHeight), inner)
            if (i > 0) total += px(QuizDims.CardGap)
        }
        if (explanation != null) {
            val n = layout(explanation, noteStyle(step), noteWidth)
            total += px(QuizDims.NoteTop) + n.size.height
        }
        return total <= heightPx
    }

    return TextSteps.firstOrNull { fits(it) } ?: TextSteps.last()
}

/** Sizes of the quiz body in dp, shared by the layout and by the measuring above. */
internal object QuizDims {
    const val BodySide = 24f
    const val BodyTop = 26f
    const val BodyBottom = 20f
    const val QuestionGap = 24f
    const val CardMinHeight = 52f
    const val CardGap = 10f
    const val BadgeSize = 28f

    /** Border (1 each side) plus padding 9 top and bottom. */
    const val CardVerticalChrome = 20f

    /** Card width minus the text: border 2, padding 10 + 12, badge 28, mark 22, two gaps of 10. */
    const val AnswerTextInset = 94f

    const val NoteTop = 22f
    const val NoteBar = 3f
    const val NoteGap = 8f
    const val NoteInset = NoteBar + NoteGap
    const val HintGap = 14f
    const val MarkSize = 22f
}
