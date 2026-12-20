package com.znam.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExplanationStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = ExplanationStore(context)

    @Before
    fun load() {
        runBlocking { store.load() }
    }

    @Test
    fun findsTheExplanationsOfEachDatabase() {
        assertEquals(51, withExplanation("class8.db").size)
        assertEquals(70, withExplanation("class9.db").size)
        assertEquals(64, withExplanation("class10.db").size)
        assertEquals(177, withExplanation("db_entrance_exam.db").size)
    }

    @Test
    fun aQuestionThatIsNotListedGivesNull() {
        val question = Question(1, "A question nobody wrote an explanation for", "yes;no", "yes")

        assertNull(store.find(question))
    }

    @Test
    fun everyEntryOfTheFileIsUsedAtLeastOnce() {
        val used = listOf("class8.db", "class9.db", "class10.db", "db_entrance_exam.db")
            .flatMap { withExplanation(it) }
            .map { ExplanationStore.keyOf(it.questionText, it.correctAnswer) }
            .toSet()

        assertEquals(store.keys, used)
    }

    @Test
    fun normalisingTrimsCollapsesSpacesAndLowersCase() {
        assertEquals("a b c", ExplanationStore.normalize("  A \n  B\t C  "))
    }

    private fun withExplanation(dbName: String): List<Question> {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .createFromAsset(dbName)
            .allowMainThreadQueries()
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .build()
        try {
            return db.questionDao().getAllQuestions().filter { store.find(it) != null }
        } finally {
            db.close()
        }
    }
}
