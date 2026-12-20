package com.znam.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.znam.app.data.GamificationDao
import com.znam.app.ui.HomeContent
import com.znam.app.ui.HomeProfile
import com.znam.app.ui.ZnamBackground
import com.znam.app.ui.theme.ZnamTheme
import com.znam.app.ui.theme.enableZnamEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

class WelcomeActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    private val gamificationDao: GamificationDao by inject()
    private val dailyChallengeManager: DailyChallengeManager by inject()

    private var profile by mutableStateOf<HomeProfile?>(null)
    private var challengeDone by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableZnamEdgeToEdge()

        setContent {
            ZnamTheme {
                ZnamBackground {
                    HomeContent(
                        languageIsBulgarian = LocaleHelper.getSavedLanguage(this@WelcomeActivity) == LocaleHelper.LANGUAGE_BG,
                        profile = profile,
                        challengeNameRes = dailyChallengeManager.getTodaysChallengeNameResId(),
                        challengeDone = challengeDone,
                        onToggleLanguage = this::toggleLanguage,
                        onStart = this::navigateToQuiz,
                        onDailyChallenge = this::startDailyChallenge,
                        onStats = this::navigateToStats
                    )
                }
            }
        }

        // Level, XP, streak and the daily state are read again every time Home comes to the front.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { refresh() }
        }
    }

    private suspend fun refresh() {
        val (loaded, completed) = withContext(Dispatchers.IO) {
            val loadedProfile = try {
                gamificationDao.getProfile()
            } catch (e: Exception) {
                null
            }
            loadedProfile to dailyChallengeManager.isTodaysChallengeCompleted()
        }
        profile = loaded?.let { HomeProfile(it.level, it.totalXp, it.currentStreak) }
        challengeDone = completed
    }

    private fun toggleLanguage() {
        val nextLanguage = if (LocaleHelper.getSavedLanguage(this) == LocaleHelper.LANGUAGE_BG) {
            LocaleHelper.LANGUAGE_EN
        } else {
            LocaleHelper.LANGUAGE_BG
        }
        LocaleHelper.setSavedLanguage(this, nextLanguage)
        recreate()
    }

    private fun startDailyChallenge() {
        lifecycleScope.launch {
            val completed = withContext(Dispatchers.IO) {
                dailyChallengeManager.isTodaysChallengeCompleted()
            }
            if (completed) {
                challengeDone = true
                return@launch
            }

            val currentChallengeType = dailyChallengeManager.getTodaysChallengeType()
            val intent = Intent(this@WelcomeActivity, ComposeQuizActivity::class.java).apply {
                putExtra("QUIZ_TYPE", currentChallengeType)
                putExtra("IS_DAILY_CHALLENGE", true)
            }
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    private fun navigateToQuiz() {
        val intent = Intent(this, SelectQuizActivity::class.java)
        startActivity(intent)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun navigateToStats() {
        val intent = Intent(this, ComposeStatsActivity::class.java)
        startActivity(intent)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}
