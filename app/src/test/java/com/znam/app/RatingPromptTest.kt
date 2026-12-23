package com.znam.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingPromptTest {

    private val now = 1_800_000_000_000L
    private val ninetyDays = 90L * 24 * 3600 * 1000

    private fun ask(score: Int = 15, total: Int = 15, finishedTests: Int = 3, lastRequest: Long = 0L) =
        shouldAskForRating(score, total, finishedTests, lastRequest, now)

    @Test
    fun needsEightyPercent() {
        assertTrue(ask(score = 12))
        assertFalse(ask(score = 11))
    }

    @Test
    fun needsThreeFinishedTests() {
        assertTrue(ask(finishedTests = 3))
        assertFalse(ask(finishedTests = 2))
    }

    @Test
    fun waitsNinetyDaysAfterTheLastRequest() {
        assertTrue(ask(lastRequest = now - ninetyDays))
        assertFalse(ask(lastRequest = now - ninetyDays + 1))
    }

    @Test
    fun neverAskedNeedsNoPause() {
        assertTrue(shouldAskForRating(15, 15, 3, 0L, ninetyDays - 1))
    }

    @Test
    fun saysNoWhenTheLastRequestIsInTheFuture() {
        assertFalse(ask(lastRequest = now + 1))
        assertFalse(ask(lastRequest = now + ninetyDays))
    }

    @Test
    fun saysNoWithoutQuestions() {
        assertFalse(ask(score = 0, total = 0))
    }
}
