package dev.shortsreelsblocker.android

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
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

    /** One rule step. Returns true while YouTube is the active window or a YouTube mini window plays during a lock. */
    private fun tick(): Boolean {
        val root = rootInActiveWindow
        val inFront = root?.packageName?.toString() == ShortsDetector.YOUTUBE
        if (!inFront && System.currentTimeMillis() < store.load().lockUntilMs && youtubePipVisible()) {
            pauseMedia()
            return true
        }
        val node = if (inFront && root != null) AndroidUiNode(root) else null
        val shorts = ShortsDetector.isShorts(node)
        if (node != null) {
            Diagnostics.lastViewIds = ShortsDetector.viewIds(node)
            Diagnostics.lastShortsSeen = shorts
        }
        val rule = if (store.testMode) ShortsRule(shortsBudgetMs = 20_000, lockMs = 60_000) else ShortsRule()
        val d = rule.tick(store.load(), System.currentTimeMillis(), inFront, shorts)
        store.save(d.state)
        if (d.action == Action.GO_HOME) leaveYoutube()
        if (d.lockStarted) Notifier.locked(this, d.state.lockUntilMs)
        if (d.warnDetection) Notifier.detectionMaybeBroken(this)
        return inFront && d.action == Action.NONE
    }

    /**
     * Home alone sends a playing video into YouTube's picture-in-picture mini window, which keeps playing.
     * Pause first and leave the player with Back, so nothing is playing when Home is pressed.
     */
    private fun leaveYoutube() {
        pauseMedia()
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, HOME_DELAY_MS)
    }

    private fun pauseMedia() {
        val audio = getSystemService(AudioManager::class.java)
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
    }

    private fun youtubePipVisible(): Boolean = windows.any {
        it.isInPictureInPictureMode && it.root?.packageName?.toString() == ShortsDetector.YOUTUBE
    }

    private companion object {
        const val HOME_DELAY_MS = 250L
    }
}
