package com.margelo.nitro.munimwifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.AwarePairingConfig
import android.net.wifi.aware.Characteristics
import android.net.wifi.aware.DiscoverySession
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.PublishConfig
import android.net.wifi.aware.PublishDiscoverySession
import android.net.wifi.aware.ServiceDiscoveryInfo
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.aware.WifiAwareNetworkInfo
import android.net.wifi.aware.WifiAwareNetworkSpecifier
import android.net.wifi.aware.WifiAwareSession
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Session options with JS buffers already copied, so any thread may use them. */
internal class AwareSessionConfig(
  val options: NativeWifiAwareSessionOptions,
  val serviceInfo: ByteArray?,
) {
  val isPublisher: Boolean get() = options.role == WifiAwareRole.PUBLISH

  companion object {
    /** Call on the thread that received [options] from JS. */
    fun from(options: NativeWifiAwareSessionOptions) =
      AwareSessionConfig(options, options.serviceInfo?.toByteArray())
  }
}

/**
 * Owns the attachment to the Wi-Fi Aware service, the publish/subscribe
 * sessions and the TCP connections over their data paths. Everything except
 * status(), connectionInfo() and the socket threads runs on WifiSupport.handler.
 */
@SuppressLint("MissingPermission")
@RequiresApi(Build.VERSION_CODES.O)
internal class WifiAwareController(private val context: Context) {
  private inner class Session(
    val id: String,
    var config: AwareSessionConfig,
    val emit: (WifiAwareEvent) -> Unit,
  ) {
    var discovery: DiscoverySession? = null
    val peers = LinkedHashMap<String, PeerHandle>()
    private val peerIds = HashMap<PeerHandle, String>()
    val pendingMessages = HashMap<Int, (WifiOperationOutcome) -> Unit>()
    /** Resolves startSession(); null once it did. */
    var pendingStart: ((WifiOperationOutcome) -> Unit)? = null
    var pendingUpdate: ((WifiOperationOutcome) -> Unit)? = null
    var nextMessageId = 1
    var acceptor: DataPath? = null

    fun peerId(peer: PeerHandle): String = peerIds.getOrPut(peer) {
      "peer-${peerIds.size + 1}".also { peers[it] = peer }
    }
  }

  /** A network request for a data path, plus the server socket of a publisher. */
  private inner class DataPath(val server: ServerSocket?) {
    var callback: ConnectivityManager.NetworkCallback? = null
    private val released = AtomicBoolean(false)

    fun release() {
      if (!released.compareAndSet(false, true)) return
      try {
        server?.close()
      } catch (_: IOException) {
        // Nothing left to close.
      }
      callback?.let {
        try {
          connectivityManager.unregisterNetworkCallback(it)
        } catch (_: IllegalArgumentException) {
          // The system already dropped the request.
        }
      }
    }
  }

  private class LiveConnection(
    val connection: WifiAwareConnection,
    /** Data path to release with the connection; null when a session owns it. */
    val dataPath: DataPath?,
    val network: Network?,
  )

  private val manager = context.getSystemService(Context.WIFI_AWARE_SERVICE) as WifiAwareManager
  private val connectivityManager =
    context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
  private val handler get() = WifiSupport.handler

  private var awareSession: WifiAwareSession? = null
  private var attaching = false
  private val attachWaiters = mutableListOf<(WifiAwareSession?) -> Unit>()
  private val sessions = LinkedHashMap<String, Session>()
  private val connections = ConcurrentHashMap<String, LiveConnection>()
  private var availabilityReceiver: BroadcastReceiver? = null

  // ---------- Status ----------

  private fun characteristics(): Characteristics? = manager.characteristics

  fun isPairingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
    characteristics()?.isAwarePairingSupported == true

  fun status(): WifiAwareStatus {
    val traits = characteristics()
    val resources = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) manager.availableAwareResources else null
    val atLeastT = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val available = manager.isAvailable
    return WifiAwareStatus(
      supported = true,
      available = available,
      pairingSupported = isPairingSupported(),
      offloadedBootstrappingMethods = offloadedBootstrappingMethods(traits),
      cipherSuites = cipherSuites(traits),
      instantCommunicationSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        traits?.isInstantCommunicationModeSupported
      } else {
        null
      },
      maxServiceNameLength = traits?.maxServiceNameLength?.toDouble(),
      maxServiceInfoLength = traits?.maxServiceSpecificInfoLength?.toDouble(),
      maxMatchFilterLength = traits?.maxMatchFilterLength?.toDouble(),
      maxPublishSessions = if (atLeastT) traits?.numberOfSupportedPublishSessions?.toDouble() else null,
      maxSubscribeSessions = if (atLeastT) traits?.numberOfSupportedSubscribeSessions?.toDouble() else null,
      maxConnections = if (atLeastT) traits?.numberOfSupportedDataPaths?.toDouble() else null,
      availablePublishSessions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        resources?.availablePublishSessionsCount?.toDouble()
      } else {
        null
      },
      availableSubscribeSessions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        resources?.availableSubscribeSessionsCount?.toDouble()
      } else {
        null
      },
      availableConnections = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        resources?.availableDataPathsCount?.toDouble()
      } else {
        null
      },
      declaredPublishServices = null,
      declaredSubscribeServices = null,
      message = if (available) {
        null
      } else {
        "munim-wifi: $UNAVAILABLE_MESSAGE"
      },
    )
  }

  /** Characteristics.getSupportedOffloadBootstrappingMethods() is newer than the compile SDK. */
  private fun offloadedBootstrappingMethods(traits: Characteristics?): Array<WifiAwareBootstrappingMethod> {
    if (traits == null || !WifiSupport.isAtLeast(WifiSupport.API_37_2)) return emptyArray()
    return try {
      val mask = Characteristics::class.java
        .getMethod("getSupportedOffloadBootstrappingMethods").invoke(traits) as Int
      BOOTSTRAPPING_METHODS.filter { mask and it.second != 0 }.map { it.first }.toTypedArray()
    } catch (_: ReflectiveOperationException) {
      emptyArray()
    }
  }

  private fun cipherSuites(traits: Characteristics?): Array<WifiAwareCipherSuite> {
    if (traits == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyArray()
    var mask = traits.supportedCipherSuites
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      mask = mask or traits.supportedPairingCipherSuites
    }
    return CIPHER_SUITES.filter { mask and it.second != 0 }.map { it.first }.toTypedArray()
  }

  fun startAvailabilityObserver(onChange: (Boolean) -> Unit) {
    handler.post {
      stopAvailabilityObserverNow()
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context, intent: Intent) = onChange(manager.isAvailable)
      }
      val filter = IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_EXPORTED)
      } else {
        context.registerReceiver(receiver, filter, null, handler)
      }
      availabilityReceiver = receiver
      onChange(manager.isAvailable)
    }
  }

  fun stopAvailabilityObserver() {
    handler.post { stopAvailabilityObserverNow() }
  }

  private fun stopAvailabilityObserverNow() {
    availabilityReceiver?.let(context::unregisterReceiver)
    availabilityReceiver = null
  }

  // ---------- Attachment ----------

  private fun withAttachment(onReady: (WifiAwareSession?) -> Unit) {
    awareSession?.let {
      onReady(it)
      return
    }
    attachWaiters += onReady
    if (attaching) return
    attaching = true
    try {
      manager.attach(object : AttachCallback() {
        override fun onAttached(session: WifiAwareSession) = finishAttach(session)
        override fun onAttachFailed() = finishAttach(null)
        override fun onAwareSessionTerminated() = endEverything("Wi-Fi Aware was turned off or taken over by the system")
      }, handler)
    } catch (error: Throwable) {
      attaching = false
      attachWaiters.clear()
      throw error
    }
  }

  private fun finishAttach(session: WifiAwareSession?) {
    attaching = false
    awareSession = session
    val waiters = attachWaiters.toList()
    attachWaiters.clear()
    waiters.forEach { it(session) }
    detachIfIdle()
  }

  private fun detachIfIdle() {
    if (sessions.isNotEmpty() || attaching) return
    awareSession?.close()
    awareSession = null
  }

  private fun endEverything(message: String) {
    sessions.values.toList().forEach { end(it, message) }
    detachIfIdle()
  }

  // ---------- Sessions ----------

  fun startSession(
    config: AwareSessionConfig,
    emit: (WifiAwareEvent) -> Unit,
    done: (WifiOperationOutcome) -> Unit,
  ) {
    if (!WifiSupport.hasNearbyAccess(context)) {
      done(WifiSupport.permissionDenied())
      return
    }
    if (!manager.isAvailable) {
      done(WifiSupport.failure(UNAVAILABLE_MESSAGE, WifiOperationStatus.UNAVAILABLE))
      return
    }
    val session = Session(UUID.randomUUID().toString(), config, emit)
    // Registered before attaching so an idle check cannot detach underneath it.
    sessions[session.id] = session
    session.pendingStart = done
    try {
      withAttachment { attached ->
        // Stopped while attaching; end() already answered.
        if (sessions[session.id] !== session) return@withAttachment
        if (attached == null) {
          finishStart(session, WifiSupport.failure("attaching to Wi-Fi Aware failed", WifiOperationStatus.UNAVAILABLE))
          return@withAttachment
        }
        try {
          val callback = SessionCallback(session)
          if (config.isPublisher) {
            attached.publish(publishConfig(config), callback, handler)
          } else {
            attached.subscribe(subscribeConfig(config), callback, handler)
          }
        } catch (error: SecurityException) {
          finishStart(session, WifiSupport.permissionDenied(error))
        } catch (error: RuntimeException) {
          finishStart(session, WifiSupport.failure(error.message ?: "the session options were rejected"))
        }
      }
    } catch (error: Throwable) {
      sessions.remove(session.id)
      throw error
    }
  }

  private fun finishStart(session: Session, outcome: WifiOperationOutcome) {
    val done = session.pendingStart ?: return
    session.pendingStart = null
    if (outcome.status != WifiOperationStatus.SUCCESS) {
      sessions.remove(session.id)
      detachIfIdle()
    }
    done(outcome)
  }

  fun updateSession(
    sessionId: String,
    config: AwareSessionConfig,
    done: (WifiOperationOutcome) -> Unit,
  ) {
    val session = sessions[sessionId]
    val discovery = session?.discovery
    if (session == null || discovery == null) {
      done(missingSession(sessionId))
      return
    }
    if (session.config.isPublisher != config.isPublisher) {
      done(WifiSupport.failure("a session cannot change its role"))
      return
    }
    if (session.pendingUpdate != null) {
      done(WifiSupport.failure("an update of this session is still running"))
      return
    }
    session.pendingUpdate = { outcome ->
      if (outcome.status == WifiOperationStatus.SUCCESS) session.config = config
      done(outcome)
    }
    try {
      when (discovery) {
        is PublishDiscoverySession -> discovery.updatePublish(publishConfig(config))
        is SubscribeDiscoverySession -> discovery.updateSubscribe(subscribeConfig(config))
      }
    } catch (error: RuntimeException) {
      session.pendingUpdate = null
      throw error
    }
  }

  fun stopSession(sessionId: String): WifiOperationOutcome {
    val session = sessions[sessionId] ?: return missingSession(sessionId)
    end(session, null)
    detachIfIdle()
    return WifiSupport.success(sessionId)
  }

  /** Closes a session with its connections and reports it once. */
  private fun end(session: Session, message: String?) {
    if (sessions.remove(session.id) == null) return
    connections.values.filter { it.connection.sessionId == session.id }.forEach { it.connection.close() }
    session.acceptor?.release()
    session.acceptor = null
    session.discovery?.close()
    session.discovery = null
    val ended = WifiSupport.failure("the session ended", WifiOperationStatus.CANCELLED)
    session.pendingMessages.values.toList().forEach { it(ended) }
    session.pendingMessages.clear()
    session.pendingUpdate?.invoke(ended)
    session.pendingUpdate = null
    session.pendingStart?.let {
      // Never started, so there is no session to report as ended.
      session.pendingStart = null
      it(ended)
      return
    }
    session.emit(awareEvent(
      WifiAwareEventType.SESSIONENDED,
      session.id,
      message = message?.let { "munim-wifi: $it" },
    ))
  }

  private fun missingSession(sessionId: String) =
    WifiSupport.failure("no Wi-Fi Aware session matches \"$sessionId\"")

  private fun missingPeer(peerId: String) =
    WifiSupport.failure("this session has not seen a peer \"$peerId\"")

  private fun warn(session: Session, message: String) = session.emit(
    awareEvent(WifiAwareEventType.WARNING, session.id, message = "munim-wifi: $message")
  )

  private inner class SessionCallback(private val session: Session) : DiscoverySessionCallback() {
    private fun started(discovery: DiscoverySession) {
      if (sessions[session.id] !== session) {
        // Stopped while it was starting.
        discovery.close()
        return
      }
      session.discovery = discovery
      finishStart(session, WifiSupport.success(session.id))
      if (session.config.options.acceptConnections == true && discovery is PublishDiscoverySession) {
        acceptConnections(session, discovery)
      }
    }

    override fun onPublishStarted(discovery: PublishDiscoverySession) = started(discovery)

    override fun onSubscribeStarted(discovery: SubscribeDiscoverySession) = started(discovery)

    override fun onSessionConfigFailed() {
      val outcome = WifiSupport.failure("Android rejected the session configuration")
      if (session.pendingStart != null) {
        finishStart(session, outcome)
      } else {
        session.pendingUpdate?.invoke(outcome)
        session.pendingUpdate = null
      }
    }

    override fun onSessionConfigUpdated() {
      session.pendingUpdate?.invoke(WifiSupport.success(session.id))
      session.pendingUpdate = null
    }

    override fun onSessionTerminated() {
      if (session.pendingStart != null) {
        finishStart(session, WifiSupport.failure("the session ended before it started"))
        return
      }
      end(session, "the session expired or was ended by the system")
      detachIfIdle()
    }

    private fun found(
      peer: PeerHandle,
      info: ByteArray?,
      matchFilter: List<ByteArray>?,
      distanceMm: Int? = null,
      pairable: Boolean? = null,
      alias: String? = null,
    ) = session.emit(awareEvent(
      WifiAwareEventType.PEERFOUND,
      session.id,
      peerId = session.peerId(peer),
      data = info?.takeIf { it.isNotEmpty() },
      matchFilter = matchFilter?.takeIf { it.isNotEmpty() },
      distanceMeters = distanceMm?.let { it / 1_000.0 },
      pairable = pairable,
      alias = alias,
    ))

    // Android 13+ delivers each discovery through both the old and the new
    // callback; only the ServiceDiscoveryInfo one is used there.
    override fun onServiceDiscovered(
      peerHandle: PeerHandle,
      serviceSpecificInfo: ByteArray?,
      matchFilter: MutableList<ByteArray>?,
    ) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        found(peerHandle, serviceSpecificInfo, matchFilter)
      }
    }

    override fun onServiceDiscoveredWithinRange(
      peerHandle: PeerHandle,
      serviceSpecificInfo: ByteArray?,
      matchFilter: MutableList<ByteArray>?,
      distanceMm: Int,
    ) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        found(peerHandle, serviceSpecificInfo, matchFilter, distanceMm)
      }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onServiceDiscovered(info: ServiceDiscoveryInfo) = discovered(info, null)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onServiceDiscoveredWithinRange(info: ServiceDiscoveryInfo, distanceMm: Int) =
      discovered(info, distanceMm)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun discovered(info: ServiceDiscoveryInfo, distanceMm: Int?) {
      val atLeastU = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
      found(
        info.peerHandle,
        info.serviceSpecificInfo,
        info.matchFilters,
        distanceMm,
        pairable = if (atLeastU) info.pairingConfig?.isPairingSetupEnabled == true else null,
        alias = if (atLeastU) info.pairedAlias else null,
      )
    }

    override fun onServiceLost(peerHandle: PeerHandle, reason: Int) = session.emit(
      awareEvent(WifiAwareEventType.PEERLOST, session.id, peerId = session.peerId(peerHandle))
    )

    override fun onMessageReceived(peerHandle: PeerHandle, message: ByteArray) = session.emit(
      awareEvent(WifiAwareEventType.MESSAGE, session.id, peerId = session.peerId(peerHandle), data = message)
    )

    override fun onMessageSendSucceeded(messageId: Int) {
      session.pendingMessages.remove(messageId)?.invoke(WifiSupport.success(messageId.toString()))
    }

    override fun onMessageSendFailed(messageId: Int) {
      session.pendingMessages.remove(messageId)?.invoke(
        WifiSupport.failure("the message was not acknowledged; the peer may be out of range")
      )
    }

    private fun pairing(
      type: WifiAwareEventType,
      peer: PeerHandle,
      alias: String? = null,
      requestId: Int? = null,
      method: WifiAwareBootstrappingMethod? = null,
    ) = session.emit(awareEvent(
      type,
      session.id,
      peerId = session.peerId(peer),
      alias = alias,
      requestId = requestId,
      bootstrappingMethod = method,
    ))

    override fun onBootstrappingSucceeded(peerHandle: PeerHandle, method: Int) = pairing(
      WifiAwareEventType.BOOTSTRAPPINGSUCCEEDED,
      peerHandle,
      method = BOOTSTRAPPING_METHODS.firstOrNull { it.second == method }?.first,
    )

    override fun onBootstrappingFailed(peerHandle: PeerHandle) =
      pairing(WifiAwareEventType.BOOTSTRAPPINGFAILED, peerHandle)

    override fun onPairingSetupRequestReceived(peerHandle: PeerHandle, requestId: Int) =
      pairing(WifiAwareEventType.PAIRINGREQUESTED, peerHandle, requestId = requestId)

    override fun onPairingSetupSucceeded(peerHandle: PeerHandle, alias: String) =
      pairing(WifiAwareEventType.PAIRINGSUCCEEDED, peerHandle, alias = alias)

    override fun onPairingSetupFailed(peerHandle: PeerHandle) =
      pairing(WifiAwareEventType.PAIRINGFAILED, peerHandle)

    override fun onPairingVerificationSucceed(peerHandle: PeerHandle, alias: String) =
      pairing(WifiAwareEventType.PAIRINGVERIFIED, peerHandle, alias = alias)

    override fun onPairingVerificationFailed(peerHandle: PeerHandle) =
      pairing(WifiAwareEventType.PAIRINGVERIFICATIONFAILED, peerHandle)
  }

  // ---------- Configuration ----------

  private fun publishConfig(config: AwareSessionConfig): PublishConfig {
    val options = config.options
    val builder = PublishConfig.Builder().setServiceName(options.serviceName)
    config.serviceInfo?.let(builder::setServiceSpecificInfo)
    options.matchFilter?.let { builder.setMatchFilter(it.map(::utf8)) }
    options.ttlSeconds?.let { builder.setTtlSec(it.toInt()) }
    builder.setPublishType(
      if (options.active == true) PublishConfig.PUBLISH_TYPE_SOLICITED else PublishConfig.PUBLISH_TYPE_UNSOLICITED
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && options.rangingEnabled == true) {
      builder.setRangingEnabled(true)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canUseInstantMode()) {
      options.instantCommunicationBandGhz?.let { builder.setInstantCommunicationModeEnabled(true, instantBand(it)) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isPairingSupported()) {
      options.pairing?.let { pairing ->
        builder.setPairingConfig(pairingConfig(pairing))
        enableOffloadedPairing(builder, pairing)
      }
    }
    return builder.build()
  }

  private fun subscribeConfig(config: AwareSessionConfig): SubscribeConfig {
    val options = config.options
    val builder = SubscribeConfig.Builder().setServiceName(options.serviceName)
    config.serviceInfo?.let(builder::setServiceSpecificInfo)
    options.matchFilter?.let { builder.setMatchFilter(it.map(::utf8)) }
    options.ttlSeconds?.let { builder.setTtlSec(it.toInt()) }
    builder.setSubscribeType(
      if (options.active == true) SubscribeConfig.SUBSCRIBE_TYPE_ACTIVE else SubscribeConfig.SUBSCRIBE_TYPE_PASSIVE
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      // Deprecated on 37.0 for ingress/egress distances, which newer versions derive from these.
      @Suppress("DEPRECATION")
      options.minDistanceMeters?.let { builder.setMinDistanceMm((it * 1_000).toInt()) }
      @Suppress("DEPRECATION")
      options.maxDistanceMeters?.let { builder.setMaxDistanceMm((it * 1_000).toInt()) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canUseInstantMode()) {
      options.instantCommunicationBandGhz?.let { builder.setInstantCommunicationModeEnabled(true, instantBand(it)) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isPairingSupported()) {
      options.pairing?.let { pairing ->
        builder.setPairingConfig(pairingConfig(pairing))
        enableOffloadedPairing(builder, pairing)
      }
    }
    return builder.build()
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun canUseInstantMode(): Boolean = characteristics()?.isInstantCommunicationModeSupported == true

  @RequiresApi(Build.VERSION_CODES.S)
  private fun instantBand(bandGhz: Double): Int =
    if (bandGhz >= 5) ScanResult.WIFI_BAND_5_GHZ else ScanResult.WIFI_BAND_24_GHZ

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun pairingConfig(options: WifiAwarePairingOptions): AwarePairingConfig {
    val methods = options.bootstrappingMethods?.takeIf { it.isNotEmpty() }
      ?.fold(0) { mask, method -> mask or bootstrappingFlag(method) }
      ?: AwarePairingConfig.PAIRING_BOOTSTRAPPING_OPPORTUNISTIC
    return AwarePairingConfig.Builder()
      .setPairingSetupEnabled(options.setup != false)
      .setPairingCacheEnabled(options.cache != false)
      .setPairingVerificationEnabled(options.verification != false)
      .setBootstrappingMethods(methods)
      .build()
  }

  /** setFrameworkOffloadedPairingEnabled() is newer than the compile SDK. */
  private fun enableOffloadedPairing(builder: Any, options: WifiAwarePairingOptions) {
    if (options.frameworkOffloaded != true || !WifiSupport.isAtLeast(WifiSupport.API_37_2)) return
    try {
      builder.javaClass
        .getMethod("setFrameworkOffloadedPairingEnabled", Boolean::class.javaPrimitiveType)
        .invoke(builder, true)
    } catch (_: ReflectiveOperationException) {
      // The build does not have the API after all; app-driven pairing still works.
    }
  }

  private fun utf8(value: String): ByteArray = value.toByteArray(StandardCharsets.UTF_8)

  // ---------- Messages ----------

  fun sendMessage(
    sessionId: String,
    peerId: String,
    data: ByteArray,
    done: (WifiOperationOutcome) -> Unit,
  ) {
    val session = sessions[sessionId]
    val discovery = session?.discovery
    if (session == null || discovery == null) {
      done(missingSession(sessionId))
      return
    }
    val peer = session.peers[peerId]
    if (peer == null) {
      done(missingPeer(peerId))
      return
    }
    val limit = characteristics()?.maxServiceSpecificInfoLength
    if (limit != null && data.size > limit) {
      done(WifiSupport.failure("a message holds at most $limit bytes on this device, not ${data.size}; use a connection"))
      return
    }
    val messageId = session.nextMessageId++
    session.pendingMessages[messageId] = done
    try {
      discovery.sendMessage(peer, messageId, data)
    } catch (error: RuntimeException) {
      session.pendingMessages.remove(messageId)
      throw error
    }
  }

  // ---------- Connections ----------

  private fun dataPathRequest(specifier: WifiAwareNetworkSpecifier): NetworkRequest = NetworkRequest.Builder()
    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI_AWARE)
    .setNetworkSpecifier(specifier)
    .build()

  @RequiresApi(Build.VERSION_CODES.Q)
  private fun secure(
    builder: WifiAwareNetworkSpecifier.Builder,
    passphrase: String?,
    server: ServerSocket?,
  ): WifiAwareNetworkSpecifier {
    if (!passphrase.isNullOrEmpty()) {
      builder.setPskPassphrase(passphrase)
      // The port travels in the encrypted setup; open data paths cannot carry it.
      if (server != null) builder.setPort(server.localPort)
    }
    return builder.build()
  }

  private fun openServer(passphrase: String?, port: Double?): ServerSocket {
    val wanted = port?.toInt() ?: if (passphrase.isNullOrEmpty()) DEFAULT_OPEN_PORT else 0
    return ServerSocket().apply {
      reuseAddress = true
      bind(InetSocketAddress(wanted))
    }
  }

  /**
   * The server socket listens on every interface, so callers from anywhere
   * else than a Wi-Fi Aware interface are turned away.
   */
  private fun acceptFromPeer(server: ServerSocket): Socket {
    while (true) {
      val socket = server.accept()
      val remote = socket.inetAddress
      val interfaceName = (remote as? Inet6Address)?.scopedInterface?.name
      if (remote is Inet6Address && remote.isLinkLocalAddress && interfaceName?.startsWith("aware") == true) {
        return socket
      }
      socket.close()
    }
  }

  private fun register(
    session: Session,
    socket: Socket,
    peerId: String?,
    dataPath: DataPath?,
    network: Network?,
  ): WifiAwareConnection {
    socket.tcpNoDelay = session.config.options.performanceMode == WifiAwarePerformanceMode.REALTIME
    val connection = WifiAwareConnection(
      id = UUID.randomUUID().toString(),
      sessionId = session.id,
      peerId = peerId,
      socket = socket,
      emit = session.emit,
      onClosed = { closed -> connections.remove(closed.id)?.dataPath?.release() },
    )
    connections[connection.id] = LiveConnection(connection, dataPath, network)
    return connection
  }

  private fun announce(session: Session, connection: WifiAwareConnection) {
    session.emit(awareEvent(
      WifiAwareEventType.CONNECTIONOPENED,
      session.id,
      peerId = connection.peerId,
      connectionId = connection.id,
    ))
    connection.start()
  }

  /** Publisher: one request that lets every subscriber connect (Android 12+). */
  private fun acceptConnections(session: Session, discovery: PublishDiscoverySession) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      warn(
        session,
        "accepting connections from any peer requires Android 12+; call connectWifiAwarePeer() for each peer " +
          "after it sent a message",
      )
      return
    }
    val options = session.config.options
    val dataPath = try {
      DataPath(openServer(options.passphrase, options.port))
    } catch (error: IOException) {
      warn(session, "connections cannot be accepted: ${error.message}")
      return
    }
    val server = dataPath.server ?: return
    session.acceptor = dataPath
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onUnavailable() = warn(session, "Android refused to accept connections for this session")
    }
    try {
      val specifier = secure(WifiAwareNetworkSpecifier.Builder(discovery), options.passphrase, server)
      connectivityManager.requestNetwork(dataPathRequest(specifier), callback, handler)
      dataPath.callback = callback
    } catch (error: RuntimeException) {
      session.acceptor = null
      dataPath.release()
      warn(session, "connections cannot be accepted: ${error.message}")
      return
    }
    Thread({
      try {
        while (true) {
          val socket = acceptFromPeer(server)
          handler.post {
            if (sessions[session.id] === session) {
              announce(session, register(session, socket, null, null, null))
            } else {
              socket.close()
            }
          }
        }
      } catch (_: IOException) {
        // The session ended and closed the server socket.
      }
    }, "munim-wifi-aware-accept").start()
  }

  /**
   * Opens a data path to one peer and a TCP connection over it. A subscriber
   * dials; a publisher listens for that peer.
   */
  @RequiresApi(Build.VERSION_CODES.Q)
  fun connect(
    sessionId: String,
    peerId: String,
    options: WifiAwareConnectOptions,
    done: (WifiAwareConnectionOutcome) -> Unit,
  ) {
    fun failed(message: String?, status: WifiOperationStatus = WifiOperationStatus.FAILED) =
      WifiAwareConnectionOutcome(status, null, null, null, message)

    val session = sessions[sessionId]
    val discovery = session?.discovery
    if (session == null || discovery == null) {
      done(failed(missingSession(sessionId).message))
      return
    }
    val peer = session.peers[peerId]
    if (peer == null) {
      done(failed(missingPeer(peerId).message))
      return
    }
    if (session.acceptor != null) {
      done(failed("munim-wifi: this session already accepts connections; wait for connectionOpened"))
      return
    }

    val timeoutMs = options.timeout?.toLong() ?: DEFAULT_TIMEOUT_MS
    val server = if (session.config.isPublisher) openServer(options.passphrase, options.port) else null
    val dataPath = DataPath(server)
    val settled = AtomicBoolean(false)
    val dialing = AtomicBoolean(false)
    fun fail(message: String) {
      if (!settled.compareAndSet(false, true)) return
      dataPath.release()
      done(failed("munim-wifi: $message"))
    }
    val timeout = Runnable { fail("connecting to the peer timed out after ${timeoutMs}ms") }

    /** Runs on a socket thread; hands the socket over on the handler. */
    fun connected(socket: Socket, network: Network?) {
      handler.post {
        if (sessions[session.id] !== session || !settled.compareAndSet(false, true)) {
          socket.close()
          dataPath.release()
          return@post
        }
        handler.removeCallbacks(timeout)
        val connection = register(session, socket, peerId, dataPath, network)
        done(WifiAwareConnectionOutcome(
          WifiOperationStatus.SUCCESS,
          connection.id,
          connection.peerAddress,
          connection.peerPort.toDouble(),
          null,
        ))
        announce(session, connection)
      }
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        if (server != null) return
        val info = capabilities.transportInfo as? WifiAwareNetworkInfo ?: return
        val address = info.peerIpv6Addr ?: return
        if (!dialing.compareAndSet(false, true)) return
        val port = info.port.takeIf { it > 0 } ?: options.port?.toInt() ?: DEFAULT_OPEN_PORT
        Thread({
          // The peer's server socket may come up a moment after the data path.
          var lastError: IOException? = null
          while (!settled.get()) {
            val socket = network.socketFactory.createSocket()
            try {
              socket.connect(InetSocketAddress(address, port), DIAL_ATTEMPT_MS)
              connected(socket, network)
              return@Thread
            } catch (error: IOException) {
              lastError = error
              socket.close()
              Thread.sleep(DIAL_RETRY_MS)
            }
          }
          lastError?.let { android.util.Log.w("munim-wifi", "Wi-Fi Aware connection failed", it) }
        }, "munim-wifi-aware-dial").start()
      }

      override fun onUnavailable() {
        handler.removeCallbacks(timeout)
        fail("the peer did not accept the data path")
      }

      override fun onLost(network: Network) {
        fail("the data path was lost")
        connections.values.filter { it.dataPath === dataPath }.forEach { it.connection.close() }
      }
    }
    try {
      val specifier = secure(WifiAwareNetworkSpecifier.Builder(discovery, peer), options.passphrase, server)
      connectivityManager.requestNetwork(dataPathRequest(specifier), callback, handler, timeoutMs.toInt())
      dataPath.callback = callback
    } catch (error: RuntimeException) {
      dataPath.release()
      throw error
    }
    handler.postDelayed(timeout, timeoutMs)
    if (server != null) {
      Thread({
        try {
          connected(acceptFromPeer(server), null)
        } catch (_: IOException) {
          // Timed out or cancelled; already reported.
        }
      }, "munim-wifi-aware-accept").start()
    }
  }

  fun sendData(connectionId: String, data: ByteArray, done: (WifiOperationOutcome) -> Unit) {
    val live = connections[connectionId]
    if (live == null) done(missingConnection(connectionId)) else live.connection.send(data, done)
  }

  fun closeConnection(connectionId: String): WifiOperationOutcome {
    val live = connections[connectionId] ?: return missingConnection(connectionId)
    live.connection.close()
    return WifiSupport.success(connectionId)
  }

  private fun missingConnection(connectionId: String) =
    WifiSupport.failure("no open Wi-Fi Aware connection matches \"$connectionId\"")

  fun connectionInfo(connectionId: String): WifiAwareConnectionInfo? {
    val live = connections[connectionId] ?: return null
    val network = live.network
    val link: LinkProperties? = network?.let(connectivityManager::getLinkProperties)
    val channels = if (network != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      (connectivityManager.getNetworkCapabilities(network)?.transportInfo as? WifiAwareNetworkInfo)?.channelInfoList
    } else {
      null
    }
    return WifiAwareConnectionInfo(
      connectionId = connectionId,
      peerId = live.connection.peerId,
      peerAddress = live.connection.peerAddress,
      peerPort = live.connection.peerPort.toDouble(),
      interfaceName = link?.interfaceName,
      frequenciesMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        channels?.map { it.channelFrequencyMhz.toDouble() }?.toDoubleArray()
      } else {
        null
      },
      bandwidthMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        channels?.firstOrNull()?.channelBandwidth?.let(::channelWidthMhz)
      } else {
        null
      },
      signalStrength = null,
      throughputCeilingMbps = null,
      throughputCapacityMbps = null,
      transmitLatencyMs = null,
      activeSeconds = live.connection.activeSeconds,
    )
  }

  // ---------- Ranging ----------

  @RequiresApi(Build.VERSION_CODES.P)
  fun rangeToPeers(
    sessionId: String,
    peerIds: List<String>,
    timeoutMs: Long,
    done: (RttRangingOutcome) -> Unit,
  ) {
    val session = sessions[sessionId]
    if (session == null) {
      done(rttOutcome(RttRangingStatus.FAILED, missingSession(sessionId).message))
      return
    }
    val peers = LinkedHashMap<PeerHandle, String>()
    for (peerId in peerIds) {
      val peer = session.peers[peerId]
      if (peer == null) {
        done(rttOutcome(RttRangingStatus.NOTARGETS, missingPeer(peerId).message))
        return
      }
      peers[peer] = peerId
    }
    WifiRtt.rangeToAwarePeers(context, handler, peers, timeoutMs, done)
  }

  // ---------- Pairing ----------

  private fun bootstrappingFlag(method: WifiAwareBootstrappingMethod): Int =
    BOOTSTRAPPING_METHODS.first { it.first == method }.second

  private fun onPeer(
    sessionId: String,
    peerId: String,
    block: (DiscoverySession, PeerHandle) -> Unit,
  ): WifiOperationOutcome {
    val session = sessions[sessionId] ?: return missingSession(sessionId)
    val discovery = session.discovery ?: return missingSession(sessionId)
    val peer = session.peers[peerId] ?: return missingPeer(peerId)
    block(discovery, peer)
    return WifiSupport.success(peerId)
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun bootstrapPairing(
    sessionId: String,
    peerId: String,
    method: WifiAwareBootstrappingMethod,
  ): WifiOperationOutcome = onPeer(sessionId, peerId) { discovery, peer ->
    discovery.initiateBootstrappingRequest(peer, bootstrappingFlag(method))
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  private fun pairingCipher(options: NativeWifiAwarePairOptions): Int = if (options.strongCipher == true) {
    Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_PK_PASN_256
  } else {
    Characteristics.WIFI_AWARE_CIPHER_SUITE_NCS_PK_PASN_128
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun requestPairing(
    sessionId: String,
    peerId: String,
    options: NativeWifiAwarePairOptions,
  ): WifiOperationOutcome = onPeer(sessionId, peerId) { discovery, peer ->
    discovery.initiatePairingRequest(peer, options.alias, pairingCipher(options), options.password)
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun respondToPairing(
    sessionId: String,
    peerId: String,
    requestId: Int,
    accept: Boolean,
    options: NativeWifiAwarePairOptions,
  ): WifiOperationOutcome = onPeer(sessionId, peerId) { discovery, peer ->
    if (accept) {
      discovery.acceptPairingRequest(requestId, peer, options.alias, pairingCipher(options), options.password)
    } else {
      discovery.rejectPairingRequest(requestId, peer)
    }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun pairedDevices(done: (Array<WifiAwarePairedDevice>) -> Unit) {
    manager.getPairedDevices({ command -> handler.post(command) }) { aliases ->
      done(aliases.map { WifiAwarePairedDevice(it, it, null, null, null) }.toTypedArray())
    }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  fun removePairedDevice(alias: String): WifiOperationOutcome {
    manager.removePairedDevice(alias)
    return WifiSupport.success(alias)
  }

  private companion object {
    const val UNAVAILABLE_MESSAGE =
      "Wi-Fi Aware is unavailable right now (Wi-Fi or location is off, or another feature is using the radio)"
    const val DEFAULT_TIMEOUT_MS = 30_000L
    /** Listening port of open data paths, which cannot carry one. */
    const val DEFAULT_OPEN_PORT = 47_813
    const val DIAL_ATTEMPT_MS = 5_000
    const val DIAL_RETRY_MS = 250L

    /** AwarePairingConfig.PAIRING_BOOTSTRAPPING_* (API 34), as literals for older devices. */
    val BOOTSTRAPPING_METHODS = listOf(
      WifiAwareBootstrappingMethod.OPPORTUNISTIC to 1,
      WifiAwareBootstrappingMethod.PINDISPLAY to 2,
      WifiAwareBootstrappingMethod.PASSPHRASEDISPLAY to 4,
      WifiAwareBootstrappingMethod.QRDISPLAY to 8,
      WifiAwareBootstrappingMethod.NFCTAG to 16,
      WifiAwareBootstrappingMethod.PINKEYPAD to 32,
      WifiAwareBootstrappingMethod.PASSPHRASEKEYPAD to 64,
      WifiAwareBootstrappingMethod.QRSCAN to 128,
      WifiAwareBootstrappingMethod.NFCREADER to 256,
    )

    /** Characteristics.WIFI_AWARE_CIPHER_SUITE_* (API 30-34). */
    val CIPHER_SUITES = listOf(
      WifiAwareCipherSuite.NCSSK128 to 1,
      WifiAwareCipherSuite.NCSSK256 to 2,
      WifiAwareCipherSuite.NCSPK128 to 4,
      WifiAwareCipherSuite.NCSPK256 to 8,
      WifiAwareCipherSuite.NCSPKPASN128 to 16,
      WifiAwareCipherSuite.NCSPKPASN256 to 32,
    )
  }
}
