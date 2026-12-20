package com.znam.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocaleHelperTest {

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun savedEnglishAndEnglishPhoneStillGiveBulgarian() {
        RuntimeEnvironment.setQualifiers("en")
        val base = ApplicationProvider.getApplicationContext<Context>()
        base.getSharedPreferences("QuizPrefs", Context.MODE_PRIVATE)
            .edit().putString("app_language", "en").commit()

        val context = LocaleHelper.applyLocale(base)

        assertEquals("bg", context.resources.configuration.locales[0].language)
        assertEquals("Започни", context.getString(R.string.start_button))
    }
}
