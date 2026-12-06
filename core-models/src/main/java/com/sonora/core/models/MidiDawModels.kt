package com.sonora.core.models

import kotlinx.serialization.Serializable

@Serializable
enum class MidiTransportType(val label: String) {
  USB("USB MIDI"),
  BLUETOOTH("Bluetooth MIDI"),
  VIRTUAL("Internal Bus"),
}

@Serializable
data class MidiDeviceSummary(
  val id: Int,
  val name: String,
  val manufacturer: String,
  val transportType: MidiTransportType,
  val inputPortCount: Int,
  val outputPortCount: Int,
  val isConnected: Boolean = false,
)

@Serializable
data class MidiMessageLog(
  val timestampMs: Long,
  val direction: MidiDirection,
  val statusDescription: String,
  val channel: Int,
  val data1: Int,
  val data2: Int,
  val rawHex: String,
)

@Serializable
enum class MidiDirection {
  IN,
  OUT,
}

@Serializable
data class MidiMappingConfig(
  val sendNotesOnDetect: Boolean = true,
  val sendMidiClock: Boolean = false,
  val receiveTransportControl: Boolean = true,
  val outputChannel: Int = 1,
  val programNumber: Int = 25,
  val pitchBendRangeSemitones: Int = 2,
)

@Serializable
data class DawBridgeConfig(
  val oscEnabled: Boolean = false,
  val oscHost: String = "192.168.1.100",
  val oscPort: Int = 9000,
  val sendTempoOsc: Boolean = true,
  val sendNotesOsc: Boolean = true,
  val sendChordsOsc: Boolean = true,
)

@Serializable
data class AppSettingsSnapshot(
  val a4ReferenceHz: Float = 440f,
  val sampleRateHz: Int = 44100,
  val noiseGateDb: Float = -52f,
  val cloudAiConsentGranted: Boolean = false,
  val showConfidenceBadges: Boolean = true,
  val autoScrollTabs: Boolean = true,
  val showLyricsInTabs: Boolean = true,
  val preferredFlatNotation: Boolean = false,
)
