# Shorts & Reels Blocker

An Android YouTube Shorts blocker with a time limit: after 5 minutes of Shorts it sends you to the home screen and keeps YouTube closed for 30 minutes.

## Why

Endless short-video scrolling makes it easy to lose hours to YouTube Shorts and Instagram Reels. A hard block often backfires because you turn it off the first time someone sends you a clip. A reminder popup is too easy to dismiss without thinking. A 5-minute budget lets you watch an occasional clip without fighting the blocker. When the 5 minutes run out, a 30-minute lock on YouTube breaks the scroll loop for you.

## How it works

- **5-minute Shorts budget that carries over:** Only time spent on the YouTube Shorts player counts. Normal YouTube videos never count. Leftover Shorts time carries across breaks and across days with no daily reset; it resets to zero only when the lock fires.
- **Immediate exit at 5 minutes:** When your Shorts budget reaches 5 minutes, the app pauses the video, presses Back to leave the Shorts player, and presses Home, with no prompt or confirmation dialog. Pausing first stops YouTube from shrinking the video into a picture-in-picture mini window that keeps playing; if a YouTube mini window does appear during a lock, the app pauses it.
- **30-minute lock on all of YouTube:** For the next 30 minutes, every time you open YouTube (including normal videos), the app sends you straight back to the home screen.
- **Survives restarts and reboots:** Timer and lock state are saved locally on the device, so restarting the app or rebooting the phone does not clear an active lock.
- **Detection warning:** If 3 hours of YouTube use pass without a single Shorts detection, the app posts a notification so you know a YouTube update may have changed its screen layout.
- **Test mode:** A switch on the status screen lowers the limits to 20 seconds of Shorts and a 60-second lock so you can test the app without waiting 35 minutes.

## Privacy

- **No internet permission:** The app does not declare `android.permission.INTERNET` anywhere, and `scripts/check-apk.sh` verifies every built APK against it.
- **No screen text stored:** Video titles, comments, and other on-screen text are never saved.
- **View IDs in memory only:** The diagnostics view keeps only the last-seen YouTube view IDs in memory so you can spot layout changes after a YouTube update.
- **No accounts or analytics:** Everything runs offline on your phone.

## Status and roadmap

- **Works today:** YouTube Shorts blocking on Android (v1, currently being verified on a real phone).
- **Planned, not built yet:**
  - Instagram Reels blocking on Android.
  - A Chrome extension for YouTube Shorts and Instagram Reels on the laptop.
  - Optional protection against turning the app off or uninstalling it.

Nothing in the planned list is built yet; this repository currently contains only the Android v1 app for YouTube Shorts.

## Install

Download `app-debug.apk` from this repository's GitHub Releases page.

The app needs Android's Accessibility permission only to check whether the YouTube Shorts player is on screen and to press Home when your limit is reached; it is configured to watch only the YouTube app.

1. Open `app-debug.apk` on your phone and allow your browser or Files app to install unknown apps when asked.
2. If Google Play Protect blocks the install, tap **More details -> Install anyway** if it is offered. If it is not, open **Play Store -> profile picture -> Play Protect -> gear icon**, turn off **Scan apps with Play Protect**, install the APK, then turn scanning back on.
3. Open **Settings -> Accessibility**, choose **Shorts & Reels Blocker**, and try to switch it on. On Android 13 and newer this first attempt shows a "restricted setting" message; tap **OK**. The attempt is what unlocks the next step.
4. Open **Settings -> Apps -> Shorts & Reels Blocker -> ⋮ (top right) -> Allow restricted settings** and confirm.
5. Go back to **Settings -> Accessibility -> Shorts & Reels Blocker** and switch it on.
6. Open **Shorts & Reels Blocker**, allow notifications, and check that the first line says `Service: ON`.

If **Allow restricted settings** never appears, install the APK from a computer with `adb install app-debug.apk` instead: Android does not restrict apps installed over USB.

Updating: a newer `app-debug.apk` from Releases installs over the old one and keeps your Accessibility setting and timer state.

## Known limits

- Turning off Shorts & Reels Blocker in Accessibility settings, force-stopping it, or uninstalling it will stop the blocker.
- Changing the phone's clock can bypass an active lock because the lock uses wall-clock time.
- YouTube in a mobile browser (such as Chrome or Brave) and Instagram Reels are not watched yet.
- A YouTube app update can change view IDs; the 3-hour warning notification catches this eventually, not instantly.
- If YouTube's picture-in-picture mini window still opens on your phone after the limit, turn it off in **Settings -> Apps -> YouTube -> Picture-in-picture**.

## Build from source

Requires JDK 17 and Android SDK 35. `scripts/env.sh` expects a user-local toolchain.

```bash
source scripts/env.sh
./gradlew testDebugUnitTest assembleDebug
bash scripts/check-apk.sh
```

## Contributing

Issues and pull requests are welcome, especially reports when a YouTube update changes screen view IDs. If Shorts stops being detected, please include your YouTube app version and the view IDs listed on the app's diagnostics screen.

## License

MIT License. See [LICENSE](LICENSE).

Not affiliated with or endorsed by Google, YouTube, or Instagram/Meta; names are used only to describe what the app works with.
