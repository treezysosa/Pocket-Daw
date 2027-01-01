# Pocket Studio DAW

Produce. Write. Record. Mix. Anywhere.

**0.3.0-alpha25 · Internal testing**. Read the [install and signing guide](RELEASE.md), [hardware test matrix](HARDWARE.md), [feature checklist](FEATURE_CHECKLIST.md) and [known limitations](KNOWN_ISSUES.md) before upgrading.

Android 10+ development build. Sequence drums and instruments in the Channel Rack alongside Playlist synth patterns and PCM WAV clips. The Piano Roll adds polyphonic notes and MIDI file exchange. Assign one of eight instruments per Playlist track. Record dry mono or stereo takes into the Playlist. Export a mix, stems, MIDI or a portable project from Projects → Export. Rename the app through app/src/main/res/values/strings.xml.

## Choose a studio mode

A fresh launch opens the mode chooser for the current project. Rotating the device keeps the selection. From Home tap **Modes** to switch. Switching stops playback and keeps the project.

- **Make A Beat** opens the channel rack. Tap steps and press Play. Home has MIDI import, keyboard, pads, instruments and sample shortcuts.
- **Record A Song** opens recording setup. To sing over an instrumental, tap **‹ Studio → Backing WAV**, choose a file, then tap **Record**. Use headphones. Home also includes lyrics, effects, channels and export.
- **Both** opens the Playlist with all five tabs. Home retains customizable shortcuts.

Use **+** to import 16-bit mono or stereo PCM WAV or type 0/1 MIDI at the song start. Project audio can total 128 MiB across 64 files. MIDI imports can contain 32 MiB of track data and 32,768 notes in the merged clip. Use shorter excerpts in the sample editor.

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

- **Home** shows the current session and up to four recent projects. Tap a recent project to stop playback and open it. Use New project, Templates, Songwriter or Export directly. Tap the project name from any main tab for the full library, save options and project media.
- **Create** opens the Channel Rack. Perform opens the keyboard and pads. Instruments edits the first track. To edit a different track, select it under Arrange and tap Instruments. Samples opens the waveform editor.
- **Arrange** opens the Playlist and Piano Roll. **Mix** opens the mixer, effects, automation and mastering. **Record** stops the transport and opens recording setup. Select an input and track before starting a take.
- **Quick add** is the plus in the header or Add track on Home. Instrument creates a new lane before opening the preset editor. Piano roll creates a one-bar clip on a new lane. Audio WAV and MIDI file import into a new lane at the song start. Drums opens the shared rack. Effects and Automation open their editors. Stop playback for new lanes. The curved arrow undoes arrangement changes. Project library operations have separate save and backup behavior.
- **Transport** keeps playback available on the five-tab studio shell. Tap BPM to change tempo or meter while stopped, use Tap tempo, or view the beat indicator. The bell mutes the metronome. Stop rewinds playback.
- **Settings** is the gear in the header. Switch modes or choose Appearance. Small phones keep mode selection in Settings and the recording shortcut in the tab bar. Navigation moves to a side rail on wide or short windows.

The app stops audio when the activity pauses, including rotation. Mode, tempo, click level and meter survive activity recreation. The active project reopens automatically. Interface mode is separate from project data.

GitHub Actions also runs tests/screens.py on a disposable Android emulator. It changes emulator display settings, exercises the UI and captures PNGs in the studio-screens artifact.

## Projects

Tap **Projects** or the name in the header. **New project** starts with an empty 120 BPM, 4/4 session. **Save as** makes a separate copy of the current settings and media references. Choose **Open** on any recent project to resume it. Opening or creating a project stops playback. Rename and Delete apply to the current project.

Tempo, meter, metronome level and mute autosave after 400 ms of inactivity. **Save** writes immediately. The app keeps a previous library snapshot in private storage. If the latest snapshot fails validation, it tries the previous one and displays a recovery notice. Review the restored state before saving. If both fail, the app reports an error and leaves the files in place.

Use **Attach audio** to copy a file into private storage. **Detach** removes the reference from this project. **Relink** accepts an exact copy of a missing file, even if renamed. The original file on your device is never edited.

**Export .psdaw** bundles the current project and audio into one portable archive using Android’s file picker. Choose a new filename and keep backups outside the app before uninstalling or changing debug signing keys. **Import** opens a new copy and preserves existing projects. For offline use choose local device storage.

### Project formats v1–v4

Version 2 adds tracks, clips and timeline markers after each project’s media references. Phase 4 files load with three empty lanes and save as version 11. Version 3 stores an optional list of notes after each clip’s flags. A count of −1 preserves the earlier step or audio representation. Keep a copy of your older export if using both versions.

A .psdaw file is a ZIP with a binary project entry first, followed by media entries in manifest order named by lowercase SHA-256. The project record uses Java DataOutputStream encoding with PSDAW magic, version, project count, ID, title, BPM, meter numerator, level, mute, asset count and name/hash pairs. A CRC32 is stored as the final long. Portable files contain one project. The private index holds recent projects in active-first order. The importer validates metadata, sizes, order and hashes without extracting arbitrary paths.

## Playlist

1. Open **Arrange** and tap a lane to set the insertion cursor. The grid starts at bar 1. Swipe horizontally to scroll, pinch to zoom, or use the zoom buttons. Snap cycles through quarter, eighth and sixteenth notes.
2. Choose **+ Pattern**, toggle steps in the 4×4 grid, pick a MIDI pitch and choose **Add pattern**. The first step is enabled initially. Each clip starts one bar long. Its single-pitch synth pattern cycles every 16 steps. Shorter clips play only the steps within their length.
3. For audio, use **Projects → Attach audio** and select a mono or stereo 16-bit PCM WAV. Return to **Arrange → + Audio** to place the attached file. Its initial length rounds up to a sixteenth. Extend it with Repeat source enabled to loop the audio.
4. Press Play to hear the arrangement from the start. The bell mutes only the metronome. The playhead follows the audio clock. Pause holds the current position. Stop rewinds and enables editing.
5. Tap a clip to select it. Hold and drag to move it between lanes. Swipe the tool rows for copy, delete, move, resize and merge. Duplicate places a copy directly after the clip. Paste uses the selected lane and cursor. Split uses the cursor inside the clip or its midpoint otherwise. Select the left part to merge matching contiguous sections with the same source offset progression.
6. Use **Edit** for gain, reverse, edge fades and pattern or loop options. Use **Track settings** to rename, recolor, reorder, mute, solo, pan, adjust level or remove a lane.
7. Choose **Marker** at the cursor for a section name or custom label. At the same position you can rename or remove it. Undo and redo cover the last 64 arrangement changes during the session. Switching projects or changing the media list resets history.

8. Hold the handle on the selected clip’s right edge and drag to change length by the snap increment. Zoom in or use **Shorten** and **Extend** for narrow clips.
9. Swipe the top tool row to **Select clips**. Tap clips across tracks to toggle them. Tap a track header then **Select lane**, or use **Select all clips**. **Duplicate group** repeats the full selected span, preserving gaps and track assignments. Group moves use one snap increment. Undo reverts the entire group edit.
10. Tap a section button below the transport tools to jump to a marker. **Prev bar** and **Next bar** navigate a bar at a time. The zoom buttons keep the cursor in place when possible.
11. Stop playback and choose **Playback**. Start from the cursor or loop 1, 2, 4 or 8 bars, a selected clip’s time span across all lanes, or the section up to the next marker. Press **Play**. The mint strip shows the range and the numbers show bar and sixteenth step. For custom lengths, choose **Play from cursor**, move the cursor forward and choose **Loop from range start to cursor**. Stop and tap **Clear range** to restore playback from bar 1.

WAV clips display a compact source waveform after background analysis. The display reflects source offset, reverse and looping. Project autosave and .psdaw export include the arrangement. Media referenced by a clip stays attached until the clip is removed.

## Piano Roll

1. Stop playback and open **Arrange**. Tap a blank lane, then **Piano roll** to create a new clip. To edit an existing pattern, tap the pattern first. A step pattern keeps its original playback until the first note edit converts the visible section to a polyphonic clip.
2. Tap the keyboard to audition pitches. **Draw** adds notes and lets you drag them in time or pitch. Drag the right edge to resize. **Select** toggles notes in a group. **Erase** removes individual notes.
3. Swipe the horizontal tool rows to see all actions. Use the octave buttons for pitches 0–127 and the arrows below the grid to change the time window. The snap menu includes straight, triplet and free timing. Length sets the duration of new notes independently.
4. Open the scale name to pick a key, a preset or custom intervals. Scale lock restricts new pitches and transpositions. The keys highlighted at the ruler cursor show notes sounding at that position. Translucent blocks show other clips.
5. Tap below the notes to edit velocity at the nearest onset. For a chord, select the desired note first. Tap **Velocity** to cycle through pitch bend, modulation, channel pressure and velocity. These are values at note onset.
6. Select notes to copy, duplicate, transpose, quantize, adjust length, mute or delete. Tap the ruler to set the paste point. **Tools** offers swing, humanization, half or double time, strumming and arpeggiation. Undo and redo share the playlist history.
7. Choose **MIDI** to merge a Standard MIDI File into the current clip, or export its audible notes as type 0 or 1. Import starts at the clip origin. Type 1 export uses a timing track and one note track per active MIDI channel. Import uses project tempo and meter.
8. Play starts the arrangement from the beginning. Return to the playlist with the back arrow. Project autosave includes your note edits.

## Channel Rack

Open **Create** and tap steps on the Kick, Snare, Hat, Open hat, Clap, Tom, Bass and Keys rows. All eight voices are synthesized locally. Press Play to run the chain from bar one alongside the playlist. You can change hits, channel levels and routing while it plays. The bell controls the metronome separately. **Rack on** enables or bypasses the whole rack. **Loop** repeats the chain without restarting the playlist.

- Hold a step or select **Step** to set velocity, probability, pitch, pan, timing and 1–8 repeats. Apply hit also activates an empty cell. A step and its repeats share one probability decision. The result can change each pass and is reproducible from the start.
- Tap the channel name to open mute, solo, gain, pan, bus assignment and quick fills. Fills replace that channel’s visible pattern range. Choose **Mixer** to adjust the four stereo buses. Channel and bus mutes override solos.
- Tap the length to choose 16, 32, 64, 128 or a custom 1–128 steps. Each step is a sixteenth note. Prev and Next page through longer patterns. Shortening hides later hits until you extend the pattern again. Swing delays every second step by up to half a step. Timing offsets use 960 ticks per quarter note.
- Open **Pattern A** to duplicate, create, delete or switch patterns. New patterns append to the chain. Selecting a pattern changes the editor, while **Chain** determines what plays. Tap a chain entry to remove it and a pattern letter below to append it. Use **Use only** to audition a single pattern.
- With playback stopped, choose **To piano roll → Create clips** to copy the first pass into new playlist tracks at bar one. The rack switches off to prevent doubled playback. Select a new clip and open **Piano roll** to edit individual hits. Use Undo to reverse the conversion.

Version 4 of .psdaw stores the rack after timeline markers and adds a voice and pan value to each note. Versions 1–3 load with an empty rack and their previous note sound. Export a separate backup before moving projects to a new build.

## Play an instrument

1. Stop transport, open Arrange and select a track. Tap Instruments. Existing notes and step patterns use the selected sound. Detach restores their previous voices. Audio clips play unchanged.
2. Pick Flux Mini for a two-wave synth, Citron for mono bass, Halo for layered saws or Prism for three oscillators. Choose a preset and tap the keys to preview. Scroll for envelope, filter and voice controls. Save preset keeps a copy in the current project.
3. For drums choose Volt. Tap Step entry, play the pads, then tap Insert to place a sixteenth-note sequence at the Playlist cursor. Return to Playlist and press Play. Open the inserted clip in Piano roll for timing, velocity, editing and MIDI export. Leaving the editor discards uninserted taps.
4. For samples, attach a mono or stereo 16-bit PCM WAV in Projects. Choose Atlas, Mosaic or Volt and select the file in the zone controls. Atlas maps keyboard and velocity ranges. Layer duplicates the selected zone. Overlapping zones play together unless Round robin is on. A shared nonzero choke group cuts off earlier hits.
5. In Mosaic select the source for a zone, then choose equal slices, detected transients or cuts at the project beat interval. These operations replace the entire slice map. Tap a pad to select a slice, then adjust its start, end, pitch, gain or playback direction. Start and end run from 0 to 10000 across the file.
6. Meridian uses zero-based MIDI program numbers. Channel 10 plays percussion. Imported program and supported bank messages override the preset at note onset. The channel control filters notes. Set it to 0 to hear all channels.

Save a backup before opening an older project. This build reads schemas 1–11 and writes version 11. Earlier builds cannot open version 11.

## Browse the offline library

Stop playback and select a Playlist track. Tap **Instruments → Sounds**. Search by name, category and genre in any order. Try **hiphop bass**. Tap a name or **Hear** to preview. Switching tabs clears filters. The star saves a favorite on the device. Recent lists up to 24 distinct previews and loads available in this project. Use **Load** to replace the selected instrument. The track keeps its existing notes. Try a new track to keep the previous sound.

The factory catalog contains 950 editable Prism patches and 250 mono PCM WAVs. The patches include 150 bass, 100 bells, 150 keys, 100 plucks, 100 pads, 100 leads, 75 guitar-like, 75 orchestral and 100 effects sounds. The guitar, orchestral and keyboard sounds use synthesis. Edit the oscillators, filter and envelope after loading, then save a project preset. Genre collections use distinct brightness, release and vibrato settings alongside selected percussion families.

Load a factory drum to add its WAV to project media and play it through Atlas at C2. For your own kit, open **My WAVs**. Scroll the toolbar horizontally on narrow phones.

1. Choose **Import WAVs** for one or more files or **Import ZIP** for a WAV pack. Imported files appear under Imported. Use **Folders** to browse original ZIP paths.
2. Tap **Build kit**. Choose **Add** beside each WAV in pad order. Tap an assigned pad number to remove it. Selections carry across pages and folders.
3. **Load kit** replaces the selected instrument with Volt, mapping up to 16 pads from C2 upward. The track retains its notes. Tap a pad to audition it and save a project preset to reuse the mapping.

A pack is a ZIP of 16-bit PCM WAV files at 8–192 kHz, mono or stereo. Use at most 64 files, 128 total entries including folders and 64 MiB uncompressed. The entire project also has a 64-file, 128 MiB media limit. Export includes valid WAV media in the current project, including any personal recordings attached to it. Choose a new destination. Export excludes synthesis patches, kit mappings and favorites. Use portable project export to preserve those patches and mappings.

## Playlist effects

Open **Mix → Effects** with playback stopped. Tap **Add effect**, pick a family and select a processor. Repeat to chain up to eight inserts. They run in numbered order on the summed Playlist tracks. The Channel Rack and metronome bypass this chain. For a quick test, place a short note on a Playlist track, add Stereo delay and press Play. The sound browser and keyboard preview also bypass the effects.

- Tap a slot to select it. Adjust either control or Wet while listening. Changes apply on slider release with a short smoothing interval. Bypass fades to dry while the processor continues updating its internal state. Stop to remove or reorder slots.
- Subtle and Full recall factory settings at two mix levels. Reset restores that processor's default settings. Save preset stores the current settings, including bypass and ramp, in this project. Use a unique name. Each project holds up to 128 effect presets.
- Automate first control ramps from the first slider's value to Target over 1–128 beats from the start of the song. The target holds after the ramp. Disable the ramp to return to manual control.
- Use Sidechain compressor with a playing Channel Rack pattern. The combined rack output controls gain reduction on the Playlist. Autoduck instead uses a beat-synced envelope.
- Pitch shifter spans one octave down to one octave up. Pitch correction targets the nearest chromatic semitone at A4 = 440 Hz. For best results use an isolated, clearly pitched mono WAV and mute other Playlist tracks.

Project version 6 appends the insert chain and effect presets after instrument presets. Earlier projects start with an empty effects chain. Keep a separate export before upgrading.

## Mix channels

Open **Mix → Channels**. Scroll sideways to see Playlist tracks, groups A–D, returns A and B, the rack and master. Select a strip to edit it. Press Play to check post-fader peak levels. Red indicates a peak at or above full scale. Lower a channel or group to restore headroom. The metronome has its own independent controls and bypasses the master.

1. Use Volume, Pan and Width to balance a track. Width at 0 folds to mono and 100 preserves stereo. Mute also silences sends. Solo is scoped by channel type. Clear solos before comparing the whole mix.
2. Stop playback and choose a track output. Assign related tracks to the same group to process them together. **Inserts** opens an ordered chain of up to eight effects on that strip. Copy and paste replaces the destination chain. Save strip stores a project-local snapshot including routing and insert settings.
3. To share a reverb, select Return A, add Reverb and set Wet to 100. Select a track and raise Send A. Pre-fader taps after inserts and pan but before volume. Post-fader follows volume. The pre/post choice affects both sends on that strip.
4. Add Sidechain compressor to a channel. Select Rack or a Playlist track under Sidechain key. The detector reads the raw source before its channel mute and fader. Return signals cannot feed themselves or one another.
5. If you know a source's processing latency, enter it in frames while stopped. At Play, the mixer delays the other Playlist sources and rack to match the largest declared latency. Leave at zero when unknown.
6. **Freeze** replaces synthesis and clip playback with a cached WAV. Keep mixing and editing inserts while frozen. Unfreeze to use the original source. Changing clips, the patch or tempo invalidates the freeze. Unfreeze keeps the WAV in project media. Remove unneeded files from Projects.
7. **Export track** writes a dry 48 kHz stereo PCM16 WAV from song start, including leading silence. Choose a new file in the Android picker. This excludes mixer automation, faders, sends, inserts and other tracks. Freeze uses the same renderer.

The original **Mix → Effects** chain runs on the summed Playlist path after groups and returns. The rack joins after this chain and before the master inserts. Version 7 saves the mixer, source key assignments and freeze references.

## Record vocals and instruments

1. Stop playback. Tap **Record** in the navigation bar. Choose an existing track or **+ Vocal track**. You can also arm a track from **Mix → Channels** before opening Record. The destination is shown above Start recording.
2. Select the system input, a built-in mic or an input Android exposes for an attached device. Tap Refresh after connecting hardware. Start with mono. Stereo requires a compatible route. The app requests 48 kHz PCM16 and prefers Android's unprocessed input when supported. Android or device firmware may still process the signal.
3. Choose zero, one or two count-in bars. Enable the click and raise metronome volume for an audible count. The backing track plays from bar 1 after the count. Start bar sets punch-in. Set Bars to zero for manual stop or choose a fixed length to set punch-out. With multiple passes the backing range repeats. Each pass becomes a separate WAV.
4. Use headphones. Monitoring starts off. Set a low monitor level only with a wired headset or an appropriate USB headphone output. Verify that an interface's speakers and hardware direct monitor are off first. Avoid feedback. The app blocks monitoring when it cannot identify a supported output. Pitch correction offers key, scale, strength, speed and wet amount. Enable the pitch guide to see your input even at zero monitor level. The saved take stays dry.
5. Tap **Start recording** and grant microphone access when prompted. The meter shows peak input level. Reduce gain on your interface if it reaches red. **Stop & save** ends an open take. Leaving the app or losing audio focus also requests a stop. The app does not record in the background.
6. The last recorded pass starts active. Select a different take to mute its alternatives. **Split takes** divides a group at the midpoint of the shortest section. Select a different pass on each side to comp a performance. Return to Studio to listen, then reopen Record and select the same track to change takes. Mute or remove unwanted older clips if recording another independent session at the same location.
7. Positive input compensation skips that many milliseconds before the first captured frame. Use a known timing reference to estimate the value for your device. This control does not remove live monitoring delay.
8. After an interrupted save, reopen Record, arm a destination and choose **Recover** for the appropriate timestamp. The app repairs complete sample frames and places the WAVs at the stored bar in the current project. Choose the original project and tempo for correct timing.

Version 8 adds a take group identifier to each clip. Stored WAVs count toward the project media limit. A portable project or WAV pack export can include your recordings. No upload service is used.

## Edit a sample

Open **Projects → Sample editor** and pick an attached PCM WAV. Choose **Factory crash** to try editing without importing a file. From the Playlist, stop playback, select an audio clip and tap **Waveform**. This opens the complete source file, including material outside the visible clip.

1. Tap Start or End and then tap the waveform to position that edge. Drag the range handles, zoom in, pan with View and use −1 or +1 for single-frame adjustments. The end frame is exclusive. Preview plays the selection once. Loop repeats it until Stop.
2. **Edit** applies to the selected range. Crop trims both ends. Cut removes the selection and keeps it on the editor clipboard. Paste inserts at the selected edge. Crossfade blends from the selection into the clipboard over the full selection, repeating shorter clipboard audio. Fade, reverse, silence, normalize, remove DC offset or adjust gain as needed. Undo and Redo affect audio edits.
3. **Slices** shows faint attack markers. Choose Transients, Equal ×4 or set a selection edge and tap Split here. Select a slice to preview it. Save slices writes separate WAVs to project media. Insert them through Playlist → + Audio or assign them to instrument zones.
4. **Stretch** applies independent semitone and duration controls. At pitch 0, length 150% makes a two-second selection last three seconds without changing its intended pitch. Length 100% keeps timing when changing pitch. Melodic uses the standard analysis window. Vocal enables formant compensation. Drums uses shorter windows and splits at detected attacks for ordinary ratios. To match a loop, check Source BPM and tap Sync. For traditional pitch-linked speed changes use Resample.
5. **Warp** moves timing inside the full file. Select the gap between the original and desired positions. Move right maps the left edge to the right. Move left does the reverse. Snap attacks proposes markers at nearby project beats from file zero. Remove individual markers with ×, or Clear to start again. Apply warp preserves the total frame count. Source and destination positions must increase together.
6. **Save copy → Save to media** creates a WAV while retaining the original. From a Playlist clip you can instead choose Replace clip to set its length from the new file, or Loop in clip to repeat the entire new WAV within the old clip length. Both start at frame zero and clear the clip reverse flag. Crop first to make a loop from a subrange. Saving closes the editor. Save the edited audio or slices before leaving.

## Play and record notes

1. Stop playback and open **Create → Perform**. Choose a sound or a project track patch. Tap **Drum pads** for the Volt kit. Edit sample assignments and choke groups in the track instrument editor before entering Perform.
2. **Solo** plays the instrument alone. Switch to **With song** before enabling audio to hear the current arrangement from the beginning. Tap **Enable audio** and play. Scroll the control rows sideways on smaller screens.
3. On the keyboard, change octave with − and +. Tap **Single** to choose a chord. **Scale triad** stacks alternate scale degrees. The orange dot shows the root and green dots show other scale tones. **Locked** removes pitches outside the scale, including individual chord tones. Choose an inversion, open voicing, Strum or Arp. On pads, tap **Roll off** to turn rolls on, then hold a pad. Select 1/8, 1/16, 1/32 or 1/64 to set repeat and quantization spacing before recording.
4. Tap **Record notes**, play, then tap **Finish take**. Solo measures from Record. With song keeps the elapsed time from Enable audio. Quantized moves starts to the nearest grid line. Each take becomes a new Playlist track. Stop and re-enable audio to refresh the backing arrangement. Use **‹ Studio → Playlist** to edit the clip, undo it or export its notes as MIDI from the Piano Roll.
5. For a controller, choose **From** under MIDI. Choose **To** for external note output instead. Android must already expose the port. Enable audio, select Omni or a channel, then use **Learn velocity** and move a continuous controller to override velocity. Clear CC restores incoming note velocities. Shift changes the mapping in octaves. Tap Profile to cycle through four saved mappings. **Panic** releases held notes and resets sustain and expression.

MIDI Start or Continue begins a note take while audio is enabled. Stop finishes it. MIDI clock drives repeat, arpeggio and strum intervals. Switch back to local clock when disconnected. The song timeline always uses project BPM.

## Automation

Open **Mix → Automation** with playback stopped. Select the channel, then the parameter. The editor starts on master volume. The channel menu shows lane counts. A dot identifies a parameter with saved points.

1. Tap the graph to add a point. Drag it to change time and value. The base setting applies up to the first point. The last value holds after the final point.
2. Tap **Linear** to cycle through Smooth, Step and Exponential. The shape applies to the segment leaving each selected point and to new points. Smooth eases both ends. Exponential uses a quadratic rise.
3. **Select** toggles multiple points by horizontal position. Exit Select to drag the selection. **All** includes points outside the visible page. Duplicate places the selection one grid step after its end. Copy and Paste place the first copied point at the left edge of the destination page. Coincident points merge. Scroll rows sideways for additional tools.
4. Choose a recording mode and press **Play**. **Read** follows the saved lane. **Write** starts at the base setting and overwrites as playback advances. **Touch** writes while you move the automation fader and returns to the saved curve on release. **Latch** starts on first movement and holds the latest value until stopped. Stop to commit the pass as one undo operation. Replay to hear the result.
5. Choose **Master → Tempo · BPM** to draw a tempo map before playback. The metronome, rack, Playlist, note transport, punch points and dry bounce use this map. Count-in uses the base tempo. Audio files retain their original speed. Use the sample editor for stretching.
6. Choose a track with an instrument for filter controls. Flux, Halo, Prism and Citron also offer pitch and modulation. Instrument curves are included in dry renders. Unfreeze to edit them. Mixer automation stays live after freezing. For effects, add an insert first, then select its slot parameter. Playlist effects appear on Master.
7. For external control, select a **MIDI out** parameter on Master. Choose an output port and channel under the recording modes. CC 1–119 lanes transmit while this screen is open and playing. No output port is selected automatically. Disconnect by tapping the port status.

## Native plugins and sharing

1. Stop playback. Open **Settings → Plugin manager**. Scan again checks the two bundled SDK modules and their audio probes. Select the destination track.
2. Choose a Lumen preset, preview it and tap **Load Lumen**. Confirm replacement when a track already has an instrument. Edit notes in the Piano Roll or play Lumen in Perform. Loading a patch does not create notes.
3. Tap **Add Ember**. Play the track and toggle **Bypass** to compare. Edit its parameters in **Mix → Channels → Inserts**. Choose its slot in Automation to draw excitation, crossover or wet level changes.
4. Export the assigned voice or an insert as a .pspreset. Import it through the matching module. Confirm the destination before applying. Insert imports append to the chain.
5. To send a dry render, open **Mix → Channels**, select a track with clips and choose **Share dry WAV**. Select a receiving app in the Android chooser. The file is 48 kHz stereo PCM16 before mixer inserts and fader. Sharing only happens after a user action.

Read [Native plugin SDK 1](PLUGIN_SDK.md) for the interface, examples, limitations and porting instructions. This build saves schema 11. Back up important projects before upgrading.

## Analysis and mastering

Open **Mix → Mastering**. Start playback from this screen to measure the whole song. The meter follows the master output before the device clamp. It excludes the click and recording monitor.

1. **Spectrum** shows a Hann-windowed FFT on a logarithmic frequency axis. Cycle FFT size from 1,024 through 8,192 samples. Select the mono sum, left or right channel. The gold trace holds peaks. Reset meters clears the history.
2. **Scope** displays left above right. Gain and time span change the view only. **Stereo field** plots difference horizontally and sum vertically. A narrow vertical trace indicates similar channels. Negative correlation warns of cancellation when summed. Switch Stereo to Mono to listen.
3. **Tuner** estimates the strongest spectral peak. Use an isolated sustained note. Choose a longer FFT for bass notes. Adjust A4 between 400 and 480 Hz. The center mark is in tune.
4. **M** spans 400 ms, **S** spans three seconds and **I** is the gated integrated loudness since reset. **LRA** estimates loudness range in LU. MAX holds the highest fourfold interpolated peak in dBTP. OVER flags a reading at or above 0 dBTP. Negative headroom can indicate clipping risk even when ordinary sample peaks look safe.
5. While stopped, choose **Presets** and confirm replacement of the master inserts. Each starting point uses EQ, compression, multiband compression, saturation, stereo spread and limiting. Audition and adjust each stage in **Master inserts**. Existing slot automation still applies. Undo restores the previous chain.
6. Switch **A · Processed** to **B · Bypassed** to hear the master inserts bypassed. The fader, upstream processing and channel routing stay active. PCM16 preview clamps and rounds the monitored signal to 16-bit resolution. It does not write a file.
7. For comparison, attach a 16-bit PCM WAV to the project, then select **Reference WAV** while stopped. Start playback and use **Listen to reference** to switch to the looping file at the corresponding song time. Set a safe device volume first. The reference bypasses the master chain and plays at its own level.
8. Monitoring switches, starting playback and Reset meters start a fresh measurement. Leave the monitoring configuration unchanged through a full playback for integrated readings. If the analyzer reports missed blocks, reset and repeat. Monitoring switches and reference selection are temporary. Master inserts save in the project.

## Export and local transfer

Open **Projects → Export**. Swipe tool rows sideways for extra actions. Pick a format, then use **Save file** to choose the destination. Choose **Project** for an editable Pocket Studio archive with media.

- **Audio** — Choose Master, a Playlist track or Channel Rack. Processed stems include channel processing before groups and sends. Dry stems capture the source before mixer processing. The master includes returns and master effects. Individual stems may sound different when recombined.
- **Range** — Start at zero. Each step is a sixteenth. Enter 0 and 16 for the first bar of 4/4. The end is exclusive. Clear End for the song length. Choose zero tail and WAV for a loop. Additional seconds let effects decay after the input stops. Normalize uses two passes and targets 99% sample peak. Dither is optional on integer WAV.
- **Desktop ZIP** — Extract the archive, set the tempo and meter in Arrangement.txt and place each Stems WAV at time zero. Keep Master.wav muted for comparison. Use Song.mid or the individual MIDI files to edit notes with desktop instruments. Automation.tsv lists parameter points in ticks for manual mapping. Levels are preserved across stems.
- **MIDI** — Choose all parts, one note track or the rack. Audio clips require audio export. Use the Piano Roll for an individual pattern.

For transfer, connect both devices to a trusted private IPv4 network. Keep both apps open. Choose **Send on LAN** for the current export or **Send existing** for a file such as a sound pack. On the receiver choose **Receive**, scan the private QR with the system camera or enter the full invitation, specify a filename with extension and choose a destination. Discovery can fill the address and port. Append the private key from the sender. Never post the invitation publicly. One connection consumes it and the listener expires after two minutes. A verified transfer acknowledges receipt in temporary storage. Wait for “File saved” on the receiver before deleting any original. Import received projects through Projects.

## Personalization and writing

**Before updating**, export important projects to separate .psdaw files. Opening an older project and saving changes upgrades it to version 11. Older installations cannot open the new files. Use the same signing key to update an existing installation. Android removes private projects when you uninstall the app.

- **Home → Guide** opens ten short lessons from creating a session to exporting a mix. Use Next and Previous or close at any time. The guide does not edit a project.
- **Settings → Appearance** offers twelve palettes. Choose a palette, then optionally enter a six-digit RGB accent. Invalid or low-contrast colors leave the last usable accent in place. Clear the field to use the palette default. Picking a different theme resets the custom accent. Random mode chooses a palette at app startup. Control size scales the interface to 90%, 100% or 112%. Text size multiplies Android's current font scale. Swipe horizontal control rows for more choices. Restore defaults resets appearance only.
- **Projects → Templates** creates a separate editable session. Hip-hop, trap, R&B, drill and boom bap contain original drum patterns. Vocal, sample and mixing sessions provide named tracks for your own recordings and media. Mastering starts with a stereo track and the Streaming insert chain. Empty project starts with three blank tracks.
- **Projects → Songwriter** keeps the transport available while you type. Add a song title and artist independently of the project name. Select Lyrics to append Verse, Chorus, Hook or Bridge headings. Use Song notes or Rhymes for separate notes. Press the time button during playback to append elapsed minutes and seconds to the active page. Text and headings remain editable. Export text writes all three pages to one UTF-8 document.

The notebook follows the project through autosave, Save as, backup recovery and portable project export. Appearance preferences stay on this device. Share a text export separately when sending a desktop stem package.

## Playback performance

With playback stopped, open the gear → **Playback settings**. The preference stays on the device. Start playback, then reopen the panel to inspect the active stream.

| Mode | Behavior |
|---|---|
| Device default | Leaves the size chosen by the Android audio stack unchanged. Start here. |
| Responsive | Requests two hardware bursts for playing keys or pads. Smaller buffers give the engine less time per block. |
| Stable | Requests at least four bursts where possible, keeping an already larger buffer. Try this if you hear gaps. |
| Adaptive | Tries smaller buffers after light playback and adds headroom after underruns or sustained overload. |

Responsive and Stable check the output underrun counter twice a second on the main thread. Each check with new underruns requests one additional burst, limited by the open stream's capacity. The device can clamp or decline requests. Restart playback to retry the original preference. Recording and offline export keep their own configurations.

The buffer duration is frames divided by sample rate. Touch processing, audio routing, Bluetooth, the hardware converter and input monitoring can add delay. Callback load estimates how much of the time available for each audio block was spent inside the callback, including scheduling interruptions. Over-budget counts individual callbacks whose elapsed time exceeded the block duration. Underruns come from the audio driver and can be unavailable. Compare the counts during the same part of the song on the same output.

## Long WAV clips

Press Play as usual. Open Settings → Playback settings during playback to see streaming clips, late pages and PCM buffer usage. A late page can cause a silent gap. Try bouncing a complex arrangement or reducing simultaneous clips. Offline export reads the required audio before rendering and reports a read failure.

Playback, bounce and mix export automatically stream eligible WAV files with at least 1 MiB of PCM per reader and up to eight uses per source. Clips with source offsets, sounds shared with sampler zones and other random-access sources can stay in memory. Project and editor size limits still apply.

## Quick sound edits

Choose an instrument and tap **Presets** to search its factory and project sounds. **Next preset** applies the next sound immediately. Tap a key or pad to hear it. Undo restores the previous patch. Save custom settings before cycling if you want to recall them later.

Simple mode shows velocity, fade in, release and filter cutoff. On effects, start with Subtle or Full and adjust the first parameter and Wet %. **More controls** reveals the full editor, including sample zones on supported instruments or automation on effects. **Fewer controls** keeps the sound and any automation running. Advanced mode opens both editors expanded.

## Start a beat and add chords

1. Stop playback and open **Create → Quick beat** for a hip-hop pattern. **Styles** also offers trap, R&B, drill and boom bap. Press Play to listen. Tap individual steps to edit. The current tempo stays in place.
2. A blank default pattern used once in the chain is filled directly. Otherwise the beat goes at the end of the chain. The rack turns on. Undo reverses the whole change.
3. In the Piano Roll, select one note and tap **Chord**. Choose Major, Minor, Scale triad or an extension. The editor selects the chord for group edits. To start at the ruler cursor, clear the selection first and adjust the root with − and +. Tap **More edits** for extra tools.
4. **Create → Record take** opens the recorder. It stops playback first. Choose the recording destination and start recording there.

To start a separate project at a suggested tempo, choose Home → Templates.

## Studio layout

- **Home** opens the current project. Choose **Make a beat** for the rack or **Record take** to open the recorder. The overview shows up to five populated tracks and the first active pattern in the chain.
- **Mix** shows the metronome alongside rack buses on wide screens. In **Channels**, a tinted strip marks the selection. Tap a fader value to reset it. Volume and width return to 100%, pan to center, sends and latency to zero, and metronome level to 80%.
- **Arrange** shades alternating bars and marks the current position with a dot and line. Clip editing gestures are unchanged.
- **Sample editor** shows the selected time range in seconds. Tap **View ×1** to cycle through 2× and 4× vertical magnification. **Zoom +** still changes the visible time span. View magnification leaves playback, exports and the source unchanged.

## Record a vocal

1. Connect headphones and open **Record**. With no track armed, tap **Record new vocal** and allow microphone access when prompted. The new track is committed with the saved take. If a track is armed, **Start recording** uses that destination. Choose **New destination** for a fresh track.
2. The default count-in is one bar. Watch the countdown and input meter. If the peak reaches full scale, lower the microphone or interface gain. Stereo shows separate left and right meters. Stay in the app until you tap **Stop & save**.
3. Recent groups appear first. Tap a take or use **Next take** to cycle through loop passes. Return to Studio to listen. Recording another single pass creates a separate group that can play alongside earlier groups.
4. **Vocal FX** appends two editable playback inserts to the entire armed track. Choose Clear lead, Small room, Wide plate or Hard tune. The last uses chromatic pitch correction. Use **Undo edit** immediately to revert, or edit the chain in Mix → Channels → Inserts. The original 48 kHz, 16-bit WAV stays dry.
5. Under **Recording settings**, select input, mono or stereo, count-in, punch range, passes and optional headphone monitoring. If a test take lands late, increase input compensation by the measured delay (0–500 ms). Fine-tune by 1 ms or tap **Reset timing**. This affects future takes only.

## Beat-making shortcuts

- In **Create**, slide the pattern toolbar sideways on phones. **Variation** appends a copy with a closing hat roll and a snare pickup if that step is free. The source stays intact. Undo removes the variation.
- Hold a step and close the hit editor to position the cursor. Choose **Hat roll**, set the length in steps and choose hits per step. This edits the closed hat lane. **Swing** adjusts alternate sixteenths across the whole pattern. Tap **Apply** to commit.
- **Create → Play pads** opens Volt directly. With audio stopped, **Next kit** cycles through Volt banks, Dust, saved Volt presets and Volt track patches. The sound menu also includes Circuit. Blank pad positions are inactive.
- Tap **Fixed velocity** to enable position-sensitive velocity. The top of a pad uses the slider value and the bottom plays at about one quarter of it. Tap **Enable audio**, then **Record notes**. Hold pads for rolls and tap **Finish take** to save the performance.
- **Take swing** delays alternate grid positions when saving quantized pad takes. Free timing preserves your played timing. This setting is independent of rack swing.

## Piano Roll shortcuts

- Tap the ruler to set the cursor. **Progression** inserts four scale-based triads, one beat or one bar per chord. The numbers are scale degrees. Use the octave controls if the notes would exceed the MIDI range. Existing pitches at the same start time are preserved.
- **Select chord** selects every note spanning the cursor. **Select view** selects pitches and times visible in the grid. In Select mode, tap a piano key to toggle all notes at that pitch across the clip.
- Drag a selected note to move the group. Drag its right edge to change all selected durations by the same amount. The group stays together at pitch, scale and timeline boundaries.
- **Dynamics** sets a uniform velocity or ramps velocity across note starts. Humanize selection varies timing and velocity within the displayed bounds. Selected notes starting together share a timing offset.
- In the scale dialog, choose **Custom**, toggle the pitch classes and tap **Done** to remember the latest interval set on this device. Choose Custom again in another clip to reuse it.

## Phase 32 mixer

Open Mixer → Channels. Tap **Solo** to add a channel to your listening group. **Solo only** replaces every solo with the selected track, group, return or rack. **Clear solos** restores normal routing. Both actions preserve mutes, so unmute a silent source and its output bus if necessary. Each action takes one undo step. Swipe the tool row on narrow screens.

The channel bank scrolls to the selected bus. Meters resume with fresh readings when a channel returns to view.

## Phase 33 vocal pitch guide

Open Record and tap **Pitch guide off** to switch it on. Record a sustained note. The guide shows input frequency, the closest note in the selected scale and cents above or below it. The center line marks the target. Within five cents the guide shows **On target**. The indicator stops at ±100 cents and the text continues to show the full deviation.

Under **Recording settings → Headphone monitor**, choose a key and scale. Start with **Natural** for gentler correction, **Focused** for a stronger pull or **Hard tune** for the fastest response. Adjust strength, speed and wet mix before recording. At zero monitor level the guide is visual only. Raising the level with the guide enabled activates correction on a supported wired or USB monitor. Set Wet to zero for dry monitoring with the guide visible. Playback and export of the saved take remain dry unless you apply separate effects.

## Phase 34 sample editing

In **Sample editor → Slices**, swipe the tools row for equal divisions of 2, 4, 8, 16, 32 or 64. Tap **Audition off** to enable playback, then tap the waveform or a numbered slice. Disable audition to place a manual cut. Select a boundary with the active Start or End edge and use **Remove cut** to merge adjacent slices.

**Quiet cuts** searches up to 3 ms either side of each cut for a lower level across both channels. It can reduce clicks but can shift the timing of an attack. **Undo cut** restores up to 32 previous boundary sets for the current waveform. Save slices before editing the audio. Each unique new WAV requires a free project media slot.

In **Stretch**, select the algorithm and pitch first. Tap a beat count to fit the selection to that duration at the project BPM. The choices include one, two and four bars in the project meter. This runs immediately and ignores the length slider. Use **Undo** to compare. Disabled choices exceed the stretch ratio or memory limits.

## Phase 35 custom drum kits

1. Open **Instruments → Sounds → My WAVs → Build kit**. Add project WAVs, then tap **Edit pads**.
2. Tap a numbered pad to preview its sound. Use **Earlier** or **Later** to move it. **Duplicate** creates an independent variation using the same WAV. Removing a pad closes the gap. The first pad maps to C2, and each subsequent pad moves up one semitone.
3. Adjust pitch, level, pan or reverse and tap again to hear the change. Assign open and closed hats the same nonzero choke group to cut one off when the other plays during performance.
4. Enter an optional preset name. Tap **Done** to return to the draft, then **Load kit** to apply it to the track and save the named preset together. Existing notes stay on their original MIDI keys. Cancel discards the draft.
5. Open **Create → Play pads**. Before enabling audio, select the saved kit or track from the sound menu. Enable audio for live multi-touch playing and recording.

## Phase 36 keyboard and harmony

Open **Create → Perform** and enable audio. Pick a key and scale. Tap **Snap roots off** to guide incoming keyboard and MIDI notes to the closest scale degree. Ties go lower. Choose **Single** for melodies. Scale lock separately filters chord tones. Drum pads ignore root snapping.

Choose **Scale seventh** or **Scale ninth** to build chords from alternating degrees in the active scale. Both shapes are also in **Piano Roll → Chord**. With **Arp** selected, choose Ascending, Descending, Up and down or Outside in, then tap the octave count to expand the range. Changes apply to the next press. Hold the key to repeat the pattern. Up and down skips repeated endpoints. Duplicate pitches and notes above MIDI 127 are omitted.

The note readout follows sounding voices. Use **Record notes → Finish take** to save the resulting notes to the Playlist for Piano Roll editing or MIDI export.

## Phase 37 sound browser

Open **Instruments → Sounds**. Tap **A–Z** to sort by filename or sound name and tap again for the original order. Tap **Hear** to reveal preview controls. **Loop off** starts repeating the preview, **Next sound** and **Prev sound** follow the filtered results across pages, and **Stop preview** releases the player. The recent list keeps its order while browsing and refreshes when reopened.

For a custom ZIP, open **My WAVs → New pack**. Tap **Include** on individual WAVs or **Add matches** to include every page of the current search. Selections survive folder and search changes. **Remove** drops one selection. **Clear pack** clears the list without deleting audio. Tap **Export ZIP** and choose a filename in Android. **Done** closes the selection. **Export WAVs** remains available for the entire project.

## Phase 38 automation

Open **Mix → Automation**. Choose a channel and parameter. For Touch, Write or Latch, tap **Record · Linear** before Play to cycle through Smooth, Step, Exponential and Linear. This controls the segments written by your next pass. The live fader follows your hand directly. In Touch, release returns to the original lane. Stop commits the pass as one undoable edit.

With playback stopped, tap a point or use Select to mark several. Swipe the selection toolbar for more actions.

- **−1 / +1** changes values by one parameter unit. **Earlier / Later** shifts by one snap interval, or one tick in Free mode.
- **Ramp** interpolates selected values by time between the first and last. **Flatten** copies the first selected value to the group.
- **Invert** mirrors values across the parameter range. **Reverse values** exchanges values in time order while keeping the points and their curve types in place.

Group drags preserve differences in time and value. Moves stop at the lane boundaries and a collision with an unselected point cancels the move. Undo restores the previous edit.

## Phase 39 loudness matching

In **Mix → Mastering**, reset the meters and play the processed stereo mix. Open **Loudness goal** for a gain estimate based on playback so far. Select −12, −14, −16, −18 or −23 LUFS and a ceiling of −1, −2 or −3 dBTP. These are session settings shared with Export. They do not move the master fader.

In **Export**, enable **Match LUFS** for an audio file. The first pass analyzes the chosen range including its effect tail, then the second pass applies constant gain before encoding. The peak ceiling and a 24 dB boost limit take priority over the loudness target. If no 400 ms block passes the loudness gate, only peak attenuation is applied. For integer WAV, Dither remains optional. Normalize uses the existing sample-peak method and selecting it turns off loudness matching. Desktop packages preserve relative stem levels.

## Phase 40 Home shortcuts

On Home, tap **Customize**. Choose one of four slots and tap a tool. Picking a tool already pinned swaps the two slots. Changes save immediately on this device for all projects. Tap **Done** to return or **Restore defaults** for New project, Templates, Songwriter and Export.

Pin Keyboard, Drum pads, Sample editor, Instruments, Channels, Effects, Automation or Mastering to open them directly. The instrument shortcut opens the first track. Opening a performance instrument, sample editor or export stops playback. The main tabs and project library remain available independently of these shortcuts.

Simple and Advanced mode now persist across launches. On narrow screens use **Settings → Advanced mode**.

## Phase 41 project safety

Open **Projects → Verify media** to check every attached file against the original fingerprint. The button appears when a project contains media. The app also checks files when opening a project and when its list of attachments changes. If a check fails, scroll to **Project media → Relink** and choose the original file. A different recording with the same filename cannot replace it. Verify again before exporting a portable backup.

A normal save repairs a missing or damaged previous index when the current index is valid. The local backup shares the same media files. Keep separate portable backups outside the app before uninstalling or changing signing keys.

## Phase 42 adaptive playback

Stop playback, open **Settings → Playback settings** and select **Adaptive**. Device default remains the initial choice. Adaptive checks the active output every half second. After 20 consecutive checks below 50% callback load without new underruns or missed deadlines, it requests one burst less, down to two bursts. Paused playback does not count.

A new underrun, or two successive checks with both a new missed deadline and at least 75% load, requests one extra burst up to the device limit. After either event the policy avoids shrinking again until you stop. The output may decline a request. Reopen Playback settings while playing to inspect the actual frame count. Buffer duration is only one part of touch-to-sound latency. Recording uses separate settings.

## Phase 45 touch controls

Choose **Both** to start on the song timeline. The transport sits below the editor. Stop playback before editing.

- Tap a track name to open its mixer. Mute and Solo apply immediately. Release a slider to commit level or pan. Hold a track name for settings.
- Tap a clip for the action row above the grid. Double-tap to open its piano roll or waveform. Hold and drag a clip to move it.
- Copy or cut a clip and hold a blank spot to paste at the snapped position. Hold empty space to create a pattern or piano roll or place attached audio.
- Tap the ruler to set the next playback start. This replaces any loop. Clear range restores playback from the beginning.

Interaction reference: [Image-Line's Playlist manual](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/plugins/FL%20Studio%20Mobile_Playlist.htm).
