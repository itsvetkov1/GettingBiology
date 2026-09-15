package com.znam.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.znam.app.ui.theme.ZnamTheme
import com.znam.app.ui.StatsScreen
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * Compose-based statistics activity. Hosts StatsScreen.
 * Stats load automatically via the ViewModel's init block.
 */
class ComposeStatsActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    private val statsViewModel: StatsViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            ZnamTheme {
                StatsScreen(
                    viewModel = statsViewModel,
                    onNavigateBack = { finish() }
                )
            }
        }
    }
}
