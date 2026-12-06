package com.sonora.core.audio

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes standard 16-bit PCM RIFF WAV files for recordings and stem/tab audio exports. */
object WavWriter {

  fun writePcm16Mono(
    outputStream: OutputStream,
    samples: FloatArray,
    sampleRateHz: Int = 44100,
  ) {
    val byteRate = sampleRateHz * 2
    val dataSize = samples.size * 2
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(36 + dataSize)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16) // PCM chunk size
    header.putShort(1) // PCM format
    header.putShort(1) // Mono
    header.putInt(sampleRateHz)
    header.putInt(byteRate)
    header.putShort(2) // Block align
    header.putShort(16) // Bits per sample
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(dataSize)
    outputStream.write(header.array())

    val pcmBuffer = ByteArray(4096)
    var outIdx = 0
    for (s in samples) {
      val clamped = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
      pcmBuffer[outIdx++] = (clamped.toInt() and 0xFF).toByte()
      pcmBuffer[outIdx++] = ((clamped.toInt() shr 8) and 0xFF).toByte()
      if (outIdx == pcmBuffer.size) {
        outputStream.write(pcmBuffer)
        outIdx = 0
      }
    }
    if (outIdx > 0) {
      outputStream.write(pcmBuffer, 0, outIdx)
    }
    outputStream.flush()
  }

  fun writePcm16MonoToFile(file: File, samples: FloatArray, sampleRateHz: Int = 44100) {
    file.parentFile?.mkdirs()
    FileOutputStream(file).use { fos ->
      writePcm16Mono(fos, samples, sampleRateHz)
    }
  }
}
