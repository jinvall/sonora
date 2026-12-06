# Changelog

## [0.1.0] - 2026-12-05
### Added
- Initial multi-module architecture (`core-models`, `core-dsp`, `core-audio`, `core-midi`, `core-database`, `core-ml`, `app`).
- Custom adaptive launcher icon and bundled studio typography (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`).
- Real-time on-device DSP engine (YIN pitch, radix-2 FFT, spectral flux BPM, chromagram chords, DP tab generation, audio-tab synchronization).
- Real-time `AudioRecord` capture, `MediaCodec`/WAV import, Karplus-Strong physical modeling synth & WAV export.
- Room database with schema v1->v2 migration, instrument profile presets, music library, and JSON backup/restore.
- Android `MidiManager` USB/BT MIDI I/O, `.mid` export, MusicXML export, and OSC/UDP DAW bridge.
- Optional consent-gated Firebase AI Logic integration (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` failover).
- Full 8-screen adaptive Material 3 Compose studio UI and automated unit/Robolectric test suite.
