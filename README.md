# Pocket Studio DAW

Produce. Write. Record. Mix. Anywhere.

Android 10+ development build. The studio currently plays a metronome with a live transport and output controls. Project files, song editors, instruments, recording and export are still planned. Rename the app through app/src/main/res/values/strings.xml.

## Build

Use Android Studio with JDK 17 and SDK 35. Install these packages through SDK Manager or run the following from a configured Android SDK shell.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0" "ndk;27.2.12479018" "cmake;3.22.1" "platform-tools"
./gradlew :engine:test :app:assembleDebug :app:assembleDebugAndroidTest
```

The first build needs dependency downloads. On Linux, set JAVA_HOME to the JDK and run tests/native.sh for C++ and host JNI checks. With an authorized ARM64 phone or x86_64 emulator connected, run:

```sh
./gradlew :app:connectedDebugAndroidTest :app:installDebug
adb shell am start -n studio.pocket.daw/studio.pocket.MainActivity
```

The debug APK is app/build/outputs/apk/debug/app-debug.apk. At 120 BPM verify 2 seconds and 96000 frames. Rotate the screen and check that tempo persists.

See [development plan](DEVELOPMENT_PLAN.md), [milestones](PHASE_STATUS.md), [acceptance criteria](FEATURE_CHECKLIST.md), [limitations](KNOWN_ISSUES.md) and [licenses](THIRD_PARTY_LICENSES.md).

## Studio controls

- **Home** — set 20–400 BPM with the slider, one-BPM buttons or two taps. Swipe across the meter choices for 2/4 through 7/4. The first click of each bar is higher.
- **Transport** — press Play, Pause to hold your position, or Stop to rewind and unlock tempo and meter changes. The bell mutes the metronome while the clock keeps running.
- **Mixer** — adjust the metronome level during playback. The slider and mute work independently.
- **Settings** — toggle Advanced here or tap the mode name in the header. Scroll down for frame counts, sample rate, buffer size, device ID and available underrun counts.
- **Layout** — navigation moves to a rail on wide or short screens. Wide workspaces put beat and tempo panels side by side.

The app stops audio when the activity pauses, including rotation. Mode, tempo, click level and meter survive activity recreation. They are session settings. Project persistence is scheduled for Phase 4.

GitHub Actions also runs tests/screens.py on a disposable Android emulator. It changes emulator display settings, exercises the UI and captures PNGs in the studio-screens artifact.
