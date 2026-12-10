# shorts-v1-core report
Branch: gpt/shorts-v1-core   Base: 3b2e884   Head: 6511bab
## Result
DONE -- Tasks 1-3 completed verbatim: user-local Android toolchain and empty debug APK, ShortsRule (9 unit tests), ShortsDetector (6 unit tests), and ticked plan checkboxes.
## Commits
- 7167a8e build: Android toolchain and empty app -- verified by `./gradlew --no-daemon -q assembleDebug && test -f app/build/outputs/apk/debug/app-debug.apk && echo APK_OK` -> `APK_OK` (disk `df -h /`: 47G free before, 45G free after; `java -version`: `openjdk version "17.0.21.1"`)
- a2888ea feat: Shorts budget and lock rule -- verified by `./gradlew --no-daemon -q testDebugUnitTest` -> `ShortsRuleTest" tests="9" skipped="0" failures="0" errors="0"`
- 11467c0 feat: Shorts screen detector -- verified by `./gradlew --no-daemon -q testDebugUnitTest` -> `ShortsDetectorTest" tests="6" skipped="0" failures="0" errors="0"`
- c7e389c docs: tick Tasks 1-3 in v1 plan -- verified by `git diff --unified=0` -> 20 checkboxes ticked in Tasks 1-3, Tasks 4-6 untouched
- 6511bab chore: ignore .kotlin build cache -- verified by `git status` -> `nothing to commit, working tree clean`
## Checks
- A1: PASS -- `APK_OK` (`app/build/outputs/apk/debug/app-debug.apk` built with AGP 8.7.3, Kotlin 2.0.21, Gradle 8.9, JDK 17)
- A2: PASS -- `ShortsRuleTest" tests="9" skipped="0" failures="0" errors="0"`
- A3: PASS -- `ShortsDetectorTest" tests="6" skipped="0" failures="0" errors="0"`
- A4: PASS -- no output from `grep -rn 'android.permission.INTERNET' app/src` (positive control hit `1:android.permission.INTERNET`)
- A5: PASS -- personal-data grep: no output
- A6: PASS -- `lint-arch: PASS — all checks clean`
- M1: PASS -- Task 2 mutation (`gap`): `./gradlew --no-daemon testDebugUnitTest` -> `ShortsRuleTest > timerContinuesAfterNormalVideos FAILED` (`AssertionError at ShortsRuleTest.kt:42`, 9 completed, 1 failed); Task 3 mutation (drop `n.isSelected &&`): `ShortsDetectorTest > unselectedShortsTabIsNotShorts FAILED` (`AssertionError at ShortsDetectorTest.kt:39`, 15 completed, 1 failed); both reverted and re-verified green
- M2: PASS -- Task 2 red: `./gradlew --no-daemon testDebugUnitTest` -> `ShortsRuleTest.kt:9:24 Unresolved reference 'ShortsRule'.` (`BUILD FAILED`); Task 3 red: `ShortsDetectorTest.kt:14:5 Unresolved reference 'UiNode'.` (`BUILD FAILED`)
## Baseline
before: `lint-arch: PASS — all checks clean`; no `scripts/env.sh`, no `gradlew`; disk 47G free (`/dev/sda1 96G 50G 47G 52% /`)   after: `lint-arch: PASS — all checks clean`; `APK_OK`; 15/15 unit tests passing; disk 45G free (`/dev/sda1 96G 52G 45G 54% /`)
## Deviations
- Added `.kotlin/` to `.gitignore` (not in plan's `.gitignore` block): Kotlin 2.0.21 writes `.kotlin/sessions` and `.kotlin/errors/*.log` on build, which otherwise leaves untracked files containing local paths.
## Questions
- none
## Not verified
- `ShortsDetector.SHORTS_VIEW_IDS` against a live YouTube APK on a real Android device (explicitly deferred to Task 6 in the plan)
