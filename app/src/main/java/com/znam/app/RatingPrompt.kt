package com.znam.app

import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlin.coroutines.cancellation.CancellationException

private const val MIN_PERCENT = 80
private const val MIN_FINISHED_TESTS = 3
private const val PAUSE_MILLIS = 90L * 24 * 3600 * 1000

/**
 * Whether to ask Google for its rating window. [finishedTests] includes this one;
 * [lastRequestMillis] is 0 when never asked. A last request in the future (clock set back) says no.
 */
internal fun shouldAskForRating(
    score: Int,
    total: Int,
    finishedTests: Int,
    lastRequestMillis: Long,
    nowMillis: Long
): Boolean = total > 0 &&
    score * 100 >= total * MIN_PERCENT &&
    finishedTests >= MIN_FINISHED_TESTS &&
    (lastRequestMillis == 0L || nowMillis - lastRequestMillis >= PAUSE_MILLIS)

/** The stored count and time behind [shouldAskForRating], and the request itself. */
internal class RatingPrompt(
    private val activity: ComponentActivity,
    private val clock: Clock = SystemClock
) {
    private val prefs = activity.getSharedPreferences("RatingPrompt", Context.MODE_PRIVATE)

    /** Counts one finished test and answers whether to ask after it. */
    fun countFinishedTest(score: Int, total: Int): Boolean {
        val finished = prefs.getInt(KEY_FINISHED_TESTS, 0) + 1
        prefs.edit().putInt(KEY_FINISHED_TESTS, finished).apply()
        return shouldAskForRating(
            score, total, finished, prefs.getLong(KEY_LAST_REQUEST, 0L), clock.currentTimeMillis()
        )
    }

    /** Google decides whether a window appears. Does nothing unless the screen is in the foreground. */
    suspend fun request() {
        if (!isResumed()) return
        try {
            val manager = ReviewManagerFactory.create(activity)
            val info = manager.requestReview()
            if (!isResumed()) return
            manager.launchReviewFlow(activity, info)
                .addOnFailureListener {
                    Log.w(TAG, "Rating window failed", it)
                    prefs.edit().remove(KEY_LAST_REQUEST).apply()
                }
            prefs.edit().putLong(KEY_LAST_REQUEST, clock.currentTimeMillis()).apply()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Rating request failed", e)
        }
    }

    private fun isResumed() = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private companion object {
        const val TAG = "RatingPrompt"
        const val KEY_FINISHED_TESTS = "finishedTests"
        const val KEY_LAST_REQUEST = "lastRequestMillis"
    }
}
