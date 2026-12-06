package com.sonora.core.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DecodedAudioBuffer(
  val samples: FloatArray,
  val sampleRateHz: Int,
  val durationMs: Long,
  val displayName: String,
)

/**
 * Decodes imported audio files (WAV, MP3, M4A, AAC, FLAC, OGG) into mono normalized FloatArray PCM
 * using native RIFF WAV parsing or Android [MediaExtractor] + [MediaCodec].
 */
class AudioFileDecoder(private val context: Context) {

  suspend fun decodeUri(uri: Uri, displayName: String = "Imported Audio"): DecodedAudioBuffer =
    withContext(Dispatchers.IO) {
      // Fast-path: check if RIFF WAV stream
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val header = ByteArray(12)
        val read = stream.read(header)
        if (read == 12 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
          String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
        ) {
          return@withContext decodeWavFromUri(uri, displayName)
        }
      }
      decodeWithMediaCodec(uri, displayName)
    }

  private fun decodeWavFromUri(uri: Uri, displayName: String): DecodedAudioBuffer {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Unable to open audio URI.")
    if (bytes.size < 44) error("Invalid WAV file.")
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val channels = bb.getShort(22).toInt().coerceAtLeast(1)
    val sampleRate = bb.getInt(24).coerceAtLeast(8000)
    val bitsPerSample = bb.getShort(34).toInt().coerceAtLeast(8)

    // Locate 'data' chunk
    var pos = 12
    var dataOffset = 44
    var dataSize = bytes.size - 44
    while (pos + 8 <= bytes.size) {
      val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
      val chunkSize = bb.getInt(pos + 4)
      if (chunkId == "data") {
        dataOffset = pos + 8
        dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
        break
      }
      pos += 8 + chunkSize + (chunkSize and 1)
    }

    val bytesPerFrame = channels * (bitsPerSample / 8)
    val frameCount = (dataSize / bytesPerFrame).coerceAtLeast(0)
    val out = FloatArray(frameCount)
    var offset = dataOffset
    for (i in 0 until frameCount) {
      var monoSum = 0f
      for (ch in 0 until channels) {
        val sample = when (bitsPerSample) {
          16 -> bb.getShort(offset) / 32768f
          8 -> ((bytes[offset].toInt() and 0xFF) - 128) / 128f
          else -> bb.getShort(offset) / 32768f
        }
        monoSum += sample
        offset += (bitsPerSample / 8)
      }
      out[i] = (monoSum / channels).coerceIn(-1f, 1f)
    }
    val durationMs = (frameCount * 1000L) / sampleRate
    return DecodedAudioBuffer(out, sampleRate, durationMs, displayName)
  }

  private fun decodeWithMediaCodec(uri: Uri, displayName: String): DecodedAudioBuffer {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(context, uri, null)
      var trackIdx = -1
      var format: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val f = extractor.getTrackFormat(i)
        val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          trackIdx = i
          format = f
          break
        }
      }
      if (trackIdx < 0 || format == null) {
        error("No audio track found in selected file.")
      }
      extractor.selectTrack(trackIdx)
      val mime = format.getString(MediaFormat.KEY_MIME)!!
      var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

      val codec = MediaCodec.createDecoderByType(mime)
      codec.configure(format, null, null, 0)
      codec.start()

      val pcmOut = ByteArrayOutputStream()
      val info = MediaCodec.BufferInfo()
      var inputDone = false
      var outputDone = false
      val maxBytes = 48000 * 2 * 2 * 180 // Cap at ~180s to stay safe on memory

      try {
        while (!outputDone && pcmOut.size() < maxBytes) {
          if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(10_000L)
            if (inIdx >= 0) {
              val inBuf = codec.getInputBuffer(inIdx)!!
              val sampleSize = extractor.readSampleData(inBuf, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }

          val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
          if (outIdx >= 0) {
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && info.size > 0) {
              val chunk = ByteArray(info.size)
              outBuf.position(info.offset)
              outBuf.get(chunk)
              pcmOut.write(chunk)
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            val outFmt = codec.outputFormat
            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
              sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
              channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            }
          }
        }
      } finally {
        codec.stop()
        codec.release()
      }

      val rawBytes = pcmOut.toByteArray()
      val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
      val totalFrames = rawBytes.size / (2 * channelCount)
      val mono = FloatArray(totalFrames)
      for (i in 0 until totalFrames) {
        var sum = 0f
        for (ch in 0 until channelCount) {
          sum += bb.short / 32768f
        }
        mono[i] = (sum / channelCount).coerceIn(-1f, 1f)
      }
      val durationMs = (totalFrames * 1000L) / sampleRate.coerceAtLeast(8000)
      return DecodedAudioBuffer(mono, sampleRate, durationMs, displayName)
    } finally {
      extractor.release()
    }
  }
}
