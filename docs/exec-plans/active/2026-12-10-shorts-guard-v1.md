# Shorts & Reels Blocker v1 Implementation Plan

**Status:** active
**Last verified:** 2026-12-10

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An Android app that sends the user to the home screen after 5 minutes of YouTube Shorts and then keeps the whole YouTube app closed for 30 minutes.

**Architecture:** One Accessibility Service watches only the YouTube app. Every second while YouTube is in front, it asks a pure-Kotlin detector "is Shorts on screen?" and a pure-Kotlin rule "what now?". The rule's state is saved in SharedPreferences, so a restart or reboot does not reset a running lock. A small Activity shows status and diagnostics. The app has no INTERNET permission.

**Tech Stack:** Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, compileSdk/targetSdk 35, minSdk 26, JUnit 4.13.2. No AndroidX, no Compose, no other libraries.

## Global Constraints

- Target app: YouTube only, package `com.google.android.youtube`. Instagram, browsers (Brave, Chrome) and other apps are out of scope for v1.
- Shorts budget: 5 minutes of Shorts on screen. Normal YouTube videos never count.
- The Shorts timer continues across breaks: 2 min Shorts, then normal videos, then Shorts again continues from 2 min. It resets to 0 only when the lock fires.
- Action at 5 minutes: press Home (`GLOBAL_ACTION_HOME`). No prompt, no confirmation.
- Lock: 30 minutes. ~~During the lock, every YouTube open goes straight Home, normal videos included.~~ Replaced 2026-12-26: the lock covers Shorts only, see the `ARCHITECTURE.md` decision log.
- Privacy: no `android.permission.INTERNET` in the APK, ever. No screen text is stored; diagnostics keep only YouTube view IDs, in memory.
- Silent failure is not allowed: if 3 hours of YouTube use pass without one Shorts detection, show a notification that detection may be broken.
- The repo will become public: no personal data (names, phone model, email, paths with the user name) in tracked files. The signing keystore is never committed.
- Builds run on the VPS (Linux, user-local tools, no sudo, no shell rc edits). The owner approved the JDK and Android SDK install on 2026-12-10, in the claude-lab session; re-confirm in one line before Task 1 runs.
- Package name and applicationId: `dev.shortsreelsblocker`.

## File map

| File | Responsibility |
|---|---|
| `scripts/env.sh` | Exports `JAVA_HOME`, `ANDROID_HOME`, `PATH` for the user-local toolchain. Sourced per command. |
| `scripts/check-apk.sh` | Fails if the built APK requests INTERNET (with a positive control). |
| `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts` | Build config. |
| `app/src/main/java/dev/shortsreelsblocker/core/ShortsRule.kt` | Pure state machine: budget, lock, detection warning. |
| `app/src/main/java/dev/shortsreelsblocker/core/ShortsDetector.kt` | Pure: `UiNode` interface + "is Shorts on screen?". |
| `app/src/main/java/dev/shortsreelsblocker/android/AndroidUiNode.kt` | Adapts `AccessibilityNodeInfo` to `UiNode`. |
| `app/src/main/java/dev/shortsreelsblocker/android/PrefsRuleStore.kt` | Saves `RuleState` and the test-mode flag. |
| `app/src/main/java/dev/shortsreelsblocker/android/Diagnostics.kt` | In-memory last-seen YouTube view IDs and last detection. |
| `app/src/main/java/dev/shortsreelsblocker/android/Notifier.kt` | Lock and detection-warning notifications. |
| `app/src/main/java/dev/shortsreelsblocker/android/BlockerService.kt` | The Accessibility Service: tick loop, Home action. |
| `app/src/main/java/dev/shortsreelsblocker/android/MainActivity.kt` | Status screen, test-mode switch, settings shortcut. |
| `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/blocker_service.xml`, `app/src/main/res/values/strings.xml` | Android wiring. |
| `app/src/test/java/dev/shortsreelsblocker/core/ShortsRuleTest.kt`, `ShortsDetectorTest.kt` | JVM unit tests. |

---

### Task 1: Toolchain on the VPS and an empty build that passes

**Files:**
- Create: `scripts/env.sh`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` (temporary minimal), `.gitignore` additions
- Generated: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`

**Interfaces:**
- Produces: `source scripts/env.sh && ./gradlew <task>` works from the repo root. Later tasks use `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`.

- [x] **Step 1: Check disk and confirm the install with the owner**

Run: `df -h / | tail -1`
Expected: at least 8 GB free (24 GB free on 2026-12-10). Ask the owner in one line: "Installing JDK 17 + Android SDK into ~/opt and ~/Android/Sdk now, about 3–5 GB — OK?"

- [x] **Step 2: Verify the download URLs before using them**

Run:
```bash
curl -sI "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse" | head -1
curl -sI "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" | head -1
curl -sI "https://services.gradle.org/distributions/gradle-8.9-bin.zip" | head -1
```
Expected: each line is `HTTP/2 200` or a 30x redirect. If the command-line tools URL returns 404, take the current Linux zip name from https://developer.android.com/studio#command-line-tools-only and use it in Step 3.

- [x] **Step 3: Install user-local (no sudo)**

```bash
mkdir -p ~/opt ~/Android/Sdk/cmdline-tools
cd ~/opt
curl -fLo jdk17.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
tar xzf jdk17.tar.gz && rm jdk17.tar.gz
curl -fLo cmdtools.zip "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
unzip -q cmdtools.zip -d ~/Android/Sdk/cmdline-tools && mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest && rm cmdtools.zip
curl -fLo gradle.zip "https://services.gradle.org/distributions/gradle-8.9-bin.zip"
unzip -q gradle.zip && rm gradle.zip
```

- [x] **Step 4: Write `scripts/env.sh`**

```bash
#!/usr/bin/env bash
# Source this before any gradle/sdkmanager command: `source scripts/env.sh`.
# Toolchain is user-local on purpose: no sudo, no shell rc edits.
JAVA_HOME="$(ls -d "$HOME"/opt/jdk-17* 2>/dev/null | head -1)"
export JAVA_HOME
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$HOME/opt/gradle-8.9/bin:$PATH"
if [[ -z "$JAVA_HOME" ]]; then echo "env.sh: JDK 17 not found under ~/opt" >&2; return 1 2>/dev/null || exit 1; fi
```

- [x] **Step 5: Install SDK packages**

Run:
```bash
source scripts/env.sh
yes | sdkmanager --licenses > /dev/null
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
java -version 2>&1 | head -1
```
Expected: last line contains `17.0.`.

- [x] **Step 6: Write the build files**

`settings.gradle.kts`:
```kotlin
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "shorts-reels-blocker"
include(":app")
```

`build.gradle.kts`:
```kotlin
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}
```

`gradle.properties`:
```properties
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
android.nonTransitiveRClass=true
kotlin.code.style=official
```

`app/build.gradle.kts`:
```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.shortsreelsblocker"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.shortsreelsblocker"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
```

`app/src/main/AndroidManifest.xml` (temporary, replaced in Task 4):
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:label="Shorts &amp; Reels Blocker" />
</manifest>
```

Append to `.gitignore`:
```
# Build output and local machine files
.gradle/
build/
app/build/
local.properties
*.keystore
*.jks
```

- [x] **Step 7: Generate the wrapper and build**

Run:
```bash
source scripts/env.sh
gradle wrapper --gradle-version 8.9
./gradlew assembleDebug
ls -la app/build/outputs/apk/debug/app-debug.apk
```
Expected: `BUILD SUCCESSFUL`, and the APK file exists. If AGP 8.7.3 and Gradle 8.9 do not resolve, record the versions that do in the Decision log and in Tech Stack.

- [x] **Step 8: Commit**

```bash
git add scripts/env.sh settings.gradle.kts build.gradle.kts gradle.properties app/build.gradle.kts app/src/main/AndroidManifest.xml gradlew gradlew.bat gradle/ .gitignore && git commit -m "build: Android toolchain and empty app"
```

---

### Task 2: The rule (pure Kotlin, test first)

**Files:**
- Create: `app/src/main/java/dev/shortsreelsblocker/core/ShortsRule.kt`
- Test: `app/src/test/java/dev/shortsreelsblocker/core/ShortsRuleTest.kt`

**Interfaces:**
- Produces: `data class RuleState(...)`, `enum class Action { NONE, GO_HOME }`, `data class Decision(state: RuleState, action: Action, warnDetection: Boolean, lockStarted: Boolean)`, `class ShortsRule(shortsBudgetMs, lockMs, maxTickGapMs, detectionWarnMs)` with `fun tick(s: RuleState, nowMs: Long, youtubeInFront: Boolean, shortsVisible: Boolean): Decision`.

- [x] **Step 1: Write the failing tests**

```kotlin
package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsRuleTest {
    private val rule = ShortsRule()

    /** Ticks once per second, starting at [fromMs]. Returns the final state and every decision. */
    private fun run(
        r: ShortsRule, start: RuleState, fromMs: Long, seconds: Int, yt: Boolean, shorts: Boolean,
    ): Pair<RuleState, List<Decision>> {
        var s = start
        val out = mutableListOf<Decision>()
        for (i in 0 until seconds) {
            val d = r.tick(s, fromMs + i * 1000L, yt, shorts)
            s = d.state
            out += d
        }
        return s to out
    }

    @Test fun fiveMinutesOfShortsGoesHomeAndLocks() {
        // First Shorts tick adds 0 ms; 300 more ticks add 300 000 ms.
        val (s, ds) = run(rule, RuleState(), 1_000, 301, yt = true, shorts = true)
        assertEquals(300, ds.indexOfFirst { it.action == Action.GO_HOME })
        assertTrue(ds[300].lockStarted)
        assertEquals(0L, s.shortsMs)
        assertEquals(1_000 + 300_000L + 30 * 60_000L, s.lockUntilMs)
    }

    @Test fun timerContinuesAfterNormalVideos() {
        val (a, _) = run(rule, RuleState(), 1_000, 121, yt = true, shorts = true)
        assertEquals(120_000L, a.shortsMs)
        val (b, ds1) = run(rule, a, 122_000, 60, yt = true, shorts = false)
        assertEquals(120_000L, b.shortsMs)
        assertTrue(ds1.all { it.action == Action.NONE })
        // Back to Shorts: first tick adds 0, then 180 ticks reach 300 000 ms.
        val (_, ds2) = run(rule, b, 182_000, 181, yt = true, shorts = true)
        assertEquals(180, ds2.indexOfFirst { it.action == Action.GO_HOME })
    }

    @Test fun lockBlocksAllYoutubeUntilItEnds() {
        val locked = RuleState(lockUntilMs = 10_000_000)
        assertEquals(Action.GO_HOME, rule.tick(locked, 9_999_999, true, false).action)
        assertEquals(Action.GO_HOME, rule.tick(locked, 5_000_000, true, true).action)
        assertEquals(Action.NONE, rule.tick(locked, 10_000_000, true, false).action)
    }

    @Test fun lockDoesNotCountShortsTime() {
        val locked = RuleState(lockUntilMs = 10_000_000)
        val (s, _) = run(rule, locked, 1_000, 10, yt = true, shorts = true)
        assertEquals(0L, s.shortsMs)
    }

    @Test fun otherAppsNeverActOrCount() {
        val (s, ds) = run(rule, RuleState(shortsMs = 299_000), 1_000, 600, yt = false, shorts = false)
        assertTrue(ds.all { it.action == Action.NONE })
        assertEquals(299_000L, s.shortsMs)
    }

    @Test fun longGapBetweenTicksIsCapped() {
        val a = rule.tick(RuleState(), 1_000, true, true).state
        val b = rule.tick(a, 1_000 + 600_000, true, true).state
        assertEquals(5_000L, b.shortsMs)
    }

    @Test fun clockGoingBackwardsAddsNothing() {
        val a = rule.tick(RuleState(), 100_000, true, true).state
        val b = rule.tick(a, 50_000, true, true).state
        assertEquals(0L, b.shortsMs)
    }

    @Test fun detectionWarningFiresOnceAfterLongYoutubeUseWithoutShorts() {
        val r = ShortsRule(detectionWarnMs = 10_000)
        val (_, ds) = run(r, RuleState(), 1_000, 30, yt = true, shorts = false)
        assertEquals(listOf(10), ds.indices.filter { ds[it].warnDetection })
    }

    @Test fun shortsDetectionResetsTheWarningClock() {
        val r = ShortsRule(detectionWarnMs = 10_000)
        val (a, _) = run(r, RuleState(), 1_000, 9, yt = true, shorts = false)
        val (b, _) = run(r, a, 10_000, 1, yt = true, shorts = true)
        assertEquals(0L, b.youtubeMsSinceDetection)
        val (_, ds) = run(r, b, 11_000, 5, yt = true, shorts = false)
        assertFalse(ds.any { it.warnDetection })
    }
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `source scripts/env.sh && ./gradlew testDebugUnitTest`
Expected: FAIL, compile errors `Unresolved reference: ShortsRule`.

- [x] **Step 3: Write the implementation**

```kotlin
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
```

- [x] **Step 4: Run tests to verify they pass**

Run: `source scripts/env.sh && ./gradlew testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`, 9 tests passed (`app/build/reports/tests/testDebugUnitTest/index.html`).

- [x] **Step 5: Mutation check (global Working Rule 9)**

Temporarily change `if (s.lastTickWasShorts) gap else 0L` to `gap`. Run the tests: `timerContinuesAfterNormalVideos` must FAIL. Revert, rerun, all pass.

- [x] **Step 6: Commit**

```bash
git add app/src/main/java/dev/shortsreelsblocker/core/ShortsRule.kt app/src/test/java/dev/shortsreelsblocker/core/ShortsRuleTest.kt && git commit -m "feat: Shorts budget and lock rule"
```

---

### Task 3: The detector (pure Kotlin, test first)

**Files:**
- Create: `app/src/main/java/dev/shortsreelsblocker/core/ShortsDetector.kt`
- Test: `app/src/test/java/dev/shortsreelsblocker/core/ShortsDetectorTest.kt`

**Interfaces:**
- Produces: `interface UiNode { val viewId: String?; val text: CharSequence?; val contentDescription: CharSequence?; val isSelected: Boolean; val childCount: Int; fun child(i: Int): UiNode? }`, `object ShortsDetector { const val YOUTUBE: String; fun isShorts(root: UiNode?, maxNodes: Int = 2000): Boolean; fun viewIds(root: UiNode?, maxNodes: Int = 2000): List<String> }`.

The view IDs below come from community Shorts blockers and are **not verified** on the user's phone. Task 6 verifies them with the diagnostics screen; update the set there.

- [x] **Step 1: Write the failing tests**

```kotlin
package dev.shortsreelsblocker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data class FakeNode(
    override val viewId: String? = null,
    override val text: CharSequence? = null,
    override val contentDescription: CharSequence? = null,
    override val isSelected: Boolean = false,
    val kids: List<FakeNode> = emptyList(),
) : UiNode {
    override val childCount get() = kids.size
    override fun child(i: Int): UiNode? = kids.getOrNull(i)
}

private const val YT = ShortsDetector.YOUTUBE

class ShortsDetectorTest {
    @Test fun reelPlayerIdMeansShorts() {
        val root = FakeNode(kids = listOf(FakeNode(kids = listOf(FakeNode(viewId = "$YT:id/reel_player_page_container")))))
        assertTrue(ShortsDetector.isShorts(root))
    }

    @Test fun selectedShortsTabMeansShorts() {
        val tab = FakeNode(contentDescription = "Shorts", isSelected = true)
        assertTrue(ShortsDetector.isShorts(FakeNode(kids = listOf(tab))))
    }

    @Test fun unselectedShortsTabIsNotShorts() {
        // Negative control: the Shorts tab is visible on every YouTube home screen.
        val home = FakeNode(kids = listOf(
            FakeNode(contentDescription = "Home", isSelected = true),
            FakeNode(contentDescription = "Shorts", isSelected = false),
            FakeNode(viewId = "$YT:id/watch_player"),
        ))
        assertFalse(ShortsDetector.isShorts(home))
    }

    @Test fun nullRootIsNotShorts() {
        assertFalse(ShortsDetector.isShorts(null))
    }

    @Test fun nodeLimitStopsTheWalk() {
        val deep = FakeNode(kids = List(50) { FakeNode() } + FakeNode(viewId = "$YT:id/reel_recycler"))
        assertFalse(ShortsDetector.isShorts(deep, maxNodes = 10))
        assertTrue(ShortsDetector.isShorts(deep, maxNodes = 100))
    }

    @Test fun viewIdsListsDistinctIdsOnly() {
        val root = FakeNode(viewId = "a", kids = listOf(FakeNode(viewId = "b"), FakeNode(viewId = "a"), FakeNode(text = "private text")))
        assertEquals(listOf("a", "b"), ShortsDetector.viewIds(root))
    }
}
```

- [x] **Step 2: Run tests to verify they fail**

Run: `source scripts/env.sh && ./gradlew testDebugUnitTest`
Expected: FAIL, `Unresolved reference: UiNode`.

- [x] **Step 3: Write the implementation**

```kotlin
package dev.shortsreelsblocker.core

/** The slice of an accessibility node the detector needs. Lets tests use plain fakes. */
interface UiNode {
    val viewId: String?
    val text: CharSequence?
    val contentDescription: CharSequence?
    val isSelected: Boolean
    val childCount: Int
    fun child(i: Int): UiNode?
}

object ShortsDetector {
    const val YOUTUBE = "com.google.android.youtube"

    /** Unverified until Task 6; update from the diagnostics screen when YouTube changes. */
    private val SHORTS_VIEW_IDS = setOf(
        "$YOUTUBE:id/reel_recycler",
        "$YOUTUBE:id/reel_player_page_container",
        "$YOUTUBE:id/reel_watch_player",
    )

    fun isShorts(root: UiNode?, maxNodes: Int = 2000): Boolean {
        var found = false
        walk(root, maxNodes) { n ->
            if (n.viewId in SHORTS_VIEW_IDS) found = true
            if (n.isSelected && (isShortsLabel(n.contentDescription) || isShortsLabel(n.text))) found = true
            found
        }
        return found
    }

    /** Distinct view IDs only: never text, so diagnostics hold no screen content. */
    fun viewIds(root: UiNode?, maxNodes: Int = 2000): List<String> {
        val ids = LinkedHashSet<String>()
        walk(root, maxNodes) { n -> n.viewId?.let { ids += it }; false }
        return ids.toList()
    }

    private fun isShortsLabel(s: CharSequence?) = s?.toString()?.trim().equals("Shorts", ignoreCase = true)

    /** Breadth-first; [visit] returns true to stop early. */
    private fun walk(root: UiNode?, maxNodes: Int, visit: (UiNode) -> Boolean) {
        if (root == null) return
        val queue = ArrayDeque<UiNode>().apply { add(root) }
        var seen = 0
        while (queue.isNotEmpty() && seen < maxNodes) {
            val n = queue.removeFirst()
            seen++
            if (visit(n)) return
            for (i in 0 until n.childCount) n.child(i)?.let { queue.add(it) }
        }
    }
}
```

- [x] **Step 4: Run tests to verify they pass**

Run: `source scripts/env.sh && ./gradlew testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`, 15 tests passed in total.

- [x] **Step 5: Mutation check**

Temporarily remove `n.isSelected &&` from `isShorts`. `unselectedShortsTabIsNotShorts` must FAIL. Revert, rerun, all pass.

- [x] **Step 6: Commit**

```bash
git add app/src/main/java/dev/shortsreelsblocker/core/ShortsDetector.kt app/src/test/java/dev/shortsreelsblocker/core/ShortsDetectorTest.kt && git commit -m "feat: Shorts screen detector"
```

---

### Task 4: Android wiring — service, storage, notifications, status screen

**Files:**
- Create: `app/src/main/java/dev/shortsreelsblocker/android/AndroidUiNode.kt`, `PrefsRuleStore.kt`, `Diagnostics.kt`, `Notifier.kt`, `BlockerService.kt`, `MainActivity.kt`, `app/src/main/res/xml/blocker_service.xml`, `app/src/main/res/values/strings.xml`, `scripts/check-apk.sh`
- Modify: `app/src/main/AndroidManifest.xml` (replace whole file)

**Interfaces:**
- Consumes: `ShortsRule`, `RuleState`, `Action`, `Decision` (Task 2); `UiNode`, `ShortsDetector` (Task 3).
- Produces: an installable `app-debug.apk` with service class `dev.shortsreelsblocker.android.BlockerService`.

- [x] **Step 1: `AndroidUiNode.kt`**

```kotlin
package dev.shortsreelsblocker.android

import android.view.accessibility.AccessibilityNodeInfo
import dev.shortsreelsblocker.core.UiNode

class AndroidUiNode(private val n: AccessibilityNodeInfo) : UiNode {
    override val viewId: String? get() = n.viewIdResourceName
    override val text: CharSequence? get() = n.text
    override val contentDescription: CharSequence? get() = n.contentDescription
    override val isSelected: Boolean get() = n.isSelected
    override val childCount: Int get() = n.childCount
    override fun child(i: Int): UiNode? = n.getChild(i)?.let { AndroidUiNode(it) }
}
```

- [x] **Step 2: `PrefsRuleStore.kt`**

```kotlin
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
```

- [x] **Step 3: `Diagnostics.kt`**

```kotlin
package dev.shortsreelsblocker.android

/** In memory only, never written to disk: last YouTube view IDs seen, for fixing detection. */
object Diagnostics {
    @Volatile var lastViewIds: List<String> = emptyList()
    @Volatile var lastShortsSeen: Boolean = false
}
```

- [x] **Step 4: `Notifier.kt`**

```kotlin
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
        show(c, 1, "YouTube locked", "Shorts limit reached. YouTube opens again at " +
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
```

- [x] **Step 5: `BlockerService.kt`**

```kotlin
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
```

- [x] **Step 6: `MainActivity.kt`**

```kotlin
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
        setContentView(ScrollView(this).apply { addView(col) })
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
```

- [x] **Step 7: Resources and manifest**

`app/src/main/res/values/strings.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Shorts &amp; Reels Blocker</string>
    <string name="service_description">Watches only the YouTube app. After 5 minutes of Shorts it goes to the home screen and keeps YouTube closed for 30 minutes. Nothing leaves the phone: the app has no internet permission.</string>
</resources>
```

`app/src/main/res/xml/blocker_service.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagReportViewIds"
    android:canRetrieveWindowContent="true"
    android:canPerformGestures="false"
    android:notificationTimeout="200"
    android:packageNames="com.google.android.youtube"
    android:description="@string/service_description" />
```

`app/src/main/AndroidManifest.xml` (replace whole file):
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <!-- No INTERNET permission, on purpose. scripts/check-apk.sh enforces it. -->
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:label="@string/app_name"
        android:icon="@android:drawable/ic_lock_idle_lock"
        android:allowBackup="false">
        <activity android:name=".android.MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <service
            android:name=".android.BlockerService"
            android:exported="false"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/blocker_service" />
        </service>
    </application>
</manifest>
```

- [x] **Step 8: `scripts/check-apk.sh`**

```bash
#!/usr/bin/env bash
# Fails if the debug APK requests INTERNET. Positive control: it must see POST_NOTIFICATIONS,
# which the manifest declares, or the check is not reading the APK at all.
set -euo pipefail
source "$(dirname "$0")/env.sh"
apk="app/build/outputs/apk/debug/app-debug.apk"
perms="$("$ANDROID_HOME/build-tools/35.0.0/aapt2" dump permissions "$apk")"
grep -q "android.permission.POST_NOTIFICATIONS" <<< "$perms" || { echo "check-apk: control failed, POST_NOTIFICATIONS not seen"; exit 1; }
if grep -q "android.permission.INTERNET" <<< "$perms"; then echo "check-apk: FAIL, APK requests INTERNET"; exit 1; fi
echo "check-apk: OK, no INTERNET permission"
```

- [x] **Step 9: Build, test and check**

Run:
```bash
chmod +x scripts/check-apk.sh
source scripts/env.sh && ./gradlew testDebugUnitTest assembleDebug && bash scripts/check-apk.sh
```
Expected: `BUILD SUCCESSFUL`, then `check-apk: OK, no INTERNET permission`.

- [x] **Step 10: Negative control for the check**

Temporarily add `<uses-permission android:name="android.permission.INTERNET" />` to the manifest, rebuild, run `bash scripts/check-apk.sh`: it must print `FAIL`. Remove the line, rebuild, rerun: `OK`.

- [x] **Step 11: Commit**

```bash
git add app/src/main scripts/check-apk.sh && git commit -m "feat: accessibility service, status screen, notifications"
```

---

### Task 5: Get the APK onto the phone

**Files:**
- Modify: `CLAUDE.md` (Stack, Dev commands, Install section)

- [ ] **Step 1: Back up the debug signing key**

Every update must be signed with the same key, or Android refuses to install it over the old one. Run: `ls -la ~/.android/debug.keystore`. Expected: file exists. Copy it to a backup outside the repo, for example `cp ~/.android/debug.keystore ~/opt/shorts-reels-blocker-debug.keystore.bak`. Never commit it.

- [ ] **Step 2: Ask the owner how to deliver the file**

The plan does not choose a delivery path. Ask one question with these options: (a) private GitHub repo + release; the owner pushes, then `gh release create` attaches the APK; the phone downloads it while logged in to GitHub; (b) copy the file to the laptop and install it with `adb install` over USB; (c) another path the owner already uses to get files to the phone. Recommend (a): it needs no laptop and gives every later update a fixed place. Creating a GitHub repo is outward-facing: create it only after a yes. Rename check before it goes public: Rule 3 audit (no personal data in history).

- [ ] **Step 3: Hand the owner the phone steps (paste into the reply, exactly)**

1. Open the APK file on the phone and allow your browser or Files app to install unknown apps when asked.
2. If Google Play Protect warns, choose "Install anyway".
3. Open **Settings → Apps → Shorts & Reels Blocker → ⋮ (top right) → Allow restricted settings** (Android 13 and newer).
4. Open Shorts & Reels Blocker, allow notifications, tap **Open Accessibility settings**, choose **Shorts & Reels Blocker**, switch it on.
5. Back in Shorts & Reels Blocker, the first line must say `Service: ON`.

- [ ] **Step 4: Update `CLAUDE.md`**

Fill Stack (Kotlin, Android, no libraries), Dev commands (`source scripts/env.sh && ./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, `bash scripts/check-apk.sh`) and the chosen delivery path. Commit:
```bash
git add CLAUDE.md && git commit -m "docs: build and install instructions"
```

---

### Task 6: Verify on the real phone and fix the view IDs

Done only when every check below passes on the phone. The owner runs them; read the owner's screenshots yourself (global Working Rule 18).

- [ ] **Step 1: Diagnostics on a Shorts screen.** Open YouTube, open Shorts, then switch to Shorts & Reels Blocker and tap Refresh. Ask for a screenshot of the diagnostics list. If `Shorts=false`, pick the Shorts-specific IDs from the list (names with `reel` or `shorts`), update `SHORTS_VIEW_IDS` in `ShortsDetector.kt`, add a test with the new ID, rebuild, reinstall, repeat.
- [ ] **Step 2: Diagnostics on a normal video.** Same with a normal video: must show `Shorts=false`. If true, the detector has a false positive; find which signal fired and narrow it, with a test.
- [ ] **Step 3: Test mode end to end.** Switch Test mode on. Watch Shorts: after about 20 s the phone goes Home and the "YouTube locked" notification shows. Open YouTube within 60 s: it goes Home at once, also for a normal video. After 60 s, YouTube opens normally.
- [ ] **Step 4: Timer continues.** In test mode: 10 s Shorts, a normal video for 30 s, Shorts again: Home after about 10 more seconds.
- [ ] **Step 5: Survives a restart.** Trigger the test lock, reboot the phone, open YouTube before the 60 s end: it must go Home.
- [ ] **Step 6: Normal mode.** Switch Test mode off. Status must show `Mode: normal (5 min / 30 min)`.
- [ ] **Step 7: Record results** in the Decision log below (date, YouTube app version from the phone's App info, IDs that matched), commit, move this plan to `docs/exec-plans/completed/`.

---

## Known bypasses in v1 (accepted, upgrade candidates)

- Turning off Shorts & Reels Blocker in Accessibility settings, force-stopping it, or uninstalling it.
- Changing the phone's clock (the lock uses wall-clock time).
- YouTube in a browser (Brave, Chrome) and Instagram Reels are not watched.
- A YouTube update can change view IDs; the 3-hour warning catches it, not instantly.

v2 candidates, decided later with the owner: protect the Settings pages and block uninstall (with an unlock delay), Instagram Reels, browsers, hide-apps via minimo-launcher as the home screen.

## Decision log

- 2026-12-10: Standalone blocker app, not a launcher fork; minimo-launcher (MIT) stays the home screen unmodified. Escape-Launcher rejected as a base: AGPL from 3.0 and branding rules.
- 2026-12-10: Budget 5 min cumulative, reset only when the lock fires; 30 min lock on all of YouTube; Home, no prompt (the owner).
- 2026-12-10: No daily reset. Leftover Shorts time carries over to the next day; only a lock resets it (the owner: "keep it strict").
- 2026-12-10: Brave/Chrome out of scope: the owner uses Brave for music only, not Shorts.
- 2026-12-10: No INTERNET permission; diagnostics hold view IDs only, in memory.
- 2026-12-10: Renamed to Shorts & Reels Blocker (repo shorts-reels-blocker, package dev.shortsreelsblocker) before the first public release; one repo will also hold a Chrome extension for YouTube Shorts and Instagram Reels later.
- 2026-12-10: Delivery path for Task 5: public GitHub repo shorts-reels-blocker (MIT), APK attached to a GitHub release, so the phone downloads it without a login. Published as one fresh first commit; the earlier local history is kept on a local backup branch only.
