package com.znam.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.google.android.material.card.MaterialCardView
import com.znam.app.ui.QuizRewardSummary
import com.znam.app.ui.theme.ZnamTheme
import java.util.Locale

class ResultActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_result)

        val quizResult = readQuizResult() ?: run {
            Log.e("QuizDebug", "Missing quiz result extra")
            finish()
            return
        }
        val score = quizResult.score
        val questions = quizResult.questions
        val userAnswers = quizResult.userAnswers
        val elapsedTimeInSeconds = quizResult.elapsedTimeInSeconds
        val totalQuestions = questions.size.coerceAtMost(QuizViewModel.MAX_QUESTIONS_PER_SESSION)

        // Format the elapsed time
        val minutes = elapsedTimeInSeconds / 60
        val seconds = elapsedTimeInSeconds % 60
        val timeString = String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)

        findViewById<TextView>(R.id.result_text_view).apply {
            val fullText = getString(R.string.result_format, score, totalQuestions)
            val spannable = SpannableString(fullText)
            val tealColor = ContextCompat.getColor(this@ResultActivity, R.color.md_theme_light_primary)
            val scoreStart = fullText.indexOf("$score/$totalQuestions")
            if (scoreStart != -1) {
                spannable.setSpan(
                    ForegroundColorSpan(tealColor),
                    scoreStart,
                    fullText.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            text = spannable
            alpha = 0f
            animate().alpha(1f).setDuration(1000).start()
        }

        findViewById<TextView>(R.id.time_text_view).apply {
            text = getString(R.string.time_format, timeString)
            alpha = 0f
            animate().alpha(1f).setDuration(1000).start()
        }

        // Gamification summary
        setupGamificationView()

        val questionsLayout = findViewById<LinearLayout>(R.id.questions_layout)

        questions.forEachIndexed { index, question ->
            if (index < totalQuestions) {
                val userAnswer = userAnswers.getOrNull(index) ?: SKIPPED_ANSWER
                Log.d("QuizDebug", "Displaying Question ${index + 1}: Correct Answer: ${question.correctAnswer}, User Answer: $userAnswer")
                questionsLayout.addView(createQuestionView(questionsLayout, question, userAnswer))
            }
        }

        findViewById<Button>(R.id.restart_quiz_button).setOnClickListener {
            startActivity(Intent(this, SelectQuizActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }
    }

    private fun setupGamificationView() {
        val composeView = findViewById<ComposeView>(R.id.gamification_compose_view)
        val xpEarned = intent.getIntExtra(EXTRA_XP_EARNED, -1)

        if (xpEarned < 0) {
            // No gamification data — hide the view
            composeView.visibility = View.GONE
            return
        }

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

        val gamResult = GamificationManager.GamificationResult(
            xpEarned = xpEarned,
            newTotalXp = newTotalXp,
            oldLevel = oldLevel,
            newLevel = newLevel,
            leveledUp = leveledUp,
            currentStreak = currentStreak,
            newAchievements = newAchievements,
            xpBreakdown = xpBreakdown
        )

        composeView.setContent {
            ZnamTheme {
                QuizRewardSummary(result = gamResult)
            }
        }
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

    private fun createQuestionView(parent: ViewGroup, question: Question, userAnswer: String?): View {
        val view = layoutInflater.inflate(R.layout.item_question_result, parent, false)

        val questionTextView = view.findViewById<TextView>(R.id.tv_question_text)
        val correctAnswerTextView = view.findViewById<TextView>(R.id.tv_correct_answer)
        val userAnswerTextView = view.findViewById<TextView>(R.id.tv_user_answer)

        questionTextView.text = question.questionText
        correctAnswerTextView.text = getString(R.string.correct_answer_format, question.correctAnswer)

        val isCorrect = userAnswer?.trim()?.equals(question.correctAnswer.trim(), ignoreCase = true) == true

        if (!isCorrect) {
            userAnswerTextView.visibility = View.VISIBLE
            userAnswerTextView.text = if (userAnswer == SKIPPED_ANSWER) {
                getString(R.string.skipped_answer)
            } else {
                getString(R.string.your_answer_format, userAnswer)
            }
        } else {
            userAnswerTextView.visibility = View.GONE
        }

        return view
    }
}
