package com.znam.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat

class SelectQuizActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_select_quiz)

        findViewById<Button>(R.id.btnClass8).setOnClickListener {
            startQuiz("class8.db")
        }
        findViewById<Button>(R.id.btnClass9).setOnClickListener {
            startQuiz("class9.db")
        }
        findViewById<Button>(R.id.btnClass10).setOnClickListener {
            startQuiz("class10.db")
        }
        findViewById<Button>(R.id.btnEntranceExam).setOnClickListener {
            startQuiz("db_entrance_exam.db")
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
