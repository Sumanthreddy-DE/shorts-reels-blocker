package dev.shortsreelsblocker.android

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import dev.shortsreelsblocker.core.Action
import dev.shortsreelsblocker.core.ShortsDetector
import dev.shortsreelsblocker.core.ShortsRule

class BlockerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: PrefsRuleStore
    private var ticking = false

    private val tickLoop = object : Runnable {
        override fun run() {
            val stillYoutube = tick()
            if (stillYoutube) handler.postDelayed(this, 1_000) else ticking = false
        }
    }

    override fun onServiceConnected() {
        store = PrefsRuleStore(this)
        Notifier.createChannel(this)
    }

    // The service config limits events to YouTube, so this only fires for YouTube.
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName?.toString() != ShortsDetector.YOUTUBE || ticking) return
        ticking = true
        handler.post(tickLoop)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tickLoop)
        super.onDestroy()
    }

    /** One rule step. Returns true while YouTube is still the active window. */
    private fun tick(): Boolean {
        val root = rootInActiveWindow
        val inFront = root?.packageName?.toString() == ShortsDetector.YOUTUBE
        val node = if (inFront && root != null) AndroidUiNode(root) else null
        val shorts = ShortsDetector.isShorts(node)
        if (node != null) {
            Diagnostics.lastViewIds = ShortsDetector.viewIds(node)
            Diagnostics.lastShortsSeen = shorts
        }
        val rule = if (store.testMode) ShortsRule(shortsBudgetMs = 20_000, lockMs = 60_000) else ShortsRule()
        val d = rule.tick(store.load(), System.currentTimeMillis(), inFront, shorts)
        store.save(d.state)
        if (d.action == Action.GO_HOME) performGlobalAction(GLOBAL_ACTION_HOME)
        if (d.lockStarted) Notifier.locked(this, d.state.lockUntilMs)
        if (d.warnDetection) Notifier.detectionMaybeBroken(this)
        return inFront && d.action == Action.NONE
    }
}
