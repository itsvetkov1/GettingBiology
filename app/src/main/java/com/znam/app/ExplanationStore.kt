package com.znam.app

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Short explanations for some questions, read once from `assets/explanations.json`.
 *
 * Call [load] before the first [find]; it reads the file off the main thread and is cheap on
 * every later call. A broken or missing file means no explanations, never a crash.
 */
class ExplanationStore(private val context: Context) {

    private val mutex = Mutex()

    @Volatile
    private var entries: Map<String, String>? = null

    /** Keys of every entry of the file, in the form [keyOf] builds them. Empty until [load] ran. */
    internal val keys: Set<String>
        get() = entries?.keys.orEmpty()

    /** Reads the file once, off the main thread. Safe to call from any coroutine, any number of times. */
    suspend fun load() {
        if (entries != null) return
        mutex.withLock {
            if (entries == null) {
                entries = withContext(Dispatchers.IO) { read() }
            }
        }
    }

    /** The explanation for [question], matched by its normalised text and right answer, or null. */
    fun find(question: Question): String? =
        entries?.get(keyOf(question.questionText, question.correctAnswer))

    private fun read(): Map<String, String> = try {
        val text = context.assets.open(FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(text)
        val result = HashMap<String, String>(array.length() * 2)
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val why = item.optString("why").trim()
            if (why.isNotEmpty()) {
                result[keyOf(item.getString("q"), item.getString("a"))] = why
            }
        }
        result
    } catch (e: Exception) {
        Log.w(TAG, "Explanations could not be read", e)
        emptyMap()
    }

    internal companion object {
        private const val TAG = "ExplanationStore"
        private const val FILE_NAME = "explanations.json"
        private const val SEPARATOR = '\n'

        /** Trim, runs of whitespace become one space, lower case. */
        fun normalize(text: String): String {
            val out = StringBuilder(text.length)
            var pendingSpace = false
            for (ch in text.trim()) {
                if (ch.isWhitespace()) {
                    pendingSpace = true
                } else {
                    if (pendingSpace) out.append(' ')
                    pendingSpace = false
                    out.append(ch)
                }
            }
            return out.toString().lowercase()
        }

        fun keyOf(question: String, answer: String): String =
            normalize(question) + SEPARATOR + normalize(answer)
    }
}
