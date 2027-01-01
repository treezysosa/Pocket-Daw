# Milestones

| Phase | Scope | Status |
|---|---|---|
| 1 | Foundation | Local build and host tests passed |
| 2 | Oboe transport | In progress |
| 3 | Transport and navigation | Studio shell verified on Android 15 emulator |
| 4 | Versioned .psdaw projects | Storage tests and Android 15 restart walkthrough passed |
| 5 | Playlist | Core editor and playback verified on Android 15 emulator |
| 6 | Piano roll | Core note editor, playback and clip MIDI verified |
| 7 | Channel rack | Live rack, sequencing, routing and conversion verified |
| 8 | Instruments | Eight core engines, release and preset recall verified |
| 9 | Library | Offline catalog, audio hashes, search and pack validation passed |
| 10 | Effects | 40 Playlist processors verified with fixtures and live bypass tested |
| 11 | Mixer | Routing, inserts, declared alignment, freeze and live levels verified |
| 12 | Recording | Capture workflow and synthetic checks passed. Physical audio and USB validation pending |
| 13 | Sample editor | WAV editing, slicing, stretch and warp verified |
| 14 | Performance | Live keyboard, pads and MIDI implemented. Hardware checks open |
| 15 | Automation | Editor, ride modes, tempo map and CC lanes implemented. Hardware checks open |
| 16 | Plugins | Bundled SDK 1, module manager, presets and WAV sharing implemented | |
| 17 | Mastering | Analysis, master chains and comparison monitoring implemented | |
| 18 | Delivery | Export and local transfer implemented. Physical network and desktop verification open |
| 19 | Personalization | Themes, sizing, notebooks, guide and templates implemented. Accessibility review open |
| 20 | Release | Internal candidate 0.2.0-rc1. Physical qualification and owner signing open |
| 21 | Navigation | Five studio destinations, project dashboard and quick-add workflows |
| 22 | Audio performance | Optimized mixer, adaptive playback options and callback diagnostics. Hardware measurements open |
| 23 | Sample memory | Bounded WAV streaming and cached waveform analysis. Physical device testing open |
| 24 | Instrument and effect controls | Preset navigation and expandable editors passed emulator verification |
| 25 | Faster creation | Starter beats, chord entry and recorder shortcut passed emulator verification |
| 26 | Studio layout | Dashboard, mixer, timeline and waveform updates passed Android verification |
| 27 | Recording and vocals | One-tap capture, saved take and effect undo passed emulator verification |
| 28 | Sound browser | Genre browsing, favorites, recent previews and Volt pad loading passed Android verification |
| 29 | Beat performance | Variations, swing, kit changes and held roll recording passed emulator checks |
| 30 | Piano Roll | Progression entry, selection, velocity ramps and undo verified on emulator |
| 31 | Playlist | Cross-track duplication and group undo verified on emulator |
| 32 | Mixer | Exclusive solo, lazy channel bank and sidechain copy optimization. Native tests and 72 JVM tests passed. |
| 33 | Vocal guide | 74 JVM tests and native suite passed. Headphone and USB listening checks pending. |
| 34 | Sample editor | 77 JVM tests and native suite passed. Physical slice audition checks pending. |
| 35 | Kit editor | 77 JVM tests and native suite passed. Physical pad checks pending. |
| 36 | Keyboard | Native suite and 80 JVM tests passed. Physical MIDI timing pending. |
| 37 | Sound browser | 81 JVM tests and native suite passed. Physical preview timing pending. |
| 38 | Automation | Native suite and 84 JVM tests passed. Physical touch timing pending. |
| 39 | Loudness matching | Native tests and 87 JVM tests passed. Independent meter checks pending. |
| 40 | Home and playback | Native suite and 89 JVM tests passed. Hardware profiling pending. |
| 41 | Stability and release audit | 92 JVM tests and native suite passed. Production and physical device checks pending. |
| 42 | Adaptive playback | Native suite and 95 JVM tests passed. Physical profiling pending. |
| 43 | Playlist playback ranges | Release build, 95 JVM tests and native boundary tests passed. Physical listening tests pending. |
| 44 | Startup modes and larger imports | Release build, native suite and 98 JVM tests passed. Device profiling pending. |
| 45 | Touch Playlist | Local release build and engine tests passed. Hardware validation pending. |

## Phase 2 checks
Host renders at 44100 and 48000 Hz matched across blocks of 64, 128, 256, 512 and 1024 frames. These are software test sizes. Device support, xruns, latency and route changes still require hardware checks.

[Android verification for 3a20e9a](https://github.com/treezysosa/Pocket-Daw/actions/runs/52476386906) passed on the API 35 x86_64 emulator, including JNI timing and sustained Oboe callback checks. Physical ARM64 testing is outstanding.

## Phase 3 studio shell

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52480345102) passed for e75e564. The emulator exercised tempo, mode changes, transport pause and resume, mute, navigation and configuration changes. The studio-screens artifact includes phone, mixer, landscape, tablet and foldable-sized captures. The Phase 2 hardware checks remain open. Only implemented destinations are shown. Additional editor navigation and transport controls will arrive alongside those features.

## Phase 4 project library

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52482565581) passed. Android 15 exercised Save, Save as, editing, force-stop, autosave restoration and reopening the unchanged original. JVM tests covered portable archive round trips, missing media, exact relinking, malformed input, interrupted saves and backup recovery. Android document provider interactions and physical hardware remain unverified.

## Phase 5 playlist

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52485822363) passed for 0fc379c. The emulator exercised pattern creation, duplication, splitting, undo, redo, playback, adding a marker and resizing a second lane’s clip. Instrumentation verified a known WAV signal level in the native callback after a split and archive round trip. Host tests cover block-size consistency, stereo pan, reverse, looping, project migration, marker persistence and cross-track movement. Physical speaker output, latency and multitouch behavior require device testing. See KNOWN_ISSUES.md for advanced features still pending.

## Phase 6 Piano Roll

[Android 15 verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52491750558) passed for the app at 59951b9. The walkthrough exercised note drawing, overlapping notes, length, history, scale lock, velocity, half time, reopening, MIDI options and transport playback. Instrumentation checked the output level of a type 1 MIDI note through the native audio callback. Phone and tablet captures are in studio-screens.

All 17 local JVM tests passed, including independent Java Sound interoperability checks for MIDI types 0 and 1, conversion from 480 PPQ, all 128 pitches, expression snapshots and prior project versions. Native tests compared polyphonic output across block sizes. Physical devices, Android document-provider file selection and external DAW playback still need testing. Continuous controller curves are pending.

## Phase 7 Channel Rack

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52590121611) passed for 00b0f60. The Android 15 walkthrough covered step entry, repeat editing, quick fills, pattern duplication, chain playback, length changes, paging, mixer access and conversion into playlist clips. Instrumentation verified live rack output with the metronome muted. Phone and tablet screenshots are in studio-screens.

All 23 local JVM tests passed, including probability, swing, routing, version 3 note migration, project archives, late repeats and a 9216-hit conversion. Native tests verified eight voices, loop timing, buffer consistency and switching live sequences. Physical device latency and sustained high-load performance are still unverified.

## Phase 8 Instruments

[Android verification for 84dd825](https://github.com/treezysosa/Pocket-Daw/actions/runs/52596643907) passed. Native checks covered finite output, note release and 128 distinct Meridian energy measurements. The 26 JVM tests included version 5 preset persistence, layering, round robin, voice limits and MIDI program changes. The local debug APK passed signature verification.

On the Android 15 x86_64 emulator all eight default patches produced nonzero PCM and silent tails. Tests checked WAV slicing, pitch analysis and Oboe playback after an isolated preview. The UI walkthrough auditioned Flux Mini and inserted a Volt step clip. See [debug APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52596643907/artifacts/18176568778) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52596643907/artifacts/18177487652) while retained.

This verifies core instrument acceptance. See KNOWN_ISSUES.md for remaining advanced features and hardware testing. Phase 9 library work is pending.

## Phase 9 Sound library

[Verification of 7dcc653](https://github.com/treezysosa/Pocket-Daw/actions/runs/52599880036) passed. The Android 15 x86_64 test compared SHA-256 digests of 950 native C4 renders and the PCM payloads of 250 original WAV files. All 1200 were nonzero and distinct. The UI walkthrough found the full catalog, auditioned a sound and loaded Prism. Local signing verification, native tests and 28 JVM tests passed, including search, distribution, ZIP round trips, deduplication and malicious entry rejection.

[Debug APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52599880036/artifacts/18179095251) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52599880036/artifacts/18177728591) are available while retained. See KNOWN_ISSUES.md for listening review and device limitations. Phase 10 effects remain pending.

## Phase 10 Effects

[Android verification for 00a4c58](https://github.com/treezysosa/Pocket-Daw/actions/runs/52602819521) passed. Native tests checked 40 processors at 44.1 and 48 kHz, dry bypass, finite changed output, tempo delay, sidechain response, a limiter ramp and smoothed bypass. At 48 kHz, octave shifting 220 Hz and correcting 432 Hz both measured 440 Hz. The 29 JVM tests included project recall of eight slots and all 40 preset types.

Android 15 x86_64 verified the limiter and live bypass through the output callback. The walkthrough added Stereo delay and toggled bypass during playback. The local debug APK signature passed verification. [GitHub APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52602819521/artifacts/18179446750) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52602819521/artifacts/18179803454) are available while retained. See KNOWN_ISSUES.md for processor and hardware limitations. Per-track mixing remains Phase 11 work.

## Phase 11 Mixer

[Verification of 482099e](https://github.com/treezysosa/Pocket-Daw/actions/runs/52656361175) passed. Native fixtures covered isolated insert chains, group summation, rack, returns, pre/post sends, pan, mute, sidechain response, meter peaks and a 300-frame alignment delay. The 30 JVM tests included mixer persistence, invalid routing rejection and sidechain remapping.

Android 15 x86_64 verified a dry stereo WAV render, frozen playback through a group, metering and live gain changes. The walkthrough added a compressor and captured the channel view during playback. The local debug APK signature passed verification. [GitHub APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52656361175/artifacts/18202001134) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52656361175/artifacts/18202616832) are available while retained. See KNOWN_ISSUES.md for hardware and routing limitations. Phase 12 recording is pending.

## Phase 12 Recording

[GitHub Android verification for 402b282](https://github.com/treezysosa/Pocket-Daw/actions/runs/52659196085) passed. The 32 JVM tests include stereo dry PCM boundaries with two passes, punch-in, count-in, manual offset, take selection, reopening and repair of an incomplete header. Native tests verified backing range wrapping and 432 Hz to approximately 440 Hz monitoring while keeping the original samples unchanged. The local debug APK signature passed verification.

On Android 15 x86_64 the walkthrough granted microphone permission to the disposable emulator, started AudioRecord, saved a take, verified the take selector, restarted the app, checked the additional track and clip and started transport. The meter showed no input level. This verifies the workflow only. Audible physical input, USB, routing, monitoring quality and latency tests remain open. [APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52659196085/artifacts/18202263028) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52659196085/artifacts/18203181834) are available while retained.

## Phase 13 Sample editor

[Verification of 77844e0](https://github.com/treezysosa/Pocket-Daw/actions/runs/52661927082) passed. Native fixtures measured independent pitch and duration at 44.1 and 48 kHz across three modes and preserved initial drum impulses at five stretch ratios. The 34 JVM tests included stereo editing, source byte preservation, WAV output, transient locations, BPM and beat marker mapping.

On Android 15 x86_64, JNI tests shifted a 220 Hz signal up one octave while changing 48,000 frames to 72,000 and moved an impulse from frame 24,000 to 30,000. The UI walkthrough opened the bundled crash, previewed, reversed, undid, split four ways, selected the second slice, cropped and saved a new WAV. Local APK signature verification passed. [APK archive](https://github.com/treezysosa/Pocket-Daw/actions/runs/52661927082/artifacts/18203931994) and [screenshots](https://github.com/treezysosa/Pocket-Daw/actions/runs/52661927082/artifacts/18203279800) are available while retained. Physical listening and performance validation remain open.

## Phase 14 Performance

[Android verification for 1744378](https://github.com/treezysosa/Pocket-Daw/actions/runs/52665901408) passed. The Android 15 x86_64 emulator measured live output with the click off. The installed walkthrough recorded a scale triad and a pad hit into separate Playlist tracks and started playback. The native tests exercised voice overlap, release and overflow recovery. JVM tests verified voicings, fragmented MIDI, project save and reopen, and clip MIDI export. Physical devices and remaining controller and chord features are listed in KNOWN_ISSUES.md.

## Phase 15 Automation

[Android verification for 8ffe0cb](https://github.com/treezysosa/Pocket-Daw/actions/runs/52671763176) passed. All 40 JVM tests and the native suite passed. Android 15 x86_64 measured the saved gain, live override and return, plus mapped WAV length and punch timing calculations. The installed walkthrough drew four points, changed them to Smooth, recorded a Touch gesture, undid and restored the pass. The final screenshot shows 25 points without the false disconnect warning seen in the first run. Hardware timing remains unverified.

## Phase 16 Plugin architecture

[Android verification for 3a669ab](https://github.com/treezysosa/Pocket-Daw/actions/runs/52678246811) passed with the native suite, 44 JVM tests and Android 15 x86_64 tests. The emulator checked the compiled registry, audible output through Lumen and Ember, WAV provider path restrictions, rescan, preview, adding an insert, bypass, re-enable and removal. Physical device and receiving-app checks remain open. See [SDK 1](PLUGIN_SDK.md).

## Phase 17 Analysis and mastering

Local checks passed for 48 JVM tests, the native suite and the signed debug APK. For the 48 kHz stereo fixtures, the table compares app readings with FFmpeg ebur128 using true peak mode. Inputs use identical channels except the 12 kHz cases, which use opposite polarity and a π/4 initial phase.

| Signal | Quantity | Pocket Studio | FFmpeg |
|---|---|---:|---:|
| Five seconds of 1 kHz at 0.1 amplitude | Integrated LUFS | −19.993 | −20.0 |
| Same signal | dBTP | −20.000 | −20.0 |
| Six seconds at 0.025 then six at 0.1, 1 kHz | Integrated LUFS | −22.740 | −22.7 |
| Same level change | Range LU | 12.040 | 12.0 |
| 12 kHz, amplitude 1.1, one second, 50 ms fades | dBTP | +0.829 | +0.8 |
| Same 12 kHz signal with abrupt boundaries | dBTP | +0.929 | +1.4 |

[Android verification for e3881be](https://github.com/treezysosa/Pocket-Daw/actions/runs/52681010883) passed. Android 15 x86_64 checked a live 440 Hz master signal, peak and correlation. The installed walkthrough applied Pop, captured live spectrum and loudness readings, opened the scope, stereo field and tuner, switched bypass and mono, and verified six master insert slots.

## Phase 18 export and transfer

[Android verification of 60a0ad2](https://github.com/treezysosa/Pocket-Daw/actions/runs/52806175778) passed. Android 15 x86_64 opened the export panel, read back supported audio containers, checked ZIP alignment and render cancellation, transferred 150,000 bytes over TLS loopback and rejected a receiver with the wrong token. Earlier runs exposed a Conscrypt handshake failure fixed by allowing the Android Keystore key to sign the prehashed TLS transcript.

Native tests measured dry, post-fader and master peaks of 0.26, 0.13 and 0.065 and checked the range cutoff. FFmpeg decoded the separate half-amplitude MP3 fixture at −6.3 dB peak. Two-device discovery, camera pairing, interruption and desktop DAW import remain unverified.

## Phase 19 personalization and songwriting

[Android verification of e0f58d0](https://github.com/treezysosa/Pocket-Daw/actions/runs/52809944889) passed. The native suite, 52 local JVM tests and Android 15 emulator checks covered project persistence, palette accent contrast and existing workflows. The walkthrough opened the guide, selected Purple Neon, created a Hip-hop beat, inserted a verse heading, started playback and checked the rack. It force-stopped and relaunched the app and verified the theme and verse heading. Physical accessibility testing remains open.

## Phase 20 internal release candidate

[GitHub verification for cc09328](https://github.com/treezysosa/Pocket-Daw/actions/runs/52817197493) passed. The Android 10 x86_64 emulator installed the test-signed release variant, loaded a template, started and stopped playback and opened Export. Android 15 x86_64 ran 20 debug instrumentation tests and the release variant UI walkthrough. The first CI signing attempt assumed a fixed keystore path. The passing workflow resolves it through the Android Gradle plugin.

The 52 JVM tests, native suite and nine sanitizer fixtures passed. The mixer now clears only active tracks and shared buses. A regression fixture checks that discarded lane audio cannot feed an active sidechain. Local lint reported 0 errors and 11 warnings. APK and AAB had eight identical, aligned native libraries. Bundletool 1.17.2 validated the bundle and produced four test-signed splits for an API 35 ARM64 profile. All passed signature and ZIP alignment verification. No physical ARM64 execution was performed.

See [release guide](RELEASE.md) and [physical qualification plan](HARDWARE.md). Owner signing, distribution review, physical tests and previously open acceptance items remain outstanding.

## Phase 21 navigation and project shortcuts

[GitHub verification for 56c52c8](https://github.com/treezysosa/Pocket-Daw/actions/runs/52850332939) passed on Android 10 and 15 x86_64 emulators. The walkthrough checked all five destinations, creating an empty piano clip via Add track, undoing that addition, editing BPM, changing layouts, resuming projects and exercising existing editors. The project format stays at schema 11. The build also passed 54 JVM tests, native and sanitizer suites, package checks and bundletool validation. Local release lint reported 0 errors and 11 warnings. No new performance claims or physical-device certifications.

## Phase 22 audio performance

[GitHub verification for 4a63e36](https://github.com/treezysosa/Pocket-Daw/actions/runs/52854868299) passed the Android 10 smoke test, Android 15 instrumentation and UI checks, native suite and sanitizers. Local tests included 57 JVM tests and release lint with 0 errors and 11 warnings. The Android 15 emulator displayed 1,920 frames at 48 kHz in Responsive mode with a 960-frame burst. The snapshot recorded zero underruns. This observation is specific to that virtual device.

Run tests/compare-mixer.sh in a Linux checkout with Phase 21 history. The benchmark uses g++ -O2 with FP contraction disabled, 128-frame blocks at 48 kHz and 1,300 timed blocks after 100 warmups. Results below are median wall times in microseconds for mixer sum and finish on this host.

| Workload | Phase 21 | Phase 22 |
|---|---:|---:|
| 3 steady tracks | 9.419 | 3.549 |
| 16 steady tracks | 21.270 | 8.021 |
| 64 steady tracks | 65.213 | 24.942 |
| 16 changing faders | 21.240 | 13.438 |
| 16 routed tracks | 37.117 | 26.581 |

A second pass compared 120 variable-length blocks per scenario. The emitted PCM, selected stems and meters matched byte for byte across the fixtures. Physical hardware performance and sustained underrun reduction remain unverified.

## Phase 23 sample memory

Run tests/stream-memory.sh on Linux. For a synthetic 48 MiB stereo PCM file the resident reader allocated 50,331,648 bytes and the four-page reader allocated 262,160 bytes, a 99.48% reduction in sample buffers. Peak RSS in separate host runs was 50,688 KiB and 1,664 KiB respectively. These measurements apply to the isolated test. Android application memory includes additional allocations and system caches.

Native tests compared live and offline output to resident audio for mono and stereo, forward and reverse loops, fades and rate conversion. Local Gradle tests, Android builds, release packaging and bundle validation passed.

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52870272403) passed both emulator runs and the automated build checks. Physical device validation remains open.

## Phase 24 instrument and effect controls

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52875133878) passed both emulator runs. UI checks cycle Flux Mini presets, restore Copper lead using the picker and toggle both instrument and stereo delay details. Local builds and bundle validation passed. Lint reported 11 warnings and zero errors. Physical device testing remains open.

## Phase 25 faster creation

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52879897824) passed both emulator runs. UI checks insert and undo a major chord, append a trap beat after Quick beat, undo both changes and record from Create. Local engine tests, builds and bundle validation passed. Lint reported 11 warnings and zero errors. Physical device testing remains open.

## Phase 26 studio layout

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52885023574) passed both emulator runs. The tests open the rack and timeline from Home, change and reset the metronome level, check pan accessibility and cycle waveform magnification. Phone and tablet screenshots were reviewed. Local builds and bundle validation passed. Lint reported zero errors and 11 warnings. Physical device testing remains open.

## Phase 27 recording and vocals

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52898732526) passed both emulator runs. The UI test opened settings, recorded a new track, saved a take, applied Clear lead, checked two inserts, undid the edit and reopened the project. Local engine tests (62), builds and bundle validation passed. Lint reported zero errors and 11 warnings. Emulator input was nearly silent. Physical stereo input, monitoring, audible results and latency remain unverified.

## Phase 28 sound browser

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52903012440) passed both emulator runs. UI tests filtered by genre, previewed and starred a sound, checked recent history and loaded a recorded WAV into Volt. Local engine tests (64), builds and bundle validation passed. Lint reported zero errors and 11 warnings. Batch WAV validation was tested in the engine. Physical Android file pickers and preview latency remain unverified.

## Phase 29 beat performance

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52907004412) passed both emulator runs. UI tests appended and undid a variation, edited swing and hat repeats, switched to Dust, activated touch velocity and saved multiple notes from a held pad at 1/64. Local engine tests (66), builds and bundle validation passed. Lint reported zero errors and 11 warnings. Physical touch latency remains unverified.

## Phase 30 Piano Roll

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52911290908) passed both emulator runs. UI checks covered inserting a progression, chord and viewport selection, applying a velocity ramp and undoing both edits. Local engine tests (69), builds and bundle validation passed. Lint reported zero errors and 11 warnings. Physical touchscreen precision remains unverified.

## Phase 31 Playlist

[Android verification](https://github.com/treezysosa/Pocket-Daw/actions/runs/52935737767) passed both emulator runs. UI checks selected four clips on two tracks, duplicated them to eight and undid the group edit. Local engine tests (71), builds and bundle validation passed. Lint reported zero errors and 11 warnings. Physical touchscreen precision remains unverified.

## Phase 32 mixer verification

Run `bash tests/compare-mixer.sh bfa6fc4` to reproduce the byte comparison. Master audio, stems and peaks matched Phase 31 for 3, 16 and 64 tracks, including changing levels and sidechain routing. Host timings are informational. The Android workflow exercises Solo only and Clear solos.

## Phase 33 vocal pitch checks

A 432 Hz stereo signal produced a pitch reading with an empty monitoring queue and unchanged input. The detector cleared on silence. A separate mono test checked correction toward 440 Hz. JVM tests cover signed cents, scale ties, octave boundaries and invalid readings.

## Phase 34 sample checks

Verified uneven divisions, stereo quiet cuts, stable silent boundaries, tightly spaced cuts, exact beat lengths and the final PCM size limit. Android automation switches between two and four slices before cropping and saving a copy.

## Phase 35 kit checks

The WAV import test now saves and reopens a named kit with duplicate sample variations. It checks note mapping, preset collisions and pad limits. Android automation opens the editor and taps the first pad before loading the kit.

## Phase 36 keyboard checks

Unit tests cover scale ties, bounds, chord degrees, octave overlap and arpeggio order. Android automation records a triad, switches on root snapping and selects a two-octave outside-in arpeggio.

## Phase 37 sound pack checks

The round-trip test selects two of three WAVs in reverse order and verifies both hashes after import. Empty, duplicate and missing selections fail before writing archive data. Android automation exercises loop, previous and next, stopping previews, selecting a WAV and clearing the selection.

## Phase 38 automation checks

Tests cover interpolation during playback of Touch passes, return to baseline, timing and value bounds, point collisions and transformations on unevenly spaced points. Android automation selects Smooth recording before a Touch pass and checks undo and redo.

## Phase 39 loudness checks

Tests cover matched gain at 44.1 and 48 kHz, competing loudness and peak constraints, true-peak filter tails and silence. The Android suite renders a 16-bit calibration WAV through the export graph and remeasures the file. UI automation changes the loudness goal during playback.

## Phase 40 navigation checks

JVM tests cover pinning, swapping, restoring saved order and recovering from unknown or duplicate entries. Android automation pins Keyboard, opens it, restores the defaults and checks that Advanced mode persists on restart.

## Phase 41 recovery checks

Tests simulate a truncated backup, missing index, altered media of the same length, rejected replacement and incomplete portable archive. The emulator workflow runs Verify media after recording and the package audit checks WAV contents, permissions and release version.

## Phase 42 playback evidence

The Phase 41 comparison produced identical PCM, stems and peak values for 3, 16 and 64 tracks. On this host, median time per 128-frame stereo placement block changed from 17.42 to 10.34 µs for 16 tracks and from 61.95 to 31.85 µs for 64 tracks. These are single-run synthetic measurements. The buffer tests cover the two-burst floor, isolated spikes, sustained load, underruns and device capacity.
