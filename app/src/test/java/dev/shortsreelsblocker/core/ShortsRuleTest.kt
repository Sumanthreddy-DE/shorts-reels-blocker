package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsRuleTest {
    private val rule = ShortsRule()

    /** Ticks once per second, starting at [fromMs]. Returns the final state and every decision. */
    private fun run(
        r: ShortsRule, start: RuleState, fromMs: Long, seconds: Int, yt: Boolean, shorts: Boolean,
    ): Pair<RuleState, List<Decision>> {
        var s = start
        val out = mutableListOf<Decision>()
        for (i in 0 until seconds) {
            val d = r.tick(s, fromMs + i * 1000L, yt, shorts)
            s = d.state
            out += d
        }
        return s to out
    }

    @Test fun fiveMinutesOfShortsGoesHomeAndLocks() {
        // First Shorts tick adds 0 ms; 300 more ticks add 300 000 ms.
        val (s, ds) = run(rule, RuleState(), 1_000, 301, yt = true, shorts = true)
        assertEquals(300, ds.indexOfFirst { it.action == Action.GO_HOME })
        assertTrue(ds[300].lockStarted)
        assertEquals(0L, s.shortsMs)
        assertEquals(1_000 + 300_000L + 30 * 60_000L, s.lockUntilMs)
    }

    @Test fun timerContinuesAfterNormalVideos() {
        val (a, _) = run(rule, RuleState(), 1_000, 121, yt = true, shorts = true)
        assertEquals(120_000L, a.shortsMs)
        val (b, ds1) = run(rule, a, 122_000, 60, yt = true, shorts = false)
        assertEquals(120_000L, b.shortsMs)
        assertTrue(ds1.all { it.action == Action.NONE })
        // Back to Shorts: first tick adds 0, then 180 ticks reach 300 000 ms.
        val (_, ds2) = run(rule, b, 182_000, 181, yt = true, shorts = true)
        assertEquals(180, ds2.indexOfFirst { it.action == Action.GO_HOME })
    }

    @Test fun lockBlocksAllYoutubeUntilItEnds() {
        val locked = RuleState(lockUntilMs = 10_000_000)
        assertEquals(Action.GO_HOME, rule.tick(locked, 9_999_999, true, false).action)
        assertEquals(Action.GO_HOME, rule.tick(locked, 5_000_000, true, true).action)
        assertEquals(Action.NONE, rule.tick(locked, 10_000_000, true, false).action)
    }

    @Test fun lockDoesNotCountShortsTime() {
        val locked = RuleState(lockUntilMs = 10_000_000)
        val (s, _) = run(rule, locked, 1_000, 10, yt = true, shorts = true)
        assertEquals(0L, s.shortsMs)
    }

    @Test fun otherAppsNeverActOrCount() {
        val (s, ds) = run(rule, RuleState(shortsMs = 299_000), 1_000, 600, yt = false, shorts = false)
        assertTrue(ds.all { it.action == Action.NONE })
        assertEquals(299_000L, s.shortsMs)
    }

    @Test fun longGapBetweenTicksIsCapped() {
        val a = rule.tick(RuleState(), 1_000, true, true).state
        val b = rule.tick(a, 1_000 + 600_000, true, true).state
        assertEquals(5_000L, b.shortsMs)
    }

    @Test fun clockGoingBackwardsAddsNothing() {
        val a = rule.tick(RuleState(), 100_000, true, true).state
        val b = rule.tick(a, 50_000, true, true).state
        assertEquals(0L, b.shortsMs)
    }

    @Test fun detectionWarningFiresOnceAfterLongYoutubeUseWithoutShorts() {
        val r = ShortsRule(detectionWarnMs = 10_000)
        val (_, ds) = run(r, RuleState(), 1_000, 30, yt = true, shorts = false)
        assertEquals(listOf(10), ds.indices.filter { ds[it].warnDetection })
    }

    @Test fun shortsDetectionResetsTheWarningClock() {
        val r = ShortsRule(detectionWarnMs = 10_000)
        val (a, _) = run(r, RuleState(), 1_000, 9, yt = true, shorts = false)
        val (b, _) = run(r, a, 10_000, 1, yt = true, shorts = true)
        assertEquals(0L, b.youtubeMsSinceDetection)
        val (_, ds) = run(r, b, 11_000, 5, yt = true, shorts = false)
        assertFalse(ds.any { it.warnDetection })
    }
}
