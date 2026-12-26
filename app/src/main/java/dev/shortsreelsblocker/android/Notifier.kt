package dev.shortsreelsblocker.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import java.text.DateFormat
import java.util.Date

object Notifier {
    private const val CHANNEL = "blocker"

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Shorts & Reels Blocker", NotificationManager.IMPORTANCE_DEFAULT)
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun locked(c: Context, untilMs: Long) =
        show(c, 1, "Shorts locked", "Shorts limit reached. Normal videos still work. Shorts open again at " +
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(untilMs)) + ".")

    fun detectionMaybeBroken(c: Context) =
        show(c, 2, "Shorts detection may be broken",
            "3 hours of YouTube without one Shorts detection. Open Shorts & Reels Blocker and check the view IDs.")

    private fun show(c: Context, id: Int, title: String, body: String) {
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .build()
        c.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}
