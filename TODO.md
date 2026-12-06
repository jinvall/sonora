# SONORA — Implementation Status & Roadmap

## Completed
- [x] Project metadata, unique applicationId (`com.aistudio.sonora.kxrqmw`), Firebase AI Logic backend provisioning + App Check configuration.
- [x] Custom adaptive launcher icon (`img_launcher_foreground.jpg` + density mipmaps) and bundled Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`).
- [x] Multi-module Gradle architecture (`:core-models`, `:core-dsp`, `:core-audio`, `:core-midi`, `:core-database`, `:core-ml`, `:app`).
- [x] Core domain models, real-time DSP algorithms (Radix-2 FFT, YIN pitch detection, autocorrelation BPM/beat tracking, triad/7th chord recognition, spectral instrument classifier & isolation filter, DP playable fretboard tab generator, audio-to-tab PLL synchronizer).
- [x] Real audio capture/playback/file decoding engine (`AudioRecord`, `AudioTrack`, `MediaExtractor`/`MediaCodec`, `WavWriter`, Karplus-Strong & synth pad synthesis).
- [x] Room database (`v2` with `MIGRATION_1_2`), DataStore preferences, and full JSON library backup/restore.
- [x] Android `MidiManager` USB/BT MIDI I/O, SMF `.mid` export, MusicXML 4.0 export, and OSC/UDP DAW companion bridge.
- [x] Material 3 Compose UI across all 8 screens + adaptive `NavigationRail` / `NavigationBar` / `ModalNavigationDrawer`.
- [x] Consent-gated Firebase AI Logic cloud enhancement (`gemini-4-hydrogen` / `gemini-3.5-flash-lite` fallback) and copyright-safe local lyric sync (`SpeechRecognizer`, LRC parser, tap-to-sync).
- [x] Synthetic signal DSP tests, WAV/synth tests, MIDI/MusicXML export tests, LRC lyric sync tests, Room migration & backup tests, and Robolectric Compose UI navigation tests.

## Platform-Constrained (Documented Alternatives Implemented)
- **Native VST/AU Hosting on Android**: Unsupported by Android OS; implemented via USB/BT MIDI I/O + OSC/UDP DAW Companion Bridge + SMF `.mid`, MusicXML, and `.wav` export.
- **Commercial Copyrighted Lyric Fetching**: Intentionally omitted to comply with copyright; implemented via user-provided LRC/text import, live speech-to-text dictation, and manual tap-to-sync.
