package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface SonoraRoute {
  @Serializable data object Listen : SonoraRoute
  @Serializable data object LiveTabs : SonoraRoute
  @Serializable data object Lyrics : SonoraRoute
  @Serializable data object Tuner : SonoraRoute
  @Serializable data object Instruments : SonoraRoute
  @Serializable data object Library : SonoraRoute
  @Serializable data object DawMidi : SonoraRoute
  @Serializable data object Settings : SonoraRoute
}

enum class SonoraDestination(
  val route: SonoraRoute,
  val label: String,
  val shortLabel: String,
) {
  LISTEN(SonoraRoute.Listen, "Listen", "Listen"),
  LIVE_TABS(SonoraRoute.LiveTabs, "Live Tabs", "Tabs"),
  LYRICS(SonoraRoute.Lyrics, "Lyrics", "Lyrics"),
  TUNER(SonoraRoute.Tuner, "Tuner", "Tuner"),
  INSTRUMENTS(SonoraRoute.Instruments, "Instruments", "Profile"),
  LIBRARY(SonoraRoute.Library, "Library", "Library"),
  DAW_MIDI(SonoraRoute.DawMidi, "DAW / MIDI", "DAW"),
  SETTINGS(SonoraRoute.Settings, "Settings", "Settings"),
}
