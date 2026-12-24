package com.margelo.nitro.munimwifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.MacAddress
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Parcelable
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import com.facebook.proguard.annotations.DoNotStrip
import com.margelo.nitro.core.NullType
import com.margelo.nitro.core.Promise

/**
 * Wi-Fi Direct (Wi-Fi P2P). One framework channel serves the whole app; it and
 * the DNS-SD bookkeeping are only touched on WifiSupport.handler.
 */
@SuppressLint("MissingPermission")
@Keep
@DoNotStrip
class HybridMunimWifiDirect : HybridMunimWifiDirectSpec() {
  private class FoundService(val instanceName: String, val serviceType: String, val device: WifiP2pDevice)

  private val context: Context by lazy { WifiSupport.context.applicationContext }
  private val manager: WifiP2pManager? by lazy {
    if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) {
      context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    } else {
      null
    }
  }

  private var channel: WifiP2pManager.Channel? = null
  private var receiver: BroadcastReceiver? = null
  @Volatile private var emit: ((WifiDirectEvent) -> Unit)? = null
  /** TXT records and services by "device address/full service name"; either can arrive first. */
  private val txtRecords = HashMap<String, Map<String, String>>()
  private val foundServices = HashMap<String, FoundService>()

  // ---------- Plumbing ----------

  private fun openChannel(manager: WifiP2pManager): WifiP2pManager.Channel =
    channel ?: manager.initialize(context, WifiSupport.handler.looper) {
      channel = null
      emit?.invoke(event(WifiDirectEventType.CHANNELDISCONNECTED))
    }.also { channel = it }

  /** Runs [block] on the peer-to-peer thread; [unavailable] answers without Wi-Fi Direct. */
  private fun <T : Any> withChannel(
    unavailable: T,
    block: (WifiP2pManager, WifiP2pManager.Channel, (T) -> Unit) -> Unit,
  ): Promise<T> {
    val manager = manager ?: return Promise.resolved(unavailable)
    val promise = Promise<T>()
    WifiSupport.handler.post {
      try {
        block(manager, openChannel(manager)) { promise.resolve(it) }
      } catch (error: Throwable) {
        promise.reject(error)
      }
    }
    return promise
  }

  private val unsupported: WifiOperationOutcome
    get() = WifiSupport.unsupported("this device has no Wi-Fi Direct (FEATURE_WIFI_DIRECT)")

  /** A call that reports through an ActionListener. */
  private fun action(
    needsPermission: Boolean = true,
    block: (WifiP2pManager, WifiP2pManager.Channel, WifiP2pManager.ActionListener) -> Unit,
  ): Promise<WifiOperationOutcome> = withChannel(unsupported) { manager, channel, done ->
    if (needsPermission && !WifiSupport.hasNearbyAccess(context)) {
      done(WifiSupport.permissionDenied())
      return@withChannel
    }
    try {
      block(manager, channel, listener(done))
    } catch (error: SecurityException) {
      done(WifiSupport.permissionDenied(error))
    } catch (error: UnsupportedOperationException) {
      done(WifiSupport.unsupported(error.message ?: "this device does not support the operation"))
    } catch (error: RuntimeException) {
      done(WifiSupport.failure(error.message ?: "Wi-Fi Direct rejected the request"))
    }
  }

  private fun listener(done: (WifiOperationOutcome) -> Unit) = object : WifiP2pManager.ActionListener {
    override fun onSuccess() = done(WifiSupport.success())

    override fun onFailure(reason: Int) = done(when (reason) {
      WifiP2pManager.P2P_UNSUPPORTED -> unsupported
      WifiP2pManager.BUSY -> WifiSupport.failure(
        "Wi-Fi Direct is busy or turned off; try again",
        WifiOperationStatus.UNAVAILABLE,
      )
      WifiP2pManager.NO_SERVICE_REQUESTS -> WifiSupport.failure("no service search is active")
      NO_PERMISSION -> WifiSupport.permissionDenied()
      else -> WifiSupport.failure("the Wi-Fi Direct framework reported an internal error")
    })
  }

  private fun event(
    type: WifiDirectEventType,
    enabled: Boolean? = null,
    discovering: Boolean? = null,
    peers: Array<WifiDirectDevice>? = null,
    connection: WifiDirectConnection? = null,
    group: WifiDirectGroup? = null,
    device: WifiDirectDevice? = null,
    service: WifiDirectService? = null,
  ) = WifiDirectEvent(type, enabled, discovering, peers, connection, group, device, service)

  // ---------- Events ----------

  override fun startListening(onEvent: (event: WifiDirectEvent) -> Unit): WifiOperationOutcome {
    val manager = manager ?: return unsupported
    emit = onEvent
    WifiSupport.handler.post {
      openChannel(manager)
      if (receiver != null) return@post
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context, intent: Intent) = handle(intent)
      }
      val filter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.registerReceiver(receiver, filter, null, WifiSupport.handler, Context.RECEIVER_EXPORTED)
      } else {
        context.registerReceiver(receiver, filter, null, WifiSupport.handler)
      }
      this.receiver = receiver
    }
    return WifiSupport.success()
  }

  override fun stopListening() {
    emit = null
    WifiSupport.handler.post {
      // A new listener may have started in the meantime.
      if (emit != null) return@post
      receiver?.let(context::unregisterReceiver)
      receiver = null
    }
  }

  private fun handle(intent: Intent) {
    val emit = emit ?: return
    when (intent.action) {
      WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> emit(event(
        WifiDirectEventType.STATECHANGED,
        enabled = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, 0) == WifiP2pManager.WIFI_P2P_STATE_ENABLED,
      ))
      WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION -> emit(event(
        WifiDirectEventType.DISCOVERYCHANGED,
        discovering = intent.getIntExtra(WifiP2pManager.EXTRA_DISCOVERY_STATE, 0) ==
          WifiP2pManager.WIFI_P2P_DISCOVERY_STARTED,
      ))
      WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
        val manager = manager ?: return
        if (!WifiSupport.hasNearbyAccess(context)) return
        try {
          manager.requestPeers(openChannel(manager)) { list ->
            emit(event(WifiDirectEventType.PEERSCHANGED, peers = toDevices(list?.deviceList)))
          }
        } catch (_: SecurityException) {
          // Permission was revoked; the next call reports it.
        }
      }
      WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> emit(event(
        WifiDirectEventType.CONNECTIONCHANGED,
        connection = toConnection(intent.extra(WifiP2pManager.EXTRA_WIFI_P2P_INFO)),
        group = intent.extra<WifiP2pGroup>(WifiP2pManager.EXTRA_WIFI_P2P_GROUP)?.let(::toGroup),
      ))
      WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> emit(event(
        WifiDirectEventType.THISDEVICECHANGED,
        device = intent.extra<WifiP2pDevice>(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)?.let(::toDevice),
      ))
    }
  }

  private inline fun <reified T : Parcelable> Intent.extra(name: String): T? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      getParcelableExtra(name, T::class.java)
    } else {
      @Suppress("DEPRECATION")
      getParcelableExtra(name)
    }

  // ---------- Discovery ----------

  override fun discoverPeers(options: WifiDirectDiscoveryOptions): Promise<WifiOperationOutcome> =
    action { manager, channel, listener ->
      val frequency = options.frequencyMhz
      if (options.socialChannelsOnly != true && frequency == null) {
        manager.discoverPeers(channel, listener)
      } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !manager.isChannelConstrainedDiscoverySupported) {
        throw UnsupportedOperationException("this device cannot limit peer discovery to some channels")
      } else if (frequency != null) {
        manager.discoverPeersOnSpecificFrequency(channel, frequency.toInt(), listener)
      } else {
        manager.discoverPeersOnSocialChannels(channel, listener)
      }
    }

  override fun stopPeerDiscovery(): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener -> manager.stopPeerDiscovery(channel, listener) }

  override fun getPeers(): Promise<Array<WifiDirectDevice>> =
    withChannel(emptyArray<WifiDirectDevice>()) { manager, channel, done ->
      manager.requestPeers(channel) { list -> done(toDevices(list?.deviceList)) }
    }

  // ---------- Connections and groups ----------

  override fun connect(options: WifiDirectConnectOptions): Promise<WifiOperationOutcome> =
    action { manager, channel, listener ->
      val config = WifiP2pConfig().apply {
        deviceAddress = options.deviceAddress
        wps.setup = when (options.setupMethod) {
          WifiDirectSetupMethod.PINDISPLAY -> WpsInfo.DISPLAY
          WifiDirectSetupMethod.PINKEYPAD -> WpsInfo.KEYPAD
          WifiDirectSetupMethod.PINLABEL -> WpsInfo.LABEL
          WifiDirectSetupMethod.PUSHBUTTON, null -> WpsInfo.PBC
        }
        options.pin?.let { wps.pin = it }
        options.groupOwnerIntent?.let { groupOwnerIntent = it.toInt() }
      }
      manager.connect(channel, config, listener)
    }

  override fun cancelConnect(): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener -> manager.cancelConnect(channel, listener) }

  override fun joinGroup(options: WifiDirectGroupOptions): Promise<WifiOperationOutcome> =
    action { manager, channel, listener ->
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        throw UnsupportedOperationException("joining a Wi-Fi Direct group by name requires Android 10+")
      }
      manager.connect(channel, groupConfig(options), listener)
    }

  override fun createGroup(options: WifiDirectGroupOptions): Promise<WifiOperationOutcome> =
    action { manager, channel, listener ->
      if (options.networkName == null) {
        manager.createGroup(channel, listener)
      } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        throw UnsupportedOperationException("choosing the Wi-Fi Direct group's name requires Android 10+")
      } else {
        manager.createGroup(channel, groupConfig(options), listener)
      }
    }

  @RequiresApi(Build.VERSION_CODES.Q)
  private fun groupConfig(options: WifiDirectGroupOptions): WifiP2pConfig {
    val builder = WifiP2pConfig.Builder()
      .setNetworkName(options.networkName.orEmpty())
      .setPassphrase(options.passphrase.orEmpty())
      .enablePersistentMode(options.persistent == true)
    val band = options.bandGhz
    val frequency = options.frequencyMhz
    if (frequency != null) {
      builder.setGroupOperatingFrequency(frequency.toInt())
    } else if (band != null) {
      builder.setGroupOperatingBand(when {
        band < 3 -> WifiP2pConfig.GROUP_OWNER_BAND_2GHZ
        band < 6 -> WifiP2pConfig.GROUP_OWNER_BAND_5GHZ
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> WifiP2pConfig.GROUP_OWNER_BAND_6GHZ
        else -> throw UnsupportedOperationException("6 GHz Wi-Fi Direct groups require Android 16+")
      })
    }
    return builder.build()
  }

  override fun removeGroup(): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener -> manager.removeGroup(channel, listener) }

  override fun removeClient(deviceAddress: String): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener ->
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !manager.isGroupClientRemovalSupported) {
        throw UnsupportedOperationException("this device cannot remove single clients from a group")
      }
      manager.removeClient(channel, MacAddress.fromString(deviceAddress), listener)
    }

  override fun getGroup(): Promise<Variant_NullType_WifiDirectGroup> =
    withChannel(Variant_NullType_WifiDirectGroup.create(NullType.NULL)) { manager, channel, done ->
      manager.requestGroupInfo(channel) { group ->
        done(
          if (group == null) {
            Variant_NullType_WifiDirectGroup.create(NullType.NULL)
          } else {
            Variant_NullType_WifiDirectGroup.create(toGroup(group))
          }
        )
      }
    }

  override fun getConnection(): Promise<WifiDirectConnection> =
    withChannel(toConnection(null)) { manager, channel, done ->
      manager.requestConnectionInfo(channel) { info -> done(toConnection(info)) }
    }

  override fun getThisDevice(): Promise<Variant_NullType_WifiDirectDevice> {
    val none = Variant_NullType_WifiDirectDevice.create(NullType.NULL)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Promise.resolved(none)
    return withChannel(none) { manager, channel, done ->
      manager.requestDeviceInfo(channel) { device ->
        done(if (device == null) none else Variant_NullType_WifiDirectDevice.create(toDevice(device)))
      }
    }
  }

  // ---------- DNS-SD ----------

  override fun advertiseService(
    instanceName: String,
    serviceType: String,
    txt: Array<WifiDirectServiceTxt>,
  ): Promise<WifiOperationOutcome> = action { manager, channel, listener ->
    val info = WifiP2pDnsSdServiceInfo.newInstance(
      instanceName,
      serviceType,
      txt.associate { it.key to it.value },
    )
    manager.addLocalService(channel, info, listener)
  }

  override fun clearAdvertisedServices(): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener -> manager.clearLocalServices(channel, listener) }

  override fun discoverServices(serviceType: String): Promise<WifiOperationOutcome> =
    withChannel(unsupported) { manager, channel, done ->
      if (!WifiSupport.hasNearbyAccess(context)) {
        done(WifiSupport.permissionDenied())
        return@withChannel
      }
      txtRecords.clear()
      foundServices.clear()
      manager.setDnsSdResponseListeners(
        channel,
        { instanceName, registrationType, device ->
          val type = registrationType.removeSuffix(".").removeSuffix(".local")
          val key = serviceKey(device, "$instanceName.$type")
          val service = FoundService(instanceName, type, device)
          foundServices[key] = service
          emitService(key, service)
        },
        { fullDomainName, record, device ->
          val key = serviceKey(device, fullDomainName.removeSuffix(".").removeSuffix(".local"))
          val changed = txtRecords.put(key, record.orEmpty()) != record
          // The service usually follows its TXT record; when it came first, report it again.
          if (changed) foundServices[key]?.let { emitService(key, it) }
        },
      )
      val request = if (serviceType.isEmpty()) {
        WifiP2pDnsSdServiceRequest.newInstance()
      } else {
        WifiP2pDnsSdServiceRequest.newInstance(serviceType)
      }
      // Replace an earlier search, register this one, then start; each step reports failures.
      fun step(next: () -> Unit) = listener { outcome ->
        if (outcome.status == WifiOperationStatus.SUCCESS) next() else done(outcome)
      }
      manager.clearServiceRequests(channel, step {
        manager.addServiceRequest(channel, request, step {
          try {
            manager.discoverServices(channel, listener(done))
          } catch (error: SecurityException) {
            done(WifiSupport.permissionDenied(error))
          }
        })
      })
    }

  override fun stopServiceDiscovery(): Promise<WifiOperationOutcome> =
    action(needsPermission = false) { manager, channel, listener -> manager.clearServiceRequests(channel, listener) }

  private fun serviceKey(device: WifiP2pDevice, name: String) =
    "${device.deviceAddress}/$name".lowercase()

  private fun emitService(key: String, service: FoundService) {
    emit?.invoke(event(
      WifiDirectEventType.SERVICEFOUND,
      service = WifiDirectService(
        instanceName = service.instanceName,
        serviceType = service.serviceType,
        txt = txtRecords[key].orEmpty().map { WifiDirectServiceTxt(it.key, it.value) }.toTypedArray(),
        device = toDevice(service.device),
      ),
    ))
  }

  // ---------- Mapping ----------

  private fun toDevices(devices: Collection<WifiP2pDevice>?): Array<WifiDirectDevice> =
    devices.orEmpty().map(::toDevice).toTypedArray()

  private fun toDevice(device: WifiP2pDevice) = WifiDirectDevice(
    address = device.deviceAddress.orEmpty(),
    name = device.deviceName.orEmpty(),
    status = when (device.status) {
      WifiP2pDevice.CONNECTED -> WifiDirectDeviceStatus.CONNECTED
      WifiP2pDevice.INVITED -> WifiDirectDeviceStatus.INVITED
      WifiP2pDevice.FAILED -> WifiDirectDeviceStatus.FAILED
      WifiP2pDevice.AVAILABLE -> WifiDirectDeviceStatus.AVAILABLE
      else -> WifiDirectDeviceStatus.UNAVAILABLE
    },
    isGroupOwner = device.isGroupOwner,
    primaryDeviceType = device.primaryDeviceType,
    supportsServiceDiscovery = device.isServiceDiscoveryCapable,
    supportsPushButton = device.wpsPbcSupported(),
    supportsPinDisplay = device.wpsDisplaySupported(),
    supportsPinKeypad = device.wpsKeypadSupported(),
    ipAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      device.ipAddress?.hostAddress
    } else {
      null
    },
  )

  private fun toGroup(group: WifiP2pGroup) = WifiDirectGroup(
    networkName = group.networkName.orEmpty(),
    passphrase = group.passphrase,
    isGroupOwner = group.isGroupOwner,
    interfaceName = group.`interface`,
    owner = group.owner?.let(::toDevice),
    clients = toDevices(group.clientList),
    frequencyMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      group.frequency.takeIf { it > 0 }?.toDouble()
    } else {
      null
    },
  )

  private fun toConnection(info: WifiP2pInfo?) = WifiDirectConnection(
    groupFormed = info?.groupFormed == true,
    isGroupOwner = info?.isGroupOwner == true,
    groupOwnerAddress = info?.groupOwnerAddress?.hostAddress,
  )

  private companion object {
    /** WifiP2pManager.NO_PERMISSION (API 36). */
    const val NO_PERMISSION = 4
  }
}
