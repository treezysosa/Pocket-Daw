# Pocket Studio native plugin SDK 1

The host compiles trusted C++17 modules into libpocket.so for Android ARM64 and x86_64. The interface is a source contract. Rebuild the app when adding a module. Open Settings → Plugin manager to scan the signed app's registry, select a track and try the two examples.

| Module | Registry key | Host binding | Controls |
|---|---|---|---|
| Lumen | studio.pocket.lumen | Voice 8 | Modulation depth and decay rate |
| Ember | studio.pocket.ember | Insert 41 | Excitation and crossover |

## Port a DSP implementation

1. Confirm redistribution and modification rights for code, tables and presets. Record license obligations in THIRD_PARTY_LICENSES.md. Use the DSP core only. Remove desktop file, window, audio driver and thread dependencies.
2. Read [plugin.hpp](engine/native/sdk/plugin.hpp) and [modules.hpp](engine/native/sdk/modules.hpp). Implement a function returning Stereo with the exact Render signature. This example shows the insert contract.

```cpp
inline pocket::sdk::Stereo trim(pocket::sdk::State&, const pocket::sdk::Frame& f) noexcept {
    const float gain = 0.25f + 1.5f * f.first;
    return {f.left * gain * (1.f - f.second), f.right * gain * f.second};
}
```

3. Render one stereo sample per call. State supplies 16 zeroed doubles per voice or insert. It resets on voice setup or processor initialization. Use no mutable globals, allocation, locks, file access, exceptions or JNI in render. Return finite samples. Larger DSP algorithms require a reviewed host change to provision storage before playback.
4. For voices, phase and increment are cycles and cycles per sample. The host handles note timing, pitch, polyphony, amplitude envelope, filtering and gain. The current adapter supplies Blend and Drive as normalized first and second controls. For inserts, phase is fractional beat from base BPM, increment is beats per sample, and left and right are input samples. Controls are smoothed amount and tone in 0–1. The host applies wet/dry, bypass and slot automation.
5. Add a registry entry with API 1, version 1.0, kind, unused append-only slot, unique lowercase dotted key, ASCII name and category without pipes, and render function. The registry checks slot ranges and duplicates at compile time. Probe runs a deterministic finite-output test outside the audio callback. Adapt the fixture if another type of processor legitimately passes this input unchanged.
6. Mirror the key and version in [Modules.kt](engine/src/main/kotlin/studio/pocket/Modules.kt). For a voice, append an Instrument enum entry, factory patches, editor controls and automation mapping. For an insert, append an EffectType at the matching one-based ID and check the effect picker range. Preserve all existing IDs. Add fixtures for parameter changes, dry bypass, release, instance independence and both sample rates.
7. Run `tests/native.sh` with JAVA_HOME set. Run `./gradlew :engine:test :app:assembleDebug :app:assembleDebugAndroidTest` and `./gradlew :app:connectedDebugAndroidTest` with a disposable test device. Check load, save, restart, automated playback and preset exchange. Test thermal and latency behavior on physical ARM64 hardware before shipping.

## State and trust boundary

Schema 10 keeps patch parameters, insert settings, bypass and automation in the project. The module binding is the stable instrument ordinal or effect slot type ID. Never repurpose an existing ID. Runtime filter histories and active voices reset on playback. Breaking changes need a new binding or explicit state migration.

A .pspreset contains a big-endian PSP1 magic, Java modified UTF module key, unsigned 16-bit major and minor versions, then one Patch or packed Insert. Import accepts a maximum of 1,024 bytes, requires the selected module and exact version, checks parameter ranges and canonical encoding, and rejects trailing bytes and sample zones. Imported settings require confirmation. No preset can register code.

Bundled modules share the host process. Separate state prevents voice history leaking across instances but provides no crash or memory sandbox. Review all source before inclusion. The app never searches user storage for native libraries and has no desktop binary loader.

## Platform investigation

- [Steinberg VST 3.8 SDK platform table](https://github.com/steinbergmedia/vst3sdk#system-requirements) lists Windows, macOS, iOS and Ubuntu. Android ARM64 hosting remains unverified. An ARM64 build for a different OS uses a different ABI. The SDK's MIT terms do not grant rights to redistribute third-party plugins or branding. VST3 hosting stays disabled.
- [AOSP Audio Plugins](https://github.com/atsushieno/aap-core) describes an out-of-process Android host and plugin service model. A future integration needs review of service identity, permissions, protocol versions, shared audio buffers, timeouts, service death and latency. No AAP runtime ships here.
- [Android MIDI](https://developer.android.com/reference/android/media/midi/MidiManager) provides MIDI ports, including virtual ports published by compatible apps. It carries performance messages. For audio transfer use the Android chooser with a read grant for a single WAV. USB routing depends on Android and the hardware. Apple IAA and Audiobus are unavailable.
