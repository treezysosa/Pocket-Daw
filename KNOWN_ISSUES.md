# Validation limits

- Development builds target ARM64 and x86_64. Android 10 is the minimum. No physical device, USB interface or MIDI controller has been certified.
- This machine lacks /dev/kvm. Device tests must run separately. Host tests cannot establish Android audio routing, interruption behavior or latency.
- The timing calculator uses a 48 kHz reference. It does not measure the connected device.
- Production signing, compatibility checks and distribution remain pending. No VST3, FLP, IAA or Audiobus support.
