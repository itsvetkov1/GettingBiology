package com.znam.app

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.znam.app.data.QuizSession
import com.znam.app.data.StatsDao
import com.znam.app.data.GamificationDao
import java.util.Locale

/**
 * Sealed class representing possible quiz events emitted as one-shots.
 * Consumed by the UI layer to trigger side effects (navigation, ads, toasts).
 */
sealed class QuizEvent {
    /** Navigate to the result screen with these results. */
    data class NavigateToResults(val results: QuizResults, val gamificationResult: GamificationManager.GamificationResult? = null) : QuizEvent()

    /** Show an interstitial ad before navigating to results. */
    data class ShowInterstitialAd(val results: QuizResults, val gamificationResult: GamificationManager.GamificationResult? = null) : QuizEvent()

    /** No questions available for the selected quiz type. */
    object NoQuestionsAvailable : QuizEvent()
}

/**
 * Immutable snapshot of a completed quiz, passed to the result screen.
 */
data class QuizResults(
    val score: Int,
    val questions: List<Question>,
    val userAnswers: List<String>,
    val elapsedTimeSeconds: Int
)

/**
 * The hint display state for the current question.
 */
data class HintState(
    val hint1Text: String? = null,
    val hint2Text: String? = null,
    val hint1Visible: Boolean = false,
    val hint2Visible: Boolean = false,
    val canShowMore: Boolean = false
) {
    val hintsShown: Int
        get() = when {
            hint2Visible -> 2
            hint1Visible -> 1
            else -> 0
        }
}

/**
 * Represents the feedback state after the user selects an answer.
 */
data class AnswerFeedback(
    val selectedOption: Int,       // 0-indexed
    val correctOption: Int,        // 0-indexed
    val isCorrect: Boolean
)

/**
 * Complete UI state for the quiz screen. The single source of truth.
 */
data class QuizUiState(
    val isLoading: Boolean = true,
    val quizType: String = "",
    val currentQuestionIndex: Int = 0,
    val totalQuestions: Int = 15,
    val question: Question? = null,
    val parsedOptions: List<String> = emptyList(),
    val score: Int = 0,
    val elapsedSeconds: Int = 0,
    val hintState: HintState = HintState(),
    val answerFeedback: AnswerFeedback? = null,  // null = not yet answered
    val explanation: String? = null,  // for the current question, if there is one
    val isQuizFinished: Boolean = false
) {
    val questionCounterText: String
        get() = "${currentQuestionIndex + 1}/$totalQuestions"

    val scoreText: String
        get() = "$score / $totalQuestions"

    val timerText: String
        get() {
            val minutes = elapsedSeconds / 60
            val seconds = elapsedSeconds % 60
            return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }

    val isAnswered: Boolean
        get() = answerFeedback != null

    val canRequestHint: Boolean
        get() = hintState.canShowMore && !isAnswered
}

/**
 * ViewModel managing the full quiz lifecycle.
 *
 * Responsibilities:
 * - Load questions from Room (filtering previously answered)
 * - Manage quiz progression (next question on request, score, timer)
 * - Handle hint reveal logic
 * - Track user answers for the result screen
 * - Persist progress to SharedPreferences
 *
 * Does NOT handle:
 * - Ad loading/display (that stays in the Activity/Composable as a side effect)
 * - Navigation (emits events, UI layer acts on them)
 * - Direct UI manipulation
 */
class QuizViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
    private val statsDao: StatsDao? = null,
    private val databaseProvider: DatabaseProvider = DatabaseProvider(application),
    private val gamificationManager: GamificationManager? = null,
    private val smartSelector: SmartQuestionSelector? = null,
    private val explanationStore: ExplanationStore? = null
) : AndroidViewModel(application) {

    companion object {
        const val MAX_QUESTIONS_PER_SESSION = 15
        private const val PREFS_NAME = "QuizPrefs"
        private const val KEY_ANSWERED_IDS = "AnsweredQuestionIds"
        private const val KEY_LAST_QUIZ_TYPE = "LAST_QUIZ_TYPE"
    }

    //  State 

    private val _uiState = MutableStateFlow(QuizUiState())
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<QuizEvent?>(null)
    val events: StateFlow<QuizEvent?> = _events.asStateFlow()

    private val _gamificationResult = MutableStateFlow<GamificationManager.GamificationResult?>(null)
    val gamificationResult: StateFlow<GamificationManager.GamificationResult?> = _gamificationResult.asStateFlow()

    fun consumeGamificationResult() {
        _gamificationResult.value = null
    }

    //  Internal 

    private var questions: List<Question> = emptyList()
    private val userAnswers = mutableListOf<String>()
    private val answeredQuestionIds = mutableListOf<Int>()
    private var timerJob: Job? = null
    private var initializeCalled = false

    // Part of the current second that had passed before the timer job started its delay,
    // and the moment (elapsedRealtime) the current delay began.
    private var partialMillis = 0L
    private var segmentStartedAt = 0L
    private var totalHintsUsed: Int = 0
    private var isDailyChallenge: Boolean = false

    private val sharedPrefs by lazy {
        getApplication<Application>().getSharedPreferences(PREFS_NAME, 0)
    }

    //  Public API 

    /**
     * Initialize the quiz with a given type. Call once from the UI layer.
     * Loads the database, fetches questions, and starts the timer.
     */
    fun initialize(quizType: String, isDailyChallenge: Boolean = false) {
        if (initializeCalled) return  // a rotation during loading must not load twice
        initializeCalled = true

        this.isDailyChallenge = isDailyChallenge
        _uiState.update { it.copy(quizType = quizType) }

        // Load previously answered question IDs
        val savedIds = sharedPrefs.getStringSet(KEY_ANSWERED_IDS, null)
        if (savedIds != null) {
            answeredQuestionIds.addAll(savedIds.map { it.toInt() })
        }

        // Save quiz type preference
        sharedPrefs.edit().putString(KEY_LAST_QUIZ_TYPE, quizType).apply()

        viewModelScope.launch {
            try {
                val loadedQuestions = withContext(Dispatchers.IO) {
                    val database = databaseProvider.createDatabase(quizType)
                    val allQuestions = database.questionDao().getAllQuestions()

                    // Use smart selection if available, otherwise fall back to shuffle
                    if (smartSelector != null && allQuestions.isNotEmpty()) {
                        smartSelector.selectQuestions(
                            allQuestions = allQuestions,
                            quizType = quizType,
                            count = MAX_QUESTIONS_PER_SESSION,
                            excludeIds = answeredQuestionIds.toSet()
                        )
                    } else {
                        val filtered = allQuestions.filterNot { it.id in answeredQuestionIds }
                        if (filtered.isEmpty() && allQuestions.isNotEmpty()) {
                            answeredQuestionIds.clear()
                            allQuestions.shuffled()
                        } else {
                            filtered
                        }
                    }
                }

                // Clear saved progress if we just reset
                if (answeredQuestionIds.isEmpty()) {
                    sharedPrefs.edit().remove(KEY_ANSWERED_IDS).apply()
                }

                if (loadedQuestions.isEmpty()) {
                    _events.value = QuizEvent.NoQuestionsAvailable
                    return@launch
                }

                explanationStore?.load()

                questions = loadedQuestions
                val totalToShow = minOf(questions.size, MAX_QUESTIONS_PER_SESSION)

                // Initialize user answers list with placeholder
                repeat(totalToShow) {
                    userAnswers.add(SKIPPED_ANSWER)
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        totalQuestions = totalToShow,
                        question = questions[0],
                        parsedOptions = questions[0].getParsedOptions(),
                        hintState = buildHintState(questions[0], 0),
                        explanation = explanationStore?.find(questions[0])
                    )
                }

                startTimer()
            } catch (e: Exception) {
                Log.e("QuizViewModel", "Failed to load questions", e)
                _events.value = QuizEvent.NoQuestionsAvailable
            }
        }
    }

    /**
     * User selected an answer option (0-indexed).
     */
    fun selectAnswer(optionIndex: Int) {
        val state = _uiState.value
        if (state.isAnswered || state.question == null) return

        val question = state.question
        val options = state.parsedOptions
        val selectedText = options.getOrNull(optionIndex) ?: return
        val correctAnswer = question.correctAnswer.trim()
        val isCorrect = selectedText.equals(correctAnswer, ignoreCase = true)
        val correctIndex = options.indexOfFirst {
            it.equals(correctAnswer, ignoreCase = true)
        }

        // Record answer
        if (state.currentQuestionIndex < userAnswers.size) {
            userAnswers[state.currentQuestionIndex] = selectedText
        }
        answeredQuestionIds.add(question.id)
        persistProgress()

        // Record answer for smart learning
        viewModelScope.launch(Dispatchers.IO) {
            try {
                smartSelector?.recordAnswer(
                    quizType = _uiState.value.quizType,
                    questionId = question.id,
                    wasCorrect = isCorrect
                )
            } catch (e: Exception) {
                Log.w("QuizViewModel", "Smart learning recording failed (best-effort)", e)
            }
        }

        val newScore = if (isCorrect) state.score + 1 else state.score

        // The clock stands still until the next question
        stopTimer()

        _uiState.update {
            it.copy(
                score = newScore,
                answerFeedback = AnswerFeedback(
                    selectedOption = optionIndex,
                    correctOption = correctIndex,
                    isCorrect = isCorrect
                )
            )
        }
    }

    /**
     * User tapped "next". Acts only when the current question is answered and the quiz is not
     * finished, so a double tap neither skips a question nor finishes the quiz twice.
     */
    fun nextQuestion() {
        val state = _uiState.value
        if (!state.isAnswered || state.isQuizFinished) return
        advanceToNextQuestion()
    }

    /**
     * User tapped the hint button.
     */
    fun requestHint() {
        val state = _uiState.value
        if (!state.canRequestHint || state.question == null) return

        val question = state.question
        val currentHints = state.hintState

        val newHintState = when (currentHints.hintsShown) {
            0 -> {
                if (!question.hint1.isNullOrBlank()) {
                    currentHints.copy(
                        hint1Text = question.hint1,
                        hint1Visible = true,
                        canShowMore = !question.hint2.isNullOrBlank()
                    )
                } else currentHints
            }
            1 -> {
                if (!question.hint2.isNullOrBlank()) {
                    currentHints.copy(
                        hint2Text = question.hint2,
                        hint2Visible = true,
                        canShowMore = false
                    )
                } else currentHints
            }
            else -> currentHints
        }

        if (newHintState.hintsShown > currentHints.hintsShown) {
            totalHintsUsed++
        }
        _uiState.update { it.copy(hintState = newHintState) }
    }

    /**
     * Consume a one-shot event after the UI layer has acted on it.
     */
    fun consumeEvent() {
        _events.value = null
    }

    //  Internals 

    private fun buildHintState(question: Question, hintsShown: Int): HintState {
        return HintState(
            hint1Text = if (hintsShown >= 1) question.hint1 else null,
            hint2Text = if (hintsShown >= 2) question.hint2 else null,
            hint1Visible = hintsShown >= 1,
            hint2Visible = hintsShown >= 2,
            canShowMore = when {
                !question.hasHints() -> false
                hintsShown >= 2 -> false
                hintsShown == 1 && question.hint2.isNullOrBlank() -> false
                else -> true
            }
        )
    }

    private fun startTimer() {
        timerJob?.cancel()
        segmentStartedAt = SystemClock.elapsedRealtime()
        var nextDelay = (1000L - partialMillis).coerceIn(1L, 1000L)
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(nextDelay)
                nextDelay = 1000L
                partialMillis = 0L
                segmentStartedAt = SystemClock.elapsedRealtime()
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun stopTimer() {
        if (timerJob == null) return  // already stopped: count nothing twice
        timerJob?.cancel()
        timerJob = null
        val passed = SystemClock.elapsedRealtime() - segmentStartedAt
        partialMillis = (partialMillis + passed).coerceIn(0L, 999L)
    }

    private fun advanceToNextQuestion() {
        val state = _uiState.value
        val nextIndex = state.currentQuestionIndex + 1

        if (nextIndex >= state.totalQuestions || nextIndex >= questions.size) {
            finishQuiz()
            return
        }

        val nextQuestion = questions[nextIndex]
        _uiState.update {
            it.copy(
                currentQuestionIndex = nextIndex,
                question = nextQuestion,
                parsedOptions = nextQuestion.getParsedOptions(),
                answerFeedback = null,
                hintState = buildHintState(nextQuestion, 0),
                explanation = explanationStore?.find(nextQuestion)
            )
        }
        startTimer()
    }

    private fun finishQuiz() {
        stopTimer()

        val state = _uiState.value
        val results = QuizResults(
            score = state.score,
            questions = questions.take(state.totalQuestions),
            userAnswers = ArrayList(userAnswers),
            elapsedTimeSeconds = state.elapsedSeconds
        )

        _uiState.update { it.copy(isQuizFinished = true) }

        // Persist quiz session to stats database + process gamification
        viewModelScope.launch(Dispatchers.IO) {
            try {
                statsDao?.insertSession(
                    QuizSession(
                        quizType = state.quizType,
                        score = state.score,
                        totalQuestions = state.totalQuestions,
                        elapsedTimeSeconds = state.elapsedSeconds,
                        hintsUsed = totalHintsUsed,
                        timestamp = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                Log.w("QuizViewModel", "Stats persistence failed (best-effort)", e)
            }

            // Gamification: award XP, update streak, check achievements
            val result = try {
                gamificationManager?.processQuizCompletion(
                    score = state.score,
                    totalQuestions = state.totalQuestions,
                    elapsedTimeSeconds = state.elapsedSeconds,
                    hintsUsed = totalHintsUsed,
                    isDailyChallenge = isDailyChallenge,
                    quizType = state.quizType
                )
            } catch (e: Exception) {
                Log.w("QuizViewModel", "Gamification processing failed (best-effort)", e)
                null
            }
            if (result != null) {
                _gamificationResult.value = result
            }

            // Emit after persistence/gamification continuation so the result UI receives rewards.
            withContext(Dispatchers.Main) {
                _events.value = QuizEvent.ShowInterstitialAd(results, result)
            }
        }
    }

    private fun persistProgress() {
        sharedPrefs.edit()
            .putStringSet(KEY_ANSWERED_IDS, answeredQuestionIds.map { it.toString() }.toSet())
            .apply()
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
    }
}
