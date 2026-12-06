package com.sonora.core.midi

import com.sonora.core.models.TabDocument
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Generates valid Standard MIDI File (SMF Type 1) binary streams from [TabDocument].
 */
object StandardMidiExporter {
  private const val TICKS_PER_QUARTER = 480

  fun exportToBytes(
    document: TabDocument,
    channel: Int = 1,
    program: Int = 25,
  ): ByteArray {
    val trackBytes = buildTrackChunk(document, (channel - 1).coerceIn(0, 15), program.coerceIn(0, 127))
    val out = ByteArrayOutputStream()
    // Header chunk MThd: format=1, ntrks=1, division=480 TPQN
    out.write("MThd".toByteArray(Charsets.US_ASCII))
    writeInt32(out, 6)
    writeInt16(out, 1)
    writeInt16(out, 1)
    writeInt16(out, TICKS_PER_QUARTER)
    out.write(trackBytes)
    return out.toByteArray()
  }

  fun writeToStream(
    outputStream: OutputStream,
    document: TabDocument,
    channel: Int = 1,
    program: Int = 25,
  ) {
    outputStream.write(exportToBytes(document, channel, program))
    outputStream.flush()
  }

  private data class MidiEvent(
    val tick: Long,
    val bytes: ByteArray,
  )

  private fun buildTrackChunk(document: TabDocument, channel: Int, program: Int): ByteArray {
    val events = mutableListOf<MidiEvent>()
    val bpm = document.tempoBpm.coerceIn(40f, 240f)
    val mpqn = (60_000_000.0 / bpm).roundToInt()

    // Tempo Meta-Event FF 51 03 tt tt tt
    events.add(
      MidiEvent(
        tick = 0L,
        bytes = byteArrayOf(
          0xFF.toByte(),
          0x51,
          0x03,
          ((mpqn shr 16) and 0xFF).toByte(),
          ((mpqn shr 8) and 0xFF).toByte(),
          (mpqn and 0xFF).toByte(),
        ),
      )
    )

    // Program Change
    events.add(MidiEvent(0L, byteArrayOf((0xC0 or channel).toByte(), program.toByte())))

    val msPerTick = (60_000.0 / bpm) / TICKS_PER_QUARTER
    for (tabEvent in document.allEvents) {
      val startTick = (tabEvent.startMs / msPerTick).roundToInt().toLong().coerceAtLeast(0L)
      val durTicks = (tabEvent.durationMs / msPerTick).roundToInt().toLong().coerceAtLeast(60L)
      for (note in tabEvent.notes) {
        val midi = note.midiNote.coerceIn(0, 127)
        val vel = note.velocity.coerceIn(1, 127)
        events.add(MidiEvent(startTick, byteArrayOf((0x90 or channel).toByte(), midi.toByte(), vel.toByte())))
        events.add(MidiEvent(startTick + durTicks, byteArrayOf((0x80 or channel).toByte(), midi.toByte(), 0)))
      }
    }

    val sorted = events.sortedBy { it.tick }
    val trackBody = ByteArrayOutputStream()
    var lastTick = 0L
    for (ev in sorted) {
      val delta = (ev.tick - lastTick).coerceAtLeast(0L)
      writeVlq(trackBody, delta)
      trackBody.write(ev.bytes)
      lastTick = ev.tick
    }
    // End of Track Meta-Event FF 2F 00
    writeVlq(trackBody, 0L)
    trackBody.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))

    val bodyBytes = trackBody.toByteArray()
    val chunk = ByteArrayOutputStream()
    chunk.write("MTrk".toByteArray(Charsets.US_ASCII))
    writeInt32(chunk, bodyBytes.size)
    chunk.write(bodyBytes)
    return chunk.toByteArray()
  }

  private fun writeVlq(out: ByteArrayOutputStream, value: Long) {
    var v = value
    val stack = IntArray(5)
    var count = 0
    stack[count++] = (v and 0x7F).toInt()
    v = v ushr 7
    while (v > 0 && count < 5) {
      stack[count++] = ((v and 0x7F) or 0x80).toInt()
      v = v ushr 7
    }
    for (i in count - 1 downTo 0) {
      out.write(stack[i])
    }
  }

  private fun writeInt32(out: ByteArrayOutputStream, v: Int) {
    out.write((v ushr 24) and 0xFF)
    out.write((v ushr 16) and 0xFF)
    out.write((v ushr 8) and 0xFF)
    out.write(v and 0xFF)
  }

  private fun writeInt16(out: ByteArrayOutputStream, v: Int) {
    out.write((v ushr 8) and 0xFF)
    out.write(v and 0xFF)
  }
}
