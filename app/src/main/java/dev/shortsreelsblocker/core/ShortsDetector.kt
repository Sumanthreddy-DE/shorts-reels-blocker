package dev.shortsreelsblocker.core

/** The slice of an accessibility node the detector needs. Lets tests use plain fakes. */
interface UiNode {
    val viewId: String?
    val text: CharSequence?
    val contentDescription: CharSequence?
    val isSelected: Boolean
    val childCount: Int
    fun child(i: Int): UiNode?
}

object ShortsDetector {
    const val YOUTUBE = "com.google.android.youtube"

    /** Unverified until Task 6; update from the diagnostics screen when YouTube changes. */
    private val SHORTS_VIEW_IDS = setOf(
        "$YOUTUBE:id/reel_recycler",
        "$YOUTUBE:id/reel_player_page_container",
        "$YOUTUBE:id/reel_watch_player",
    )

    fun isShorts(root: UiNode?, maxNodes: Int = 2000): Boolean {
        var found = false
        walk(root, maxNodes) { n ->
            if (n.viewId in SHORTS_VIEW_IDS) found = true
            if (n.isSelected && (isShortsLabel(n.contentDescription) || isShortsLabel(n.text))) found = true
            found
        }
        return found
    }

    /** Distinct view IDs only: never text, so diagnostics hold no screen content. */
    fun viewIds(root: UiNode?, maxNodes: Int = 2000): List<String> {
        val ids = LinkedHashSet<String>()
        walk(root, maxNodes) { n -> n.viewId?.let { ids += it }; false }
        return ids.toList()
    }

    private fun isShortsLabel(s: CharSequence?) = s?.toString()?.trim().equals("Shorts", ignoreCase = true)

    /** Breadth-first; [visit] returns true to stop early. */
    private fun walk(root: UiNode?, maxNodes: Int, visit: (UiNode) -> Boolean) {
        if (root == null) return
        val queue = ArrayDeque<UiNode>().apply { add(root) }
        var seen = 0
        while (queue.isNotEmpty() && seen < maxNodes) {
            val n = queue.removeFirst()
            seen++
            if (visit(n)) return
            for (i in 0 until n.childCount) n.child(i)?.let { queue.add(it) }
        }
    }
}
