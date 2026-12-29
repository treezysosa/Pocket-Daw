# Pocket Studio DAW

Produce. Write. Record. Mix. Anywhere.

Android 10+ development build. The foundation screen calculates the duration and sample count of a 4/4 bar as you adjust tempo. Rename the app through app/src/main/res/values/strings.xml.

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

## Metronome
Set a tempo and press Start metronome. The first beat of each four-beat bar has a higher pitch. Stop before changing the tempo. Leaving the activity stops playback. The current build has no song editor or recording yet.
