package com.znam.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.znam.app.ui.StatsScreen
import com.znam.app.ui.theme.ZnamTheme
import com.znam.app.ui.theme.enableZnamEdgeToEdge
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
        enableZnamEdgeToEdge()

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
