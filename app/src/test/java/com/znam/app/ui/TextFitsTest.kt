package com.znam.app.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.znam.app.AnswerFeedback
import com.znam.app.ComposeStatsActivity
import com.znam.app.GamificationManager
import com.znam.app.HintState
import com.znam.app.Question
import com.znam.app.QuizUiState
import com.znam.app.R
import com.znam.app.StatsUiState
import com.znam.app.data.Achievement
import com.znam.app.data.CategoryStats
import com.znam.app.data.QuizSession
import com.znam.app.data.UserProfile
import com.znam.app.ui.theme.ZnamTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * On every screen, at 100 %, 130 % and 200 % font size and on a 320 dp and a 360 dp wide screen:
 * no text is cut, none is missing, and no word is split in the middle without a hyphen.
 *
 * One test method on purpose: Compose's main dispatcher is static and belongs to the looper of
 * the first test method of the class, so effects would not run in a second one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TextFitsTest {

    private val question = Question(
        1,
        "Коя от изброените е най-малката структурна и функционална единица на живите организми?",
        "Тъкан;Клетка;Орган;Молекула",
        "Клетка",
        "По-малка е от тъканта.",
        "Изучава я цитологията."
    )

    private val quiz = QuizUiState(
        isLoading = false,
        quizType = "db_entrance_exam.db",
        currentQuestionIndex = 3,
        question = question,
        parsedOptions = question.getParsedOptions(),
        score = 3,
        elapsedSeconds = 73,
        hintState = HintState(question.hint1, question.hint2, true, true, false)
    )

    private val answered = quiz.copy(
        answerFeedback = AnswerFeedback(0, 1, false),
        explanation = "Клетката е най-малката жива единица, а тъканите и органите са изградени от много клетки."
    )

    private val reward = GamificationManager.GamificationResult(
        xpEarned = 180, newTotalXp = 1240, oldLevel = 4, newLevel = 5, leveledUp = true, currentStreak = 5,
        newAchievements = listOf("first_perfect", "streak_3"),
        xpBreakdown = listOf(GamificationManager.XpComponent("Perfect score", 50))
    )

    private val stats = StatsUiState(
        isLoading = false, totalSessions = 8, totalQuestionsAnswered = 120, totalCorrectAnswers = 93,
        overallAccuracy = 77.5f, totalTimeSeconds = 1640, bestScore = 14, bestAccuracy = 93.3f,
        categoryStats = listOf(CategoryStats("class8.db", 3, 45, 39, 86.6f), CategoryStats("db_entrance_exam.db", 5, 75, 34, 45f)),
        recentSessions = listOf(QuizSession(quizType = "class8.db", score = 13, totalQuestions = 15, elapsedTimeSeconds = 210)),
        sessionsThisWeek = 4,
        userProfile = UserProfile(totalXp = 1240, level = 5, currentStreak = 5, longestStreak = 9, perfectScoreCount = 2, totalQuizzesCompleted = 8),
        achievements = listOf(Achievement("first_quiz", 0), Achievement("streak_3", 0))
    )

    private val screens: Map<String, @Composable () -> Unit> = mapOf(
        "home" to { HomeContent(HomeProfile(5, 1240, 5), R.string.daily_challenge_class9, false, {}, {}, {}, false, {}, {}) },
        "home, challenge done" to { HomeContent(HomeProfile(5, 1240, 5), R.string.daily_challenge_class9, true, {}, {}, {}, false, {}, {}) },
        "home, both links" to { HomeContent(HomeProfile(5, 1240, 5), R.string.daily_challenge_class9, false, {}, {}, {}, true, {}, {}) },
        "select" to { SelectQuizContent({}) },
        "loading" to { QuizLoadingContent() },
        "quiz with hints" to { QuizContent(quiz, {}, {}, {}) },
        "quiz answered" to { QuizContent(answered, {}, {}, {}) },
        "result" to {
            ResultContent(1, 2, 205, buildResultItems(listOf(question, question), listOf("Тъкан", "Клетка"), 2), reward, false, {}, {})
        },
        "stats" to { StatsScreenContent(stats, {}) },
        "stats, empty" to { StatsScreenContent(StatsUiState(isLoading = false), {}) }
    )

    @After
    fun tearDown() = stopKoin()

    @Test
    fun noTextIsCutOrSplitOnAnyScreen() {
        val faults = ArrayList<String>()
        val counts = HashMap<String, Int>()
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        for ((width, height) in listOf(360 to 800, 320 to 640)) {
            for (font in listOf(1f, 1.3f, 2f)) {
                for ((name, content) in screens) {
                    val where = "$name, $width dp, font $font"
                    val seen = inspect(where, width, height, font, content, faults)
                    // A text that got no room at all is missing from the tree, so the number must not change.
                    val expected = counts.getOrPut(name) { seen }
                    if (seen != expected || seen == 0) faults.add("$where: $seen texts instead of $expected")
                }
            }
        }
        assertEquals("", faults.joinToString("\n"))
    }

    private fun inspect(
        where: String, width: Int, height: Int, font: Float, content: @Composable () -> Unit, faults: MutableList<String>
    ): Int {
        RuntimeEnvironment.setQualifiers("bg-w${width}dp-h${height}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(font)
        val controller = Robolectric.buildActivity(ComposeStatsActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent { ZnamTheme { ZnamBackground { content() } } }
        repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }

        var seen = 0
        fun visit(node: SemanticsNode) {
            val layouts = ArrayList<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            layouts.forEach { layout ->
                seen++
                val text = layout.layoutInput.text.text
                val textWidth = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
                if (node.size.height + 1 < layout.multiParagraph.height || node.size.width + 2 < textWidth) {
                    faults.add("$where: cut: $text")
                }
                for (line in 0 until layout.lineCount - 1) {
                    val end = layout.getLineEnd(line)
                    if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) {
                        faults.add("$where: split: ${text.substring(0, end)}|${text.substring(end)}")
                    } else if (end in 2 until text.length && text[end - 1] == '-' &&
                        text[end - 2].isLetter() && text[end].isLetter()
                    ) {
                        var from = end - 1
                        while (from > 0 && !text[from - 1].isWhitespace()) from--
                        var to = end
                        while (to < text.length && !text[to].isWhitespace()) to++
                        if (to - from <= 20) {
                            faults.add("$where: split at hyphen: ${text.substring(0, end)}|${text.substring(end)}")
                        }
                    }
                }
            }
            node.children.forEach(::visit)
        }
        roots(activity.window.decorView).forEach { visit(it.semanticsOwner.unmergedRootSemanticsNode) }
        controller.pause().stop().destroy()
        return seen
    }

    private fun roots(view: View): List<RootForTest> =
        (if (view is RootForTest) listOf(view) else emptyList()) +
            (if (view is ViewGroup) (0 until view.childCount).flatMap { roots(view.getChildAt(it)) } else emptyList())
}
