package com.sonora.core.midi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

/**
 * Open Sound Control (OSC) over UDP client for the SONORA Desktop DAW Companion Bridge.
 * Sends real OSC 1.0 formatted binary packets (tempo, detected notes, chord symbols, transport).
 */
class OscBridgeClient {

  fun encodeOscMessage(address: String, vararg args: Any): ByteArray {
    val out = ByteArrayOutputStream()
    writePaddedString(out, address)
    val typeTag = buildString {
      append(',')
      for (arg in args) {
        when (arg) {
          is Int -> append('i')
          is Float -> append('f')
          is String -> append('s')
        }
      }
    }
    writePaddedString(out, typeTag)
    for (arg in args) {
      when (arg) {
        is Int -> out.write(ByteBuffer.allocate(4).putInt(arg).array())
        is Float -> out.write(ByteBuffer.allocate(4).putFloat(arg).array())
        is String -> writePaddedString(out, arg)
      }
    }
    return out.toByteArray()
  }

  suspend fun sendPacket(host: String, port: Int, address: String, vararg args: Any): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val payload = encodeOscMessage(address, *args)
        val inet = InetAddress.getByName(host)
        DatagramSocket().use { socket ->
          val packet = DatagramPacket(payload, payload.size, inet, port)
          socket.send(packet)
        }
      }
    }

  private fun writePaddedString(out: ByteArrayOutputStream, text: String) {
    val bytes = text.toByteArray(Charsets.UTF_8)
    out.write(bytes)
    out.write(0) // null terminator
    val total = bytes.size + 1
    val pad = (4 - (total % 4)) % 4
    repeat(pad) { out.write(0) }
  }
}
