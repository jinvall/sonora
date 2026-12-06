# SONORA — Overview

**SONORA** is an offline-first Android AI music transcription, live synchronized tablature, precision chromatic tuning, virtual instrument, and DAW/MIDI companion platform.

## Core Capabilities
1. **Ambient & File Listening (`Listen`)**: Real-time microphone capture (`AudioRecord`), imported audio file decoding (`MediaExtractor`/`MediaCodec` + WAV), hardware input selection (built-in, USB audio interfaces, Bluetooth), continuous YIN + FFT pitch tracking, spectral-flux BPM & beat phase tracking, chromagram chord & key detection, and timbre-based instrument identification with explicit confidence indicators.
2. **Playable Tab Generation & Live Sync (`Live Tabs`)**: Dynamic-programming fretboard optimization across 6/7/8-string guitars, 4/5/6-string basses, ukulele, and custom tunings; expressive techniques (hammer-on, pull-off, slide, bend, vibrato, palm mute, harmonic, open strings); alternative playable fingerings; manual note/fret editing; Karplus-Strong / additive audio playback; and real-time audio-to-tab cursor synchronization with manual offset control.
3. **Vocal & Lyric Sync (`Lyrics`)**: On-device live speech-to-text dictation (`SpeechRecognizer`), LRC/timestamped lyric import, manual tap-to-sync word/line alignment, copyright-safe user-provided lyrics workflow, and explicit unavailability/uncertainty notices (never fabricates lyrics).
4. **Pro Chromatic Tuner (`Tuner`)**: Hybrid YIN + FFT harmonic validation, adjustable A4 reference (415–465 Hz, default 440 Hz), auto-string or manual-string targeting across all instrument presets, cent deviation gauge, clipping/noise floor alerts, and stability history.
5. **Instrument Profiles (`Instruments`)**: Persistent profile CRUD (create, edit, duplicate, delete, set active/default) covering tuning, string count, notation style, playing position, difficulty, and MIDI/effects config.
6. **Music Library (`Library`)**: Offline Room persistence for transcription sessions, favorite riffs/chords/tabs, search, tag/instrument filtering, and JSON backup/restore.
7. **DAW / MIDI & Virtual Instrument (`DAW / MIDI`)**: Android `MidiManager` USB & Bluetooth MIDI I/O, MIDI monitor, Clock/CC/Program Change routing, Standard MIDI File (`.mid`) export, MusicXML export, WAV audio export, and documented OSC/UDP desktop DAW bridge protocol.
8. **Optional Cloud AI Enhancement**: Consent-gated Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` fallback) for transcription refinement and fingering suggestions; strictly disabled unless explicitly enabled by the user.
