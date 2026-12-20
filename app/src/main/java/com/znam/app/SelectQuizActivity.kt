package com.znam.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.znam.app.ui.SelectQuizContent
import com.znam.app.ui.ZnamBackground
import com.znam.app.ui.theme.ZnamTheme
import com.znam.app.ui.theme.enableZnamEdgeToEdge

class SelectQuizActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableZnamEdgeToEdge()

        setContent {
            ZnamTheme {
                ZnamBackground {
                    SelectQuizContent(onSelect = this::startQuiz)
                }
            }
        }
    }

    private fun startQuiz(databaseName: String) {
        val intent = Intent(this, ComposeQuizActivity::class.java).apply {
            putExtra("QUIZ_TYPE", databaseName)
        }
        // Save quiz type to SharedPreferences
        val sharedPref = getSharedPreferences("QuizPrefs", MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString("LAST_QUIZ_TYPE", databaseName)
            apply()
        }
        startActivity(intent)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}
