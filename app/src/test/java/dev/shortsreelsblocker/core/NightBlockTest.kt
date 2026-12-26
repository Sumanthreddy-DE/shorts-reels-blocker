package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NightBlockTest {
    private val night = NightBlock()
    private fun at(h: Int, m: Int = 0) = h * 60 + m

    @Test fun defaultRunsFrom23To10() {
        assertFalse(night.isActive(at(22, 59)))
        assertTrue(night.isActive(at(23)))
        assertTrue(night.isActive(at(0)))
        assertTrue(night.isActive(at(9, 59)))
        assertFalse(night.isActive(at(10)))
        assertFalse(night.isActive(at(15)))
    }

    @Test fun canOnlyBeLoosenedInTheDaytime() {
        assertTrue(night.canLoosen(at(10)))
        assertTrue(night.canLoosen(at(17, 59)))
        assertFalse(night.canLoosen(at(18)))
        assertFalse(night.canLoosen(at(22, 59)))
        assertFalse(night.canLoosen(at(23)))
        assertFalse(night.canLoosen(at(3)))
        assertFalse(night.canLoosen(at(9, 59)))
    }

    @Test fun neverLoosenableWhileActive() {
        for (start in NightBlock.START_RANGE step 17) for (end in NightBlock.END_RANGE step 13) {
            val n = NightBlock(start, end)
            for (m in 0 until 24 * 60) assertFalse("$n at $m", n.isActive(m) && n.canLoosen(m))
        }
    }

    @Test fun rejectsTimesThatWouldSwitchItOff() {
        assertThrows(IllegalArgumentException::class.java) { NightBlock(startMin = at(3)) }
        assertThrows(IllegalArgumentException::class.java) { NightBlock(endMin = 0) }
    }

    @Test fun blocksTheThreeAppsAndOnlyThem() {
        assertEquals(setOf("Brave", "YouTube", "Instagram"), NightApps.blocked(withExtra = false).values.toSet())
        assertEquals(setOf("Brave", "YouTube", "Instagram", "Chrome", "X"), NightApps.blocked(withExtra = true).values.toSet())
        assertFalse("com.whatsapp" in NightApps.blocked(withExtra = true))
    }

    @Test fun labelsHaveTwoDigits() {
        assertEquals("09:05", NightBlock.label(at(9, 5)))
    }
}
