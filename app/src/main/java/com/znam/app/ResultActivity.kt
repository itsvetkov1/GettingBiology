package com.znam.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.znam.app.ui.ResultContent
import com.znam.app.ui.ZnamBackground
import com.znam.app.ui.animationsEnabled
import com.znam.app.ui.buildResultItems
import com.znam.app.ui.theme.ZnamTheme
import com.znam.app.ui.theme.enableZnamEdgeToEdge
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ResultActivity : AppCompatActivity() {
    private var ratingWait: Job? = null
    private var ratingDueAt = 0L // 0 = no rating request is waiting

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableZnamEdgeToEdge()

        val quizResult = readQuizResult() ?: run {
            Log.e("QuizDebug", "Missing quiz result extra")
            finish()
            return
        }
        val totalQuestions = quizResult.questions.size.coerceAtMost(QuizViewModel.MAX_QUESTIONS_PER_SESSION)
        val items = buildResultItems(quizResult.questions, quizResult.userAnswers, totalQuestions)
        val reward = readGamificationResult()
        val perfect = totalQuestions > 0 && quizResult.score == totalQuestions
        scheduleRatingRequest(savedInstanceState, quizResult.score, totalQuestions)

        setContent {
            ZnamTheme {
                ZnamBackground {
                    // The rain plays once: not again after a rotation, not when animations are off.
                    var rainPlayed by rememberSaveable { mutableStateOf(false) }
                    val context = LocalContext.current
                    val rain = remember { !rainPlayed && perfect && animationsEnabled(context) }
                    LaunchedEffect(Unit) { rainPlayed = true }

                    ResultContent(
                        score = quizResult.score,
                        total = totalQuestions,
                        elapsedSeconds = quizResult.elapsedTimeInSeconds,
                        items = items,
                        reward = reward,
                        confetti = rain,
                        onNewTest = this@ResultActivity::startNewTest,
                        onShare = { shareResult(quizResult.score, totalQuestions) }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_RATING_DUE_AT, ratingDueAt)
    }

    override fun onStop() {
        // Leaving the screen cancels the waiting; a rotation is not leaving.
        if (!isChangingConfigurations) {
            ratingWait?.cancel()
            ratingDueAt = 0L
        }
        super.onStop()
    }

    /** Counts the test once, when the screen is first opened; a rotation only resumes the waiting. */
    private fun scheduleRatingRequest(savedInstanceState: Bundle?, score: Int, total: Int) {
        val prompt = RatingPrompt(this)
        ratingDueAt = if (savedInstanceState != null) {
            savedInstanceState.getLong(STATE_RATING_DUE_AT)
        } else if (prompt.countFinishedTest(score, total)) {
            SystemClock.currentTimeMillis() + RATING_DELAY_MILLIS
        } else {
            0L
        }
        if (ratingDueAt == 0L) return
        ratingWait = lifecycleScope.launch {
            // At least 1 ms, so that a recreated screen is resumed before the check.
            delay((ratingDueAt - SystemClock.currentTimeMillis()).coerceIn(1L, RATING_DELAY_MILLIS))
            prompt.request()
            ratingDueAt = 0L
        }
    }

    private fun shareResult(score: Int, total: Int) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text_format, score, total, STORE_LINK))
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_button)))
        } catch (e: ActivityNotFoundException) {
            Log.w("ResultActivity", "No app can share", e)
        }
    }

    private fun startNewTest() {
        // Returns to the "Избери тест" screen already open underneath, instead of starting a second one.
        startActivity(
            Intent(this, SelectQuizActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    private fun readGamificationResult(): GamificationManager.GamificationResult? {
        val xpEarned = intent.getIntExtra(EXTRA_XP_EARNED, -1)
        if (xpEarned < 0) return null

        val newTotalXp = intent.getIntExtra(EXTRA_NEW_TOTAL_XP, 0)
        val oldLevel = intent.getIntExtra(EXTRA_OLD_LEVEL, 1)
        val newLevel = intent.getIntExtra(EXTRA_NEW_LEVEL, 1)
        val leveledUp = intent.getBooleanExtra(EXTRA_LEVELED_UP, false)
        val currentStreak = intent.getIntExtra(EXTRA_CURRENT_STREAK, 0)
        val newAchievements = intent.getStringArrayExtra(EXTRA_NEW_ACHIEVEMENTS)?.toList() ?: emptyList()
        val breakdownLabels = intent.getStringArrayExtra(EXTRA_XP_BREAKDOWN_LABELS)?.toList() ?: emptyList()
        val breakdownAmounts = intent.getIntArrayExtra(EXTRA_XP_BREAKDOWN_AMOUNTS)?.toList() ?: emptyList()
        val xpBreakdown = breakdownLabels.zip(breakdownAmounts).map { (label, amount) ->
            GamificationManager.XpComponent(label = label, amount = amount)
        }

        return GamificationManager.GamificationResult(
            xpEarned = xpEarned,
            newTotalXp = newTotalXp,
            oldLevel = oldLevel,
            newLevel = newLevel,
            leveledUp = leveledUp,
            currentStreak = currentStreak,
            newAchievements = newAchievements,
            xpBreakdown = xpBreakdown
        )
    }

    private fun readQuizResult(): QuizResult? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_QUIZ_RESULT, QuizResult::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_QUIZ_RESULT)
        }
    }

    companion object {
        private const val STORE_LINK = "https://play.google.com/store/apps/details?id=com.znam.app"
        private const val STATE_RATING_DUE_AT = "ratingDueAt"
        private const val RATING_DELAY_MILLIS = 2000L
        const val EXTRA_QUIZ_RESULT = "com.znam.app.EXTRA_QUIZ_RESULT"
        const val EXTRA_XP_EARNED = "com.znam.app.EXTRA_XP_EARNED"
        const val EXTRA_NEW_TOTAL_XP = "com.znam.app.EXTRA_NEW_TOTAL_XP"
        const val EXTRA_OLD_LEVEL = "com.znam.app.EXTRA_OLD_LEVEL"
        const val EXTRA_NEW_LEVEL = "com.znam.app.EXTRA_NEW_LEVEL"
        const val EXTRA_LEVELED_UP = "com.znam.app.EXTRA_LEVELED_UP"
        const val EXTRA_CURRENT_STREAK = "com.znam.app.EXTRA_CURRENT_STREAK"
        const val EXTRA_NEW_ACHIEVEMENTS = "com.znam.app.EXTRA_NEW_ACHIEVEMENTS"
        const val EXTRA_XP_BREAKDOWN_LABELS = "com.znam.app.EXTRA_XP_BREAKDOWN_LABELS"
        const val EXTRA_XP_BREAKDOWN_AMOUNTS = "com.znam.app.EXTRA_XP_BREAKDOWN_AMOUNTS"
    }
}
