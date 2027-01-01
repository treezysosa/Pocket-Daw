# Acceptance checklist

- [x] 1. Foundation. Reproduce APK, run timing tests and verify JNI packaging.
- [ ] 2. Oboe transport. Compare live and offline float stereo renders, measure xruns, focus loss, 44.1/48 kHz and supported buffers.
- [x] 3. Transport and navigation. Exercise both modes in portrait, landscape, tablet and foldable layouts.
- [x] 4. Versioned .psdaw files. Round-trip assets, recover interrupted atomic saves and relink missing media.
- [x] 5. Playlist. Arrange, resize, split and undo audio and pattern clips against a snapped timeline with markers.
- [x] 6. Piano roll. Verify all pitches, scale lock, expressive controls and type 0/1 MIDI round trips.
- [x] 7. Channel rack. Check variable lengths, swing, ratchets, probability and note conversion.
- [x] 8. Instruments. Audition subtractive, multisample, GM, acid, saw ensemble, slicer, triple oscillator and drum engines. Check note release and preset recall.
- [x] 9. Library. Audit provenance and uniqueness of 1200 sounds. Test offline search, preview and safe ZIP handling.
- [x] 10. Effects. Validate all 40 processors with audio fixtures, bypass, smoothing, automation and state recall.
- [x] 11. Mixer. Test eight inserts, sends, buses, sidechains, delay alignment, freeze and cycle rejection.
- [ ] 12. Recording. Verify audible hardware input, USB routing, headphone monitoring and physical round-trip timing.
  - [x] Validate dry PCM, monitor correction, punch, repeated passes, take selection and file recovery with test signals.
  - [x] Record, save, reopen and start playback in an Android 15 emulator.
- [x] 13. Sample editor. Verify nondestructive edits, slicing, independent pitch and time, warp and transient accuracy.
- [ ] 14. Performance. Test chords, multitouch, pads, USB/BLE MIDI, mapping and disconnect cleanup.
  - [x] Native overlap, release and overflow. Chord voicings, MIDI stream decoding, saved clip and MIDI export round trip.
  - [x] Android 15 emulator live signal, keyboard triad and pad recording, Playlist playback start.
  - [ ] Physical multitouch, USB and BLE ports, mapping recall, clock jitter, sustained disconnect and external note cleanup.
- [ ] 15. Automation. Compare rendered curves across read, write, touch and latch modes.
  - [x] Native interpolation and mixer output, lane migration and reorder, ride modes, timed events and count-in.
  - [x] Android 15 live gain override and return, mapped bounce and punch calculations, drawing, Touch capture, undo, redo and normal stop.
  - [ ] Physical MIDI output, microphone punch alignment and dense-project performance.
- [ ] 16. Plugins. Document SDK, validate modules and isolation, investigate Android hosting and inter-app routes.
  - [x] Compiled module validation, independent state, DSP fixtures, preset rejection, project recall and platform investigation.
  - [x] Android 15 registry, playback, FileProvider containment, scan, preview, bypass and removal.
  - [ ] Verify external receiving apps and sustained performance on physical ARM64 hardware.
- [ ] 17. Mastering. Check FFT, scope, tuning, stereo, BS.1770 loudness and true peak against references.
  - [x] Signal fixtures, loudness and peak reference checks, FFT and tuner accuracy, stereo tests, ten preset chains, monitor and overflow handling.
  - [x] Android 15 master capture, live signal checks, analysis views, Pop chain, bypass and mono controls.
  - [ ] Formal meter conformance vectors and sustained physical ARM64 performance.
- [ ] 18. Delivery. Reimport encoded mixes, stems, MIDI and desktop bundles. Verify paired LAN transfer, integrity and cancellation.
  - [x] Check WAV PCM and float layouts, offline mixer levels, range boundaries, MP3 signal and multitrack MIDI.
  - [x] Check emulator audio extraction, desktop ZIP alignment, cancellation, TLS loopback and wrong-token rejection.
  - [ ] Verify LAN discovery, QR pairing and interruption on two physical devices and import into desktop DAWs.
- [ ] 19. Personalization. Check 12 themes, accessible sizing, project-linked lyrics, tutorial and editable templates.
  - [x] Round-trip notebooks and ten editable session templates through local storage and verify portable notebook import.
  - [x] Verify all twelve palette accent ratios and exercise guide navigation, template creation, playback, theme and lyric recall on Android 15.
  - [ ] Audit all custom editor surfaces, system font extremes and assistive navigation on physical devices.
- [ ] 20. Release. Run full creation-to-transfer workflow on diverse hardware, audit licenses, prepare manual, signed APK and AAB.
  - [x] Compile the release APK, bundle, debug APK and instrumentation suite. Validate the test APK certificate separately from production credentials.
  - [x] Verify native binary alignment, APK packaging, bundle validation and ARM64 split generation.
  - [x] Run the native suite and nine sanitizer fixtures, including the reduced-track sidechain regression.
  - [x] Run Android 10 release smoke checks, 20 Android 15 instrumentation tests and the Android 15 release UI walkthrough.
  - [x] Provide user, build, signing and hardware instructions, runtime dependency inventory and test packages.
  - [ ] Verify ARM64 hardware, two-device transfers, external accessories, sustained performance and outstanding workflows above.
  - [ ] Confirm publisher keys and store requirements, review distribution notices, sign production binaries and verify a signed upgrade.

## Phase 21 studio navigation

- [x] Expose Home, Create, Arrange, Mix and Record with shared tablet and phone destinations.
- [x] Add project shortcuts, session preview, recent sessions and global tempo and arrangement controls.
- [x] Add instrument, piano, rack, recording, WAV, MIDI, effects and automation shortcuts.
- [x] Check MIDI duration rounding, WAV attachment, malformed WAV rejection, track limits and preservation of existing lanes.
- [ ] Test large fonts and device-specific document pickers on physical devices.

## Phase 22 audio performance

- [x] Compare fixed-fixture master PCM, solo stems and peak values with Phase 21 on Linux.
- [x] Exercise the responsive and stable policies with unavailable counters, repeated readings, counter reset and capacity limits.
- [x] Expose measured callback timing, active buffer size, burst and driver underruns.
- [ ] Measure touch-to-audio latency, actual dropout reduction, CPU load and battery life on physical ARM64 devices.

## Phase 23 sample memory

- [x] Automatic WAV streaming for eligible arrangement playback, bounce and mix export
- [x] Playback diagnostics for streaming clips, late pages and sample memory
- [x] Chunked waveform analysis with a bounded cache keyed by content
- [ ] Measure memory pressure and dropouts on physical low-memory Android devices

## Phase 24

- [x] Search and cycle instrument presets within the selected instrument
- [x] Expand instrument and effect parameters in place
- [x] Show active effect ramps in the collapsed editor

## Phase 25

- [x] Quick beat and five styles with undo
- [x] Chord insertion from one note or the cursor with scale lock
- [x] Collapsible Piano Roll tools, starter guidance and recorder shortcut

## Phase 26

- [x] Home creation and recording shortcuts with responsive layout
- [x] Resettable mixer faders with units, selection tint and wide mixer layout
- [x] Alternating bars, high-contrast selection and marked playhead
- [x] Waveform display magnification, selection times and edge markers

## Phase 27

- [x] Record to a fresh track without separate arming
- [x] Countdown, per-channel recording meters and peak hold
- [x] Recent take groups first and loop take cycling
- [x] Four playback presets and manual compensation in 1 ms steps

## Phase 28

- [x] Multi-term genre, name and category search
- [x] Tap-to-preview with a 2 MiB PCM cache, favorites and recent loads
- [x] Project WAV folders, multi-file import and ordered Volt kit builder

## Phase 29

- [x] Append variations and edit closed-hat rolls
- [x] Pattern swing presets and separate quantized pad swing
- [x] Direct pad navigation, labels, position-sensitive velocity and kit cycling
- [x] Hold-to-repeat controls through 1/64 and MIDI note capture

## Phase 30

- [x] Group move and resize, chord, pitch and viewport selection
- [x] Degree-based progressions with adjustable chord length
- [x] Velocity ramps and humanization that preserves simultaneous attacks
- [x] Remember custom scale intervals on this device

## Phase 31

- [x] Multi-clip selection, repeat, mute, move and delete
- [x] Selected right-edge resize with snap
- [x] Colored section labels, marker jumps and cursor-focused zoom
- [x] WAV peak previews with offsets, reverse and looping

## Phase 32

- [x] Exclusive solo and clearing all solos preserve mute, send and routing settings in the mixer model.
- [ ] Check scrolling, peak readings and CPU use on a physical device with 64 tracks.

## Phase 33

- [x] Compute target note and signed cents for the selected scale.
- [x] Track pitch with no audio queued at zero monitor gain and preserve dry PCM.
- [ ] Audition the three correction profiles with real voices on physical headphone and USB routes.

## Phase 34

- [x] Equal divisions through 64 slices, individual boundary removal and cut history.
- [x] Stereo quiet-point search and beat-based stretch length checks.
- [ ] Check slice audition responsiveness on a physical phone.

## Phase 35

- [x] Named project kits with independent sample variations, pad order, tuning, gain, pan, reverse and choke settings.
- [x] Verify kit persistence and prevent named preset replacement.
- [ ] Check pad responsiveness and choke behavior on physical hardware.

## Phase 36

- [x] Nearest scale roots and shared diatonic seventh and ninth shapes.
- [x] Ascending, descending, bounce and outside-in cycles with MIDI range checks.
- [ ] Measure live timing on physical MIDI controllers.

## Phase 37

- [x] Select project WAVs for ZIP export and verify selected contents after import.
- [x] Sort results by name, navigate previews and prepare one neighboring preview in the background.
- [ ] Measure preview latency on physical devices.

## Phase 38

- [x] Recorded interpolation and Touch return across all four curve types.
- [x] Group move limits, collision rejection and value transformations.
- [ ] Check touch latency on physical devices with large projects.

## Phase 39

- [x] Session loudness targets, peak-limited gain estimates and optional two-pass audio matching.
- [x] Check 44.1 and 48 kHz loudness, short transients and gated silence.
- [ ] Compare decoded output against an independent reference meter and test physical playback.

## Phase 40

- [x] Configurable Home shortcuts with duplicate prevention, swapping and restore defaults.
- [x] Limit transport updates to display precision and skip frame queries outside diagnostics and projects.
- [ ] Measure performance and battery changes on physical devices.

## Phase 41

- [x] Detect missing and altered project media and verify original-file relinking.
- [x] Preserve good backup history, repair missing or damaged backups and reject incomplete archives before publishing media.
- [ ] Verify physical device matrix, publisher signing and production upgrades.

## Phase 42

- [x] Opt-in adaptive buffer sizing with quiet windows, overload protection and capacity limits.
- [x] Compare stereo mixer output, stems and peak values against Phase 41.
- [ ] Measure low-end Android touch latency, temperature and underruns.

## Phase 43
- [x] Start from the Playlist cursor and loop fixed bars, clip spans, marker sections or custom ranges.
- [x] Split native playback at the exclusive end and align metronome beats to song time.
- [ ] Verify device memory use and audible seams with long multitrack sessions.

## Phase 44
- [x] Launch into the channel rack, recorder or full studio and switch from Home.
- [x] Raise project media capacity to 128 MiB and MIDI track data to 32 MiB with bounded parsing.
- [ ] Measure dense MIDI editing and large file playback on low-memory devices.

## Phase 45
- [x] Playlist startup in Both and transport below the main editors.
- [x] Track header mixer, hold for track settings, clip actions, double-tap editor and hold to insert.
- [ ] Verify physical-device touch timing and accessibility across screen sizes.
