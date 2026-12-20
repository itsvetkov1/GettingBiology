package com.znam.app.ui

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.znam.app.AnswerFeedback
import com.znam.app.ComposeStatsActivity
import com.znam.app.HintState
import com.znam.app.Question
import com.znam.app.QuizUiState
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
 * Real touches on the quiz: the hint pill and the "next" pill share one place at the foot, and
 * only the visible one may react. Positions are in pixels of a 360 x 800 dp screen at 2x.
 *
 * One test method on purpose, see [TextFitsTest]. The SDK differs from that test's on purpose as
 * well: each SDK has its own sandbox, and Compose's main dispatcher lives as long as the sandbox.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QuizTapTest {

    private val calls = ArrayList<String>()
    private lateinit var activity: ComponentActivity

    @After
    fun tearDown() = stopKoin()

    @Test
    fun onlyTheVisiblePillTakesTaps() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        RuntimeEnvironment.setQualifiers("bg-w360dp-h800dp-port-xhdpi")
        val first = QuizUiState(
            isLoading = false,
            quizType = "class8.db",
            currentQuestionIndex = 3,
            question = Question(1, "First?", "A1;B1;C1;D1", "B1", "h1", "h2"),
            parsedOptions = listOf("A1", "B1", "C1", "D1"),
            hintState = HintState(null, null, false, false, true)
        )
        var state by mutableStateOf(first)
        activity = Robolectric.buildActivity(ComposeStatsActivity::class.java).setup().get()
        activity.setContent {
            ZnamTheme {
                ZnamBackground {
                    QuizContent(
                        state = state,
                        onOptionSelected = {
                            calls.add("option $it")
                            state = state.copy(answerFeedback = AnswerFeedback(it, 1, it == 1))
                        },
                        onHintRequested = { calls.add("hint") },
                        onNext = {
                            calls.add("next")
                            state = first.copy(currentQuestionIndex = state.currentQuestionIndex + 1, question = first.question!!.copy(questionText = "Question ${state.currentQuestionIndex + 2}?"))
                        }
                    )
                }
            }
        }
        frames(40)

        expect("a tap on the hint pill", "hint") { tapFoot(); frames(20) }
        expect("a tap beside the hint pill") { tap(80f, 1490f); frames(20) }
        expect("a tap on the second answer", "option 1") { tap(400f, 490f); frames(40) }
        expect("a tap on an answer after the answer") { tap(400f, 610f); frames(20) }
        expect("a double tap on next", "next") { tapFoot(); tapFoot(); frames(60) }
        expect("the hint pill of the next question", "hint") { tapFoot(); frames(20) }
        expect("an answer of the next question", "option 1") { tap(400f, 490f); frames(40) }
        expect("next again", "next") { tapFoot(); frames(60) }
        expect("the first tap after the change is an answer", "option 2") { tap(400f, 610f); frames(40) }
    }

    private fun expect(what: String, vararg expected: String, action: () -> Unit) {
        calls.clear()
        action()
        assertEquals(what, expected.toList(), calls.toList())
    }

    private fun tapFoot() = tap(360f, 1490f)

    private fun tap(x: Float, y: Float) {
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
            activity.window.decorView.dispatchTouchEvent(event)
            event.recycle()
            frames(2)
        }
    }

    private fun frames(count: Int) = repeat(count) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
}
