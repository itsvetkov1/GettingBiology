package com.znam.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.znam.app.GamificationManager
import com.znam.app.QuizEvent
import com.znam.app.QuizResults
import com.znam.app.QuizUiState
import com.znam.app.QuizViewModel
import com.znam.app.R
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily

private const val FOOT_FADE_MS = 200

private val HeaderTitle = TextStyle(
    fontFamily = ZnamFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 13.sp,
    lineHeight = (13 * 1.3f).sp,
    color = ZnamColors.label
)

private val HeaderMeta = TextStyle(
    fontFamily = ZnamFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = (13 * 1.3f).sp,
    color = ZnamColors.label,
    fontFeatureSettings = "tnum"
)

/**
 * The quiz: collects the view model's state and one-shot events and wraps [QuizContent] in the
 * shared background.
 */
@Composable
fun QuizScreen(
    viewModel: QuizViewModel,
    onNavigateToResults: (QuizResults, GamificationManager.GamificationResult?) -> Unit,
    onShowInterstitialAd: (QuizResults, GamificationManager.GamificationResult?) -> Unit,
    onNoQuestions: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val event by viewModel.events.collectAsStateWithLifecycle()

    LaunchedEffect(event) {
        when (val e = event) {
            is QuizEvent.NavigateToResults -> {
                onNavigateToResults(e.results, e.gamificationResult)
                viewModel.consumeEvent()
            }
            is QuizEvent.ShowInterstitialAd -> {
                onShowInterstitialAd(e.results, e.gamificationResult)
                viewModel.consumeEvent()
            }
            is QuizEvent.NoQuestionsAvailable -> {
                onNoQuestions()
                viewModel.consumeEvent()
            }
            null -> {}
        }
    }

    ZnamBackground {
        if (uiState.isLoading) {
            QuizLoadingContent()
        } else {
            QuizContent(
                state = uiState,
                onOptionSelected = viewModel::selectAnswer,
                onHintRequested = viewModel::requestHint,
                onNext = viewModel::nextQuestion
            )
        }
    }
}

/** The logo and "Зареждане…" in the middle of the screen. */
@Composable
internal fun QuizLoadingContent(modifier: Modifier = Modifier) {
    ZnamFrame(modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZnamLogo(size = 96.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.loading),
                style = TextStyle(
                    fontFamily = ZnamFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp,
                    color = ZnamColors.label,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

/** The whole quiz screen except the shared background: header, body and foot. */
@Composable
internal fun QuizContent(
    state: QuizUiState,
    onOptionSelected: (Int) -> Unit,
    onHintRequested: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZnamFrame(modifier) {
        QuizHeader(state)
        QuizBody(
            state = state,
            onOptionSelected = onOptionSelected,
            modifier = Modifier.weight(1f)
        )
        QuizFoot(state = state, onHintRequested = onHintRequested, onNext = onNext)
    }
}

@Composable
private fun QuizHeader(state: QuizUiState) {
    val classLabel = when (state.quizType) {
        "class8.db" -> R.string.category_class8
        "class9.db" -> R.string.category_class9
        "class10.db" -> R.string.category_class10
        "db_entrance_exam.db" -> R.string.category_entrance_exam
        else -> null
    }
    val title = if (classLabel == null) {
        stringResource(R.string.quiz_header_subject)
    } else {
        stringResource(R.string.quiz_header_with_class, stringResource(classLabel))
    }
    val number = state.currentQuestionIndex + 1
    val total = state.totalQuestions
    val progress = stringResource(R.string.quiz_progress_description, number, total)

    Row(
        modifier = Modifier
            // Above the body: a card's 48 dp touch area must not cover the score line.
            .zIndex(1f)
            .fillMaxWidth()
            .padding(start = 24.dp, top = 30.dp, end = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            FitText(text = title, style = HeaderTitle)
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.quiz_meta_format, state.score, total, state.timerText),
                style = HeaderMeta
            )
        }
        ProgressRing(
            fraction = number.toFloat() / total.coerceAtLeast(1),
            size = 44.dp,
            strokeWidth = 4.2.dp,
            modifier = Modifier.clearAndSetSemantics { contentDescription = progress }
        ) {
            Text(
                text = number.toString(),
                style = TextStyle(
                    fontFamily = ZnamFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = fixedSp(17f),
                    color = ZnamColors.text
                )
            )
        }
    }
}

/**
 * Before the answer the hint pill, after it the green "Напред" pill. Both stay in place, so the
 * foot keeps its height; they swap with a 0.2 s fade and only the visible one takes taps.
 */
@Composable
private fun QuizFoot(
    state: QuizUiState,
    onHintRequested: () -> Unit,
    onNext: () -> Unit
) {
    val showHint = state.canRequestHint
    val showNext = state.isAnswered
    val fade = tween<Float>(FOOT_FADE_MS, easing = LinearEasing)
    val hintAlpha by animateFloatAsState(if (showHint) 1f else 0f, fade, label = "hintPill")
    val nextAlpha by animateFloatAsState(if (showNext) 1f else 0f, fade, label = "nextPill")

    // A pill takes touches only when it is wanted and the fade is over (fully visible).
    val hintTouchable = showHint && !showNext && hintAlpha >= 1f
    val nextTouchable = showNext && !showHint && nextAlpha >= 1f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 28.dp)
    ) {
        ZnamPill(
            text = stringResource(
                if (state.hintState.hintsShown == 0) R.string.hint_label else R.string.hint_more_label
            ),
            onClick = onHintRequested,
            style = PillStyle.Quiet,
            enabled = showHint,
            touchable = hintTouchable,
            minHeight = 48.dp,
            icon = AppIcons.Bulb,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { alpha = hintAlpha }
                .hiddenWhen(!showHint)
        )
        ZnamPill(
            text = stringResource(R.string.next_button),
            onClick = onNext,
            style = PillStyle.Primary,
            enabled = showNext,
            touchable = nextTouchable,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = nextAlpha }
                .hiddenWhen(!showNext)
        )
    }
}

/** Takes the control out of the accessibility tree while it is faded out. */
private fun Modifier.hiddenWhen(hidden: Boolean): Modifier =
    if (hidden) clearAndSetSemantics { } else this
