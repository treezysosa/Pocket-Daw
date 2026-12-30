# Hardware compatibility and release checks

The Android build includes arm64-v8a and x86_64 libraries. Android 10 or newer is required. A 32-bit OS on a 64-bit CPU cannot load this build. The x86_64 emulator exercises Android behavior. No physical device, accessory, latency or uninterrupted recording duration is certified.

| Area | Test to perform | Acceptance evidence |
|---|---|---|
| Phone and tablet | Install on low-memory and high-end ARM64 hardware. Rotate, resize and change font size during playback. | Controls accessible, project intact, no crash or hung audio. Record model, OS and peak memory. |
| Foldable and accessibility | Fold and unfold with an open editor. Try TalkBack, large controls and all themes. | No lost edits. Focus, labels, contrast and touch targets usable. |
| Audio | Start at low volume. Test built-in audio and Android-routed USB interfaces with headphones. Check stream diagnostics before and after a 30-minute session. | Log actual rate, buffer, underrun delta, thermal state, audible artifacts and round-trip offset. No drift or dropouts. |
| Recording | Try denied permission, mono and stereo takes where available, punch and loop, input removal and an interruption. | Dry recording audible, timing measured, recoverable takes, no microphone use after stop. |
| MIDI | Connect compatible USB and BLE controllers. Exercise sustain, pitch, repeated notes, MIDI learn and removal while holding notes. | No stuck voices. Mapping survives restart. Record device and routing. |
| Save and recovery | Use a disposable project with MIDI, WAV, automation, lyrics and inserts. Interrupt saving and reopen. Relink a missing copy. | Latest intact save or backup opens. Verify media, timing, settings and text. |
| Delivery | Compare offline mix and stems with playback. Reimport MIDI, decoded audio and desktop ZIP in a desktop DAW. | Check duration, notes, tempo, alignment and clipping. Allow documented lossy encoder padding. |
| LAN | Pair two devices on a private WLAN, test discovery, QR, manual entry, incorrect code, cancellation, lost Wi-Fi and a full destination. | Compare original and received bytes. No unauthorized transfers or false completion messages. |
| Distribution | Test a signed update and Play-generated splits on 4 KB and 16 KB page devices. | Launch, audio, local data and upgrade paths work. Confirm signing identity. |

Record results per device with the commit, build variant, OS, accessories, steps and observed values. Keep user media out of diagnostics. USB and MIDI availability depends on Android exposing compatible routes. No iOS-only connectivity, desktop binary loading or native FLP export is claimed.
