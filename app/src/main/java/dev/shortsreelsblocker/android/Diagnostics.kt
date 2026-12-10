package dev.shortsreelsblocker.android

/** In memory only, never written to disk: last YouTube view IDs seen, for fixing detection. */
object Diagnostics {
    @Volatile var lastViewIds: List<String> = emptyList()
    @Volatile var lastShortsSeen: Boolean = false
}
