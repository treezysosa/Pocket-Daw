# Validation limits

- Development builds target ARM64 and x86_64. Android 10 is the minimum. No physical device, USB interface or MIDI controller has been certified.
- This machine lacks /dev/kvm. Device tests must run separately. Host tests cannot establish Android audio routing, interruption behavior or latency.
- The timing calculator uses 48 kHz when stopped and the stream rate during playback. Stop before changing tempo. Disconnect recovery and latency measurement remain pending.
- Production signing, compatibility checks and distribution remain pending. No VST3, FLP, IAA or Audiobus support.
- Mixer includes a separate Channels view alongside metronome and rack controls. Recording has its own loop range. Playback ranges are session settings. Changing projects clears them. Perform, recording and export use their own timing. Advanced mode exposes stream diagnostics.
- Layout checks used Android 15 emulator window sizes. Physical fold hinges, audio latency and interruption handling on real devices are unverified. Short landscape windows require vertical scrolling.
- Phase 4 stores the settings the app currently edits. Phase 5 adds timeline playback for supported WAV files.
- Limits are 64 media files and 128 MiB total per project, 1,000 projects and a 4 MiB metadata index. Import rejects files outside the supported schema. Local backups retain one previous index, so very recent changes can be lost on a crash.
- App-private storage is removed by uninstalling. Export first. Android document providers control external writes. Choose a fresh export location because provider writes may be interrupted.

## Playlist limits

- Editing requires stopping playback. Use Playback to apply the insertion cursor before starting. Loop playback reads automation but disables writing. Ranged playback loads clip audio into memory and can require more RAM. No effect pre-roll or crossfade is applied at loop boundaries. Tails may carry over and discontinuous edits may click. Playback continues after the last clip until stopped.
- Current limits are 64 tracks, 2048 clips, 512 markers and 16 million sixteenth notes per arrangement. The metadata and media limits above still apply. The engine preloads referenced audio before playback. Large arrangements and many overlapping clips need performance testing on physical phones.
- The audio reader accepts standard little-endian PCM WAV, 16-bit, mono or stereo at 8–192 kHz. Other attachments remain portable but cannot play on the timeline. Sample-rate conversion uses linear interpolation. Changing project tempo moves grid boundaries without stretching the source audio.
- Step patterns use one pitch until converted in the Piano Roll. Playlist crossfades between overlapping clips and live audio stretching remain pending. Independent stretching is available as an offline sample edit.

## Piano Roll limits

- The grid uses 960 ticks per quarter note. Step-to-note conversion accepts clips up to 32,768 sixteenth notes. The editor supports 32,768 notes per clip and the playback snapshot supports 65,536 audible note events, subject to device performance and project storage limits. Dense chords can clip at high levels. Lower track gain if needed.
- MIDI import accepts metrical type 0 and 1 files up to 32 MiB of track data. Imported tracks merge into one clip, retaining note channels. Tempo maps, bank LSB, sustain, arbitrary CC curves, SysEx, text, SMPTE and type 2 are not imported. Export covers the current clip. Back up the source MIDI for full fidelity.
- Pitch bend assumes ±2 semitones. Modulation (CC1), channel pressure and bend are note-on snapshots. They do not capture continuous gestures. MIDI channels share controller state, so overlapping notes with different expression on one channel can sound different in other software. The preview uses pitch and velocity. Audition the full arrangement for modulation and pressure.
- Scale and view settings are editor preferences for the current session. Scale lock leaves existing and imported notes unchanged. A split sustained note retriggers at the split. Editing a trimmed clip converts only the visible section.

## Channel Rack limits

- Eight fixed synthesized channels share four level and pan buses. The combined rack has a mixer strip. The four internal buses do not have individual inserts.
- Projects hold 16 rack patterns and a 32-entry chain. The rack starts at bar one. The loop toggle affects the rack only. Live changes apply on an audio buffer boundary and can change a sounding hit.
- Timing is constrained to the pattern so all ratchets fit. Conversion captures one pass with probability, mute, solo, level and pan applied. It supports up to 65,536 hits subject to playlist, project metadata and playback limits. Dense lanes split across clips after 8192 notes. MIDI export preserves notes but does not embed the native rack sounds.
- ARM64 phones, hardware latency, touch response and sustained playback under heavy load remain unverified.

## Instrument limits

- Meridian synthesizes approximations in 16 program families. Channel 10 maps to a limited percussion set. CC0 banks 0–3 vary gain. Full GM conformance and SoundFont playback are unverified or unavailable.
- Previews play one note at a time for up to 1.5 seconds. The arrangement supports polyphony. The editor captures steps, with live multitouch performance, pad banks, note repeat and per-pad mixer routing still pending. A choke or stolen voice can shorten a release.
- Each track has one patch with up to 128 zones. Projects allow 64 named presets. Assigning a patch to a legacy step pattern longer than 8192 steps requires splitting it first. Playback has a 65,536 event budget including layers.
- WAVs load into memory. Analysis estimates pitch from the opening 125 ms and tempo from median transient spacing. Silence, chords and irregular attacks can mislead these estimates. Beat slicing starts at file zero. Mosaic pitch changes use resampling. Use the sample editor for an independent offline stretch or tempo match. Dragging slices to the timeline remains pending.
- The 19 starter settings and original synthesis models are separate from the planned Phase 9 sound library. Physical device latency, instrument timbre and high-polyphony performance need listening and stress tests.

## Factory library limits

- The 22 genre collections use synthesis profiles and percussion mappings. Placement has not been assessed by ear. Distinct PCM hashes identify exact duplicates only. Some related patches may sound similar. Guitar, orchestral and keyboard sounds are synthetic approximations.
- Search covers sound names, categories and genre tags. BPM, key and loop metadata, custom folder management, downloadable packs and drag-and-drop remain pending. WAV packs are project-scoped. Import uses the existing project capacity and accepts WAV-only ZIP archives.
- Drum previews play the original one-shot at reduced level. Atlas playback applies the track envelope, tuning and gain. A short note may truncate a long sample. A preview uses one note at a time.

## Phase 10 effects

- Processing is shared across Playlist tracks. Phase 11 adds a separate channel mixer with inserts, source keys and declared latency alignment. Channel Rack playback remains dry and serves as the sidechain source. Stop before changing slot order. Stopping transport cuts tails.
- These are compact DSP implementations. Graphic EQ has two adjustable shelves and fixed mids. Reverbs use synthetic reflection networks. The limiter controls sample peaks without lookahead or true-peak detection. Tempo delay caps at 990 ms. Tape stop repeats each beat.
- Pitch correction uses filtered zero crossings and overlapping delay windows for a single sustained tone around 65–1050 Hz. Chords, noise, consonants and unstable pitch can cause tracking errors. Pitch effects introduce latency and may color the sound. The recording monitor adds scale selection. Formant preservation remains unavailable.
- No physical Android device, sustained eight-effect stress test or critical listening review has been completed. Start with low playback volume, especially for resonant, nonlinear or feedback processors.

## Phase 11 mixer

- Routing is feed-forward with four groups and two parallel returns. The combined Channel Rack has a master-bound strip. Its four internal buses retain level and pan. The metronome bypasses the master. The recording panel handles input setup for one armed track.
- Latency compensation accepts declared values from 0 to 4096 frames per source. Hardware latency measurement, variable pitch window compensation and automatic plugin reporting remain unverified. No external plugins are hosted.
- Dry WAV export and freeze use the existing 64 MiB limit, approximately 5 minutes 49 seconds at 48 kHz stereo PCM16. Freezes also need space within the project media budget. Samples are clipped to PCM full scale. Wet stems and batch export remain Phase 18 work.
- Playback prepares muted and non-soloed sources for live switching and sidechains. They must have valid media and count toward voice and memory limits. Physical phone performance, touch ergonomics and high-load dropout behavior remain unverified.

## Phase 12 recording

- Recording targets one mono or stereo input and one Playlist track per session. Multitrack overdubs are supported in successive sessions. No simultaneous independent multichannel capture, Bluetooth monitoring or background recording. USB discovery and routing depend on the Android audio driver. Physical devices and interfaces have not been validated.
- Takes are limited to 128 MiB of total project media and 64 project files. An empty project holds about 23 min 18 s mono or 11 min 39 s stereo. Keep free disk space for temporary and project copies. Recovery requires intact local take data and format metadata.
- Input timing is anchored to the output frame counter with manual compensation from 0 to 500 ms. Physical round-trip latency and long-term clock drift are unmeasured. Loop boundaries use bar positions. Sustained synth voices and effect tails can differ across passes.
- The correction monitor is intended for a single sustained voice. Harmonic layering, detailed formant control and automatic latency calibration remain pending. Speaker monitoring is disabled. Android policy, route changes and device limitations may silence capture or disable monitoring. A USB output may still feed speakers. Verify hardware routing before enabling monitoring.

## Phase 13 sample editor

- The editor holds working audio in memory and accepts up to 8 MiB of decoded PCM per source and per result. At 48 kHz this is about 44 seconds stereo or 87 seconds mono. The project-wide 128 MiB limit still applies. Preview depends on Android playback support for the sample rate.
- Editing is copy-based. The original remains in project media. The undo stack holds up to 12 earlier audio versions within a 16 MiB history budget. Unsaved selections, marker lists and undo history are session-local. Applying an audio edit clears the current markers. Save copy stores rendered audio, not a future-editable warp map.
- Up to 63 internal cuts or warp markers. Each warp segment must be 25–400% of the original duration. Pitch range is ±12 semitones. Signal edges, dense transients, large transformations and short segments may exhibit artifacts. Automatic BPM, root and attack positions are estimates. Tempo matching is a one-time render.
- Normalization uses the selection sample peak. Processing may clip. Resample uses linear interpolation. The editor currently lacks automatic crossfades between adjacent Playlist clips. Physical ARM64 performance and critical listening remain unverified.

## Phase 14 performance

- Physical multitouch, device latency, USB and BLE MIDI, virtual routing and unplug behavior need hardware validation. Android must publish a MIDI 1.0 port. One port and direction at a time. There is no in-app Bluetooth pairing or network MIDI. Output sends note events only.
- Clock follows incoming pulses for performance gestures only. Transport controls note takes. Gesture timing depends on main-thread scheduling. Pitch and modulation are live across voices. Takes store their values at note onset only. Learn targets velocity and Shift maps in octaves. Full controller remapping and suggested genre progressions remain open.
- The live pool has 32 voices, subject to patch limits. Monitoring feeds the master directly. Replaying the take uses a new default mixer channel. Stop audio before changing sounds. Custom zones only respond within their mapped ranges. Takes are capped at 8,192 events and existing project limits apply.

## Phase 15 automation

- Projects use schema 9. Older files load with empty lanes. Earlier builds cannot open schema 9. Limits are 256 lanes per arrangement, 4,096 points per lane and the existing 4 MiB metadata budget. Lanes follow track moves. They use absolute song ticks, so moving a clip does not move its automation.
- One fader records at a time in Automation. Live positions refresh roughly every 40 ms. Native values update at audio block boundaries and use parameter smoothing. This is unsuitable for sample-accurate control pulses. The curve labeled Exponential is a power curve. Snap applies to manual editing.
- Instrument targets depend on the selected patch. Effect automation follows slot numbers when inserts change. A lane overrides an older amount ramp starting at its first point. Remove the lane to restore that ramp.
- Tempo is drawn while stopped, with integer BPM and up to 128 subdivisions per segment. It does not time-stretch audio or dynamically retune effect delay times. Existing clip MIDI exports use base BPM. Changing tempo automation invalidates frozen renders.
- External CC uses one explicitly chosen Android output and channel while Automation is open. It excludes bank select CC 0 and channel mode CC 120–127. Controller response, dense projects, physical microphone alignment and timing jitter require device tests.

## Phase 16 plugins

- Scanning covers two bundled SDK modules. The original eight instruments and forty effects remain in their existing editors. Additional compiled modules require an app rebuild. Instance state is independent, but a native fault can affect the app.
- Presets require the exact module version. Earlier app versions cannot read schema 10. The shared WAV cache is eligible for cleanup on later shares after 24 hours or earlier if Android reclaims space.
- No VST3, AAP, IAA, Audiobus or live app-to-app audio streaming. Android MIDI ports and WAV sharing depend on available receiving apps. Physical ARM64 latency and external app interoperability need device checks.

## Phase 17 analysis and mastering

- Stereo estimates use BS.1770 weighting and gating with a 0.01 LU histogram. LRA uses one-second hops. The true-peak estimator uses fourfold windowed-sinc interpolation. It has 16 samples of reconstruction delay and does not flush the final tail on stop. This build has no formal ITU or EBU certification. For the abrupt 12 kHz test, the estimate differed from FFmpeg by about 0.5 dB. Allow headroom and cross-check critical masters.
- The analyzer runs while the mastering workspace is open. An overflow drops analysis blocks to preserve audio output. Restart the measurement after any drops. UI refresh and sustained high-rate playback need low-end and ARM64 device tests.
- The tuner tracks the strongest peak around 40–1,600 Hz. Harmonics, chords, noise or stereo cancellation can mislead it. Use a single channel and longer FFT for difficult signals.
- Reference playback loops a preloaded WAV with linear resampling and no automatic loudness matching. It bypasses master processing. The PCM16 monitor omits dithering, sample-rate conversion and file encoding. Mastering presets provide starting values only.

## Phase 18 delivery

- Stereo 44.1 or 48 kHz. WAV has a 4 GiB RIFF ceiling. Android AAC, FLAC and 48 kHz Ogg Opus depend on installed encoders and use intermediate PCM16 with the same RIFF ceiling. Codec padding can shift loops. Use WAV for alignment. Export reads the arrangement and does not include live input or reference monitoring.
- Renders need temporary storage and pre-roll from the song start. Cancellation is cooperative. Project packaging and MIDI writing may finish before cancellation takes effect. The document picker may leave an empty or partial destination after cancellation or provider failure. Use a fresh filename.
- One file per invitation, up to 2 GiB. The sender uses the first active private IPv4 interface. VPNs, isolated clients or multicast restrictions can interfere. Camera preview resolution varies. Manual pairing remains available. Anyone with the invitation can request the file before it expires. A failed connection requires a new invitation.
- [Image-Line’s FLP documentation](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/fformats_save_flp.htm) describes native project contents and sample packaging, without an interoperable writer specification. No FLP writer has been verified. Desktop ZIP contains standard files and requires manual import. Plugin state and routing are not recreated in desktop DAWs.

## Phase 19 personalization

- Schema 11 includes song text. Back up with the older version before upgrading. The title and artist each accept 120 UTF-16 units. Each of three pages accepts 20,000 units. The combined library metadata limit remains 4 MiB. The timestamp button appends a text cue at whole-second precision. It does not create a Playlist marker.
- The guide is optional and available from Home on first and subsequent launches. It is a written walkthrough. Templates provide starting patterns or track configurations and do not include complete songs.
- Theme accent checks cover the base and panel surfaces. Custom editor canvases, extreme font settings, narrow landscape layouts, system bar visibility and assistive technology require further testing. Compact mode reduces touch target dimensions. Choose Default or Large for larger controls.

## Phase 20 release candidate

- Internal testing only. The directly supplied test APK uses the development signature used for the direct Phase 19 build. GitHub jobs may use different test keys. Production artifacts require publisher signing and a distribution review. No store upload or public release was performed.
- Android Lint reported no errors locally. The 11 warnings cover five dependency updates, five Kotlin extension suggestions and the local transfer certificate validator. Backup is disabled with explicit Android 12+ extraction exclusions. LAN trust is restricted to the fingerprint in the private invitation. Treat that invitation as a secret.
- Passing host sanitizers and verifying 16 KB alignment cannot establish device stability or a latency guarantee. See HARDWARE.md for outstanding acceptance tests. The release build targets API 35. Recheck the distribution channel's current target SDK rules before publication.

## Phase 21 navigation

- The Home graphic summarizes up to five nonempty Playlist tracks and two combined rows from the first chained drum pattern. It is not an audio waveform. Open Arrange for precise clip editing.
- Quick WAV import accepts mono or stereo PCM16. MIDI import uses the existing note reader and combines notes into one lane. Imports start at zero. Use the Playlist or Piano Roll for cursor-based placement. New instrument lanes remain until removed or undone even if you leave preset selection.
- Performance, waveform and microphone recording retain dedicated full-screen controls. Return to Studio for the five tabs. On narrow layouts use Record in navigation and Settings for mode selection.

## Phase 22 audio performance

- Buffer resizing and underrun counts depend on the connected Android output. If either is unavailable the app keeps the current size. No fixed round-trip latency, CPU percentage or battery improvement has been established.
- Playback preferences apply to the transport and performance keyboard. Recording retains its dedicated output path. The callback timing value includes scheduling delays and averages about a quarter second. Its over-budget counter resets when a stream starts.
- The mixer comparison measures only the C++ sum and finish operations. Dense instruments, effects, recording and UI work can dominate the full session. Smoothing state approaching zero below 1e-30 is cleared at block boundaries. This deliberately changes extremely small residuals on long fades.

## Phase 23 sample memory

The project media limit is 128 MiB and the sample editor limit remains 8 MiB. Short clips, recording backing tracks and some shared or offset sources still use resident audio. Slow storage can exhaust read-ahead. The callback emits silence for missed samples and resumes at the current position. Check late pages in Playback settings. Device memory pressure, battery impact and sustained performance on slow storage still need physical testing.

## Phase 24

Preset matching uses patch values. Identical patches display the first matching name. The preset picker searches one instrument at a time. Use Sounds for the full library.

## Phase 25

Beat starters use 16 steps regardless of meter. They retain mixer mute and solo settings. Appending requires a free pattern and chain entry. Chord insertion skips existing pitches on the same channel and voice at the same tick, including muted notes. A chord is unavailable if incomplete under scale lock, MIDI range or project limits.

## Phase 26

Waveform magnification caps the drawing at the view bounds. Return to 1× to judge relative peak heights. The overview is a summary of up to five populated tracks. Mixer and dashboard layout depend on available width. Large text and foldable hinge positions still need physical device testing.

## Phase 27

Meters run during capture and show sample peaks. Full-scale warnings cover the whole session including count-in. Input compensation is manual. Hardware monitoring latency, USB routing and acoustic results need device tests. Vocal presets need two free slots, affect all clips on the track and are separate from headphone monitoring. New vocal tracks require a free track slot.

## Phase 28

Preview cache lifetime is one browser session and changes to project assets clear it. Only PCM16 WAV media is supported by the kit importer. Duplicate content retains the original project asset name and folder. Export WAVs creates a flat ZIP. Use portable project export for pad mappings.

## Phase 29

Performance rolls follow the transport clock from the UI polling loop. Heavy load can affect live repeat timing. Pad swing is applied when saving quantized takes. Touch velocity uses position within the pad. Change kits with audio stopped. Variations need free pattern and chain slots.

## Phase 30

The latest custom interval set is stored locally. Scale choices are editor settings. Progressions require at least five distinct scale tones and every requested degree. They preserve matching pitch and start pairs, including muted notes. Test gesture precision on physical touchscreens.

## Phase 31

Playlist waveform previews use 512 source peak bins at the project BPM. They omit tempo automation, fades, gain and processing. Missing files have no waveform. Group duplication copies clips as independent events, outside the original recording take groups. It leaves markers and automation in place. Physical touch precision needs device testing.

## Phase 32

Offscreen strips do not retain a visible peak history. Recheck peaks during playback after scrolling. The sidechain copy optimization applies only when no insert processors are prepared, including on buses. Physical device CPU and underrun changes remain unmeasured.

## Phase 33 vocal guide

The readout estimates a single input pitch. Noise, strong overtones, backing tracks leaking into the mic and overlapping voices can produce incorrect notes. The target shows the scale reference, not a measurement of corrected output. Presets adjust existing monitor parameters and do not add formant preservation. Physical headset and USB latency still require device testing.

## Phase 34 samples

Beat fitting uses the project BPM without following tempo automation. The 8 MiB PCM limit and 25–400% stretch range still apply. Projects hold 64 unique WAVs including source assets. A 64-slice set may need a new project or fewer divisions. Quiet cuts minimize nearby sample levels without guaranteeing a zero crossing.

## Phase 35 kit editor

The editor previews one rendered hit at a time. Use Perform for simultaneous hits, choke groups and recording. Kit edits change the samples mapped to MIDI keys. Existing notes are not transposed when pads move. Presets are stored within the project.

## Phase 36 performance

Live arpeggios use the existing performance clock and can jitter under load. Range and order changes apply to new presses. Keyboard controls are session settings. Recorded notes persist in the project. Physical controller timing remains unverified.

## Phase 37 sound packs

Loop repeats the short browser preview at its rendered rate. It does not tempo-match the full file. Packs contain WAV audio with numbered filenames in selection order. They omit pad settings and instrument presets. Staging an export requires temporary storage for the ZIP. Preview latency varies by device.

## Phase 38 automation

Recording interpolation affects saved playback between sampled fader positions. Live input follows the fader. Tempo remains draw-only. Ramp and Flatten change selected points only, so skipped points can still affect the result. Physical touch response under heavy project load remains unmeasured.

## Phase 39 loudness matching

Mastering estimates use the analyzed playback, which may differ from export range, sample rate or tail. The ceiling applies to the estimated 4× true peak before encoding. Quantization, resampling and lossy codecs can alter peaks. Gating and gain limits can change achieved LUFS. Check final files with an independent meter for delivery requirements. No external conformance certification is claimed.

## Phase 40 Home and playback

Shortcuts and interface mode stay on the device and are not included in portable projects. Advanced diagnostics still request frequent frame updates. Physical-device frame time, battery and CPU changes have not been measured.

## Phase 41 release audit

Media verification reads each attachment in the background and may add time when opening projects. Staged imports require enough space for all incoming media. Interrupted writes can leave temporary files or unreferenced media. A metadata backup cannot reconstruct lost audio. External document providers control final writes. This internal build has no production signature or physical device certification.

## Phase 42 performance

Adaptive mode needs a working output buffer API and underrun counter. It cannot guarantee a particular latency or remove CPU overload. Host benchmark results apply to synthetic mixer workloads. Device touch latency, thermal throttling and power use remain unmeasured.

## Phase 44
Projects containing clips above 8,192 notes or more than 64 MiB of media may not open in earlier builds. Export a portable backup before upgrading. Large WAV files can use significant RAM for range playback, recording and export. The sample editor still has an 8 MiB working limit and sound pack ZIPs retain their 64 MiB limit.

## Phase 45
Track adjustments and ruler positioning require stopped playback. Double-tap uses Android gesture timing. Waveform editing retains its 8 MiB limit. Pocket DAW uses its own editors, file formats and navigation. Full behavioral parity with FL Studio Mobile has not been verified.
