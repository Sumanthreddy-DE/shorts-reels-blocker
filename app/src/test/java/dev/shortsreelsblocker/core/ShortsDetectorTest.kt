package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class FakeNode(
    override val viewId: String? = null,
    override val text: CharSequence? = null,
    override val contentDescription: CharSequence? = null,
    override val isSelected: Boolean = false,
    val kids: List<FakeNode> = emptyList(),
) : UiNode {
    override val childCount get() = kids.size
    override fun child(i: Int): UiNode? = kids.getOrNull(i)
}

private const val YT = ShortsDetector.YOUTUBE

class ShortsDetectorTest {
    @Test fun reelPlayerIdMeansShorts() {
        val root = FakeNode(kids = listOf(FakeNode(kids = listOf(FakeNode(viewId = "$YT:id/reel_player_page_container")))))
        assertTrue(ShortsDetector.isShorts(root))
    }

    @Test fun selectedShortsTabMeansShorts() {
        val tab = FakeNode(contentDescription = "Shorts", isSelected = true)
        assertTrue(ShortsDetector.isShorts(FakeNode(kids = listOf(tab))))
    }

    @Test fun unselectedShortsTabIsNotShorts() {
        // Negative control: the Shorts tab is visible on every YouTube home screen.
        val home = FakeNode(kids = listOf(
            FakeNode(contentDescription = "Home", isSelected = true),
            FakeNode(contentDescription = "Shorts", isSelected = false),
            FakeNode(viewId = "$YT:id/watch_player"),
        ))
        assertFalse(ShortsDetector.isShorts(home))
    }

    @Test fun nullRootIsNotShorts() {
        assertFalse(ShortsDetector.isShorts(null))
    }

    @Test fun nodeLimitStopsTheWalk() {
        val deep = FakeNode(kids = List(50) { FakeNode() } + FakeNode(viewId = "$YT:id/reel_recycler"))
        assertFalse(ShortsDetector.isShorts(deep, maxNodes = 10))
        assertTrue(ShortsDetector.isShorts(deep, maxNodes = 100))
    }

    @Test fun viewIdsListsDistinctIdsOnly() {
        val root = FakeNode(viewId = "a", kids = listOf(FakeNode(viewId = "b"), FakeNode(viewId = "a"), FakeNode(text = "private text")))
        assertEquals(listOf("a", "b"), ShortsDetector.viewIds(root))
    }
}
