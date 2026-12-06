package com.sonora.core.midi

import com.sonora.core.models.MusicTheory
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabTechnique

/**
 * Exports [TabDocument] to MusicXML 4.0 (widely supported by Guitar Pro, MuseScore, Finale, Sibelius,
 * and DAW notation engines) and human-readable ASCII tablature.
 */
object MusicXmlExporter {

  fun exportMusicXml(document: TabDocument): String {
    val sb = StringBuilder()
    sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    sb.appendLine("""<score-partwise version="4.0">""")
    sb.appendLine("""  <work><work-title>${escapeXml(document.title)}</work-title></work>""")
    sb.appendLine("""  <part-list>""")
    sb.appendLine("""    <score-part id="P1"><part-name>${escapeXml(document.instrumentName)}</part-name></score-part>""")
    sb.appendLine("""  </part-list>""")
    sb.appendLine("""  <part id="P1">""")

    val stringCount = document.tuningMidiNotes.size.coerceAtLeast(1)
    document.measures.forEachIndexed { idx, measure ->
      sb.appendLine("""    <measure number="${idx + 1}">""")
      if (idx == 0) {
        sb.appendLine("""      <attributes>""")
        sb.appendLine("""        <divisions>4</divisions>""")
        sb.appendLine("""        <time><beats>${measure.timeSignatureNumerator}</beats><beat-type>${measure.timeSignatureDenominator}</beat-type></time>""")
        sb.appendLine("""        <clef><sign>TAB</sign><line>5</line></clef>""")
        sb.appendLine("""        <staff-details>""")
        sb.appendLine("""          <staff-lines>$stringCount</staff-lines>""")
        // MusicXML line 1 is lowest string
        document.tuningMidiNotes.forEachIndexed { sIdx, midi ->
          val step = MusicTheory.NOTE_NAMES_SHARP[midi % 12].first()
          val alter = if (MusicTheory.NOTE_NAMES_SHARP[midi % 12].contains("#")) 1 else 0
          val octave = (midi / 12) - 1
          sb.appendLine("""          <staff-tuning line="${sIdx + 1}">""")
          sb.appendLine("""            <tuning-step>$step</tuning-step>""")
          if (alter != 0) sb.appendLine("""            <tuning-alter>$alter</tuning-alter>""")
          sb.appendLine("""            <tuning-octave>$octave</tuning-octave>""")
          sb.appendLine("""          </staff-tuning>""")
        }
        sb.appendLine("""        </staff-details>""")
        sb.appendLine("""      </attributes>""")
        sb.appendLine("""      <direction placement="above"><sound tempo="${measure.tempoBpm.toInt()}"/></direction>""")
      }

      if (!measure.chordLabel.isNullOrBlank()) {
        val root = measure.chordLabel!!.first().toString()
        sb.appendLine("""      <harmony><root><root-step>$root</root-step></root><kind text="${escapeXml(measure.chordLabel!!)}">major</kind></harmony>""")
      }

      if (measure.events.isEmpty()) {
        sb.appendLine("""      <note><rest/><duration>16</duration><type>whole</type></note>""")
      } else {
        for (ev in measure.events) {
          val xmlDur = (ev.rhythmicDuration.beats * 4).toInt().coerceIn(1, 16)
          val xmlType = when (ev.rhythmicDuration) {
            com.sonora.core.models.NoteDuration.WHOLE -> "whole"
            com.sonora.core.models.NoteDuration.HALF -> "half"
            com.sonora.core.models.NoteDuration.QUARTER,
            com.sonora.core.models.NoteDuration.DOTTED_QUARTER -> "quarter"
            com.sonora.core.models.NoteDuration.EIGHTH -> "eighth"
            com.sonora.core.models.NoteDuration.SIXTEENTH -> "16th"
          }
          ev.notes.forEachIndexed { noteIdx, note ->
            val pitchClass = MusicTheory.NOTE_NAMES_SHARP[note.midiNote % 12]
            val step = pitchClass.first()
            val alter = if (pitchClass.contains("#")) 1 else 0
            val octave = (note.midiNote / 12) - 1
            val xmlString = (stringCount - note.stringIndex).coerceIn(1, stringCount)
            sb.appendLine("""      <note>""")
            if (noteIdx > 0) sb.appendLine("""        <chord/>""")
            sb.appendLine("""        <pitch><step>$step</step>${if (alter != 0) "<alter>$alter</alter>" else ""}<octave>$octave</octave></pitch>""")
            sb.appendLine("""        <duration>$xmlDur</duration>""")
            sb.appendLine("""        <type>$xmlType</type>""")
            sb.appendLine("""        <notations><technical><string>$xmlString</string><fret>${note.fret}</fret></technical></notations>""")
            sb.appendLine("""      </note>""")
          }
        }
      }
      sb.appendLine("""    </measure>""")
    }

    sb.appendLine("""  </part>""")
    sb.appendLine("""</score-partwise>""")
    return sb.toString()
  }

  fun exportAsciiTab(document: TabDocument): String {
    val sb = StringBuilder()
    sb.appendLine("${document.title} — ${document.instrumentName}")
    sb.appendLine("Tempo: ${document.tempoBpm.toInt()} BPM | Key: ${document.keySignature} | Time: ${document.timeSignatureNumerator}/${document.timeSignatureDenominator}")
    sb.appendLine()

    val stringCount = document.tuningMidiNotes.size
    for (measure in document.measures) {
      val lines = Array(stringCount) { sIdx ->
        val label = MusicTheory.midiToPitchClassName(document.tuningMidiNotes[sIdx]).padEnd(2, ' ')
        StringBuilder("$label|")
      }
      if (measure.events.isEmpty()) {
        for (s in 0 until stringCount) lines[s].append("--------")
      } else {
        for (ev in measure.events) {
          val colWidth = 4
          for (s in 0 until stringCount) {
            val note = ev.notes.firstOrNull { it.stringIndex == s }
            val cell = if (note != null) {
              val tech = when (note.technique) {
                TabTechnique.HAMMER_ON -> "h"
                TabTechnique.PULL_OFF -> "p"
                TabTechnique.SLIDE_UP -> "/"
                TabTechnique.SLIDE_DOWN -> "\\"
                TabTechnique.BEND -> "b"
                TabTechnique.VIBRATO -> "~"
                else -> ""
              }
              "${note.fret}$tech".padEnd(colWidth, '-')
            } else {
              "-".repeat(colWidth)
            }
            lines[s].append(cell)
          }
        }
      }
      sb.appendLine("Measure ${measure.index + 1}${measure.chordLabel?.let { " [$it]" } ?: ""}")
      // Display highest pitched string at top
      for (s in stringCount - 1 downTo 0) {
        sb.appendLine("${lines[s]}|")
      }
      sb.appendLine()
    }
    return sb.toString()
  }

  private fun escapeXml(input: String): String =
    input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
