package com.znam.app

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.znam.app.data.StatsDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class QuizViewModelTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var questionDb: AppDatabase
    private lateinit var statsDb: StatsDatabase
    private lateinit var viewModel: QuizViewModel

    @Before
    fun setUp() {
        questionDb = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        questionDb.questionDao().insertAll(
            Question(0, "Q1", "A;B;C;D", "A"),
            Question(0, "Q2", "A;B;C;D", "B")
        )
        statsDb = Room.inMemoryDatabaseBuilder(application, StatsDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val provider = mock(DatabaseProvider::class.java)
        `when`(provider.createDatabase(anyString())).thenReturn(questionDb)

        viewModel = QuizViewModel(
            application = application,
            savedStateHandle = SavedStateHandle(),
            statsDao = statsDb.statsDao(),
            databaseProvider = provider
        )
        viewModel.initialize("class8.db")
        awaitUntil { !viewModel.uiState.value.isLoading }
    }

    @After
    fun tearDown() {
        questionDb.close()
        statsDb.close()
    }

    @Test
    fun afterAnAnswerNothingAdvancesByItself() {
        viewModel.selectAnswer(0)
        val answered = viewModel.uiState.value

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))

        val later = viewModel.uiState.value
        assertEquals(0, later.currentQuestionIndex)
        assertTrue(later.isAnswered)
        assertEquals(answered.elapsedSeconds, later.elapsedSeconds)
    }

    @Test
    fun nextQuestionBeforeAnAnswerDoesNothing() {
        viewModel.nextQuestion()

        val state = viewModel.uiState.value
        assertEquals(0, state.currentQuestionIndex)
        assertFalse(state.isAnswered)
        assertFalse(state.isQuizFinished)
    }

    @Test
    fun theClockRunsAgainWithTheNextQuestion() {
        viewModel.selectAnswer(0)
        viewModel.nextQuestion()
        val before = viewModel.uiState.value
        assertEquals(1, before.currentQuestionIndex)
        assertFalse(before.isAnswered)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))

        assertTrue(viewModel.uiState.value.elapsedSeconds >= before.elapsedSeconds + 2)
    }

    @Test
    fun twoQuickCallsAfterTheLastAnswerInsertOneSession() {
        viewModel.selectAnswer(0)
        viewModel.nextQuestion()
        viewModel.selectAnswer(1)
        viewModel.nextQuestion()
        viewModel.nextQuestion()

        awaitUntil { viewModel.events.value is QuizEvent.ShowInterstitialAd }
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(viewModel.uiState.value.isQuizFinished)
        assertEquals(1, runBlocking { statsDb.statsDao().totalSessions() })
    }

    @Test
    fun theStartedSecondSurvivesAnAnswer() {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(700))
        viewModel.selectAnswer(0)
        looper.idleFor(Duration.ofSeconds(5))
        viewModel.nextQuestion()
        looper.idleFor(Duration.ofMillis(400))

        assertEquals(1, viewModel.uiState.value.elapsedSeconds)
    }

    @Test
    fun initializeCalledTwiceLoadsOnce() {
        val provider = mock(DatabaseProvider::class.java)
        `when`(provider.createDatabase(anyString())).thenReturn(questionDb)
        val second = QuizViewModel(
            application = application,
            savedStateHandle = SavedStateHandle(),
            statsDao = statsDb.statsDao(),
            databaseProvider = provider
        )
        second.initialize("class8.db")
        second.initialize("class8.db")
        awaitUntil { !second.uiState.value.isLoading }

        second.selectAnswer(0)
        second.nextQuestion()
        second.selectAnswer(1)
        second.nextQuestion()
        awaitUntil { second.events.value is QuizEvent.ShowInterstitialAd }

        val results = (second.events.value as QuizEvent.ShowInterstitialAd).results
        assertEquals(2, results.userAnswers.size)
        assertEquals(2, results.questions.size)
        verify(provider, times(1)).createDatabase(anyString())
    }

    private fun awaitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > deadline) fail("Condition not met in $timeoutMillis ms")
            Thread.sleep(10)
        }
    }
}
