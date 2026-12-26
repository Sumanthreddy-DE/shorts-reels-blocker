package dev.shortsreelsblocker.android

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import dev.shortsreelsblocker.R
import dev.shortsreelsblocker.core.Action
import dev.shortsreelsblocker.core.ExitStep
import dev.shortsreelsblocker.core.NightBlock
import dev.shortsreelsblocker.core.ShortsDetector
import dev.shortsreelsblocker.core.ShortsExit
import dev.shortsreelsblocker.core.ShortsRule

class BlockerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: PrefsRuleStore
    private val shortsExit = ShortsExit()
    private var ticking = false
    private var youtubeWasInFront = false

    /** The limit fired while Shorts played: a mini window that shows up now is still that Short. */
    private var pauseMiniWindow = false
    private var lastToastMs = 0L

    private val tickLoop = object : Runnable {
        override fun run() {
            if (tick()) handler.postDelayed(this, 1_000) else ticking = false
        }
    }

    /** An app that was open before the screen went off can come back without sending an event. */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = startTicking()
    }

    override fun onServiceConnected() {
        store = PrefsRuleStore(this)
        Notifier.createChannel(this)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        startTicking()
    }

    // The service config limits events to the apps this blocker can act on.
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        when (pkg) {
            in SETTINGS_APPS -> protectOwnSettings()
            in store.nightApps() -> startTicking() // Always holds YouTube, for the Shorts rule.
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tickLoop)
        if (::store.isInitialized) unregisterReceiver(unlocked)
        super.onDestroy()
    }

    private fun startTicking() {
        if (ticking) return
        ticking = true
        handler.post(tickLoop)
    }

    /** One step. Returns true while a watched app is on screen, so the next step runs a second later. */
    private fun tick(): Boolean {
        if (!screenInUse()) return false
        val now = System.currentTimeMillis()
        val apps = store.nightApps()
        val onScreen = appsOnScreen()

        if (store.nightActive(now)) {
            val app = onScreen.firstOrNull { it in apps }
            if (app != null) {
                closeApp(isYoutube = app == ShortsDetector.YOUTUBE)
                toast("${apps[app]} is blocked until ${NightBlock.label(store.night.endMin)}")
                return true
            }
            if (miniWindows().any { it in apps }) {
                pauseMedia()
                return true
            }
            return false
        }

        val miniWindowHandled = tickShorts(now)
        return miniWindowHandled || onScreen.any { it in apps }
    }

    /** The Shorts rule. Returns true while it is holding a YouTube mini window paused. */
    private fun tickShorts(now: Long): Boolean {
        val root = rootInActiveWindow
        val inFront = root?.packageName?.toString() == ShortsDetector.YOUTUBE
        if (!inFront) {
            if (youtubeWasInFront) {
                store.save(rule().tick(store.load(), now, youtubeInFront = false, shortsVisible = false).state)
                shortsExit.youtubeLeft()
            }
            youtubeWasInFront = false
            if (pauseMiniWindow && now < store.load().lockUntilMs && ShortsDetector.YOUTUBE in miniWindows()) {
                pauseMedia()
                return true
            }
            return false
        }
        youtubeWasInFront = true

        val node = root?.let { AndroidUiNode(it) }
        val shorts = ShortsDetector.isShorts(node)
        Diagnostics.lastViewIds = ShortsDetector.viewIds(node)
        Diagnostics.lastShortsSeen = shorts
        if (!shorts) {
            shortsExit.videosReached()
            pauseMiniWindow = false
        }

        val d = rule().tick(store.load(), now, youtubeInFront = true, shortsVisible = shorts)
        store.save(d.state)
        when (d.action) {
            Action.GO_HOME -> closeApp(isYoutube = true)
            Action.LEAVE_SHORTS -> leaveShorts(locked = now < d.state.lockUntilMs)
            Action.NONE -> {}
        }
        if (d.lockStarted) {
            pauseMiniWindow = true
            Notifier.locked(this, d.state.lockUntilMs)
        }
        if (d.warnDetection) Notifier.detectionMaybeBroken(this)
        return false
    }

    private fun rule() = if (store.testMode) ShortsRule(shortsBudgetMs = 20_000, lockMs = 60_000) else ShortsRule()

    /** From the Shorts player to normal videos, see [ShortsExit]. */
    private fun leaveShorts(locked: Boolean) {
        when (shortsExit.next(SystemClock.elapsedRealtime(), locked)) {
            ExitStep.BACK -> {
                pauseMedia()
                performGlobalAction(GLOBAL_ACTION_BACK)
                toast(if (locked) "Shorts are locked. Opening your videos." else "Opening your videos instead of Shorts.")
            }
            ExitStep.OPEN_VIDEOS -> {
                pauseMedia()
                openVideos()
            }
            ExitStep.PHONE_HOME -> closeApp(isYoutube = true)
            ExitStep.WAIT -> {}
        }
    }

    private fun openVideos() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SUBSCRIPTIONS_URL))
            .setPackage(ShortsDetector.YOUTUBE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("YouTube could not open your videos.") // The next step handles the Short that is still open.
        }
    }

    /**
     * Home alone sends a playing video into a mini window, which keeps playing.
     * Pause first, and leave the YouTube player with Back, so nothing is playing when Home is pressed.
     */
    private fun closeApp(isYoutube: Boolean) {
        pauseMedia()
        if (isYoutube) performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, if (isYoutube) HOME_DELAY_MS else 0L)
    }

    /**
     * While a block runs, the system pages that can switch this app off or remove it go to the home screen.
     * Only pages that show this app's name are affected; the rest of Settings keeps working.
     */
    private fun protectOwnSettings() {
        val now = System.currentTimeMillis()
        val night = store.nightActive(now)
        val lockUntil = store.load().lockUntilMs
        if (!night && now >= lockUntil) return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() !in SETTINGS_APPS) return
        if (root.findAccessibilityNodeInfosByText(getString(R.string.app_name)).isEmpty()) return
        performGlobalAction(GLOBAL_ACTION_HOME)
        toast("This page is closed while a block is running.")
    }

    private fun screenInUse() =
        getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** Split screen shows two apps, and only one of them is the active window. */
    private fun appsOnScreen(): Set<String> {
        val shown = windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPictureMode }
            .mapNotNull { it.root?.packageName?.toString() }
        return (shown + listOfNotNull(rootInActiveWindow?.packageName?.toString())).toSet()
    }

    private fun miniWindows(): Set<String> =
        windows.filter { it.isInPictureInPictureMode }.mapNotNull { it.root?.packageName?.toString() }.toSet()

    private fun pauseMedia() {
        val audio = getSystemService(AudioManager::class.java)
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
    }

    private fun toast(text: String) {
        val now = SystemClock.elapsedRealtime()
        if (lastToastMs != 0L && now - lastToastMs < TOAST_GAP_MS) return
        lastToastMs = now
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val HOME_DELAY_MS = 250L
        const val TOAST_GAP_MS = 3_000L
        const val SUBSCRIPTIONS_URL = "https://www.youtube.com/feed/subscriptions"
        val SETTINGS_APPS = setOf(
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
        )
    }
}
