# Validation limits

- Development builds target ARM64 and x86_64. Android 10 is the minimum. No physical device, USB interface or MIDI controller has been certified.
- This machine lacks /dev/kvm. Device tests must run separately. Host tests cannot establish Android audio routing, interruption behavior or latency.
- The timing calculator uses 48 kHz when stopped and the stream rate during playback. Stop before changing tempo. Disconnect recovery and latency measurement remain pending.
- Production signing, compatibility checks and distribution remain pending. No VST3, FLP, IAA or Audiobus support.
- The Mixer tab controls only the metronome. Playlist tracks have separate level and pan controls. Recording and transport loop ranges are pending. Advanced mode exposes stream diagnostics.
- Layout checks used Android 15 emulator window sizes. Physical fold hinges, audio latency and interruption handling on real devices are unverified. Short landscape windows require vertical scrolling.
- Phase 4 stores the settings the app currently edits. Phase 5 adds timeline playback for supported WAV files.
- Limits are 64 media files and 64 MiB total per project, 1,000 projects and a 4 MiB metadata index. Import rejects files outside the supported schema. Local backups retain one previous index, so very recent changes can be lost on a crash.
- App-private storage is removed by uninstalling. Export first. Android document providers control external writes. Choose a fresh export location because provider writes may be interrupted.

## Playlist limits

- Editing requires stopping playback. The insertion cursor does not seek the transport. Playback continues after the last clip until stopped.
- Current limits are 64 tracks, 2048 clips, 512 markers and 16 million sixteenth notes per arrangement. The metadata and media limits above still apply. The engine preloads referenced audio before playback. Large arrangements and many overlapping clips need performance testing on physical phones.
- The audio reader accepts standard little-endian PCM WAV, 16-bit, mono or stereo at 8–192 kHz. Other attachments remain portable but cannot play on the timeline. Sample-rate conversion uses linear interpolation. Changing project tempo moves grid boundaries without stretching the source audio.
- Patterns use one pitched sine voice per clip. There is no full MIDI editor yet. Advanced features including grouped tracks, freezing, bouncing, independent clip pitch and time stretching, automatic crossfades, automation lanes and dedicated full-screen editing remain pending.
