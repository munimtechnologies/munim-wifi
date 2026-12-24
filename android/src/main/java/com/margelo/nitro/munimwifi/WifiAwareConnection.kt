package com.margelo.nitro.munimwifi

import java.io.IOException
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One TCP connection over a Wi-Fi Aware data path. Reads on its own thread,
 * writes in order on another, and reports its end exactly once.
 */
internal class WifiAwareConnection(
  val id: String,
  val sessionId: String,
  val peerId: String?,
  private val socket: Socket,
  private val emit: (WifiAwareEvent) -> Unit,
  private val onClosed: (WifiAwareConnection) -> Unit,
) {
  private val closed = AtomicBoolean(false)
  private val writer = Executors.newSingleThreadExecutor { task -> Thread(task, "munim-wifi-aware-write") }
  private val openedAt = System.nanoTime()

  val peerAddress: String? get() = socket.inetAddress?.hostAddress
  val peerPort: Int get() = socket.port
  val activeSeconds: Double get() = (System.nanoTime() - openedAt) / 1_000_000_000.0

  /** Starts reading; call after the connection was announced so events stay in order. */
  fun start() {
    Thread({ readLoop() }, "munim-wifi-aware-read").start()
  }

  private fun readLoop() {
    val buffer = ByteArray(READ_BUFFER_BYTES)
    try {
      val input = socket.getInputStream()
      while (!closed.get()) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        emit(awareEvent(
          WifiAwareEventType.CONNECTIONDATA,
          sessionId,
          peerId = peerId,
          connectionId = id,
          data = buffer.copyOf(count),
        ))
      }
      finish(clean = true, message = null)
    } catch (error: IOException) {
      finish(clean = false, message = error.message)
    }
  }

  fun send(data: ByteArray, onDone: (WifiOperationOutcome) -> Unit) {
    try {
      writer.execute {
        try {
          socket.getOutputStream().apply {
            write(data)
            flush()
          }
          onDone(WifiSupport.success(id))
        } catch (error: IOException) {
          onDone(WifiSupport.failure("sending failed: ${error.message}"))
        }
      }
    } catch (_: RejectedExecutionException) {
      onDone(WifiSupport.failure("the connection is closed"))
    }
  }

  fun close() = finish(clean = true, message = null)

  private fun finish(clean: Boolean, message: String?) {
    if (!closed.compareAndSet(false, true)) return
    try {
      socket.close()
    } catch (_: IOException) {
      // Closing a broken socket.
    }
    writer.shutdown()
    onClosed(this)
    emit(awareEvent(
      WifiAwareEventType.CONNECTIONCLOSED,
      sessionId,
      peerId = peerId,
      connectionId = id,
      clean = clean,
      message = message?.let { "munim-wifi: $it" },
    ))
  }

  private companion object {
    const val READ_BUFFER_BYTES = 64 * 1024
  }
}
