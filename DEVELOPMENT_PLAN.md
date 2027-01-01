# Pocket Studio DAW delivery plan

Build in numerical order. At each milestone run native tests, JVM tests, an Android debug build and applicable integration tests. Record failures, hardware coverage and artifact locations before advancing. Preserve previous projects and test fixtures through migrations. Commit each verified increment.

| Phase | Work and exit evidence |
| --- | --- |
| 1 | Foundation. Reproduce APK, run timing tests and verify JNI packaging. |
| 2 | Oboe transport. Compare live and offline float stereo renders, measure xruns, focus loss, 44.1/48 kHz and supported buffers. |
| 3 | Transport and navigation. Exercise both modes in portrait, landscape, tablet and foldable layouts. |
| 4 | Versioned .psdaw files. Round-trip assets, recover interrupted atomic saves and relink missing media. |
| 5 | Playlist. Arrange, resize, split and undo audio and pattern clips against a snapped timeline with markers. |
| 6 | Piano roll. Verify all pitches, scale lock, expressive controls and type 0/1 MIDI round trips. |
| 7 | Channel rack. Check variable lengths, swing, ratchets, probability and note conversion. |
| 8 | Instruments. Audition subtractive, multisample, GM, acid, saw ensemble, slicer, triple oscillator and drum engines. Check note release and preset recall. |
| 9 | Library. Audit provenance and uniqueness of 1200 sounds. Test offline search, preview and safe ZIP handling. |
| 10 | Effects. Validate all 40 processors with audio fixtures, bypass, smoothing, automation and state recall. |
| 11 | Mixer. Test eight inserts, sends, buses, sidechains, delay alignment, freeze and cycle rejection. |
| 12 | Recording. Compare dry takes with monitored correction. Measure timing and test USB, punch and loop modes. |
| 13 | Sample editor. Verify nondestructive edits, slicing, independent pitch and time, warp and transient accuracy. |
| 14 | Performance. Test chords, multitouch, pads, USB/BLE MIDI, mapping and disconnect cleanup. |
| 15 | Automation. Compare rendered curves across read, write, touch and latch modes. |
| 16 | Plugins. Document SDK, validate modules and isolation, investigate Android hosting and inter-app routes. |
| 17 | Mastering. Check FFT, scope, tuning, stereo, BS.1770 loudness and true peak against references. |
| 18 | Delivery. Reimport encoded mixes, stems, MIDI and desktop bundles. Verify paired LAN transfer, integrity and cancellation. |
| 19 | Personalization. Check 12 themes, accessible sizing, project-linked lyrics, tutorial and editable templates. |
| 20 | Release. Run full creation-to-transfer workflow on diverse hardware, audit licenses, prepare manual, signed APK and AAB. |

## Boundaries

The app owns Android lifecycles, device access, JNI bindings and Compose. The engine module owns timing and portable DSP. Keep UI, storage, locks and allocation out of callbacks. Pass immutable state or bounded commands to the render thread. Request permissions at point of use. Keep projects local unless explicitly shared.

Require verified Android ARM64 integration before offering VST3 and verified desktop interoperability before offering FLP. Use native modules and stems plus MIDI as planned alternatives. IAA and Audiobus are Apple-specific.

## Instrument validation

Check version 5 patch and zone persistence, MIDI program snapshots, note stealing, round robin and all eight native audio paths. Exercise sample playback with generated PCM, verify preview isolation from the transport and insert a pad sequence in Playlist. Track remaining mapping, performance and time-stretch work in KNOWN_ISSUES.md. Audit the larger library separately during Phase 9.

## Library validation

Count catalog entries by family. Reject duplicate preset configurations. Compare SHA-256 digests of the decoded one-shot PCM and fixed-note native renders. Verify offline filtering, project WAV pack round trips, duplicate handling and rejection of unsafe archive paths and malformed WAV files. Test preview and loading in the installed app. Retain listening review as a separate quality check.

## Effects validation

Exercise each processor at 44.1 and 48 kHz with stereo fixtures and a key signal. Test dry bypass, nonzero processing and finite samples. Check impulse timing, key-driven compression, ramp response, note correction and octave shifting separately. Validate project recall of eight inserts and presets for all 40 types. Test live limiter bypass through Oboe and the installed Mixer editor. Defer per-track routing to Phase 11.

## Mixer validation

Use independent synthetic inputs for channel isolation, group summation, pre/post sends, pan, meters, sidechains and an eight-processor strip. Test compensation across callback boundaries with a delayed impulse. Reject routing cycles and remap detector sources after reordering. Round-trip settings. Use Android to exercise offline WAV bounce, frozen playback, group levels, live faders and UI navigation.

## Recording validation

Verify PCM boundaries across partial buffers, count-in, punch, repeated passes, manual offset, take switching and interrupted file recovery. Check the monitor changes a known pitch while leaving source PCM untouched. Exercise capture, stop, project restart and playback on the Android emulator. Keep physical microphone, USB, routing, latency and dropout checks open until measured on actual hardware.

## Sample editing validation

Test source byte preservation, selection boundaries, stereo pairing, WAV round trips and synthetic transients. Measure pitch and duration independently for melodic, vocal and drum modes at 44.1 and 48 kHz. Check a known impulse through a warp and simultaneous pitch and duration changes through JNI. Exercise the installed editor, preview, undo, slices, crop and saving a copy.

## Performance validation

Check native voice overlap, quick releases, silence after release, queue overflow, fragmented MIDI, scale voicings and take round trips. Verify live output above silence with the click off and record keyboard and pad takes on Android. On physical devices, independently release multiple fingers, measure latency and jitter, compare USB and paired BLE, recall a mapping after restart, and disconnect under sustain while watching both audio and external note state.

## Automation validation

Compare native channel output against Kotlin interpolation at matching ticks. Check mixer mute priority, live override release, effect parameters, pre-lane defaults, Touch return, Latch hold and Write replacement. Test schema 8 migration, schema 9 round trips and track reorder/deletion. Verify exact frame boundaries under a stepped tempo change, gradual ramps, count-in, repeated passes and dry bounce lengths. Exercise drawing, changing curves, recording, undo and redo in the installed app. Measure external MIDI timing and dense-lane load on hardware before release.

## Plugin validation

Check the signed registry against host metadata, validate instance independence and preset boundaries, and exercise voice and insert playback, bypass, automation and project recall. Test the chooser provider's path restrictions. Leave external native code loading disabled until an isolated Android host is validated.

## Mastering validation

Use deterministic tones and silence at 44.1, 48 and 96 kHz. Check K-weighted levels, relative gates, range, anti-phase cancellation, FFT bin, pitch interpolation and intersample overs. Compare to FFmpeg ebur128 and track differences at signal boundaries. Exercise master capture, reference switching, queue overflow, mono and PCM16 preview, preset routing, device playback and the installed screens. Reserve formal compliance and CPU or thermal claims until tested against standardized vectors and physical devices.

## Delivery validation

Compare pre-insert, post-fader and master samples. Verify that range ends exclude later notes during effect decay. Check PCM headers, MIDI round trips, encoded files with Android MediaExtractor, aligned ZIP entries and cancellation. Exercise Android Keystore pairing over loopback with both valid and incorrect tokens. On two physical devices check discovery, QR capture, manual pairing, cancellation, storage failure, network interruption and byte equality for project, MIDI, WAV and pack transfers. Import the bundle into desktop DAWs and verify tempo, alignment and track naming.

## Phase 19 verification

Check all twelve palette accents against the background and panel at 4.5:1 or above. Exercise the optional guide, theme selection, template creation, playback and section insertion. Restart the app to check preference and lyric recall. Serialize all ten template types, reopen saved projects and round-trip multilingual writing through a portable archive. For release, audit narrow screens, large Android fonts, contrast in custom canvases and TalkBack navigation on physical devices.

## Phase 20 release qualification

Build release APK, Android App Bundle and debug binaries for ARM64 and x86_64. Keep the test signature separate from owner signing. Check ELF and APK alignment for 16 KB devices, archive integrity, manifest flags, library parity and bundle splits. Repeat native tests under sanitizers. Run an Android 10 launch, template, playback and export screen check and the Android 15 full UI walkthrough on the release variant. Run instrumentation on the debug variant. Apply [physical acceptance tests](HARDWARE.md) before distribution. Open issues remain release gates until verified.

## Phase 21 navigation

Use Home, Create, Arrange, Mix and Record on the phone bar and tablet rail. Keep project, tempo, undo, settings and quick-add actions accessible. Preserve schema 11 and existing DSP. Validate new lanes, quick import, undo, project recall, rotation, transport continuity and access to all existing tools. Follow with separately measured audio optimizations in Phase 22.

## Phase 22 audio performance

Profile static, automated and routed mixers against Phase 21 using tests/compare-mixer.sh. Keep the original insert, sidechain, alignment, automation and stem paths. Verify output parity with nonuniform block lengths and regression-test tiny smoothing residuals. Keep playback tuning optional and separate from recording. Evaluate real latency and thermal behavior with physical hardware before claiming device improvements. Phase 23 covers memory management and sample streaming.

## Phase 23 sample memory

Prime four pages per live reader before starting audio. Refill on a background worker and keep file reads outside the callback. Use a single page per offline reader. Check exact output against resident playback, including looping, reverse and rate conversion. Test stalled reads, restart, truncation and export. Measure buffer storage separately from process memory. Follow with simpler instrument and effect controls in Phase 24.

## Phase 24 instrument and effect controls

Keep patch and insert data independent of view state. Test cycling, preset recall and both detail toggles alongside the existing playback and mixer scenarios.

## Phase 25 faster creation

Reuse session patterns and keyboard voicings in the rack and roll. Preserve tempo, hidden steps and existing notes. Verify bounded insertion, undo and recording navigation.

## Phase 26 studio layout

Improve dashboard actions, theme contrast, touch targets, mixer precision, timeline navigation and waveform readability. Exercise shortcuts, fader reset and visual magnification on the emulator. Preserve existing audio processing, project schema and timeline coordinates.

## Phase 27 recording and vocals

Commit new vocal destinations with successful captures. Preserve existing track selection, dry recording and recovery. Check insert limits, existing effects, one-tap capture, take selection and undo. Validate actual input levels and latency separately on hardware.

## Phase 28 sound browser

Index normalized search fields once per catalog. Reuse bounded previews. Validate selected WAVs as a batch before attachment. Map chosen assets to Volt in selection order and check genre, favorite, history and kit navigation.

## Phase 29 beat performance

Preserve source patterns during variation, retain per-step parameters in rolls and protect hidden steps. Exercise fixed and touch velocity, kit switching, recorded swing and held notes at 1/64. Measure real touch latency separately on devices.

## Phase 30 Piano Roll

Support grouped preview, move and resize with all-or-nothing bounds checks. Add progression insertion, keyboard row selection, velocity ramps, adjustable humanization and reusable custom intervals. Verify independent undo for progression and dynamics edits.

## Phase 31 Playlist

Add multi-lane selection and bounded group edits, snapped edge resizing, colored section navigation and cursor-focused zoom. Reuse compact sample analysis off the main thread. Test clip spacing, limits, waveform phase and group undo.

## Phase 32 mixer

Add exclusive solo and a global solo reset. Compose channel strips on demand. Skip raw sidechain snapshots for sessions without insert processors. Compare mix, stem and meter output against Phase 31 and test restoring a normal mix.

## Phase 33 vocal recording

Show scale-aware tuning without requiring microphone playback. Verify pitch offsets, scale boundaries, silent monitoring, unmodified PCM and headphone correction. Exercise recording with the guide enabled on the Android emulator.

## Phase 34 sample workflow

Add waveform slice audition, adjustable equal divisions, quiet stereo boundaries and cut history. Fit a selection to project beats through the existing independent pitch and duration processor. Verify ordering, sample rounding, buffer limits and Android slice selection.

## Phase 35 drum kits

Preview draft pads, rearrange and duplicate samples, edit per-pad sound and choke settings and recall named kits in Perform. Test independent duplicate settings, project round trips, preset collisions and the 16-pad limit.

## Phase 36 keyboard and harmony

Share scale seventh and ninth voicings between Perform and Piano Roll. Add optional input snapping, real-time note labels and four arpeggio orders over one to three octaves. Check scale boundaries, MIDI range, note order and Android control selection.

## Phase 37 sound browser

Add name sorting and continuous preview controls, prefetch a single neighboring sound within the existing memory budget, and export a selection of project WAVs. Verify ZIP contents, invalid selection rejection and Android navigation.

## Phase 38 automation

Choose interpolation independently for recorded passes. Add precise group nudging, collision protection and selected-value transforms. Verify Touch release, interpolation, limits, nonuniform spacing and Android pass undo and redo.

## Phase 39 mastering and export

Share session loudness targets between master analysis and two-pass audio export. Check integrated loudness at both render rates, short transients, gated silence, true-peak headroom and Android WAV readback. Preserve standard exports and stem balance.

## Phase 40 navigation and playback UI

Provide four configurable Home actions with safe defaults and device-local mode persistence. Update the transport by whole beats, step indicators by sixteenths and songwriter timestamps by seconds. Preserve continuous playhead updates in timeline editors. Test swapping, settings recovery, direct launch, reset and restart.

## Phase 41 stability and release preparation

Audit recovery, media integrity and archive import. Validate local backup repair, relinking and late archive errors. Check Android package identity, factory WAVs, permissions, ABI alignment, licenses, native safety and emulator workflows. Keep production signing and physical hardware checks open.

## Phase 42 playback performance

Adapt buffer requests to observed load and missed deadlines without changing the default route policy. Reduce redundant smoothing and send processing on tracks with fixed stereo placement. Compare PCM, stems and meters with Phase 41 using `bash tests/compare-mixer.sh 2849555`. Test physical-device latency separately.

## Phase 43 Playlist playback

Use the song tempo map for start positions and exclusive loop ends. Split callbacks at each boundary, keep recording independent and verify repeated passes with a mid-loop tempo change. Check long WAV projects and loop seams on physical devices before release.

## Phase 44 studio modes and import capacity

Keep the project and transport shared across focused workspaces. Exercise the three entry paths, rotation, mode switching and project reopen. Bound MIDI reads per track and verify large WAV import through persistent storage. Profile dense clips and memory use on physical devices.

## Phase 45 Playlist interaction
Open Both on the arrangement, keep transport below editors and expose clip and channel actions directly from the timeline. Retain focused beat and recording entry points. Exercise gestures on Android 10 and 15.
