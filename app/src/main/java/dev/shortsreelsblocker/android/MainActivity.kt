package dev.shortsreelsblocker.android

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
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
import android.widget.Toast
import dev.shortsreelsblocker.core.NightBlock
import java.text.DateFormat
import java.util.Date

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var store: PrefsRuleStore
    private lateinit var testMode: Switch
    private lateinit var extraApps: Switch
    private lateinit var nightStart: Button
    private lateinit var nightEnd: Button
    private var refreshing = false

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
        extraApps = Switch(this).apply {
            text = "Also block Chrome and X at night"
            setOnCheckedChangeListener { _, on ->
                if (!refreshing) { if (on || mayLoosen()) store.nightExtra = on; refresh() }
            }
        }
        nightStart = Button(this).apply {
            setOnClickListener { pickTime(store.night.startMin) { store.night.copy(startMin = it) } }
        }
        nightEnd = Button(this).apply {
            setOnClickListener { pickTime(store.night.endMin) { store.night.copy(endMin = it) } }
        }
        val nightTest = Button(this).apply {
            text = "Test the night block for 1 minute"
            setOnClickListener { store.startNightTest(); refresh() }
        }
        testMode = Switch(this).apply {
            text = "Shorts test mode for 10 minutes (20 s Shorts, 60 s lock)"
            setOnCheckedChangeListener { _, on -> if (!refreshing) { store.testMode = on; refresh() } }
        }
        val refresh = Button(this).apply { text = "Refresh"; setOnClickListener { refresh() } }
        listOf(status, nightStart, nightEnd, extraApps, nightTest, testMode, openSettings, refresh).forEach { col.addView(it) }
        // targetSdk 35 forces edge-to-edge on Android 15+: without this the first lines sit under the status bar.
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun mayLoosen(): Boolean {
        if (store.canLoosen(System.currentTimeMillis())) return true
        val from = NightBlock.label(store.night.endMin)
        toast("The night block can only be changed between $from and ${NightBlock.label(NightBlock.LOOSEN_UNTIL_MIN)}.")
        return false
    }

    private fun pickTime(current: Int, change: (Int) -> NightBlock) {
        if (!mayLoosen()) return
        TimePickerDialog(this, { _, h, m ->
            // Checked again: the dialog may have stayed open past 18:00.
            if (mayLoosen()) {
                try {
                    store.night = change(h * 60 + m)
                } catch (e: IllegalArgumentException) {
                    toast("The start must be 18:00 to 23:59 and the end 05:00 to 12:00.")
                }
                refresh()
            }
        }, current / 60, current % 60, true).show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun serviceEnabled(): Boolean {
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return on.split(':').any { it.equals(me, ignoreCase = true) }
    }

    private fun refresh() {
        val s = store.load()
        val now = System.currentTimeMillis()
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        val night = store.night
        refreshing = true
        testMode.isChecked = store.testMode
        extraApps.isChecked = store.nightExtra
        refreshing = false
        nightStart.text = "Night block starts: ${NightBlock.label(night.startMin)}"
        nightEnd.text = "Night block ends: ${NightBlock.label(night.endMin)}"
        status.text = buildString {
            appendLine(if (serviceEnabled()) "Service: ON" else "Service: OFF — turn on Shorts & Reels Blocker in Accessibility settings")
            appendLine(if (store.testMode) "Mode: TEST (20 s / 60 s)" else "Mode: normal (5 min / 30 min)")
            appendLine("Shorts used: ${s.shortsMs / 1000} s")
            appendLine(if (now < s.lockUntilMs) "Shorts locked until ${fmt.format(Date(s.lockUntilMs))}" else "Shorts: open")
            appendLine("Night block: " + (if (store.nightActive(now)) "ON" else "off now") +
                " (${NightBlock.label(night.startMin)} to ${NightBlock.label(night.endMin)}: ${store.nightApps().values.joinToString()})")
            appendLine("Last Shorts detection: " + if (s.lastDetectionMs == 0L) "never" else fmt.format(Date(s.lastDetectionMs)))
            appendLine()
            appendLine("Diagnostics (last YouTube screen, view IDs only, Shorts=${Diagnostics.lastShortsSeen}):")
            Diagnostics.lastViewIds.forEach { appendLine(it.substringAfter(":id/")) }
        }
    }
}
