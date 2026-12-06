package com.sonora.core.midi

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.sonora.core.models.MidiDeviceSummary
import com.sonora.core.models.MidiDirection
import com.sonora.core.models.MidiMessageLog
import com.sonora.core.models.MidiTransportType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

data class IncomingMidiNote(
  val channel: Int,
  val note: Int,
  val velocity: Int,
  val isNoteOn: Boolean,
)

/**
 * Real Android MIDI hardware/virtual controller using [android.media.midi.MidiManager].
 * Supports USB MIDI, Bluetooth MIDI, Note On/Off, Control Change, Program Change,
 * and MIDI Clock / Transport messages.
 */
class AndroidMidiController(private val context: Context) {
  private val midiManager: MidiManager? =
    if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
      context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    } else null

  private val mainHandler = Handler(Looper.getMainLooper())
  private val executor = Executors.newSingleThreadExecutor()

  private var openDevice: MidiDevice? = null
  private var inputPort: MidiInputPort? = null   // Port we send TO external synth/DAW
  private var outputPort: MidiOutputPort? = null // Port we receive FROM external controller

  private val _devices = MutableStateFlow<List<MidiDeviceSummary>>(emptyList())
  val devices: StateFlow<List<MidiDeviceSummary>> = _devices.asStateFlow()

  private val _connectedDeviceId = MutableStateFlow<Int?>(null)
  val connectedDeviceId: StateFlow<Int?> = _connectedDeviceId.asStateFlow()

  private val _logs = MutableStateFlow<List<MidiMessageLog>>(emptyList())
  val logs: StateFlow<List<MidiMessageLog>> = _logs.asStateFlow()

  private val _incomingNotes = MutableSharedFlow<IncomingMidiNote>(extraBufferCapacity = 64)
  val incomingNotes: SharedFlow<IncomingMidiNote> = _incomingNotes.asSharedFlow()

  val isMidiSupported: Boolean
    get() = midiManager != null

  private val deviceCallback = object : MidiManager.DeviceCallback() {
    override fun onDeviceAdded(device: MidiDeviceInfo) {
      refreshDevices()
    }

    override fun onDeviceRemoved(device: MidiDeviceInfo) {
      if (_connectedDeviceId.value == device.id) {
        disconnect()
      }
      refreshDevices()
    }
  }

  private val receiver = object : MidiReceiver() {
    override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
      if (count <= 0) return
      val status = msg[offset].toInt() and 0xFF
      val d1 = if (count > 1) msg[offset + 1].toInt() and 0x7F else 0
      val d2 = if (count > 2) msg[offset + 2].toInt() and 0x7F else 0
      val hex = (0 until minOf(count, 4)).joinToString(" ") { "%02X".format(msg[offset + it]) }
      val cmd = status and 0xF0
      val ch = (status and 0x0F) + 1

      val desc = when (cmd) {
        0x90 -> if (d2 > 0) "Note On ($d1, vel $d2)" else "Note Off ($d1)"
        0x80 -> "Note Off ($d1)"
        0xB0 -> "CC #$d1 = $d2"
        0xC0 -> "Program Change #$d1"
        else -> when (status) {
          0xF8 -> "MIDI Clock"
          0xFA -> "Transport Start"
          0xFB -> "Transport Continue"
          0xFC -> "Transport Stop"
          else -> "MIDI 0x%02X".format(status)
        }
      }

      appendLog(
        MidiMessageLog(
          timestampMs = System.currentTimeMillis(),
          direction = MidiDirection.IN,
          statusDescription = desc,
          channel = ch,
          data1 = d1,
          data2 = d2,
          rawHex = hex,
        )
      )

      if (cmd == 0x90 || cmd == 0x80) {
        val isOn = cmd == 0x90 && d2 > 0
        _incomingNotes.tryEmit(IncomingMidiNote(ch, d1, d2, isOn))
      }
    }
  }

  fun startDiscovery() {
    val mgr = midiManager ?: return
    refreshDevices()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      mgr.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, executor, deviceCallback)
    } else {
      @Suppress("DEPRECATION")
      mgr.registerDeviceCallback(deviceCallback, mainHandler)
    }
  }

  fun stopDiscovery() {
    val mgr = midiManager ?: return
    try {
      mgr.unregisterDeviceCallback(deviceCallback)
    } catch (_: Exception) {
    }
    disconnect()
  }

  fun refreshDevices() {
    val mgr = midiManager ?: run {
      _devices.value = emptyList()
      return
    }
    val rawList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      mgr.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
    } else {
      @Suppress("DEPRECATION")
      mgr.devices.toList()
    }
    _devices.value = rawList.map { info ->
      val props = info.properties
      val name = props.getString(MidiDeviceInfo.PROPERTY_NAME)
        ?: props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
        ?: "MIDI Device #${info.id}"
      val mfg = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: "Generic"
      val transport = when (info.type) {
        MidiDeviceInfo.TYPE_USB -> MidiTransportType.USB
        MidiDeviceInfo.TYPE_BLUETOOTH -> MidiTransportType.BLUETOOTH
        else -> MidiTransportType.VIRTUAL
      }
      MidiDeviceSummary(
        id = info.id,
        name = name,
        manufacturer = mfg,
        transportType = transport,
        inputPortCount = info.inputPortCount,
        outputPortCount = info.outputPortCount,
        isConnected = _connectedDeviceId.value == info.id,
      )
    }
  }

  fun connectToDevice(deviceId: Int, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
    val mgr = midiManager ?: run {
      onResult(false, "Android MIDI service is unavailable on this device.")
      return
    }
    val rawList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      mgr.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
    } else {
      @Suppress("DEPRECATION")
      mgr.devices.toList()
    }
    val info = rawList.firstOrNull { it.id == deviceId } ?: run {
      onResult(false, "Selected MIDI device is no longer available.")
      return
    }

    disconnect()
    mgr.openDevice(
      info,
      { device ->
        if (device == null) {
          onResult(false, "Failed to open MIDI device.")
          return@openDevice
        }
        openDevice = device
        if (info.inputPortCount > 0) {
          inputPort = device.openInputPort(0)
        }
        if (info.outputPortCount > 0) {
          outputPort = device.openOutputPort(0)?.also { it.connect(receiver) }
        }
        _connectedDeviceId.value = info.id
        refreshDevices()
        onResult(true, "Connected to ${info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device"}")
      },
      mainHandler,
    )
  }

  fun disconnect() {
    try {
      outputPort?.disconnect(receiver)
      outputPort?.close()
    } catch (_: Exception) {
    }
    try {
      inputPort?.close()
    } catch (_: Exception) {
    }
    try {
      openDevice?.close()
    } catch (_: Exception) {
    }
    outputPort = null
    inputPort = null
    openDevice = null
    _connectedDeviceId.value = null
    refreshDevices()
  }

  fun sendNoteOn(channel: Int, note: Int, velocity: Int = 96) {
    val ch = (channel - 1).coerceIn(0, 15)
    val bytes = byteArrayOf((0x90 or ch).toByte(), note.coerceIn(0, 127).toByte(), velocity.coerceIn(0, 127).toByte())
    sendRaw(bytes, "Note On ($note, vel $velocity)", channel, note, velocity)
  }

  fun sendNoteOff(channel: Int, note: Int) {
    val ch = (channel - 1).coerceIn(0, 15)
    val bytes = byteArrayOf((0x80 or ch).toByte(), note.coerceIn(0, 127).toByte(), 0)
    sendRaw(bytes, "Note Off ($note)", channel, note, 0)
  }

  fun sendControlChange(channel: Int, controller: Int, value: Int) {
    val ch = (channel - 1).coerceIn(0, 15)
    val bytes = byteArrayOf((0xB0 or ch).toByte(), controller.coerceIn(0, 127).toByte(), value.coerceIn(0, 127).toByte())
    sendRaw(bytes, "CC #$controller = $value", channel, controller, value)
  }

  fun sendProgramChange(channel: Int, program: Int) {
    val ch = (channel - 1).coerceIn(0, 15)
    val bytes = byteArrayOf((0xC0 or ch).toByte(), program.coerceIn(0, 127).toByte())
    sendRaw(bytes, "Program #$program", channel, program, 0)
  }

  fun sendTransportStart() {
    sendRaw(byteArrayOf(0xFA.toByte()), "Transport Start", 0, 0, 0)
  }

  fun sendTransportStop() {
    sendRaw(byteArrayOf(0xFC.toByte()), "Transport Stop", 0, 0, 0)
  }

  fun sendMidiClockTick() {
    sendRaw(byteArrayOf(0xF8.toByte()), "MIDI Clock", 0, 0, 0)
  }

  private fun sendRaw(bytes: ByteArray, desc: String, channel: Int, d1: Int, d2: Int) {
    try {
      inputPort?.send(bytes, 0, bytes.size)
    } catch (_: Exception) {
    }
    val hex = bytes.joinToString(" ") { "%02X".format(it) }
    appendLog(
      MidiMessageLog(
        timestampMs = System.currentTimeMillis(),
        direction = MidiDirection.OUT,
        statusDescription = desc,
        channel = channel,
        data1 = d1,
        data2 = d2,
        rawHex = hex,
      )
    )
  }

  private fun appendLog(entry: MidiMessageLog) {
    val current = _logs.value
    val next = if (current.size >= 80) current.drop(1) + entry else current + entry
    _logs.value = next
  }

  fun clearLogs() {
    _logs.value = emptyList()
  }
}
