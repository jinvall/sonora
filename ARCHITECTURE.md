# SONORA — Architecture & Dependency Assessment

## Module Topology
```
:app (Compose M3 UI, Navigation, ViewModels, DI container, App Check)
 ├── :core-models   (Pure domain models, tunings, tab notation, MIDI/DAW contracts)
 ├── :core-dsp      (Pure Kotlin DSP: Cooley-Tukey FFT, YIN pitch, Spectral Flux BPM, Chromagram chords, DP Tab Mapper, Audio-Tab Sync)
 ├── :core-audio    (Android AudioRecord capture, AudioFileDecoder, Karplus-Strong Synth AudioTrack, WavWriter, RealtimeAnalysisPipeline)
 ├── :core-midi     (Android MidiManager USB/BT I/O, SMF .mid binary writer, MusicXML exporter, OSC/UDP DAW bridge)
 ├── :core-database (Room v1->v2 schema & migration, DAOs, Repositories, DataStore settings, JSON Backup/Restore)
 └── :core-ml       (Consent-gated Firebase AI Logic service + Local SpeechRecognizer/LRC lyric alignment)
```

## Dependency & Build Assessment
- **AGP**: `9.1.1` with built-in Kotlin (`2.4.21`), KSP (`2.3.14`), Compose BOM (`2024.09.00`).
- **Persistence**: Room `2.7.0` (KSP) + DataStore Preferences `1.1.7` + `kotlinx-serialization-json` `1.8.0`.
- **Cloud AI (Optional, Consent-Gated)**: Firebase BoM `35.1.0` (`firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`). All dependencies validated via `restricted_check`.
- **Permissions**: Least-privilege `RECORD_AUDIO` (runtime Compose permission request) + `INTERNET` (used only when user consents to Cloud AI or local-LAN OSC bridge) + `MODIFY_AUDIO_SETTINGS`. No broad storage permissions; file import/export uses Storage Access Framework (`OpenDocument` / `CreateDocument`).

## Audio Engine & Threading Design
- Dedicated high-priority audio capture & synthesis coroutines/threads with bounded `FloatArray` ring buffers (`ArrayDeque`/circular array) to avoid GC pauses on audio callbacks.
- Separate processing workers for YIN pitch, FFT/chromagram chord detection, and onset/BPM tracking.
- Never runs DSP or ML inference on the Main/UI thread.

## Platform Limitations & Documented Alternatives
- **VST / AU Plugin Hosting**: Android does not natively support desktop VST2/VST3/AU plugin hosting or arbitrary inter-app audio routing (unlike macOS AUv3). SONORA addresses this via:
  1. Native Android USB & Bluetooth MIDI (`android.media.midi.MidiManager`) for hardware & host DAW control.
  2. Standard MIDI File (`.mid`), MusicXML (`.musicxml`), and 16-bit PCM WAV export.
  3. Open Sound Control (OSC) over UDP (`OscBridgeClient`) + JSON session schema for a lightweight desktop DAW companion bridge.
- **Commercial Lyrics & Stem Separation**: Respects copyright (never fabricates or scrapes commercial lyrics; supports user-provided LRC/text and live speech dictation). Band-pass/spectral-mask isolation is implemented locally for frequency-focused instrument emphasis (Bass, Guitar/Mids, Vocals/Presence, Highs/Percussion) with transparent confidence scoring.
