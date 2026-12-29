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
