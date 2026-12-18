package dev.shortsreelsblocker.android

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var store: PrefsRuleStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = PrefsRuleStore(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        status = TextView(this).apply { textSize = 16f }
        val openSettings = Button(this).apply {
            text = "Open Accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val testMode = Switch(this).apply {
            text = "Test mode (20 s Shorts, 60 s lock)"
            isChecked = store.testMode
            setOnCheckedChangeListener { _, on -> store.testMode = on; refresh() }
        }
        val refresh = Button(this).apply { text = "Refresh"; setOnClickListener { refresh() } }
        listOf(status, openSettings, testMode, refresh).forEach { col.addView(it) }
        // targetSdk 35 forces edge-to-edge on Android 15+: without this the first lines sit under the status bar.
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun serviceEnabled(): Boolean {
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return on.split(':').any { it.equals(me, ignoreCase = true) }
    }

    private fun refresh() {
        val s = store.load()
        val now = System.currentTimeMillis()
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        status.text = buildString {
            appendLine(if (serviceEnabled()) "Service: ON" else "Service: OFF — turn on Shorts & Reels Blocker in Accessibility settings")
            appendLine(if (store.testMode) "Mode: TEST (20 s / 60 s)" else "Mode: normal (5 min / 30 min)")
            appendLine("Shorts used: ${s.shortsMs / 1000} s")
            appendLine(if (now < s.lockUntilMs) "YouTube locked until ${fmt.format(Date(s.lockUntilMs))}" else "YouTube: open")
            appendLine("Last Shorts detection: " + if (s.lastDetectionMs == 0L) "never" else fmt.format(Date(s.lastDetectionMs)))
            appendLine()
            appendLine("Diagnostics (last YouTube screen, view IDs only, Shorts=${Diagnostics.lastShortsSeen}):")
            Diagnostics.lastViewIds.forEach { appendLine(it.substringAfter(":id/")) }
        }
    }
}
