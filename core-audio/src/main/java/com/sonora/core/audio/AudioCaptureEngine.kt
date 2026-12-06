package com.sonora.core.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import com.sonora.core.models.AudioDeviceInfoModel
import com.sonora.core.models.AudioInputSourceType
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bounded lock-free-friendly float ring buffer for real-time audio capture.
 * Pre-allocated at construction so the audio thread performs zero heap allocations.
 */
class AudioRingBuffer(val capacity: Int) {
  private val buffer = FloatArray(capacity)
  private var writePos = 0L
  private val lock = Any()

  fun write(samples: FloatArray, length: Int) {
    synchronized(lock) {
      for (i in 0 until length) {
        buffer[(writePos % capacity).toInt()] = samples[i]
        writePos++
      }
    }
  }

  fun readLatest(dest: FloatArray): Int {
    synchronized(lock) {
      val available = minOf(dest.size.toLong(), writePos).toInt()
      if (available == 0) return 0
      val start = writePos - available
      for (i in 0 until available) {
        dest[i] = buffer[((start + i) % capacity).toInt()]
      }
      return available
    }
  }

  fun clear() {
    synchronized(lock) {
      buffer.fill(0f)
      writePos = 0L
    }
  }
}

/**
 * Real-time microphone / USB audio interface capture engine using Android [AudioRecord].
 * Uses dedicated high-priority audio thread and bounded ring buffer.
 */
class AudioCaptureEngine(private val context: Context) {
  private val isRunning = AtomicBoolean(false)
  private val isRecordingToFile = AtomicBoolean(false)
  private var captureThread: Thread? = null
  private var audioRecord: AudioRecord? = null
  private val ringBuffer = AudioRingBuffer(capacity = 48000 * 4)

  private val recordedChunks = ArrayList<ShortArray>()
  private var recordedSampleRate = 44100

  fun listInputDevices(): List<AudioDeviceInfoModel> {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
    val mapped = devices.mapIndexed { idx, info ->
      val type = when (info.type) {
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_USB_HEADSET -> AudioInputSourceType.USB_INTERFACE
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioInputSourceType.BLUETOOTH
        else -> AudioInputSourceType.MICROPHONE
      }
      val label = buildString {
        append(info.productName?.toString()?.takeIf { it.isNotBlank() } ?: type.label)
        if (type == AudioInputSourceType.USB_INTERFACE) append(" (USB)")
      }
      AudioDeviceInfoModel(
        id = info.id,
        name = label,
        sourceType = type,
        sampleRates = info.sampleRates.toList().ifEmpty { listOf(44100, 48000) },
        isDefault = idx == 0,
      )
    }
    return if (mapped.isNotEmpty()) mapped
    else listOf(
      AudioDeviceInfoModel(
        id = -1,
        name = "Built-in Microphone",
        sourceType = AudioInputSourceType.MICROPHONE,
        sampleRates = listOf(44100, 48000),
        isDefault = true,
      )
    )
  }

  @SuppressLint("MissingPermission")
  fun startCapture(
    sampleRateHz: Int = 44100,
    preferredDeviceId: Int? = null,
    onFrameError: (String) -> Unit = {},
  ): Boolean {
    if (isRunning.get()) return true

    val minBufBytes = AudioRecord.getMinBufferSize(
      sampleRateHz,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    )
    if (minBufBytes <= 0) {
      onFrameError("Audio hardware does not support $sampleRateHz Hz mono PCM.")
      return false
    }

    val bufferBytes = maxOf(minBufBytes * 2, 4096 * 2)
    val audioSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      MediaRecorder.AudioSource.UNPROCESSED
    } else {
      MediaRecorder.AudioSource.VOICE_RECOGNITION
    }

    val recorder = try {
      val candidate = AudioRecord(
        audioSource,
        sampleRateHz,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufferBytes,
      )
      if (candidate.state == AudioRecord.STATE_INITIALIZED) candidate
      else {
        candidate.release()
        AudioRecord(
          MediaRecorder.AudioSource.MIC,
          sampleRateHz,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferBytes,
        )
      }
    } catch (se: SecurityException) {
      onFrameError("Microphone permission is required to listen to live audio.")
      return false
    } catch (e: Exception) {
      onFrameError(e.localizedMessage ?: "Failed to initialize AudioRecord.")
      return false
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onFrameError("Unable to initialize microphone input.")
      return false
    }

    if (preferredDeviceId != null && preferredDeviceId >= 0) {
      val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      val target = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .firstOrNull { it.id == preferredDeviceId }
      if (target != null) {
        recorder.setPreferredDevice(target)
      }
    }

    ringBuffer.clear()
    recordedSampleRate = sampleRateHz
    audioRecord = recorder
    isRunning.set(true)
    recorder.startRecording()

    captureThread = Thread({
      Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
      val readShorts = ShortArray(1024)
      val floatBuf = FloatArray(1024)
      while (isRunning.get()) {
        val read = recorder.read(readShorts, 0, readShorts.size)
        if (read > 0) {
          for (i in 0 until read) {
            floatBuf[i] = readShorts[i] / 32768f
          }
          ringBuffer.write(floatBuf, read)
          if (isRecordingToFile.get()) {
            synchronized(recordedChunks) {
              recordedChunks.add(readShorts.copyOf(read))
            }
          }
        } else if (read < 0) {
          onFrameError("Audio capture read error ($read).")
          break
        }
      }
    }, "SonoraAudioCapture").apply { start() }

    return true
  }

  fun readLatestWindow(dest: FloatArray): Int = ringBuffer.readLatest(dest)

  fun startRecordingSession() {
    synchronized(recordedChunks) { recordedChunks.clear() }
    isRecordingToFile.set(true)
  }

  fun stopRecordingAndSave(outputFile: File): File? {
    isRecordingToFile.set(false)
    val snapshot = synchronized(recordedChunks) {
      val copy = recordedChunks.toList()
      recordedChunks.clear()
      copy
    }
    if (snapshot.isEmpty()) return null
    val totalSamples = snapshot.sumOf { it.size }
    val floats = FloatArray(totalSamples)
    var pos = 0
    for (chunk in snapshot) {
      for (s in chunk) {
        floats[pos++] = s / 32768f
      }
    }
    WavWriter.writePcm16MonoToFile(outputFile, floats, recordedSampleRate)
    return outputFile
  }

  fun stopCapture() {
    isRunning.set(false)
    isRecordingToFile.set(false)
    try {
      captureThread?.join(400)
    } catch (_: InterruptedException) {
    }
    captureThread = null
    try {
      audioRecord?.stop()
    } catch (_: Exception) {
    }
    try {
      audioRecord?.release()
    } catch (_: Exception) {
    }
    audioRecord = null
  }
}
