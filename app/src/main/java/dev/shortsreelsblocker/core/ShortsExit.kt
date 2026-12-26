package dev.shortsreelsblocker.core

enum class ExitStep { WAIT, BACK, OPEN_VIDEOS, PHONE_HOME }

/**
 * Gets from the Shorts player to normal YouTube videos, one step at a time:
 * Back -> open the Subscriptions page -> phone home screen (only while Shorts are locked).
 * YouTube can reopen on the Short it was closed on, so closing the app alone never gets past it.
 * Times are from a monotonic clock.
 */
class ShortsExit(private val afterBackMs: Long = 800, private val afterOpenMs: Long = 2_500) {
    private var done = ExitStep.WAIT
    private var doneAtMs = 0L

    /** True once Back closed YouTube instead of showing its videos. Then Back is skipped. */
    private var backLeavesYoutube = false

    /** Call on every tick on which Shorts must be left. */
    fun next(nowMs: Long, locked: Boolean): ExitStep {
        val settleMs = when (done) {
            ExitStep.BACK -> afterBackMs
            ExitStep.OPEN_VIDEOS -> afterOpenMs
            else -> 0L
        }
        if (nowMs - doneAtMs < settleMs) return ExitStep.WAIT
        val step = when (done) {
            ExitStep.BACK -> ExitStep.OPEN_VIDEOS
            ExitStep.OPEN_VIDEOS -> if (locked) ExitStep.PHONE_HOME else ExitStep.WAIT
            else -> if (backLeavesYoutube) ExitStep.OPEN_VIDEOS else ExitStep.BACK
        }
        if (step != ExitStep.WAIT) {
            done = step
            doneAtMs = nowMs
        }
        return step
    }

    /** YouTube is in front and shows no Shorts. */
    fun videosReached() {
        done = ExitStep.WAIT
    }

    /** YouTube is no longer in front. */
    fun youtubeLeft() {
        if (done == ExitStep.BACK) backLeavesYoutube = true
        done = ExitStep.WAIT
    }
}
