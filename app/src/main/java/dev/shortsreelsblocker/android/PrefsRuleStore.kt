package dev.shortsreelsblocker.android

import android.content.Context
import dev.shortsreelsblocker.core.NightApps
import dev.shortsreelsblocker.core.NightBlock
import dev.shortsreelsblocker.core.RuleState
import java.util.Calendar

class PrefsRuleStore(context: Context) {
    private val p = context.getSharedPreferences("rule", Context.MODE_PRIVATE)

    fun load() = RuleState(
        shortsMs = p.getLong("shortsMs", 0),
        lockUntilMs = p.getLong("lockUntilMs", 0),
        lastTickMs = p.getLong("lastTickMs", 0),
        lastTickWasShorts = p.getBoolean("lastTickWasShorts", false),
        youtubeMsSinceDetection = p.getLong("youtubeMsSinceDetection", 0),
        lastDetectionMs = p.getLong("lastDetectionMs", 0),
        sessionStartMs = p.getLong("sessionStartMs", 0),
    )

    fun save(s: RuleState) {
        p.edit()
            .putLong("shortsMs", s.shortsMs)
            .putLong("lockUntilMs", s.lockUntilMs)
            .putLong("lastTickMs", s.lastTickMs)
            .putBoolean("lastTickWasShorts", s.lastTickWasShorts)
            .putLong("youtubeMsSinceDetection", s.youtubeMsSinceDetection)
            .putLong("lastDetectionMs", s.lastDetectionMs)
            .putLong("sessionStartMs", s.sessionStartMs)
            .apply()
    }

    /**
     * Test mode: 20 s budget, 60 s lock. For checking on the phone without waiting 35 minutes.
     * It ends by itself after 10 minutes, so it cannot become a permanent short lock.
     */
    var testMode: Boolean
        get() = System.currentTimeMillis() in 0 until p.getLong("testUntilMs", 0)
        set(v) { p.edit().putLong("testUntilMs", if (v) System.currentTimeMillis() + TEST_MODE_MS else 0).apply() }

    var night: NightBlock
        get() = NightBlock().let { NightBlock(p.getInt("nightStartMin", it.startMin), p.getInt("nightEndMin", it.endMin)) }
        set(v) { p.edit().putInt("nightStartMin", v.startMin).putInt("nightEndMin", v.endMin).apply() }

    /** Also close Chrome and X at night. */
    var nightExtra: Boolean
        get() = p.getBoolean("nightExtra", false)
        set(v) { p.edit().putBoolean("nightExtra", v).apply() }

    fun nightApps(): Map<String, String> = NightApps.blocked(nightExtra)

    fun nightActive(nowMs: Long): Boolean = night.isActive(minuteOfDay(nowMs)) || nowMs < p.getLong("nightTestUntilMs", 0)

    fun canLoosen(nowMs: Long): Boolean = night.canLoosen(minuteOfDay(nowMs))

    /** Runs the night block for one minute, to check it in the daytime. */
    fun startNightTest() {
        p.edit().putLong("nightTestUntilMs", System.currentTimeMillis() + NIGHT_TEST_MS).apply()
    }

    private fun minuteOfDay(nowMs: Long) =
        Calendar.getInstance().run { timeInMillis = nowMs; get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) }

    private companion object {
        const val TEST_MODE_MS = 10 * 60_000L
        const val NIGHT_TEST_MS = 60_000L
    }
}
