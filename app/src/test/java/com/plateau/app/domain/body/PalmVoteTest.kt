package com.plateau.app.domain.body

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PalmVoteTest {
    private fun PalmVote.feed(vararg frames: Boolean): Boolean = frames.map { add(it) }.last()

    @Test
    fun threeOfFiveTriggers() {
        assertTrue(PalmVote().feed(true, false, true, false, true))
    }

    @Test
    fun twoOfFiveDoesNot() {
        assertFalse(PalmVote().feed(true, false, false, true, false))
    }

    @Test
    fun oldFramesFallOutOfWindow() {
        assertFalse(PalmVote().feed(true, true, false, false, false, false, true))
    }

    @Test
    fun resetClears() {
        val vote = PalmVote()
        vote.feed(true, true)
        vote.reset()
        assertFalse(vote.add(true))
    }
}
