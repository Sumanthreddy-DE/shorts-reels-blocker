package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortsExitTest {
    /** One call per second, as the service does it, while Shorts stay on screen. */
    private fun ticks(e: ShortsExit, from: Int, n: Int, locked: Boolean) = List(n) { e.next((from + it) * 1_000L, locked) }

    @Test fun lockedShortsGoBackThenVideosThenPhoneHome() {
        assertEquals(
            listOf(ExitStep.BACK, ExitStep.OPEN_VIDEOS, ExitStep.WAIT, ExitStep.WAIT, ExitStep.PHONE_HOME, ExitStep.BACK),
            ticks(ShortsExit(), 10, 6, locked = true),
        )
    }

    @Test fun unlockedShortsNeverCloseYoutube() {
        assertEquals(
            listOf(ExitStep.BACK, ExitStep.OPEN_VIDEOS, ExitStep.WAIT, ExitStep.WAIT, ExitStep.WAIT, ExitStep.WAIT),
            ticks(ShortsExit(), 10, 6, locked = false),
        )
    }

    @Test fun startsAgainWithBackAfterReachingVideos() {
        val e = ShortsExit()
        e.next(10_000, true)
        e.videosReached()
        assertEquals(ExitStep.BACK, e.next(11_000, true))
    }

    @Test fun skipsBackOnceBackHasClosedYoutube() {
        val e = ShortsExit()
        assertEquals(ExitStep.BACK, e.next(10_000, true))
        e.youtubeLeft()
        assertEquals(ExitStep.OPEN_VIDEOS, e.next(20_000, true))
        e.videosReached()
        assertEquals(ExitStep.OPEN_VIDEOS, e.next(90_000, true))
    }

    @Test fun userLeavingYoutubeDoesNotCountAsBackClosingIt() {
        val e = ShortsExit()
        e.next(10_000, true)
        e.videosReached()
        e.youtubeLeft()
        assertEquals(ExitStep.BACK, e.next(90_000, true))
    }
}
