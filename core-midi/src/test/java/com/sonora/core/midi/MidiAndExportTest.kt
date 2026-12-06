package com.sonora.core.midi

import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.NoteDuration
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabEvent
import com.sonora.core.models.TabMeasure
import com.sonora.core.models.TabNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MidiAndExportTest {

  private fun sampleDocument(title: String): TabDocument {
    val profile = BuiltInTunings.defaultProfiles().first()
    val ev1 = TabEvent(
      id = "e1",
      measureIndex = 0,
      beatInMeasure = 0f,
      startMs = 0L,
      durationMs = 500L,
      rhythmicDuration = NoteDuration.QUARTER,
      notes = listOf(TabNote("n1", stringIndex = 0, fret = 0, midiNote = 40)),
    )
    val ev2 = TabEvent(
      id = "e2",
      measureIndex = 0,
      beatInMeasure = 1f,
      startMs = 500L,
      durationMs = 500L,
      rhythmicDuration = NoteDuration.QUARTER,
      notes = listOf(TabNote("n2", stringIndex = 1, fret = 2, midiNote = 47)),
    )
    return TabDocument(
      id = "doc1",
      title = title,
      instrumentProfileId = profile.id,
      instrumentName = profile.name,
      tuningMidiNotes = profile.tuningMidiNotes,
      tempoBpm = 120f,
      measures = listOf(
        TabMeasure(
          index = 0,
          startMs = 0L,
          durationMs = 2000L,
          tempoBpm = 120f,
          chordLabel = "Em",
          events = listOf(ev1, ev2),
        )
      ),
    )
  }

  @Test
  fun `standard midi exporter produces valid SMF Type 1 header and track`() {
    val doc = sampleDocument("MIDI Test Riff")
    val bytes = StandardMidiExporter.exportToBytes(doc, channel = 1, program = 25)
    assertTrue(bytes.size > 30)
    assertEquals("MThd", String(bytes, 0, 4, Charsets.US_ASCII))
    assertEquals("MTrk", String(bytes, 14, 4, Charsets.US_ASCII))
  }

  @Test
  fun `musicxml and ascii tab exporters include tuning and fret annotations`() {
    val doc = sampleDocument("XML Export")
    val xml = MusicXmlExporter.exportMusicXml(doc)
    assertTrue(xml.contains("<score-partwise version=\"4.0\">"))
    assertTrue(xml.contains("<fret>0</fret>"))

    val ascii = MusicXmlExporter.exportAsciiTab(doc)
    assertTrue(ascii.contains("XML Export"))
    assertTrue(ascii.contains("Measure 1"))
  }

  @Test
  fun `osc bridge encodes 4-byte aligned osc packets`() {
    val client = OscBridgeClient()
    val packet = client.encodeOscMessage("/sonora/status", 120.0f, "A4")
    assertEquals(0, packet.size % 4)
    assertTrue(String(packet, Charsets.UTF_8).startsWith("/sonora/status"))
  }
}
