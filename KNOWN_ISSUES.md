# Validation limits

- Development builds target ARM64 and x86_64. Android 10 is the minimum. No physical device, USB interface or MIDI controller has been certified.
- This machine lacks /dev/kvm. Device tests must run separately. Host tests cannot establish Android audio routing, interruption behavior or latency.
- The timing calculator uses 48 kHz when stopped and the stream rate during playback. Stop before changing tempo. Disconnect recovery and latency measurement remain pending.
- Production signing, compatibility checks and distribution remain pending. No VST3, FLP, IAA or Audiobus support.
- Phase 3 uses a metronome-only mixer. Song playback, recording, loop ranges, undo history and project management await their underlying systems. Advanced mode exposes stream diagnostics.
- Layout checks used Android 15 emulator window sizes. Physical fold hinges, audio latency and interruption handling on real devices are unverified. Short landscape windows require vertical scrolling.
