package dev.shortsreelsblocker.android

import android.content.Context
import dev.shortsreelsblocker.core.RuleState

class PrefsRuleStore(context: Context) {
    private val p = context.getSharedPreferences("rule", Context.MODE_PRIVATE)

    fun load() = RuleState(
        shortsMs = p.getLong("shortsMs", 0),
        lockUntilMs = p.getLong("lockUntilMs", 0),
        lastTickMs = p.getLong("lastTickMs", 0),
        lastTickWasShorts = p.getBoolean("lastTickWasShorts", false),
        youtubeMsSinceDetection = p.getLong("youtubeMsSinceDetection", 0),
        lastDetectionMs = p.getLong("lastDetectionMs", 0),
    )

    fun save(s: RuleState) {
        p.edit()
            .putLong("shortsMs", s.shortsMs)
            .putLong("lockUntilMs", s.lockUntilMs)
            .putLong("lastTickMs", s.lastTickMs)
            .putBoolean("lastTickWasShorts", s.lastTickWasShorts)
            .putLong("youtubeMsSinceDetection", s.youtubeMsSinceDetection)
            .putLong("lastDetectionMs", s.lastDetectionMs)
            .apply()
    }

    /** Test mode: 20 s budget, 60 s lock. For checking on the phone without waiting 35 minutes. */
    var testMode: Boolean
        get() = p.getBoolean("testMode", false)
        set(v) { p.edit().putBoolean("testMode", v).apply() }
}
