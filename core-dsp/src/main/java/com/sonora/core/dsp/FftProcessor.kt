package com.sonora.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * In-place radix-2 Cooley-Tukey FFT processor with precomputed Hann window and twiddle tables.
 * Designed for deterministic, allocation-free execution inside real-time DSP workers.
 */
class FftProcessor(val size: Int) {
  init {
    require(size > 0 && (size and (size - 1)) == 0) { "FFT size must be a power of 2, got $size" }
  }

  private val window = FloatArray(size) { i ->
    (0.5 * (1.0 - cos(2.0 * PI * i / (size - 1)))).toFloat()
  }
  private val cosTable = DoubleArray(size / 2) { k -> cos(-2.0 * PI * k / size) }
  private val sinTable = DoubleArray(size / 2) { k -> sin(-2.0 * PI * k / size) }

  private val real = DoubleArray(size)
  private val imag = DoubleArray(size)

  fun computeMagnitudeSpectrum(
    samples: FloatArray,
    offset: Int = 0,
    outMagnitudes: FloatArray = FloatArray(size / 2),
  ): FloatArray {
    val available = (samples.size - offset).coerceAtLeast(0).coerceAtMost(size)
    for (i in 0 until available) {
      real[i] = (samples[offset + i] * window[i]).toDouble()
      imag[i] = 0.0
    }
    for (i in available until size) {
      real[i] = 0.0
      imag[i] = 0.0
    }

    fftInPlace(real, imag)

    val half = minOf(size / 2, outMagnitudes.size)
    val scale = 2.0 / size
    for (i in 0 until half) {
      outMagnitudes[i] = (hypot(real[i], imag[i]) * scale).toFloat()
    }
    return outMagnitudes
  }

  private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
      var bit = n shr 1
      while ((j and bit) != 0) {
        j = j xor bit
        bit = bit shr 1
      }
      j = j xor bit
      if (i < j) {
        val tr = re[i]
        val ti = im[i]
        re[i] = re[j]
        im[i] = im[j]
        re[j] = tr
        im[j] = ti
      }
    }

    var len = 2
    while (len <= n) {
      val halfLen = len shr 1
      val step = n / len
      var i = 0
      while (i < n) {
        var k = 0
        var tableIdx = 0
        while (k < halfLen) {
          val cosVal = cosTable[tableIdx]
          val sinVal = sinTable[tableIdx]
          val idx1 = i + k
          val idx2 = idx1 + halfLen
          val tRe = re[idx2] * cosVal - im[idx2] * sinVal
          val tIm = re[idx2] * sinVal + im[idx2] * cosVal
          re[idx2] = re[idx1] - tRe
          im[idx2] = im[idx1] - tIm
          re[idx1] += tRe
          im[idx1] += tIm
          k++
          tableIdx += step
        }
        i += len
      }
      len = len shl 1
    }
  }
}
