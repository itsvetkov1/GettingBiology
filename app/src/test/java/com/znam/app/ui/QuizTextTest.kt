package com.znam.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class QuizTextTest {

    private val nbHyphen = 0x2011.toChar()

    @Test
    fun shortWordGetsTheNonBreakingHyphen() {
        assertEquals("най" + nbHyphen + "малката", displayText("най-малката"))
    }

    @Test
    fun wordLongerThanTwentyCharactersKeepsItsHyphen() {
        val word = "свръхдълга-хипотетична-дума"
        assertEquals(true, word.length > 20)
        assertEquals(word, displayText(word))
    }

    @Test
    fun hyphenAtTheStartOrTheEndOfAWordIsKept() {
        assertEquals("-начало", displayText("-начало"))
        assertEquals("край-", displayText("край-"))
    }

    @Test
    fun hyphenBetweenSpacesIsKept() {
        assertEquals("а - б", displayText("а - б"))
    }
}
