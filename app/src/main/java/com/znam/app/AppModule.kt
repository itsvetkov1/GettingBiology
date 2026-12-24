package com.znam.app

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

val appModule = module {
    single { DatabaseProvider(androidContext()) }

    factory<AppDatabase> { (quizType: String) ->
        get<DatabaseProvider>().createDatabase(quizType)
    }

    factory<QuestionDao> { (quizType: String) ->
        get<AppDatabase> { parametersOf(quizType) }.questionDao()
    }

    factory<UserProgressDao> { (quizType: String) ->
        get<AppDatabase> { parametersOf(quizType) }.userProgressDao()
    }

    // Stats — shared database across all quiz types
    single<com.znam.app.data.StatsDatabase> {
        get<DatabaseProvider>().getStatsDatabase()
    }

    single<com.znam.app.data.StatsDao> {
        get<com.znam.app.data.StatsDatabase>().statsDao()
    }

    // Gamification
    single<Clock> { SystemClock }

    single<com.znam.app.data.GamificationDao> {
        get<com.znam.app.data.StatsDatabase>().gamificationDao()
    }

    single { DailyChallengeManager(gamificationDao = get(), clock = get()) }
    single { GamificationManager(gamificationDao = get(), dailyChallengeManager = get(), clock = get()) }

    // Smart learning
    single<com.znam.app.data.QuestionPerformanceDao> {
        get<com.znam.app.data.StatsDatabase>().questionPerformanceDao()
    }

    single { SmartQuestionSelector(performanceDao = get()) }

    // Explanations shown after an answer
    single { ExplanationStore(androidContext()) }

    // Consent for ads: a single one, it remembers whether an update has succeeded in this process
    single { AdConsent(androidContext()) }

    // ViewModels
    viewModel {
        StatsViewModel(
            application = androidContext() as android.app.Application,
            statsDao = get(),
            gamificationDao = get()
        )
    }
    viewModel {
        QuizViewModel(
            application = androidContext() as android.app.Application,
            savedStateHandle = get(),
            statsDao = get(),
            databaseProvider = get(),
            gamificationManager = get(),
            smartSelector = get(),
            explanationStore = get()
        )
    }
}
