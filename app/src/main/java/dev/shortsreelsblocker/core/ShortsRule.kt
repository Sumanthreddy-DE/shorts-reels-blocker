package dev.shortsreelsblocker.core

/** Everything the rule remembers. Persisted between ticks, restarts and reboots. */
data class RuleState(
    val shortsMs: Long = 0,
    val lockUntilMs: Long = 0,
    val lastTickMs: Long = 0,
    val lastTickWasShorts: Boolean = false,
    val youtubeMsSinceDetection: Long = 0,
    val lastDetectionMs: Long = 0,
)

enum class Action { NONE, GO_HOME }

data class Decision(
    val state: RuleState,
    val action: Action,
    val warnDetection: Boolean = false,
    val lockStarted: Boolean = false,
)

/**
 * 5 minutes of Shorts (cumulative, survives breaks) -> Home + 30-minute lock on all of YouTube.
 * Pure: no Android imports, so it runs in JVM unit tests.
 */
class ShortsRule(
    private val shortsBudgetMs: Long = 5 * 60_000L,
    private val lockMs: Long = 30 * 60_000L,
    private val maxTickGapMs: Long = 5_000L,
    private val detectionWarnMs: Long = 3 * 60 * 60_000L,
) {
    fun tick(s: RuleState, nowMs: Long, youtubeInFront: Boolean, shortsVisible: Boolean): Decision {
        val gap = if (s.lastTickMs == 0L) 0L else (nowMs - s.lastTickMs).coerceIn(0L, maxTickGapMs)
        val base = s.copy(lastTickMs = nowMs, lastTickWasShorts = false)

        if (!youtubeInFront) return Decision(base, Action.NONE)
        if (nowMs < s.lockUntilMs) return Decision(base, Action.GO_HOME)

        if (shortsVisible) {
            val total = s.shortsMs + if (s.lastTickWasShorts) gap else 0L
            val seen = base.copy(lastDetectionMs = nowMs, youtubeMsSinceDetection = 0L)
            if (total >= shortsBudgetMs) {
                val locked = seen.copy(shortsMs = 0L, lockUntilMs = nowMs + lockMs)
                return Decision(locked, Action.GO_HOME, lockStarted = true)
            }
            return Decision(seen.copy(shortsMs = total, lastTickWasShorts = true), Action.NONE)
        }

        val since = s.youtubeMsSinceDetection + gap
        val warn = since >= detectionWarnMs && s.youtubeMsSinceDetection < detectionWarnMs
        return Decision(base.copy(youtubeMsSinceDetection = since), Action.NONE, warnDetection = warn)
    }
}
