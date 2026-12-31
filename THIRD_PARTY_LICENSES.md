# Dependency inventory

| Component | Use | License and source |
|---|---|---|
| Oboe 1.9.3 | Android audio output | [Apache 2.0](https://github.com/google/oboe/blob/1.9.3/LICENSE) |
| Kotlin 2.1.20 | Standard library and build plugins | [Apache 2.0](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) |
| AndroidX Activity, Compose Material 3 and AndroidX Test | Android UI and testing | [Apache 2.0](https://source.android.com/docs/setup/about/licenses) |
| Gradle 8.11.1 wrapper | Build launcher | [Apache 2.0](https://github.com/gradle/gradle/blob/v8.11.1/LICENSE) |
| JUnit 4 | Test only | [EPL 1.0](https://junit.org/junit4/license.html) |
| Android NDK libc++ | Native runtime | [Apache 2.0 with LLVM exceptions](https://libcxx.llvm.org/) |

No bundled recordings, musical works or third-party presets. Before distribution review the resolved release runtime classpath, include applicable notices and license texts, and record provenance for each future sound pack.

Phase 8 uses original oscillator, percussion, filter, sample analysis and playback code. The built-in pluck is synthesized in memory. The starter patch settings and Meridian program models use no external samples, SoundFonts or third-party DSP dependencies.

## Phase 9 factory sound provenance

The 950 Prism configurations are defined in engine/src/main/kotlin/studio/pocket/Sounds.kt. The 250 WAVs under app/src/main/assets/drums are original synthesized one-shots. No commercial samples, external recordings, downloaded sound banks or third-party preset files were used. Run `python3 tools/drums.py` from the repository root with NumPy installed to regenerate the samples. NumPy is an optional build-time authoring tool under the [BSD 3-Clause license](https://numpy.org/doc/stable/license.html) and is absent from the APK. The Android build uses the committed WAVs directly.

Phase 10 adds original C++ DSP, Kotlin control models and generated test signals. No new runtime libraries, impulse responses, recordings, third-party plugins or preset packs are included.

Phase 11 uses original mixer, routing, delay alignment and PCM WAV writer code. It adds no external runtime assets, plugins or library dependencies.

Phase 12 uses Android AudioRecord, the existing Oboe dependency, original monitoring and take management code, and programmatically generated test tones. No new external recordings, codecs or libraries are bundled.

## Phase 13 offline stretch

The Android native library compiles the following unmodified upstream headers under engine/native/vendor. The MIT notices are included under assets/licenses in the APK.

- [Signalsmith Stretch 1.4.0](https://github.com/Signalsmith-Audio/signalsmith-stretch/tree/a670068d9aeb64913331d5cc29337b19a457a7df) provides pitch shifting, formant compensation and time stretching. [MIT notice](app/src/main/assets/licenses/signalsmith-stretch.txt)
- [Signalsmith Linear 0.6.4](https://github.com/Signalsmith-Audio/linear/tree/de55e6a50ffcf6f8f43f649692d94691c7025151) provides the FFT and STFT headers required by Stretch. [MIT notice](app/src/main/assets/licenses/signalsmith-linear.txt)

## Phase 14 performance

Uses the Android MIDI framework, existing Compose and Oboe dependencies, project instruments and original performance code. No additional sound packs, MIDI files or libraries are bundled.

## Phase 15 automation

The lane model, curve interpolation, timing map, drawing controls and native processing changes are original project code. MIDI output uses the existing Android MIDI framework. This phase adds no third-party dependencies or media.

## Phase 16 plugins

The SDK, Lumen and Ember DSP are original project code. WAV sharing uses AndroidX Core FileProvider via the existing AndroidX dependencies (Apache 2.0). Steinberg VST3 and AAP documentation informed the compatibility review. Neither SDK, third-party plugin binaries nor external presets are included.

## Phase 17 analysis and mastering

Original project implementations of the FFT, scope, stereo visualization, tuning, loudness filters, interpolator and monitoring queue. Measurement references include [ITU-R BS.1770](https://www.itu.int/rec/R-REC-BS.1770) and [EBU Tech 3342](https://tech.ebu.ch/publications/tech3342). FFmpeg ebur128 was used as an external development check. No FFmpeg code, media or libraries ship in the app.

## Phase 18 delivery

- [Jump3r 1.0.5](https://repo.maven.apache.org/maven2/de/sciss/jump3r/1.0.5/) is the Java LAME port used for MP3 encoding under LGPL 2.1. The APK includes the library source archive and license under assets/licenses. To replace or modify the library, build the sources, substitute the local JAR dependency in engine/build.gradle.kts and rebuild the app using the README. Modification and reverse engineering for debugging such modifications are permitted under the LGPL.
- [ZXing Core 3.5.3](https://github.com/zxing/zxing/tree/zxing-3.5.3) by the ZXing authors handles QR encoding and decoding under Apache 2.0. License included in assets/licenses.
- Android supplies MediaCodec, MediaMuxer, TLS, Keystore and service discovery. FFmpeg was used only for independent MP3 validation.

## Phase 19 personalization

Theme colors, session patterns, notebook and tutorial text are original project content. No new third-party assets or dependencies were added. Retro theme names describe color schemes. No console artwork, logos, samples or game content are included.

## Phase 20 package inventory

The local release dependency metadata yielded 86 distinct Maven coordinates. The snapshot is included as assets/licenses/runtime.txt alongside the LGPL source archive, Apache terms, Signalsmith notices and LLVM C++ runtime notices from NDK 27.2.12479018 NOTICE.toolchain. The themed launcher mark uses original vector geometry. Android bundletool 1.17.2 was used for validation only. Regenerate the inventory when changing dependencies and review it against the final distribution build.

## Phase 21 navigation

The tab drawings and arrangement preview are original Compose geometry. Header and shortcut icons use the existing Apache-licensed AndroidX Material icons. No new dependencies or third-party audio assets were added.

## Phase 22 audio performance

The mixer changes, playback policy and benchmark fixtures are original project code. The telemetry uses the C++ standard library and the existing Oboe dependency. No additional libraries or sound assets were introduced.

## Phase 23 sample memory

The PCM reader, waveform analysis changes and benchmark are original project code. They use the existing C++ runtime, platform file APIs and Android LruCache. No new dependencies or third-party samples were added.

## Phase 24

The editor changes use existing Compose dependencies. No additional third-party code or assets were added.

## Phase 25

Beat starters and chords reuse the existing project templates and keyboard voicings. No new third-party assets or dependencies.

## Phase 26

The layout uses existing Compose components, Material icons and original Canvas drawing code. No new dependencies or assets.

## Phase 27

The vocal presets use the existing internal effects. No new dependencies, recordings or third-party assets were added.

The full-color Pocket DAW launcher artwork is an AI adaptation of the image supplied by the project owner.

## Phase 28

Sound indexing, preview caching and kit building use existing platform APIs and project assets. No new dependencies or factory content.

## Phase 29

Beat tools reuse the existing instruments and project sounds. No new third-party assets or dependencies.

## Phase 30

Piano Roll edits use project code, platform preferences and Compose Canvas. No third-party assets or dependencies were added.

## Phase 31

Playlist editing and visualization reuse the existing local WAV analyzer, Kotlin and Compose. No new assets or third-party dependencies.
