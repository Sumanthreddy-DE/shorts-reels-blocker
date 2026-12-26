package dev.shortsreelsblocker.core

/** Daily block window in minutes since midnight. May cross midnight: 23:00 to 10:00 is the default. */
data class NightBlock(val startMin: Int = 23 * 60, val endMin: Int = 10 * 60) {
    init {
        require(startMin in START_RANGE) { "start $startMin outside 18:00-23:59" }
        require(endMin in END_RANGE) { "end $endMin outside 05:00-12:00" }
    }

    fun isActive(minuteOfDay: Int): Boolean = minuteOfDay >= startMin || minuteOfDay < endMin

    /**
     * Anything that makes the block weaker is allowed only between its end and 18:00,
     * so it cannot be changed late in the evening or during the night.
     */
    fun canLoosen(minuteOfDay: Int): Boolean = minuteOfDay in endMin until LOOSEN_UNTIL_MIN

    companion object {
        const val LOOSEN_UNTIL_MIN = 18 * 60
        val START_RANGE = LOOSEN_UNTIL_MIN until 24 * 60
        val END_RANGE = 5 * 60..12 * 60

        fun label(min: Int): String = "%02d:%02d".format(min / 60, min % 60)
    }
}

/** Apps the night block closes. The names are for messages only. */
object NightApps {
    val ALWAYS = mapOf(
        "com.brave.browser" to "Brave",
        ShortsDetector.YOUTUBE to "YouTube",
        "com.instagram.android" to "Instagram",
    )

    /** Added by a switch on the status screen. */
    val EXTRA = mapOf(
        "com.android.chrome" to "Chrome",
        "com.twitter.android" to "X",
    )

    fun blocked(withExtra: Boolean): Map<String, String> = if (withExtra) ALWAYS + EXTRA else ALWAYS
}
