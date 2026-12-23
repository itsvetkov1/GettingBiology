package com.znam.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.znam.app.GamificationManager
import com.znam.app.Question
import com.znam.app.R
import com.znam.app.SKIPPED_ANSWER
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily
import com.znam.app.ui.theme.znamText
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.Spread
import nl.dionsegijn.konfetti.core.emitter.Emitter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * One question of a finished quiz. [userAnswer] is null when the question was skipped.
 */
internal class ResultItem(
    val question: String,
    val correctAnswer: String,
    val userAnswer: String?,
    val isCorrect: Boolean
)

/** The first [count] questions with the answers given; "correct" ignores case and surrounding spaces. */
internal fun buildResultItems(
    questions: List<Question>,
    userAnswers: List<String>,
    count: Int
): List<ResultItem> = questions.take(count).mapIndexed { index, question ->
    val answer = userAnswers.getOrNull(index) ?: SKIPPED_ANSWER
    ResultItem(
        question = question.questionText,
        correctAnswer = question.correctAnswer,
        userAnswer = answer.takeUnless { it == SKIPPED_ANSWER },
        isCorrect = answer.trim().equals(question.correctAnswer.trim(), ignoreCase = true)
    )
}

/**
 * The results screen except the shared background: the ring, the reward card, every question,
 * and the "Нов тест" pill on a fixed foot. [confetti] plays the rain once over everything
 * without taking taps.
 */
@Composable
internal fun ResultContent(
    score: Int,
    total: Int,
    elapsedSeconds: Int,
    items: List<ResultItem>,
    reward: GamificationManager.GamificationResult?,
    confetti: Boolean,
    onNewTest: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize()) {
        ZnamFrame {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 20.dp)
            ) {
                ResultSummary(score = score, total = total, elapsedSeconds = elapsedSeconds)
                if (reward != null) {
                    Spacer(Modifier.height(20.dp))
                    QuizRewardSummary(result = reward)
                }
                if (total > 0) {
                    Spacer(Modifier.height(20.dp))
                    ZnamPill(
                        text = stringResource(R.string.share_button),
                        onClick = onShare,
                        modifier = Modifier.fillMaxWidth(),
                        style = PillStyle.Card,
                        icon = AppIcons.Share
                    )
                }
                items.forEach { item ->
                    Spacer(Modifier.height(12.dp))
                    QuestionResultCard(item)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 28.dp)
            ) {
                ZnamPill(
                    text = stringResource(R.string.new_quiz_button),
                    onClick = onNewTest,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (confetti) ConfettiRain()
    }
}

@Composable
private fun ResultSummary(score: Int, total: Int, elapsedSeconds: Int) {
    val time = remember(elapsedSeconds) {
        String.format(Locale.ROOT, "%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProgressRing(
            fraction = if (total > 0) score.toFloat() / total else 0f,
            size = 96.dp,
            strokeWidth = 9.dp,
            fromZero = true,
            modifier = Modifier.clearAndSetSemantics { }
        ) {
            Text(
                text = stringResource(R.string.question_counter_format, score, total),
                style = TextStyle(
                    fontFamily = ZnamFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = fixedSp(19f),
                    color = ZnamColors.text
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.result_format, score, total),
            style = znamText(24f, FontWeight.Bold, ZnamColors.text, TextAlign.Center),
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.time_format, time),
            style = znamText(14f, FontWeight.Normal, ZnamColors.label, TextAlign.Center)
        )
    }
}

@Composable
private fun QuestionResultCard(item: ResultItem) {
    ZnamPanel(contentPadding = PaddingValues(14.dp)) {
        Text(
            text = item.question,
            style = znamText(16f, FontWeight.Bold, ZnamColors.text)
        )
        Spacer(Modifier.height(10.dp))
        AnswerBlock(
            kind = MarkKind.Tick,
            fill = ZnamColors.rightFill,
            edge = ZnamColors.rightEdge,
            text = stringResource(R.string.correct_answer_format, item.correctAnswer)
        )
        if (!item.isCorrect) {
            Spacer(Modifier.height(8.dp))
            AnswerBlock(
                kind = MarkKind.Cross,
                fill = ZnamColors.wrongFill,
                edge = ZnamColors.wrongEdge,
                text = if (item.userAnswer == null) {
                    stringResource(R.string.skipped_answer)
                } else {
                    stringResource(R.string.your_answer_format, item.userAnswer)
                }
            )
        }
    }
}

@Composable
private fun AnswerBlock(kind: MarkKind, fill: Color, edge: Color, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(fill, CardShape)
            .border(1.dp, edge, CardShape)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnswerMark(kind = kind, ink = fill)
        Text(
            text = text,
            style = znamText(14f, FontWeight.Normal, ZnamColors.text),
            modifier = Modifier.weight(1f)
        )
    }
}

/** Plays once when it enters the composition; draws on a canvas and so never takes a tap. */
@Composable
private fun ConfettiRain() {
    val parties = remember {
        listOf(
            Party(
                speed = 0f,
                maxSpeed = 30f,
                damping = 0.9f,
                spread = Spread.ROUND,
                colors = listOf(ZnamColors.mint, ZnamColors.arc, ZnamColors.badgeEdge, ZnamColors.label)
                    .map { it.toArgb() },
                emitter = Emitter(duration = 2, TimeUnit.SECONDS).perSecond(80),
                position = Position.Relative(0.0, 0.0).between(Position.Relative(1.0, 0.0))
            )
        )
    }
    KonfettiView(modifier = Modifier.fillMaxSize(), parties = parties)
}
