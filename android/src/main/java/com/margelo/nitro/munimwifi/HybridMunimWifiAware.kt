package com.margelo.nitro.munimwifi

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.Keep
import com.facebook.proguard.annotations.DoNotStrip
import com.margelo.nitro.core.ArrayBuffer
import com.margelo.nitro.core.NullType
import com.margelo.nitro.core.Promise
import java.nio.charset.StandardCharsets

/** Builds an event; every field an event type does not use stays null. */
internal fun awareEvent(
  type: WifiAwareEventType,
  sessionId: String,
  peerId: String? = null,
  data: ByteArray? = null,
  matchFilter: List<ByteArray>? = null,
  distanceMeters: Double? = null,
  pairable: Boolean? = null,
  alias: String? = null,
  connectionId: String? = null,
  requestId: Int? = null,
  bootstrappingMethod: WifiAwareBootstrappingMethod? = null,
  clean: Boolean? = null,
  message: String? = null,
): WifiAwareEvent = WifiAwareEvent(
  type = type,
  sessionId = sessionId,
  peerId = peerId,
  data = data?.let { ArrayBuffer.copy(it) },
  matchFilter = matchFilter?.map { String(it, StandardCharsets.UTF_8) }?.toTypedArray(),
  distanceMeters = distanceMeters,
  pairable = pairable,
  alias = alias,
  connectionId = connectionId,
  requestId = requestId?.toDouble(),
  bootstrappingMethod = bootstrappingMethod,
  clean = clean,
  message = message,
)

/**
 * Wi-Fi Aware (Neighbor Awareness Networking). The work happens in
 * WifiAwareController, which is only touched on Android 8+ devices that have
 * the hardware.
 */
@Keep
@DoNotStrip
class HybridMunimWifiAware : HybridMunimWifiAwareSpec() {
  private val controllerDelegate = lazy { WifiAwareController(WifiSupport.context.applicationContext) }

  private fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
    WifiSupport.context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)

  private val unsupportedMessage: String
    get() = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      "Wi-Fi Aware requires Android 8+"
    } else {
      "this device has no Wi-Fi Aware hardware (FEATURE_WIFI_AWARE)"
    }

  /** Runs [block] with the controller on the peer-to-peer thread, or resolves [fallback]. */
  private fun <T : Any> onController(
    fallback: (WifiOperationStatus, String) -> T,
    block: (WifiAwareController, (T) -> Unit) -> Unit,
  ): Promise<T> {
    val promise = Promise<T>()
    if (!isSupported()) {
      promise.resolve(fallback(WifiOperationStatus.UNSUPPORTED, "munim-wifi: $unsupportedMessage"))
      return promise
    }
    WifiSupport.handler.post {
      try {
        block(controllerDelegate.value) { promise.resolve(it) }
      } catch (error: SecurityException) {
        promise.resolve(fallback(
          WifiOperationStatus.PERMISSIONDENIED,
          WifiSupport.permissionDenied(error).message.orEmpty(),
        ))
      } catch (error: Throwable) {
        promise.resolve(fallback(WifiOperationStatus.FAILED, "munim-wifi: ${error.message ?: error}"))
      }
    }
    return promise
  }

  private fun operation(
    block: (WifiAwareController, (WifiOperationOutcome) -> Unit) -> Unit,
  ): Promise<WifiOperationOutcome> =
    onController({ status, message -> WifiOperationOutcome(status, null, message) }, block)

  override fun getStatus(): Promise<WifiAwareStatus> {
    if (!isSupported()) {
      return Promise.resolved(WifiAwareStatus(
        supported = false,
        available = false,
        pairingSupported = false,
        offloadedBootstrappingMethods = emptyArray(),
        cipherSuites = emptyArray(),
        instantCommunicationSupported = null,
        maxServiceNameLength = null,
        maxServiceInfoLength = null,
        maxMatchFilterLength = null,
        maxPublishSessions = null,
        maxSubscribeSessions = null,
        maxConnections = null,
        availablePublishSessions = null,
        availableSubscribeSessions = null,
        availableConnections = null,
        declaredPublishServices = null,
        declaredSubscribeServices = null,
        message = "munim-wifi: $unsupportedMessage",
      ))
    }
    return Promise.parallel { controllerDelegate.value.status() }
  }

  override fun startAvailabilityObserver(onChange: (available: Boolean) -> Unit): Boolean {
    if (!isSupported()) return false
    controllerDelegate.value.startAvailabilityObserver(onChange)
    return true
  }

  override fun stopAvailabilityObserver() {
    if (controllerDelegate.isInitialized()) controllerDelegate.value.stopAvailabilityObserver()
  }

  override fun startSession(
    options: NativeWifiAwareSessionOptions,
    onEvent: (event: WifiAwareEvent) -> Unit,
  ): Promise<WifiOperationOutcome> {
    val prepared = AwareSessionConfig.from(options)
    return operation { controller, done -> controller.startSession(prepared, onEvent, done) }
  }

  override fun updateSession(
    sessionId: String,
    options: NativeWifiAwareSessionOptions,
  ): Promise<WifiOperationOutcome> {
    val prepared = AwareSessionConfig.from(options)
    return operation { controller, done -> controller.updateSession(sessionId, prepared, done) }
  }

  override fun stopSession(sessionId: String): Promise<WifiOperationOutcome> =
    operation { controller, done -> done(controller.stopSession(sessionId)) }

  override fun sendMessage(
    sessionId: String,
    peerId: String,
    data: ArrayBuffer,
  ): Promise<WifiOperationOutcome> {
    // The JS buffer may only be read on the calling thread.
    val bytes = data.toByteArray()
    return operation { controller, done -> controller.sendMessage(sessionId, peerId, bytes, done) }
  }

  override fun connect(
    sessionId: String,
    peerId: String,
    options: WifiAwareConnectOptions,
  ): Promise<WifiAwareConnectionOutcome> = onController(
    { status, message -> WifiAwareConnectionOutcome(status, null, null, null, message) },
  ) { controller, done ->
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      done(WifiAwareConnectionOutcome(
        WifiOperationStatus.UNSUPPORTED,
        null,
        null,
        null,
        "munim-wifi: Wi-Fi Aware connections require Android 10+",
      ))
    } else {
      controller.connect(sessionId, peerId, options, done)
    }
  }

  override fun sendData(connectionId: String, data: ArrayBuffer): Promise<WifiOperationOutcome> {
    val bytes = data.toByteArray()
    return operation { controller, done -> controller.sendData(connectionId, bytes, done) }
  }

  override fun getConnectionInfo(connectionId: String): Promise<Variant_NullType_WifiAwareConnectionInfo> =
    Promise.parallel {
      val info = if (controllerDelegate.isInitialized()) {
        controllerDelegate.value.connectionInfo(connectionId)
      } else {
        null
      }
      if (info != null) {
        Variant_NullType_WifiAwareConnectionInfo.create(info)
      } else {
        Variant_NullType_WifiAwareConnectionInfo.create(NullType.NULL)
      }
    }

  override fun closeConnection(connectionId: String): Promise<WifiOperationOutcome> =
    operation { controller, done -> done(controller.closeConnection(connectionId)) }

  override fun rangeToPeers(
    sessionId: String,
    peerIds: Array<String>,
    timeoutMs: Double,
  ): Promise<RttRangingOutcome> = onController({ status, message ->
    rttOutcome(
      when (status) {
        WifiOperationStatus.UNSUPPORTED -> RttRangingStatus.UNSUPPORTED
        WifiOperationStatus.PERMISSIONDENIED -> RttRangingStatus.PERMISSIONDENIED
        else -> RttRangingStatus.FAILED
      },
      message,
    )
  }) { controller, done ->
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
      !WifiSupport.context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
    ) {
      done(rttOutcome(RttRangingStatus.UNSUPPORTED, "munim-wifi: this device has no Wi-Fi RTT (FEATURE_WIFI_RTT)"))
    } else {
      controller.rangeToPeers(sessionId, peerIds.toList(), timeoutMs.toLong(), done)
    }
  }

  override fun presentPairing(serviceName: String, role: WifiAwareRole): Promise<WifiOperationOutcome> =
    Promise.resolved(WifiSupport.unsupported(
      "Android has no pairing screen for apps; pair through a session with bootstrapWifiAwarePairing() and " +
        "requestWifiAwarePairing(), or set pairing.frameworkOffloaded on Android 17 QPR2+",
    ))

  private fun pairing(
    block: (WifiAwareController, (WifiOperationOutcome) -> Unit) -> Unit,
  ): Promise<WifiOperationOutcome> = operation { controller, done ->
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      done(WifiSupport.unsupported("Wi-Fi Aware pairing requires Android 14+"))
    } else if (!controller.isPairingSupported()) {
      done(WifiSupport.unsupported("this device does not support Wi-Fi Aware pairing"))
    } else {
      block(controller, done)
    }
  }

  override fun bootstrapPairing(
    sessionId: String,
    peerId: String,
    bootstrapping: WifiAwareBootstrappingMethod,
  ): Promise<WifiOperationOutcome> = pairing { controller, done ->
    done(controller.bootstrapPairing(sessionId, peerId, bootstrapping))
  }

  override fun requestPairing(
    sessionId: String,
    peerId: String,
    options: NativeWifiAwarePairOptions,
  ): Promise<WifiOperationOutcome> = pairing { controller, done ->
    done(controller.requestPairing(sessionId, peerId, options))
  }

  override fun respondToPairing(
    sessionId: String,
    peerId: String,
    requestId: Double,
    accept: Boolean,
    options: NativeWifiAwarePairOptions,
  ): Promise<WifiOperationOutcome> = pairing { controller, done ->
    done(controller.respondToPairing(sessionId, peerId, requestId.toInt(), accept, options))
  }

  override fun getPairedDevices(): Promise<Array<WifiAwarePairedDevice>> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !isSupported()) {
      return Promise.resolved(emptyArray())
    }
    val promise = Promise<Array<WifiAwarePairedDevice>>()
    WifiSupport.handler.post {
      try {
        val controller = controllerDelegate.value
        if (controller.isPairingSupported()) {
          controller.pairedDevices { promise.resolve(it) }
        } else {
          promise.resolve(emptyArray())
        }
      } catch (error: Throwable) {
        promise.reject(error)
      }
    }
    return promise
  }

  override fun removePairedDevice(id: String): Promise<WifiOperationOutcome> = pairing { controller, done ->
    done(controller.removePairedDevice(id))
  }
}
