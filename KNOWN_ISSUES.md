# Validation limits

- Development builds target ARM64 and x86_64. Android 10 is the minimum. No physical device, USB interface or MIDI controller has been certified.
- This machine lacks /dev/kvm. Device tests must run separately. Host tests cannot establish Android audio routing, interruption behavior or latency.
- The timing calculator uses 48 kHz when stopped and the stream rate during playback. Stop before changing tempo. Disconnect recovery and latency measurement remain pending.
- Production signing, compatibility checks and distribution remain pending. No VST3, FLP, IAA or Audiobus support.
- Phase 3 uses a metronome-only mixer. Song playback, recording, loop ranges and undo history await their underlying systems. Advanced mode exposes stream diagnostics.
- Layout checks used Android 15 emulator window sizes. Physical fold hinges, audio latency and interruption handling on real devices are unverified. Short landscape windows require vertical scrolling.
- Phase 4 stores the settings the app currently edits. Attached audio is available for backup and transfer. Timeline playback and recording are future work.
- Limits are 64 media files and 64 MiB total per project, 1,000 projects and a 4 MiB metadata index. Import rejects files outside the supported schema. Local backups retain one previous index, so very recent changes can be lost on a crash.
- App-private storage is removed by uninstalling. Export first. Android document providers control external writes. Choose a fresh export location because provider writes may be interrupted.
