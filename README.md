# SONORA

**AI Music Transcription, Live Synchronized Tabs, Precision Chromatic Tuner & Virtual Instrument Studio for Android**

## Building & Testing
- Build APK: `gradle :app:assembleDebug`
- Run all unit & Robolectric tests: `gradle testDebugUnitTest`

## Modules
- `:core-models` — Instrument definitions, tunings, tab notation, chords, lyrics, MIDI/DAW models
- `:core-dsp` — YIN pitch detection, Cooley-Tukey FFT, BPM/onset tracker, chromagram chord recognition, DP fretboard tab mapper, audio-tab synchronizer
- `:core-audio` — `AudioRecord` capture, `MediaCodec`/WAV file decoding, Karplus-Strong `AudioTrack` synthesis, WAV export
- `:core-midi` — `MidiManager` USB/BT MIDI I/O, `.mid` SMF writer, `.musicxml` exporter, OSC/UDP DAW bridge
- `:core-database` — Room persistence with migrations, repositories, DataStore settings, JSON backup/restore
- `:core-ml` — Consent-gated Firebase AI Logic cloud assistant + on-device lyric synchronization
- `:app` — Jetpack Compose Material 3 Expressive dark studio UI across 8 screens
