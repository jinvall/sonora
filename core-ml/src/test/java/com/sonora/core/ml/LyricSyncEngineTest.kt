package com.sonora.core.ml

import com.sonora.core.models.LyricsSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricSyncEngineTest {

  @Test
  fun `lrc parser extracts timestamps and interpolates word spans`() {
    val engine = LocalLyricSyncEngine()
    val lrc = """
      [00:01.50]First line here
      [00:05.00]Second line now
    """.trimIndent()
    val track = engine.parseLrcOrText("Test Lyrics", lrc)
    assertEquals(LyricsSourceType.USER_PROVIDED, track.sourceType)
    assertEquals(2, track.lines.size)
    assertEquals(1500L, track.lines[0].startMs)
    assertEquals(5000L, track.lines[0].endMs)
    assertEquals(3, track.lines[0].words.size)
  }

  @Test
  fun `manual tap sync updates line timestamp and maintains order`() {
    val engine = LocalLyricSyncEngine()
    val track = engine.parseLrcOrText("Tap Test", "Line one\nLine two", bpm = 120f)
    val line2Id = track.lines[1].id
    val updated = engine.stampLineAtTimestamp(track, line2Id, 3400L)
    assertEquals(3400L, updated.lines.first { it.id == line2Id }.startMs)
    assertTrue(updated.lines[0].startMs <= updated.lines[1].startMs)
  }
}
