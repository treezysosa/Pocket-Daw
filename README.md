# Pocket Studio DAW

Produce. Write. Record. Mix. Anywhere.

Android 10+ development build. The studio currently plays a metronome with a live transport and output controls. Song editors, instruments, recording and export are still planned. Rename the app through app/src/main/res/values/strings.xml.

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

The app stops audio when the activity pauses, including rotation. Mode, tempo, click level and meter survive activity recreation. The active project reopens automatically. Interface mode is separate from project data.

GitHub Actions also runs tests/screens.py on a disposable Android emulator. It changes emulator display settings, exercises the UI and captures PNGs in the studio-screens artifact.

## Projects

Tap **Projects** or the name in the header. **New project** starts with an empty 120 BPM, 4/4 session. **Save as** makes a separate copy of the current settings and media references. Choose **Open** on any recent project to resume it. Opening or creating a project stops playback. Rename and Delete apply to the current project.

Tempo, meter, metronome level and mute autosave after 400 ms of inactivity. **Save** writes immediately. The app keeps a previous library snapshot in private storage. If the latest snapshot fails validation, it tries the previous one and displays a recovery notice. Review the restored state before saving. If both fail, the app reports an error and leaves the files in place.

Use **Attach audio** to copy a file into private storage. **Detach** removes the reference from this project. **Relink** accepts an exact copy of a missing file, even if renamed. The original file on your device is never edited.

**Export .psdaw** bundles the current project and audio into one portable archive using Android’s file picker. Choose a new filename and keep backups outside the app before uninstalling or changing debug signing keys. **Import** opens a new copy and preserves existing projects. For offline use choose local device storage.

### File format v1

A .psdaw file is a ZIP with a binary project entry first, followed by media entries in manifest order named by lowercase SHA-256. The project record uses Java DataOutputStream encoding with PSDAW magic, version, project count, ID, title, BPM, meter numerator, level, mute, asset count and name/hash pairs. A CRC32 is stored as the final long. Portable files contain one project. The private index holds recent projects in active-first order. The importer validates metadata, sizes, order and hashes without extracting arbitrary paths.
