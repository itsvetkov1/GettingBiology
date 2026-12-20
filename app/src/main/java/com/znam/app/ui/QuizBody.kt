package com.znam.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.znam.app.AnswerFeedback
import com.znam.app.HintState
import com.znam.app.Question
import com.znam.app.QuizUiState
import com.znam.app.R
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily
import kotlinx.coroutines.flow.distinctUntilChanged

/** Fade of the body between two questions, in milliseconds, out and then in. */
private const val PAGE_FADE_MS = 200
private const val NOTE_FADE_MS = 200
private const val NOTE_FADE_DELAY_MS = 50
private const val MARK_FADE_MS = 250
private const val TOP_FADE_DP = 20f

/** The Cyrillic letters of the answers: А Б В Г Д Е, built from their code points. */
private val AnswerLetters = listOf(0x0410, 0x0411, 0x0412, 0x0413, 0x0414, 0x0415)
    .map { it.toChar().toString() }

/** What the body of the quiz shows; the clock and the score are not part of it. */
private data class QuizPage(
    val index: Int,
    val question: Question?,
    val options: List<String>,
    val feedback: AnswerFeedback?,
    val hints: HintState,
    val explanation: String?
) {
    val isAnswered: Boolean get() = feedback != null
}

private fun QuizUiState.toPage() = QuizPage(
    index = currentQuestionIndex,
    question = question,
    options = parsedOptions,
    feedback = answerFeedback,
    hints = hintState,
    explanation = explanation
)

/**
 * Question, answers and notes. Scrolls between header and foot; its top 20 dp fade out. When the
 * question changes, the page on its way out keeps its own question and colours, takes no input,
 * fades out in 0.2 s, and the new page fades in in 0.2 s from its top.
 */
@Composable
internal fun QuizBody(
    state: QuizUiState,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    val fade = remember { Animatable(1f) }
    val latest by rememberUpdatedState(state)
    var page by remember { mutableStateOf(state.toPage()) }
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        snapshotFlow { latest.toPage() }
            .distinctUntilChanged()
            .collect { next ->
                if (next.index == page.index) {
                    page = next
                } else {
                    leaving = true
                    fade.animateTo(0f, tween(PAGE_FADE_MS, easing = LinearEasing))
                    page = next
                    scroll.scrollTo(0)
                    leaving = false
                    fade.animateTo(1f, tween(PAGE_FADE_MS, easing = LinearEasing))
                }
            }
    }

    val answered = page.isAnswered
    val noteKey = when {
        answered -> if (page.explanation != null) NOTE_ANSWER_KEY else 0
        else -> page.hints.hintsShown
    }
    LaunchedEffect(page.index, noteKey) {
        if (noteKey > 0) {
            withFrameNanos { }
            if (scroll.value < scroll.maxValue) scroll.animateScrollTo(scroll.maxValue)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().fadeTop(TOP_FADE_DP.dp)) {
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val measurer = rememberTextMeasurer()
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight

        val shownQuestion = remember(page.question) { displayText(page.question?.questionText.orEmpty()) }
        val shownOptions = remember(page.options) { page.options.map(::displayText) }
        val step = remember(shownQuestion, shownOptions, page.explanation, widthPx, heightPx, density, layoutDirection) {
            chooseTextStep(
                question = shownQuestion,
                options = shownOptions,
                explanation = page.explanation,
                widthPx = widthPx,
                heightPx = heightPx,
                measurer = measurer,
                density = density,
                layoutDirection = layoutDirection
            )
        }

        key(page.index) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = fade.value }
                    .verticalScroll(scroll)
                    .padding(
                        start = QuizDims.BodySide.dp,
                        top = QuizDims.BodyTop.dp,
                        end = QuizDims.BodySide.dp,
                        bottom = QuizDims.BodyBottom.dp
                    )
            ) {
                val originalQuestion = page.question?.questionText.orEmpty()
                Text(
                    text = shownQuestion,
                    style = questionStyle(step),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            heading()
                            contentDescription = originalQuestion
                        }
                )
                Spacer(Modifier.height(QuizDims.QuestionGap.dp))

                page.options.forEachIndexed { index, original ->
                    if (index > 0) Spacer(Modifier.height(QuizDims.CardGap.dp))
                    AnswerCard(
                        letter = AnswerLetters.getOrElse(index) { (index + 1).toString() },
                        original = original,
                        shown = shownOptions[index],
                        cardState = cardStateOf(page.feedback, index),
                        enabled = !answered && !leaving,
                        step = step,
                        onClick = { onOptionSelected(index) }
                    )
                }

                if (!answered) HintNotes(page, step)
                AnswerNotes(page, step)
            }
        }
    }
}

private const val NOTE_ANSWER_KEY = 3

private fun cardStateOf(feedback: AnswerFeedback?, index: Int): CardState = when {
    feedback == null -> CardState.Idle
    feedback.correctOption == index -> CardState.Right
    feedback.selectedOption == index -> CardState.Wrong
    else -> CardState.Faded
}

/** Hides the top [height] of the content behind a soft edge, like the mask in the mock. */
private fun Modifier.fadeTop(height: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = height.toPx().coerceAtMost(size.height)
        if (edge > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = edge
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }

@Composable
private fun AnswerCard(
    letter: String,
    original: String,
    shown: String,
    cardState: CardState,
    enabled: Boolean,
    step: TextStep,
    onClick: () -> Unit
) {
    val base = stringResource(R.string.answer_description_format, letter, original)
    val description = when (cardState) {
        CardState.Right -> base + stringResource(R.string.answer_right_suffix)
        CardState.Wrong -> base + stringResource(R.string.answer_wrong_suffix)
        else -> base
    }
    val letterStyle = TextStyle(
        fontFamily = ZnamFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = fixedSp(13f)
    )

    ZnamChoiceCard(
        onClick = onClick,
        state = cardState,
        enabled = enabled,
        minHeight = QuizDims.CardMinHeight.dp,
        description = description
    ) { palette ->
        CardBadge(palette) {
            Text(text = letter, style = letterStyle, color = palette.text)
        }
        Text(
            text = shown,
            style = answerStyle(step),
            color = palette.text,
            modifier = Modifier.weight(1f)
        )
        Box(Modifier.size(QuizDims.MarkSize.dp)) {
            val kind = when (cardState) {
                CardState.Right -> MarkKind.Tick
                CardState.Wrong -> MarkKind.Cross
                else -> null
            }
            if (kind != null) {
                val visible = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    visible.animateTo(1f, tween(MARK_FADE_MS, easing = LinearEasing))
                }
                AnswerMark(
                    kind = kind,
                    ink = if (kind == MarkKind.Tick) ZnamColors.rightFill else ZnamColors.wrongFill,
                    modifier = Modifier.graphicsLayer { alpha = visible.value }
                )
            }
        }
    }
}

/** The hints already asked for, under the answers, until the question is answered. */
@Composable
private fun HintNotes(page: QuizPage, step: TextStep) {
    val total = if (page.question?.hint2.isNullOrBlank()) 1 else 2
    val title = TextStyle(
        fontFamily = ZnamFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = ZnamColors.arc
    )
    val first = page.hints.hint1Text
    if (page.hints.hint1Visible && first != null) {
        key(1) {
            Note(
                text = first,
                title = stringResource(R.string.hint_title_format, 1, total),
                titleStyle = title,
                step = step,
                barColor = ZnamColors.arc,
                top = QuizDims.NoteTop.dp
            )
        }
    }
    val second = page.hints.hint2Text
    if (page.hints.hint2Visible && second != null) {
        key(2) {
            Note(
                text = second,
                title = stringResource(R.string.hint_title_format, 2, total),
                titleStyle = title,
                step = step,
                barColor = ZnamColors.arc,
                top = QuizDims.HintGap.dp
            )
        }
    }
}

/**
 * The polite live region that announces the verdict at the answer, and holds the explanation
 * when there is one. It is always there, 1 dp high at least, so TalkBack sees its text change.
 */
@Composable
private fun AnswerNotes(page: QuizPage, step: TextStep) {
    val feedback = page.feedback
    val announcement = when {
        feedback == null -> null
        feedback.isCorrect -> stringResource(R.string.announce_correct)
        else -> stringResource(
            R.string.announce_wrong_format,
            page.options.getOrNull(feedback.correctOption) ?: page.question?.correctAnswer.orEmpty()
        )
    }
    val explanation = page.explanation.takeIf { feedback != null }
    val spoken = if (announcement != null && explanation != null) {
        stringResource(R.string.announce_explanation_format, announcement, explanation)
    } else {
        announcement
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 1.dp)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                if (spoken != null) contentDescription = spoken
            }
    ) {
        if (explanation != null) {
            Note(
                text = explanation,
                title = null,
                titleStyle = null,
                step = step,
                barColor = ZnamColors.mint,
                top = QuizDims.NoteTop.dp
            )
        }
    }
}

/** A text with a 3 dp bar before it; fades in over 0.2 s, 0.05 s after it appears. */
@Composable
private fun Note(
    text: String,
    title: String?,
    titleStyle: TextStyle?,
    step: TextStep,
    barColor: Color,
    top: Dp
) {
    val visible = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        visible.animateTo(1f, tween(NOTE_FADE_MS, delayMillis = NOTE_FADE_DELAY_MS, easing = LinearEasing))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = top)
            .height(IntrinsicSize.Min)
            .graphicsLayer { alpha = visible.value }
    ) {
        Box(
            Modifier
                .width(QuizDims.NoteBar.dp)
                .fillMaxHeight()
                .background(barColor)
        )
        Spacer(Modifier.width(QuizDims.NoteGap.dp))
        Column(Modifier.weight(1f)) {
            if (title != null && titleStyle != null) {
                Text(text = title, style = titleStyle, modifier = Modifier.padding(bottom = 2.dp))
            }
            Text(text = text, style = noteStyle(step))
        }
    }
}
