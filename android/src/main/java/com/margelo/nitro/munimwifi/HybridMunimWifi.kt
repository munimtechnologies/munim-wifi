package com.margelo.nitro.munimwifi

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.wifi.ScanResult
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiEnterpriseConfig
import android.net.wifi.hotspot2.PasspointConfiguration
import android.net.wifi.hotspot2.pps.Credential
import android.net.wifi.hotspot2.pps.HomeSp
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.net.wifi.WifiNetworkSuggestion
import android.net.wifi.WifiSsid
import android.content.pm.PackageInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PatternMatcher
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.util.SparseIntArray
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.facebook.proguard.annotations.DoNotStrip
import com.facebook.react.modules.core.PermissionAwareActivity
import com.facebook.react.modules.core.PermissionListener
import com.margelo.nitro.NitroModules
import com.margelo.nitro.core.NullType
import com.margelo.nitro.core.Promise
import com.margelo.nitro.munimwifi.ChannelInfo
import com.margelo.nitro.munimwifi.ConnectionOptions
import com.margelo.nitro.munimwifi.CurrentNetworkInfo
import com.margelo.nitro.munimwifi.HybridMunimWifiSpec
import com.margelo.nitro.munimwifi.ScanOptions
import com.margelo.nitro.munimwifi.Variant_NullType_ChannelInfo
import com.margelo.nitro.munimwifi.Variant_NullType_CurrentNetworkInfo
import com.margelo.nitro.munimwifi.Variant_NullType_Double
import com.margelo.nitro.munimwifi.Variant_NullType_String
import com.margelo.nitro.munimwifi.Variant_NullType_WifiNetwork
import com.margelo.nitro.munimwifi.WifiFingerprint
import com.margelo.nitro.munimwifi.WifiNetwork
import java.io.ByteArrayInputStream
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.net.HttpURLConnection
import java.net.URL
import java.net.Inet4Address
import java.net.Inet6Address
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.TimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

@Keep
@DoNotStrip
class HybridMunimWifi : HybridMunimWifiSpec() {
  private data class LocalNetworkLease(
    val id: String,
    val ssid: String?,
    val callback: ConnectivityManager.NetworkCallback,
    val mode: ConnectionMode = ConnectionMode.LOCALNETWORK,
    var network: Network? = null,
    var previousBoundNetwork: Network? = null,
    var boundProcess: Boolean = false,
  )

  private val context: Context
    get() = NitroModules.applicationContext
      ?: throw IllegalStateException("munim-wifi: React Native application context is unavailable")

  private val wifiManager: WifiManager by lazy {
    context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
  }

  private val connectivityManager: ConnectivityManager by lazy {
    context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
  }

  private val mainHandler = Handler(Looper.getMainLooper())

  /**
   * Broadcast receivers, network callbacks, NSD and RTT results run here rather
   * than on the UI thread: reading scan results and link state are binder
   * calls, and none of them needs the main looper.
   */
  private val workerHandler: Handler by lazy {
    Handler(HandlerThread("munim-wifi").apply { start() }.looper)
  }

  /** Elapsed-realtime ms of scans this module started (accepted by the OS). */
  private val scanStartTimes = ArrayDeque<Long>()

  @Volatile private var cachedPermissionsInfo: PackageInfo? = null

  // Network observer state; touched only on workerHandler's thread.
  private var observerCapabilities: NetworkCapabilities? = null
  private var observerLinkProperties: LinkProperties? = null
  private var observerNetwork: Network? = null
  private var lastObserverDiagnostics: NetworkDiagnostics? = null
  private val flushObserverRunnable = Runnable { flushNetworkObserver() }
  @Volatile private var continuousReceiver: BroadcastReceiver? = null
  @Volatile private var continuousRunnable: Runnable? = null
  private var requestedNetworkCallback: ConnectivityManager.NetworkCallback? = null
  /** Process binding that was active before connectToNetwork() bound to its network. */
  @Volatile private var specifierPreviousBoundNetwork: Network? = null
  @Volatile private var specifierBoundProcess = false
  private var temporaryLegacyNetworkId: Int? = null
  private val localNetworkLeases = ConcurrentHashMap<String, LocalNetworkLease>()
  private val suggestions = ConcurrentHashMap<String, WifiNetworkSuggestion>()
  private val hotspotReservations =
    ConcurrentHashMap<String, WifiManager.LocalOnlyHotspotReservation>()
  private var networkObserverCallback: ConnectivityManager.NetworkCallback? = null
  private val discoverySessions = ConcurrentHashMap<String, NsdDiscoverySession>()
  private var suggestionPostConnectionReceiver: BroadcastReceiver? = null
  /** WifiManager.SuggestionConnectionStatusListener (API 30), typed Any for older class loading. */
  private var suggestionStatusListener: Any? = null
  /** WifiManager.SuggestionUserApprovalStatusListener (API 31), typed Any for older class loading. */
  private var suggestionApprovalListener: Any? = null
  @Volatile
  private var networkObserverEmit: ((NetworkDiagnostics) -> Unit)? = null
  private val observerLock = Any()
  private val wifiStateLock = Any()
  /** WifiManager.WifiStateChangedListener (API 36), typed Any for older class loading. */
  private var wifiStateListener: Any? = null
  private var wifiStateReceiver: BroadcastReceiver? = null
  @Volatile private var wifiStateEmit: ((WifiStateEvent) -> Unit)? = null
  private var lastWifiState: Int? = null
  private var nextPermissionRequestCode = 0x5746

  override fun isWifiEnabled(): Promise<Boolean> = Promise.resolved(wifiManager.isWifiEnabled)

  /**
   * Prompts for the runtime permissions Wi-Fi scanning needs on this API level:
   * NEARBY_WIFI_DEVICES on Android 13+ (plus location when the app's manifest
   * declares it, because reading the connected SSID/BSSID still needs it), and
   * location below 13. Resolves true when scanning is permitted afterwards.
   */
  override fun requestWifiPermission(): Promise<Boolean> {
    val missing = permissionsToRequest().filterNot(::hasPermission)
    if (missing.isEmpty()) return Promise.resolved(hasWifiScanPermission())
    val promise = Promise<Boolean>()
    requestPermissions(missing) { promise.resolve(hasWifiScanPermission()) }
    return promise
  }

  /** Shows the system permission dialog for [permissions], then calls [onDone] on the main thread. */
  private fun requestPermissions(permissions: List<String>, onDone: () -> Unit) {
    val requestCode = nextPermissionRequestCode++
    mainHandler.post {
      requestPermissionsWhenActivityReady(permissions.toTypedArray(), requestCode, onDone, 0)
    }
  }

  /**
   * The React context has no current Activity for a short window after launch,
   * which is exactly when apps tend to ask for permissions, so retry briefly.
   */
  private fun requestPermissionsWhenActivityReady(
    permissions: Array<String>,
    requestCode: Int,
    onDone: () -> Unit,
    attempt: Int,
  ) {
    val activity = NitroModules.applicationContext?.currentActivity as? PermissionAwareActivity
    if (activity == null) {
      if (attempt >= PERMISSION_ACTIVITY_RETRIES) {
        onDone()
      } else {
        mainHandler.postDelayed({
          requestPermissionsWhenActivityReady(permissions, requestCode, onDone, attempt + 1)
        }, PERMISSION_ACTIVITY_RETRY_DELAY_MS)
      }
      return
    }
    try {
      activity.requestPermissions(permissions, requestCode, PermissionListener { callbackCode, _, _ ->
        if (callbackCode != requestCode) return@PermissionListener false
        onDone()
        true
      })
    } catch (error: Throwable) {
      onDone()
    }
  }

  override fun scanNetworks(options: ScanOptions): Promise<Array<WifiNetwork>> {
    val promise = Promise<Array<WifiNetwork>>()
    val settled = AtomicBoolean(false)
    val allowCached = options?.allowCached != false

    try {
      ensureCanScan()
      val timeoutMs = normalizedTimeout(options?.timeout)
      // Validated up front: a bad value would otherwise only throw once results
      // arrive, on the worker thread inside the receiver.
      normalizedMaxResults(options?.maxResults)
      val maxAge = options?.maxAge
      require(maxAge == null || (maxAge.isFinite() && maxAge >= 0)) {
        "munim-wifi: maxAge must be a non-negative number of milliseconds"
      }
      // Fresh enough cached results cost no scan from the throttle budget.
      if (maxAge != null) {
        val age = cachedResultsAgeMs()
        if (age != null && age <= maxAge) {
          val cached = readNetworks(options.maxResults)
          settled.set(true)
          promise.resolve(cached)
          return promise
        }
      }
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context, intent: Intent) {
          if (intent.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
          if (settled.compareAndSet(false, true)) {
            unregisterReceiverSafely(this)
            try {
              val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
              if (!updated && !allowCached) {
                promise.reject(IllegalStateException(SCAN_FAILED_MESSAGE))
              } else {
                promise.resolve(readNetworks(options?.maxResults))
              }
            } catch (error: Throwable) {
              // e.g. Wi-Fi was switched off while the scan ran.
              promise.reject(error)
            }
          }
        }
      }

      registerReceiver(receiver)
      val started = startTrackedScan()
      if (!started && settled.compareAndSet(false, true)) {
        unregisterReceiverSafely(receiver)
        try {
          if (allowCached) {
            promise.resolve(readNetworks(options?.maxResults))
          } else {
            promise.reject(IllegalStateException(SCAN_THROTTLED_MESSAGE))
          }
        } catch (error: Throwable) {
          promise.reject(error)
        }
        return promise
      }

      workerHandler.postDelayed({
        if (settled.compareAndSet(false, true)) {
          unregisterReceiverSafely(receiver)
          promise.reject(TimeoutException("munim-wifi: scan timed out after ${timeoutMs}ms"))
        }
      }, timeoutMs)
    } catch (error: Throwable) {
      if (settled.compareAndSet(false, true)) promise.reject(error)
    }

    return promise
  }

  override fun startScan(
    options: ScanOptions,
    onNetworks: (networks: Array<WifiNetwork>, info: ScanResultInfo) -> Unit,
    onError: ((message: String) -> Unit)?,
  ) {
    stopScan()
    try {
      ensureCanScan()
      val intervalMs = normalizedInterval(options?.interval)
      normalizedMaxResults(options?.maxResults)
      val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context, intent: Intent) {
          if (intent.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
          try {
            val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            onNetworks(
              readNetworks(options?.maxResults),
              ScanResultInfo(
                fresh = updated,
                throttled = false,
                message = if (updated) null else SCAN_FAILED_MESSAGE,
              ),
            )
          } catch (error: Throwable) {
            onError?.invoke(error.message ?: "munim-wifi: failed to read scan results")
          }
        }
      }
      continuousReceiver = receiver
      registerReceiver(receiver)

      lateinit var scanRunnable: Runnable
      scanRunnable = Runnable {
        if (continuousReceiver !== receiver) return@Runnable
        try {
          if (!startTrackedScan()) {
            // Android refused a fresh scan (throttled). Deliver what is cached,
            // flagged as such, instead of passing it off as a new scan.
            onNetworks(
              readNetworks(options?.maxResults),
              ScanResultInfo(fresh = false, throttled = true, message = SCAN_THROTTLED_MESSAGE),
            )
          }
        } catch (error: Throwable) {
          onError?.invoke(error.message ?: "munim-wifi: continuous scan failed")
        } finally {
          if (continuousReceiver === receiver) workerHandler.postDelayed(scanRunnable, intervalMs)
        }
      }
      continuousRunnable = scanRunnable
      workerHandler.post(scanRunnable)
    } catch (error: Throwable) {
      stopScan()
      onError?.invoke(error.message ?: "munim-wifi: could not start scanning")
    }
  }

  override fun stopScan() {
    continuousRunnable?.let(workerHandler::removeCallbacks)
    continuousRunnable = null
    continuousReceiver?.let(::unregisterReceiverSafely)
    continuousReceiver = null
  }

  override fun getSSIDs(): Promise<Array<String>> = Promise.parallel {
    readNetworks(null).map { it.ssid }.filter { it.isNotBlank() }.distinct().toTypedArray()
  }

  override fun getWifiFingerprint(): Promise<WifiFingerprint> = Promise.parallel {
    WifiFingerprint(
      networks = readNetworks(null),
      timestamp = System.currentTimeMillis().toDouble(),
      location = null,
    )
  }

  override fun getRSSI(ssid: String): Promise<Variant_NullType_Double> = Promise.parallel {
    validateSsid(ssid)
    readNetworks(null).firstOrNull { it.ssid == ssid }?.rssi
      ?.let(Variant_NullType_Double::create)
      ?: Variant_NullType_Double.create(NullType.NULL)
  }

  override fun getBSSID(ssid: String): Promise<Variant_NullType_String> = Promise.parallel {
    validateSsid(ssid)
    readNetworks(null).firstOrNull { it.ssid == ssid }?.bssid
      ?.let(Variant_NullType_String::create)
      ?: Variant_NullType_String.create(NullType.NULL)
  }

  override fun getChannelInfo(ssid: String): Promise<Variant_NullType_ChannelInfo> = Promise.parallel {
    validateSsid(ssid)
    val network = readNetworks(null).firstOrNull { it.ssid == ssid }
    if (network?.channel != null && network.frequency != null) {
      Variant_NullType_ChannelInfo.create(ChannelInfo(network.channel, network.frequency))
    } else {
      Variant_NullType_ChannelInfo.create(NullType.NULL)
    }
  }

  override fun getNetworkInfo(ssid: String): Promise<Variant_NullType_WifiNetwork> = Promise.parallel {
    validateSsid(ssid)
    readNetworks(null).firstOrNull { it.ssid == ssid }
      ?.let(Variant_NullType_WifiNetwork::create)
      ?: Variant_NullType_WifiNetwork.create(NullType.NULL)
  }

  override fun getCurrentNetwork(): Promise<Variant_NullType_CurrentNetworkInfo> = Promise.parallel {
    currentNetworkInfo()?.let(Variant_NullType_CurrentNetworkInfo::create)
      ?: Variant_NullType_CurrentNetworkInfo.create(NullType.NULL)
  }

  override fun connectToNetwork(options: ConnectionOptions): Promise<Unit> {
    validateConnectionOptions(options)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      connectWithSpecifier(options)
    } else {
      connectLegacy(options)
    }
  }

  override fun disconnect(): Promise<Boolean> = Promise.parallel {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val callback = requestedNetworkCallback
      callback?.let {
        try {
          connectivityManager.unregisterNetworkCallback(it)
        } catch (_: IllegalArgumentException) {
          // Already unregistered by the system.
        }
      }
      requestedNetworkCallback = null
      restoreSpecifierBinding()
      callback != null
    } else {
      val removed = temporaryLegacyNetworkId?.let {
        @Suppress("DEPRECATION")
        wifiManager.removeNetwork(it)
      } ?: false
      temporaryLegacyNetworkId = null
      @Suppress("DEPRECATION")
      val disconnected = wifiManager.disconnect()
      removed || disconnected
    }
  }

  override fun getIPAddress(): Promise<Variant_NullType_String> = Promise.parallel {
    // Read from LinkProperties so no location permission is needed; fall back
    // to WifiInfo for devices that report nothing there.
    (wifiAddresses()?.ipv4?.firstOrNull() ?: legacyWifiIpv4())
      ?.let(Variant_NullType_String::create)
      ?: Variant_NullType_String.create(NullType.NULL)
  }

  override fun getIPAddresses(): Promise<Variant_NullType_IPAddressInfo> = Promise.parallel {
    val info = wifiAddresses()
    val ipv4 = info?.ipv4?.takeIf { it.isNotEmpty() } ?: listOfNotNull(legacyWifiIpv4()).toTypedArray()
    val ipv6 = info?.ipv6 ?: emptyArray()
    if (ipv4.isEmpty() && ipv6.isEmpty()) {
      Variant_NullType_IPAddressInfo.create(NullType.NULL)
    } else {
      Variant_NullType_IPAddressInfo.create(IPAddressInfo(info?.interfaceName, ipv4, ipv6))
    }
  }

  override fun requestLocalNetwork(options: NativeConnectionOptions): Promise<ConnectionOutcome> {
    val promise = Promise<ConnectionOutcome>()
    try {
      validateIdentifier(options.ssid, options.securityType)
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        promise.resolve(localNetworkOutcome(
          ConnectionStatus.UNSUPPORTED,
          ssid = options.ssid,
          message = "munim-wifi: local network requests require Android 10+",
        ))
        return promise
      }
      if (!hasNearbyPermission()) {
        promise.resolve(localNetworkOutcome(
          ConnectionStatus.FAILED,
          ssid = options.ssid,
          message = "munim-wifi: Nearby Wi-Fi Devices permission is required",
        ))
        return promise
      }

      val builder = WifiNetworkSpecifier.Builder()
      if (options.ssidPrefix == true) {
        builder.setSsidPattern(PatternMatcher(options.ssid, PatternMatcher.PATTERN_PREFIX))
      } else {
        builder.setSsid(options.ssid)
      }
      options.bssid?.takeIf { it.isNotBlank() }?.let { builder.setBssid(MacAddress.fromString(it)) }
      if (options.hidden == true) builder.setIsHiddenSsid(true)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        options.bandGhz?.let { builder.setBand(scanResultBand(it)) }
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        options.preferredFrequenciesMhz?.takeIf { it.isNotEmpty() }?.let { frequencies ->
          // The platform rejects longer lists; the first entries are the caller's favorites.
          val limit = wifiManager.maxNumberOfChannelsPerNetworkSpecifierRequest
          builder.setPreferredChannelsFrequenciesMhz(frequencies.take(limit).map { it.toInt() }.toIntArray())
        }
      }
      when (options.securityType) {
        WifiSecurityType.OPEN -> Unit
        WifiSecurityType.OWE -> {
          if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            promise.resolve(localNetworkOutcome(
              ConnectionStatus.UNSUPPORTED,
              ssid = options.ssid,
              message = "munim-wifi: OWE (Enhanced Open) requires Android 11+",
            ))
            return promise
          }
          builder.setIsEnhancedOpen(true)
        }
        WifiSecurityType.WPA2 -> builder.setWpa2Passphrase(requirePassphrase(options.passphrase))
        WifiSecurityType.WPA3 -> builder.setWpa3Passphrase(requirePassphrase(options.passphrase))
        WifiSecurityType.ENTERPRISE -> {
          val credentials = options.enterprise
            ?: throw IllegalArgumentException("munim-wifi: enterprise networks require EAP credentials")
          val config = try {
            buildEnterpriseConfig(credentials)
          } catch (error: UnsupportedOperationException) {
            promise.resolve(localNetworkOutcome(
              ConnectionStatus.UNSUPPORTED,
              ssid = options.ssid,
              message = error.message,
            ))
            return promise
          }
          if (credentials.wpa3 == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              builder.setWpa3EnterpriseStandardModeConfig(config)
            } else {
              @Suppress("DEPRECATION")
              builder.setWpa3EnterpriseConfig(config)
            }
          } else {
            builder.setWpa2EnterpriseConfig(config)
          }
        }
        else -> {
          promise.resolve(localNetworkOutcome(
            ConnectionStatus.UNSUPPORTED,
            ssid = options.ssid,
            message = "munim-wifi: ${options.securityType} networks cannot be requested with a network specifier",
          ))
          return promise
        }
      }

      val leaseId = UUID.randomUUID().toString()
      val bindProcess = options.bindProcess == true
      val settled = AtomicBoolean(false)
      lateinit var lease: LocalNetworkLease
      val specifier = builder.build()
      val failures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        LocalOnlyFailureApi34.listen(wifiManager, workerHandler, specifier)
      } else {
        null
      }
      val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          failures?.stop()
          lease.network = network
          if (bindProcess) {
            lease.previousBoundNetwork = connectivityManager.boundNetworkForProcess
            connectivityManager.bindProcessToNetwork(network)
            lease.boundProcess = true
          }
          if (settled.compareAndSet(false, true)) {
            promise.resolve(localNetworkOutcome(
              ConnectionStatus.CONNECTED,
              ssid = options.ssid,
              leaseId = leaseId,
              boundProcess = bindProcess,
            ))
          }
        }

        override fun onUnavailable() {
          localNetworkLeases.remove(leaseId)
          if (!settled.compareAndSet(false, true)) return
          workerHandler.postDelayed({
            val reason = failures?.stop()
            promise.resolve(localNetworkOutcome(
              ConnectionStatus.FAILED,
              ssid = options.ssid,
              message = "munim-wifi: the Wi-Fi network was unavailable or the request was denied",
              failureReason = reason,
            ))
          }, if (failures != null && failures.reason == null) FAILURE_REASON_GRACE_MS else 0L)
        }

        override fun onLost(network: Network) {
          if (lease.boundProcess) {
            connectivityManager.bindProcessToNetwork(lease.previousBoundNetwork)
            lease.boundProcess = false
          }
          if (settled.get()) {
            networkObserverEmit?.invoke(buildDiagnostics(null, NetworkState.LOST))
          }
        }
      }
      lease = LocalNetworkLease(leaseId, options.ssid, callback)
      localNetworkLeases[leaseId] = lease

      val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .setNetworkSpecifier(specifier)
        .build()
      try {
        val timeoutMs = normalizedConnectionTimeout(options.timeout)
        connectivityManager.requestNetwork(request, callback, timeoutMs.toInt())
      } catch (error: Throwable) {
        localNetworkLeases.remove(leaseId)
        failures?.stop()
        throw error
      }
    } catch (error: Throwable) {
      promise.reject(error)
    }
    return promise
  }

  override fun configureNetwork(options: NativeConnectionOptions): Promise<ConnectionOutcome> = Promise.parallel {
    validateIdentifier(options.ssid, options.securityType)
    if (options.ssidPrefix == true) {
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.UNSUPPORTED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = options.ssid,
        leaseId = null,
        configurationId = null,
        boundProcess = false,
        message = "munim-wifi: network suggestions cannot match an SSID prefix; use requestLocalNetwork",
        failureReason = null,
      )
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.UNSUPPORTED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = options.ssid,
        leaseId = null,
        configurationId = null,
        boundProcess = false,
        message = "munim-wifi: network configuration requires Android 10+ network suggestions",
        failureReason = null,
      )
    }
    val suggestion = try {
      buildSuggestion(
        ssid = options.ssid,
        securityType = options.securityType,
        passphrase = options.passphrase,
        enterprise = options.enterprise,
        passpoint = options.passpoint,
        bssid = options.bssid,
        hidden = options.hidden,
        appInteractionRequired = null,
      )
    } catch (error: UnsupportedOperationException) {
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.UNSUPPORTED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = options.ssid,
        leaseId = null,
        configurationId = null,
        boundProcess = false,
        message = error.message,
        failureReason = null,
      )
    }
    val status = wifiManager.addNetworkSuggestions(listOf(suggestion))
    if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS ||
      status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE
    ) {
      suggestions[options.ssid] = suggestion
      ConnectionOutcome(
        status = ConnectionStatus.CONFIGURED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = options.ssid,
        leaseId = null,
        configurationId = options.ssid,
        boundProcess = false,
        message = "munim-wifi: configured through an Android network suggestion",
        failureReason = null,
      )
    } else {
      ConnectionOutcome(
        status = ConnectionStatus.FAILED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = options.ssid,
        leaseId = null,
        configurationId = null,
        boundProcess = false,
        message = suggestionStatusMessage(status),
        failureReason = null,
      )
    }
  }

  override fun requestUserSavedNetwork(
    options: NativeConnectionOptions,
    hasOptions: Boolean,
  ): Promise<ConnectionOutcome> = Promise.parallel {
    val options: NativeConnectionOptions? = if (hasOptions) options else null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.UNSUPPORTED,
        mode = ConnectionMode.USERSAVEDNETWORK,
        ssid = options?.ssid,
        leaseId = null,
        configurationId = null,
        boundProcess = false,
        message = "munim-wifi: the Wi-Fi settings panel requires Android 10+",
        failureReason = null,
      )
    }
    val intent = buildUserSavedNetworkIntent(options)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    ConnectionOutcome(
      status = ConnectionStatus.PRESENTED,
      mode = ConnectionMode.USERSAVEDNETWORK,
      ssid = options?.ssid,
      leaseId = null,
      configurationId = null,
      boundProcess = false,
      message = null,
      failureReason = null,
    )
  }

  override fun releaseConnection(leaseOrConfigurationId: String): Promise<ConnectionOutcome> = Promise.parallel {
    val lease = localNetworkLeases.remove(leaseOrConfigurationId)
    if (lease != null) {
      try {
        connectivityManager.unregisterNetworkCallback(lease.callback)
      } catch (_: IllegalArgumentException) {
        // Already unregistered by the system.
      }
      if (lease.boundProcess) {
        connectivityManager.bindProcessToNetwork(lease.previousBoundNetwork)
        lease.boundProcess = false
      }
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.RELEASED,
        mode = lease.mode,
        ssid = lease.ssid,
        leaseId = lease.id,
        configurationId = null,
        boundProcess = false,
        message = null,
        failureReason = null,
      )
    }
    val suggestion = suggestions.remove(leaseOrConfigurationId)
    if (suggestion != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      wifiManager.removeNetworkSuggestions(listOf(suggestion))
      return@parallel ConnectionOutcome(
        status = ConnectionStatus.RELEASED,
        mode = ConnectionMode.MANAGEDCONFIGURATION,
        ssid = leaseOrConfigurationId,
        leaseId = null,
        configurationId = leaseOrConfigurationId,
        boundProcess = false,
        message = null,
        failureReason = null,
      )
    }
    ConnectionOutcome(
      status = ConnectionStatus.FAILED,
      mode = ConnectionMode.LOCALNETWORK,
      ssid = null,
      leaseId = null,
      configurationId = null,
      boundProcess = false,
      message = "munim-wifi: no lease or configuration matches \"$leaseOrConfigurationId\"",
      failureReason = null,
    )
  }

  override fun getConfiguredSSIDs(): Promise<Array<String>> = Promise.parallel {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      wifiManager.networkSuggestions
        .mapNotNull { it.ssid ?: it.passpointConfig?.homeSp?.fqdn }
        .distinct()
        .toTypedArray()
    } else {
      suggestions.keys.toTypedArray()
    }
  }

  override fun addNetworkSuggestion(options: NativeNetworkSuggestionOptions): Promise<SuggestionOutcome> = Promise.parallel {
    validateIdentifier(options.ssid, options.securityType)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@parallel SuggestionOutcome(
        status = SuggestionStatus.UNSUPPORTED,
        suggestionId = null,
        message = "munim-wifi: network suggestions require Android 10+",
      )
    }
    val suggestion = try {
      buildSuggestion(
        ssid = options.ssid,
        securityType = options.securityType,
        passphrase = options.passphrase,
        enterprise = options.enterprise,
        passpoint = options.passpoint,
        bssid = options.bssid,
        hidden = options.hidden,
        appInteractionRequired = options.appInteractionRequired,
        extras = options,
      )
    } catch (error: UnsupportedOperationException) {
      return@parallel SuggestionOutcome(
        status = SuggestionStatus.UNSUPPORTED,
        suggestionId = null,
        message = error.message,
      )
    }
    when (val status = wifiManager.addNetworkSuggestions(listOf(suggestion))) {
      WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS -> {
        suggestions[options.ssid] = suggestion
        SuggestionOutcome(SuggestionStatus.ADDED, options.ssid, null)
      }
      WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE -> {
        suggestions[options.ssid] = suggestion
        SuggestionOutcome(SuggestionStatus.ALREADYEXISTS, options.ssid, null)
      }
      else -> SuggestionOutcome(SuggestionStatus.FAILED, null, suggestionStatusMessage(status))
    }
  }

  override fun removeNetworkSuggestion(options: NativeNetworkSuggestionOptions): Promise<SuggestionOutcome> = Promise.parallel {
    validateIdentifier(options.ssid, options.securityType)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@parallel SuggestionOutcome(
        status = SuggestionStatus.UNSUPPORTED,
        suggestionId = null,
        message = "munim-wifi: network suggestions require Android 10+",
      )
    }
    val suggestion = suggestions.remove(options.ssid) ?: try {
      buildSuggestion(
        ssid = options.ssid,
        securityType = options.securityType,
        passphrase = options.passphrase,
        enterprise = options.enterprise,
        passpoint = options.passpoint,
        bssid = options.bssid,
        hidden = options.hidden,
        appInteractionRequired = options.appInteractionRequired,
        extras = options,
      )
    } catch (error: UnsupportedOperationException) {
      return@parallel SuggestionOutcome(
        status = SuggestionStatus.UNSUPPORTED,
        suggestionId = null,
        message = error.message,
      )
    }
    when (val status = wifiManager.removeNetworkSuggestions(listOf(suggestion))) {
      WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS ->
        SuggestionOutcome(SuggestionStatus.REMOVED, options.ssid, null)
      WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_REMOVE_INVALID ->
        SuggestionOutcome(SuggestionStatus.NOTFOUND, options.ssid, null)
      else -> SuggestionOutcome(SuggestionStatus.FAILED, options.ssid, suggestionStatusMessage(status))
    }
  }

  override fun getNetworkSuggestionStatus(options: NativeNetworkSuggestionOptions): Promise<SuggestionOutcome> = Promise.parallel {
    validateIdentifier(options.ssid, options.securityType)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@parallel SuggestionOutcome(
        status = SuggestionStatus.UNSUPPORTED,
        suggestionId = null,
        message = "munim-wifi: network suggestions require Android 10+",
      )
    }
    val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val domain = options.passpoint?.domainName
      wifiManager.networkSuggestions.any {
        if (options.securityType == WifiSecurityType.PASSPOINT && domain != null) {
          it.passpointConfig?.homeSp?.fqdn == domain
        } else {
          it.ssid == options.ssid
        }
      }
    } else {
      suggestions.containsKey(options.ssid)
    }
    when {
      !installed -> SuggestionOutcome(SuggestionStatus.NOTFOUND, options.ssid, null)
      currentNetworkInfo()?.ssid == options.ssid ->
        SuggestionOutcome(SuggestionStatus.ACTIVE, options.ssid, null)
      else -> SuggestionOutcome(SuggestionStatus.INACTIVE, options.ssid, null)
    }
  }

  override fun startSuggestionConnectionListener(
    onEvent: (event: SuggestionConnectionEvent) -> Unit,
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    stopSuggestionConnectionListener()
    val emit: (SuggestionConnectionEvent) -> Unit = { event ->
      try {
        onEvent(event)
      } catch (_: Throwable) {
        // Never crash because a JS listener threw.
      }
    }

    // Delivered only for suggestions with appInteractionRequired, only to apps
    // holding ACCESS_FINE_LOCATION, and only to runtime-registered receivers.
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(receiverContext: Context, intent: Intent) {
        if (intent.action != WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION) return
        val suggestion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_SUGGESTION, WifiNetworkSuggestion::class.java)
        } else {
          @Suppress("DEPRECATION")
          intent.getParcelableExtra<WifiNetworkSuggestion>(WifiManager.EXTRA_NETWORK_SUGGESTION)
        }
        emit(SuggestionConnectionEvent(
          type = SuggestionConnectionEventType.POSTCONNECTION,
          ssid = suggestion?.let(::suggestionIdentifier),
          failureReason = null,
          message = null,
        ))
      }
    }
    val filter = IntentFilter(WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
      @Suppress("UnspecifiedRegisterReceiverFlag")
      context.registerReceiver(receiver, filter)
    }
    suggestionPostConnectionReceiver = receiver

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val listener = WifiManager.SuggestionConnectionStatusListener { suggestion, failureReason ->
        emit(SuggestionConnectionEvent(
          type = SuggestionConnectionEventType.CONNECTIONFAILURE,
          ssid = suggestionIdentifier(suggestion),
          failureReason = when (failureReason) {
            WifiManager.STATUS_SUGGESTION_CONNECTION_FAILURE_ASSOCIATION -> SuggestionFailureReason.ASSOCIATION
            WifiManager.STATUS_SUGGESTION_CONNECTION_FAILURE_AUTHENTICATION -> SuggestionFailureReason.AUTHENTICATION
            WifiManager.STATUS_SUGGESTION_CONNECTION_FAILURE_IP_PROVISIONING -> SuggestionFailureReason.IPPROVISIONING
            else -> SuggestionFailureReason.UNKNOWN
          },
          message = null,
        ))
      }
      try {
        wifiManager.addSuggestionConnectionStatusListener(context.mainExecutor, listener)
        suggestionStatusListener = listener
      } catch (error: SecurityException) {
        emit(SuggestionConnectionEvent(
          type = SuggestionConnectionEventType.ERROR,
          ssid = null,
          failureReason = null,
          message = "munim-wifi: connection-failure events need ACCESS_FINE_LOCATION (${error.message})",
        ))
      }
    }
    if (!hasLocationPermission()) {
      emit(SuggestionConnectionEvent(
        type = SuggestionConnectionEventType.ERROR,
        ssid = null,
        failureReason = null,
        message = "munim-wifi: post-connection broadcasts are only delivered to apps holding ACCESS_FINE_LOCATION",
      ))
    }
    return true
  }

  override fun stopSuggestionConnectionListener() {
    suggestionPostConnectionReceiver?.let(::unregisterReceiverSafely)
    suggestionPostConnectionReceiver = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      (suggestionStatusListener as? WifiManager.SuggestionConnectionStatusListener)?.let {
        try {
          wifiManager.removeSuggestionConnectionStatusListener(it)
        } catch (_: Throwable) {
          // Already removed.
        }
      }
    }
    suggestionStatusListener = null
  }

  override fun startSuggestionApprovalListener(
    onStatus: (status: SuggestionApprovalStatus) -> Unit,
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    stopSuggestionApprovalListener()
    val listener = WifiManager.SuggestionUserApprovalStatusListener { status ->
      onStatus(when (status) {
        WifiManager.STATUS_SUGGESTION_APPROVAL_PENDING -> SuggestionApprovalStatus.PENDING
        WifiManager.STATUS_SUGGESTION_APPROVAL_APPROVED_BY_USER -> SuggestionApprovalStatus.APPROVEDBYUSER
        WifiManager.STATUS_SUGGESTION_APPROVAL_REJECTED_BY_USER -> SuggestionApprovalStatus.REJECTEDBYUSER
        WifiManager.STATUS_SUGGESTION_APPROVAL_APPROVED_BY_CARRIER_PRIVILEGE ->
          SuggestionApprovalStatus.APPROVEDBYCARRIERPRIVILEGE
        else -> SuggestionApprovalStatus.UNKNOWN
      })
    }
    wifiManager.addSuggestionUserApprovalStatusListener({ command -> workerHandler.post(command) }, listener)
    suggestionApprovalListener = listener
    return true
  }

  override fun stopSuggestionApprovalListener() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      (suggestionApprovalListener as? WifiManager.SuggestionUserApprovalStatusListener)
        ?.let(wifiManager::removeSuggestionUserApprovalStatusListener)
    }
    suggestionApprovalListener = null
  }

  private fun multiInternetOutcome(
    status: ConnectionStatus,
    leaseId: String? = null,
    boundProcess: Boolean = false,
    message: String? = null,
  ) = localNetworkOutcome(
    status,
    leaseId = leaseId,
    boundProcess = boundProcess,
    message = message,
    mode = ConnectionMode.MULTIINTERNET,
  )

  override fun requestMultiInternetNetwork(options: MultiInternetOptions): Promise<ConnectionOutcome> {
    val promise = Promise<ConnectionOutcome>()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      !wifiManager.isStaConcurrencyForMultiInternetSupported
    ) {
      promise.resolve(multiInternetOutcome(
        ConnectionStatus.UNSUPPORTED,
        message = "munim-wifi: a second internet Wi-Fi network needs Android 13+ and a device with multi-internet concurrency",
      ))
      return promise
    }
    if (wifiManager.staConcurrencyForMultiInternetMode == WifiManager.WIFI_MULTI_INTERNET_MODE_DISABLED) {
      promise.resolve(multiInternetOutcome(
        ConnectionStatus.FAILED,
        message = "munim-wifi: multi-internet Wi-Fi is turned off on this device",
      ))
      return promise
    }
    try {
      val timeoutMs = normalizedConnectionTimeout(options.timeout)
      val leaseId = UUID.randomUUID().toString()
      val bindProcess = options.bindProcess == true
      val settled = AtomicBoolean(false)
      lateinit var lease: LocalNetworkLease
      val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          lease.network = network
          if (bindProcess && !lease.boundProcess) {
            lease.previousBoundNetwork = connectivityManager.boundNetworkForProcess
            connectivityManager.bindProcessToNetwork(network)
            lease.boundProcess = true
          }
          if (settled.compareAndSet(false, true)) {
            promise.resolve(multiInternetOutcome(ConnectionStatus.CONNECTED, leaseId, bindProcess))
          }
        }

        override fun onUnavailable() {
          localNetworkLeases.remove(leaseId)
          if (settled.compareAndSet(false, true)) {
            promise.resolve(multiInternetOutcome(
              ConnectionStatus.FAILED,
              message = "munim-wifi: no saved or suggested network with internet access is in range on that band",
            ))
          }
        }

        override fun onLost(network: Network) {
          if (!lease.boundProcess) return
          connectivityManager.bindProcessToNetwork(lease.previousBoundNetwork)
          lease.boundProcess = false
        }
      }
      lease = LocalNetworkLease(leaseId, null, callback, ConnectionMode.MULTIINTERNET)
      localNetworkLeases[leaseId] = lease
      val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .setNetworkSpecifier(WifiNetworkSpecifier.Builder().setBand(scanResultBand(options.bandGhz)).build())
        .build()
      try {
        connectivityManager.requestNetwork(request, callback, workerHandler, timeoutMs.toInt())
      } catch (error: Throwable) {
        localNetworkLeases.remove(leaseId)
        throw error
      }
    } catch (error: Throwable) {
      promise.reject(error)
    }
    return promise
  }

  override fun provisionWithEasyConnect(uri: String): Promise<ConnectionOutcome> = Promise.parallel {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !wifiManager.isEasyConnectSupported) {
      return@parallel localNetworkOutcome(
        ConnectionStatus.UNSUPPORTED,
        message = "munim-wifi: this device does not support Wi-Fi Easy Connect",
        mode = ConnectionMode.EASYCONNECT,
      )
    }
    val intent = Intent(Settings.ACTION_PROCESS_WIFI_EASY_CONNECT_URI, Uri.parse(uri))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
      context.startActivity(intent)
      localNetworkOutcome(ConnectionStatus.PRESENTED, mode = ConnectionMode.EASYCONNECT)
    } catch (error: ActivityNotFoundException) {
      localNetworkOutcome(
        ConnectionStatus.UNSUPPORTED,
        message = "munim-wifi: no Easy Connect screen on this device",
        mode = ConnectionMode.EASYCONNECT,
      )
    }
  }

  @RequiresApi(Build.VERSION_CODES.Q)
  private fun suggestionIdentifier(suggestion: WifiNetworkSuggestion): String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      suggestion.ssid ?: suggestion.passpointConfig?.homeSp?.fqdn
    } else {
      suggestions.entries.firstOrNull { it.value == suggestion }?.key
    }

  private fun hotspotFailure(
    message: String,
    status: HotspotStatus = HotspotStatus.FAILED,
  ) = HotspotOutcome(
    status = status,
    reservationId = null,
    ssid = null,
    passphrase = null,
    securityType = WifiSecurityType.UNKNOWN,
    message = "munim-wifi: $message",
  )

  override fun startLocalOnlyHotspot(): Promise<HotspotOutcome> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return Promise.resolved(
        hotspotFailure("local-only hotspots require Android 8+", HotspotStatus.UNSUPPORTED)
      )
    }
    return startHotspot { callback -> wifiManager.startLocalOnlyHotspot(callback, workerHandler) }
  }

  override fun startConfiguredHotspot(options: HotspotOptions): Promise<HotspotOutcome> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
      return Promise.resolved(
        hotspotFailure("a custom hotspot configuration requires Android 16+", HotspotStatus.UNSUPPORTED)
      )
    }
    val configuration = try {
      HotspotConfigurationApi36.build(options)
    } catch (error: UnsupportedOperationException) {
      return Promise.resolved(hotspotFailure(error.message.orEmpty(), HotspotStatus.UNSUPPORTED))
    } catch (error: RuntimeException) {
      return Promise.resolved(hotspotFailure(error.message ?: "Android rejected the hotspot configuration"))
    }
    return startHotspot { callback ->
      wifiManager.startLocalOnlyHotspotWithConfiguration(
        configuration,
        { command -> workerHandler.post(command) },
        callback,
      )
    }
  }

  @RequiresApi(Build.VERSION_CODES.O)
  private fun startHotspot(start: (WifiManager.LocalOnlyHotspotCallback) -> Unit): Promise<HotspotOutcome> {
    if (!hasWifiScanPermission()) {
      return Promise.resolved(hotspotFailure(
        "the Nearby Wi-Fi Devices permission (Android 13+) or location (Android 12 and below) is required to start a hotspot"
      ))
    }
    val promise = Promise<HotspotOutcome>()
    val settled = AtomicBoolean(false)
    try {
      start(object : WifiManager.LocalOnlyHotspotCallback() {
        override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
          if (!settled.compareAndSet(false, true)) return
          val reservationId = UUID.randomUUID().toString()
          hotspotReservations[reservationId] = reservation
          promise.resolve(describeHotspot(reservation, reservationId))
        }

        override fun onFailed(reason: Int) {
          if (!settled.compareAndSet(false, true)) return
          promise.resolve(hotspotFailure("the hotspot failed to start (reason $reason)"))
        }
      })
    } catch (error: Throwable) {
      if (settled.compareAndSet(false, true)) {
        promise.resolve(hotspotFailure(error.message ?: "the hotspot failed to start"))
      }
    }
    return promise
  }

  override fun stopLocalOnlyHotspot(reservationId: String): Promise<HotspotOutcome> = Promise.parallel {
    val reservation = hotspotReservations.remove(reservationId)
    if (reservation == null) {
      HotspotOutcome(
        status = HotspotStatus.FAILED,
        reservationId = reservationId,
        ssid = null,
        passphrase = null,
        securityType = WifiSecurityType.UNKNOWN,
        message = "munim-wifi: no hotspot reservation matches \"$reservationId\"",
      )
    } else {
      reservation.close()
      HotspotOutcome(
        status = HotspotStatus.STOPPED,
        reservationId = reservationId,
        ssid = null,
        passphrase = null,
        securityType = WifiSecurityType.UNKNOWN,
        message = null,
      )
    }
  }

  override fun getWifiCapabilityStatus(): Promise<WifiCapabilityStatus> = Promise.parallel {
    val packageManager = context.packageManager
    val atLeastQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    WifiCapabilityStatus(
      platform = "android",
      scan = CapabilityAvailability.SUPPORTED,
      localNetworkRequest = availability(atLeastQ),
      managedConfiguration = availability(atLeastQ),
      networkSuggestions = availability(atLeastQ),
      userSavedNetworkIntent = availability(atLeastQ),
      localOnlyHotspot = availability(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O),
      wifiDirect = availability(packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)),
      wifiAware = availability(
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
          packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
      ),
      wifiRtt = availability(
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
          packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
      ),
      locationPermission = permissionState(hasLocationPermission()),
      nearbyWifiPermission = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        PermissionState.UNAVAILABLE
      } else {
        permissionState(hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES))
      },
      wifiInformationPermission = permissionState(hasPermission(Manifest.permission.ACCESS_WIFI_STATE)),
      localNetworkPermission = localNetworkPermissionState(),
    )
  }

  override fun getWifiFeatures(): Promise<WifiFeatures> = Promise.parallel {
    val wifi = wifiManager
    val q = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val r = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val t = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val u = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val v = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
    val rtt = if (u) WifiRtt.characteristics(context) else null
    WifiFeatures(
      available = true,
      supportedStandards = if (r) {
        STANDARDS.filter { wifi.isWifiStandardSupported(it) }.map(::wifiStandard).toTypedArray()
      } else {
        emptyArray()
      },
      supportedBandsGhz = listOfNotNull(
        // Every Android phone with Wi-Fi has 2.4 GHz; the query exists since Android 12.
        2.4.takeIf { !s || wifi.is24GHzBandSupported },
        5.0.takeIf { wifi.is5GHzBandSupported },
        6.0.takeIf { r && wifi.is6GHzBandSupported },
        60.0.takeIf { s && wifi.is60GHzBandSupported },
      ).toDoubleArray(),
      wpa3Personal = if (q) wifi.isWpa3SaeSupported else null,
      wpa3PersonalH2e = if (s) wifi.isWpa3SaeH2eSupported else null,
      wpa3Enterprise192Bit = if (q) wifi.isWpa3SuiteBSupported else null,
      enhancedOpen = if (q) wifi.isEnhancedOpenSupported else null,
      wep = if (v) wifi.isWepSupported else null,
      wpaPersonal = if (v) wifi.isWpaPersonalSupported else null,
      passpoint = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_PASSPOINT),
      easyConnect = if (q) wifi.isEasyConnectSupported else null,
      trustOnFirstUse = if (t) wifi.isTrustOnFirstUseSupported else null,
      tls13 = if (u) wifi.isTlsV13Supported else null,
      stationAndHotspot = if (r) wifi.isStaApConcurrencySupported else null,
      localOnlyConcurrency = if (s) wifi.isStaConcurrencyForLocalOnlyConnectionsSupported else null,
      multiInternet = if (t) {
        when (wifi.staConcurrencyForMultiInternetMode) {
          WifiManager.WIFI_MULTI_INTERNET_MODE_DBS_AP -> MultiInternetMode.DUALBANDSAMEAP
          WifiManager.WIFI_MULTI_INTERNET_MODE_MULTI_AP -> MultiInternetMode.MULTIPLEAP
          else -> MultiInternetMode.UNSUPPORTED
        }
      } else {
        null
      },
      makeBeforeBreak = if (s) wifi.isMakeBeforeBreakWifiSwitchingSupported else null,
      dualBandSimultaneous = if (u) wifi.isDualBandSimultaneousSupported else null,
      tidToLinkMapping = if (u) wifi.isTidToLinkMappingNegotiationSupported else null,
      deviceToDeviceWhenWifiOff = if (v) wifi.isD2dSupportedWhenInfraStaDisabled else null,
      rttOneSided = rtt?.oneSided,
      rttNtb = rtt?.ntbInitiator,
      maxNetworkSuggestions = if (q) wifi.maxNumberOfNetworkSuggestionsPerApp.toDouble() else null,
      maxFrequenciesPerRequest = if (u) wifi.maxNumberOfChannelsPerNetworkSpecifierRequest.toDouble() else null,
    )
  }

  override fun getScanThrottleStatus(): Promise<ScanThrottleStatus> = Promise.parallel {
    val throttleEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        wifiManager.isScanThrottleEnabled
      } catch (_: Throwable) {
        null
      }
    } else {
      null
    }
    val now = SystemClock.elapsedRealtime()
    val (count, oldest) = synchronized(scanStartTimes) {
      pruneScanStartTimes(now)
      scanStartTimes.size to scanStartTimes.firstOrNull()
    }
    val nextAllowedElapsed = if (throttleEnabled != false && count >= SCAN_THROTTLE_MAX && oldest != null) {
      oldest + SCAN_THROTTLE_WINDOW_MS
    } else {
      now
    }
    ScanThrottleStatus(
      throttleEnabled = throttleEnabled,
      maxScans = SCAN_THROTTLE_MAX.toDouble(),
      windowMs = SCAN_THROTTLE_WINDOW_MS.toDouble(),
      scansInWindow = count.toDouble(),
      nextScanAllowedAt = (System.currentTimeMillis() + (nextAllowedElapsed - now)).toDouble(),
      cachedResultsAgeMs = cachedResultsAgeMs()?.toDouble(),
    )
  }

  override fun rangeToAccessPoints(options: RttRangingOptions): Promise<RttRangingOutcome> {
    val promise = Promise<RttRangingOutcome>()
    try {
      val timeout = options?.timeout ?: 10_000.0
      require(timeout.isFinite() && timeout in 1_000.0..30_000.0) {
        "munim-wifi: ranging timeout must be between 1000 and 30000 milliseconds"
      }
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
      ) {
        promise.resolve(rttOutcome(
          RttRangingStatus.UNSUPPORTED,
          "munim-wifi: this device has no Wi-Fi RTT (IEEE 802.11mc) support",
        ))
        return promise
      }
      if (!hasWifiScanPermission()) {
        promise.resolve(rttOutcome(
          RttRangingStatus.PERMISSIONDENIED,
          "munim-wifi: Wi-Fi RTT needs the same permissions as scanning " +
            "(Nearby Wi-Fi Devices on Android 13+, precise location below)",
        ))
        return promise
      }
      WifiRtt.range(
        context = context,
        wifiManager = wifiManager,
        handler = workerHandler,
        bssids = options?.bssids?.toList(),
        includeOneSided = options?.includeOneSided == true,
        timeoutMs = timeout.toLong(),
        burstSize = options.burstSize?.toInt(),
        onDone = promise::resolve,
      )
    } catch (error: Throwable) {
      promise.reject(error)
    }
    return promise
  }

  override fun getNetworkDiagnostics(): Promise<NetworkDiagnostics> = Promise.parallel {
    buildDiagnostics(connectivityManager.activeNetwork, null)
  }

  override fun isInternetReachable(options: ReachabilityOptions): Promise<Boolean> = Promise.parallel {
    val timeout = options?.timeout ?: 5_000.0
    require(timeout.isFinite() && timeout in 1_000.0..30_000.0) {
      "munim-wifi: reachability timeout must be between 1000 and 30000 milliseconds"
    }
    val network = connectivityManager.activeNetwork ?: return@parallel false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@parallel false
    val probeUrl = options?.probeUrl
    if (probeUrl == null) {
      return@parallel capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
        !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
    }
    val url = URL(probeUrl)
    require(url.protocol == "https" || url.protocol == "http") {
      "munim-wifi: probeUrl must be an http(s) URL"
    }
    var connection: HttpURLConnection? = null
    try {
      connection = (network.openConnection(url) as HttpURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
        connectTimeout = timeout.toInt()
        readTimeout = timeout.toInt()
        requestMethod = "GET"
        setRequestProperty("Cache-Control", "no-cache")
      }
      connection.responseCode in 200..299
    } catch (error: IOException) {
      if (isLocalNetworkBlock(network, url, error)) {
        throw SecurityException(LocalNetworkAccess.deniedMessage("probing ${url.host}"), error)
      }
      false
    } catch (error: SecurityException) {
      if (localNetworkPermissionEnforced() && !hasPermission(ACCESS_LOCAL_NETWORK)) {
        throw SecurityException(LocalNetworkAccess.deniedMessage("probing ${url.host}"), error)
      }
      throw error
    } finally {
      connection?.disconnect()
    }
  }

  /**
   * Android 17 blocks LAN traffic without ACCESS_LOCAL_NETWORK: UDP fails with
   * EPERM and TCP connects time out. Only reported as a permission problem when
   * the permission is actually missing and the target is a local address.
   */
  private fun isLocalNetworkBlock(network: Network, url: URL, error: IOException): Boolean {
    if (!localNetworkPermissionEnforced() || hasPermission(ACCESS_LOCAL_NETWORK)) return false
    if (LocalNetworkAccess.isEperm(error)) return true
    if (error !is java.net.SocketTimeoutException && error !is java.net.ConnectException) return false
    return try {
      network.getAllByName(url.host).any(LocalNetworkAccess::isLocalAddress)
    } catch (_: Throwable) {
      false
    }
  }

  /**
   * Follows the default network. The capabilities and link properties the
   * callback delivers are reused instead of being queried again, and the
   * burst of callbacks Android sends for one change (available, capabilities,
   * link properties) is coalesced into one update. Updates identical to the
   * previous one (apart from the timestamp) are dropped.
   */
  override fun startNetworkObserver(onUpdate: (diagnostics: NetworkDiagnostics) -> Unit) {
    synchronized(observerLock) {
      stopNetworkObserverLocked()
      // Android 12+: ask for unredacted WifiInfo in the capabilities, so updates
      // read SSID/RSSI/link speed from the callback (when the app holds
      // location) instead of calling WifiManager again.
      val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ObserverCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)
      } else {
        ObserverCallback()
      }
      networkObserverEmit = onUpdate
      networkObserverCallback = callback
      workerHandler.post {
        clearObserverNetwork()
        lastObserverDiagnostics = null
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        connectivityManager.registerDefaultNetworkCallback(callback, workerHandler)
      } else {
        connectivityManager.registerDefaultNetworkCallback(callback)
      }
    }
  }

  override fun stopNetworkObserver() {
    synchronized(observerLock) {
      stopNetworkObserverLocked()
    }
  }

  private fun stopNetworkObserverLocked() {
    networkObserverEmit = null
    networkObserverCallback?.let {
      try {
        connectivityManager.unregisterNetworkCallback(it)
      } catch (_: IllegalArgumentException) {
        // Already unregistered.
      }
    }
    networkObserverCallback = null
    workerHandler.removeCallbacks(flushObserverRunnable)
  }

  /** Default-network callback; every event is handled on the worker thread. */
  private inner class ObserverCallback : ConnectivityManager.NetworkCallback {
    constructor() : super()

    @RequiresApi(Build.VERSION_CODES.S)
    constructor(flags: Int) : super(flags)

    override fun onAvailable(network: Network) = onWorker {
      if (observerNetwork != network) {
        observerCapabilities = null
        observerLinkProperties = null
      }
      observerNetwork = network
      scheduleObserverFlush()
    }

    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = onWorker {
      observerNetwork = network
      observerCapabilities = networkCapabilities
      scheduleObserverFlush()
    }

    override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = onWorker {
      observerNetwork = network
      observerLinkProperties = linkProperties
      scheduleObserverFlush()
    }

    override fun onLost(network: Network) = onWorker {
      if (observerNetwork != null && observerNetwork != network) return@onWorker
      clearObserverNetwork()
      emitObserverUpdate(buildDiagnostics(null, NetworkState.LOST))
    }

    override fun onUnavailable() = onWorker {
      clearObserverNetwork()
      emitObserverUpdate(buildDiagnostics(null, NetworkState.UNAVAILABLE))
    }
  }

  /** Runs [block] on the worker thread (inline when already there). */
  private fun onWorker(block: () -> Unit) {
    if (Looper.myLooper() == workerHandler.looper) {
      block()
    } else {
      workerHandler.post(block)
    }
  }

  private fun clearObserverNetwork() {
    workerHandler.removeCallbacks(flushObserverRunnable)
    observerNetwork = null
    observerCapabilities = null
    observerLinkProperties = null
  }

  private fun scheduleObserverFlush() {
    workerHandler.removeCallbacks(flushObserverRunnable)
    workerHandler.postDelayed(flushObserverRunnable, OBSERVER_COALESCE_MS)
  }

  private fun flushNetworkObserver() {
    val network = observerNetwork ?: return
    emitObserverUpdate(
      buildDiagnostics(
        network,
        NetworkState.AVAILABLE,
        capabilitiesOverride = observerCapabilities,
        linkPropertiesOverride = observerLinkProperties,
      )
    )
  }

  /** Worker thread only. */
  private fun emitObserverUpdate(diagnostics: NetworkDiagnostics) {
    val emitter = networkObserverEmit ?: return
    val previous = lastObserverDiagnostics
    if (previous != null && previous.copy(timestamp = diagnostics.timestamp) == diagnostics) return
    lastObserverDiagnostics = diagnostics
    try {
      emitter(diagnostics)
    } catch (_: Throwable) {
      // Never crash the app because a JS listener threw.
    }
  }

  override fun startWifiStateObserver(onChange: (event: WifiStateEvent) -> Unit) {
    synchronized(wifiStateLock) {
      stopWifiStateObserverLocked()
      wifiStateEmit = onChange
      if (Build.VERSION.SDK_INT >= WIFI_STATE_LISTENER_SDK) {
        wifiStateListener = WifiStateListenerApi36.add(wifiManager, workerHandler) {
          emitWifiState(wifiManager.wifiState)
        }
        // The listener only reports changes; deliver the current state first.
        workerHandler.post { emitWifiState(wifiManager.wifiState) }
      } else {
        // Sticky broadcast: registering delivers the current state straight away.
        val receiver = object : BroadcastReceiver() {
          override fun onReceive(receiverContext: Context, intent: Intent) {
            if (intent.action != WifiManager.WIFI_STATE_CHANGED_ACTION) return
            emitWifiState(intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN))
          }
        }
        wifiStateReceiver = receiver
        val filter = IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          context.registerReceiver(receiver, filter, null, workerHandler, Context.RECEIVER_NOT_EXPORTED)
        } else {
          context.registerReceiver(receiver, filter, null, workerHandler)
        }
      }
    }
  }

  override fun stopWifiStateObserver() {
    synchronized(wifiStateLock) {
      stopWifiStateObserverLocked()
    }
  }

  private fun stopWifiStateObserverLocked() {
    wifiStateEmit = null
    lastWifiState = null
    wifiStateListener?.let {
      if (Build.VERSION.SDK_INT >= WIFI_STATE_LISTENER_SDK) WifiStateListenerApi36.remove(wifiManager, it)
    }
    wifiStateListener = null
    wifiStateReceiver?.let(::unregisterReceiverSafely)
    wifiStateReceiver = null
  }

  /** Runs on the main thread; drops repeats of the last reported state. */
  private fun emitWifiState(state: Int) {
    val emitter = wifiStateEmit ?: return
    if (lastWifiState == state) return
    lastWifiState = state
    val radioState = when (state) {
      WifiManager.WIFI_STATE_DISABLED -> WifiRadioState.DISABLED
      WifiManager.WIFI_STATE_DISABLING -> WifiRadioState.DISABLING
      WifiManager.WIFI_STATE_ENABLED -> WifiRadioState.ENABLED
      WifiManager.WIFI_STATE_ENABLING -> WifiRadioState.ENABLING
      else -> WifiRadioState.UNKNOWN
    }
    try {
      emitter(
        WifiStateEvent(
          enabled = radioState == WifiRadioState.ENABLED,
          state = radioState,
          timestamp = System.currentTimeMillis().toDouble(),
        )
      )
    } catch (_: Throwable) {
      // Never crash the app because a JS listener threw.
    }
  }

  override fun startServiceDiscovery(
    type: String,
    options: ServiceDiscoveryOptions,
    onFound: (service: DiscoveredService) -> Unit,
    onLost: (service: DiscoveredService) -> Unit,
    onError: ((message: String) -> Unit)?,
  ): String {
    val serviceType = type.trimEnd('.')
    require(SERVICE_TYPE_PATTERN.matches(serviceType)) {
      "munim-wifi: service type must look like \"_name._tcp\" or \"_name._udp\""
    }
    val resolveTimeout = options?.resolveTimeout ?: 5_000.0
    require(resolveTimeout.isFinite() && resolveTimeout in 1_000.0..30_000.0) {
      "munim-wifi: resolveTimeout must be between 1000 and 30000 milliseconds"
    }
    val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val id = UUID.randomUUID().toString()
    val session = NsdDiscoverySession(
      nsdManager = nsdManager,
      handler = workerHandler,
      id = id,
      type = serviceType,
      domain = options?.domain?.takeIf { it.isNotBlank() } ?: "local.",
      resolve = options?.resolve != false,
      resolveTimeoutMs = resolveTimeout.toLong(),
      showPicker = options?.showPicker == true && Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK,
      onFound = onFound,
      onLost = onLost,
      onError = onError,
    )
    discoverySessions[id] = session
    session.start()
    return id
  }

  override fun stopServiceDiscovery(discoveryId: String) {
    discoverySessions.remove(discoveryId)?.stop()
  }

  /**
   * Android 17 (API 37) gates mDNS/NSD and LAN sockets behind the runtime
   * ACCESS_LOCAL_NETWORK permission for apps targeting API 37+. Earlier
   * versions (and lower targets) need nothing, so they resolve 'granted'.
   */
  override fun requestLocalNetworkPermission(timeoutMs: Double?): Promise<PermissionState> {
    if (Build.VERSION.SDK_INT < LOCAL_NETWORK_PERMISSION_SDK ||
      hasPermission(ACCESS_LOCAL_NETWORK) ||
      !isDeclaredInManifest(ACCESS_LOCAL_NETWORK)
    ) {
      return Promise.resolved(localNetworkRequestOutcome())
    }
    val promise = Promise<PermissionState>()
    requestPermissions(listOf(ACCESS_LOCAL_NETWORK)) { promise.resolve(localNetworkRequestOutcome()) }
    return promise
  }

  private fun localNetworkRequestOutcome(): PermissionState =
    if (hasLocalNetworkAccess()) PermissionState.GRANTED else PermissionState.DENIED

  override fun addListener(eventName: String) = Unit

  override fun removeListeners(count: Double) = Unit

  private fun localNetworkOutcome(
    status: ConnectionStatus,
    ssid: String? = null,
    leaseId: String? = null,
    boundProcess: Boolean = false,
    message: String? = null,
    failureReason: ConnectionFailureReason? = null,
    mode: ConnectionMode = ConnectionMode.LOCALNETWORK,
  ): ConnectionOutcome = ConnectionOutcome(
    status = status,
    mode = mode,
    ssid = ssid,
    leaseId = leaseId,
    configurationId = null,
    boundProcess = boundProcess,
    message = message,
    failureReason = failureReason,
  )

  private fun requirePassphrase(passphrase: String?): String {
    require(!passphrase.isNullOrEmpty()) { "munim-wifi: a passphrase is required for this security type" }
    return passphrase
  }

  private fun buildSuggestion(
    ssid: String,
    securityType: WifiSecurityType,
    passphrase: String?,
    enterprise: EnterpriseCredentials?,
    passpoint: PasspointConfig?,
    bssid: String?,
    hidden: Boolean?,
    appInteractionRequired: Boolean?,
    extras: NativeNetworkSuggestionOptions? = null,
  ): WifiNetworkSuggestion {
    val builder = WifiNetworkSuggestion.Builder()
    if (securityType == WifiSecurityType.PASSPOINT) {
      // Passpoint suggestions match networks by provider, never by SSID.
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        throw UnsupportedOperationException("munim-wifi: Passpoint suggestions require Android 11+")
      }
      builder.setPasspointConfig(
        buildPasspointConfig(
          passpoint ?: throw IllegalArgumentException("munim-wifi: Passpoint networks require a passpoint configuration"),
          enterprise ?: throw IllegalArgumentException("munim-wifi: Passpoint networks require EAP credentials"),
        )
      )
    } else {
      builder.setSsid(ssid)
      bssid?.takeIf { it.isNotBlank() }?.let { builder.setBssid(MacAddress.fromString(it)) }
    }
    when (securityType) {
      WifiSecurityType.OPEN, WifiSecurityType.PASSPOINT -> Unit
      WifiSecurityType.OWE -> builder.setIsEnhancedOpen(true)
      WifiSecurityType.WPA2 -> builder.setWpa2Passphrase(requirePassphrase(passphrase))
      WifiSecurityType.WPA3 -> builder.setWpa3Passphrase(requirePassphrase(passphrase))
      WifiSecurityType.ENTERPRISE -> {
        val credentials = enterprise
          ?: throw IllegalArgumentException("munim-wifi: enterprise networks require EAP credentials")
        val config = buildEnterpriseConfig(credentials)
        if (credentials.wpa3 == true) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setWpa3EnterpriseStandardModeConfig(config)
          } else {
            @Suppress("DEPRECATION")
            builder.setWpa3EnterpriseConfig(config)
          }
        } else {
          builder.setWpa2EnterpriseConfig(config)
        }
      }
      else -> throw UnsupportedOperationException(
        "munim-wifi: $securityType networks are not supported by this suggestion API yet"
      )
    }
    if (hidden == true) builder.setIsHiddenSsid(true)
    if (appInteractionRequired == true) builder.setIsAppInteractionRequired(true)
    extras?.priority?.let { builder.setPriority(it.toInt()) }
    extras?.metered?.let { builder.setIsMetered(it) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      extras?.autojoin?.let { builder.setIsInitialAutojoinEnabled(it) }
      extras?.shareCredentialsWithUser?.let { builder.setCredentialSharedWithUser(it) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      extras?.priorityGroup?.let { builder.setPriorityGroup(it.toInt()) }
      extras?.nonPersistentMac?.let {
        builder.setMacRandomizationSetting(
          if (it) WifiNetworkSuggestion.RANDOMIZATION_NON_PERSISTENT else WifiNetworkSuggestion.RANDOMIZATION_PERSISTENT
        )
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      extras?.wifi7Enabled?.let { builder.setWifi7Enabled(it) }
    }
    return builder.build()
  }

  private fun buildEnterpriseConfig(credentials: EnterpriseCredentials): WifiEnterpriseConfig {
    val config = WifiEnterpriseConfig()
    config.setEapMethod(when (credentials.method) {
      EapMethod.PEAP -> WifiEnterpriseConfig.Eap.PEAP
      EapMethod.TTLS -> WifiEnterpriseConfig.Eap.TTLS
      EapMethod.TLS -> WifiEnterpriseConfig.Eap.TLS
      EapMethod.PWD -> WifiEnterpriseConfig.Eap.PWD
      EapMethod.SIM -> WifiEnterpriseConfig.Eap.SIM
      EapMethod.AKA -> WifiEnterpriseConfig.Eap.AKA
      EapMethod.AKAPRIME -> WifiEnterpriseConfig.Eap.AKA_PRIME
      EapMethod.FAST -> throw UnsupportedOperationException("munim-wifi: EAP-FAST is not supported on Android")
    })
    credentials.phase2?.let { phase2 ->
      config.setPhase2Method(when (phase2) {
        EapPhase2Method.NONE -> WifiEnterpriseConfig.Phase2.NONE
        EapPhase2Method.PAP -> WifiEnterpriseConfig.Phase2.PAP
        EapPhase2Method.MSCHAP -> WifiEnterpriseConfig.Phase2.MSCHAP
        EapPhase2Method.MSCHAPV2 -> WifiEnterpriseConfig.Phase2.MSCHAPV2
        EapPhase2Method.GTC -> WifiEnterpriseConfig.Phase2.GTC
        EapPhase2Method.CHAP, EapPhase2Method.EAP -> throw UnsupportedOperationException(
          "munim-wifi: phase 2 method ${phase2.name.lowercase()} is not supported on Android"
        )
      })
    }
    credentials.identity?.let { config.setIdentity(it) }
    credentials.anonymousIdentity?.let { config.setAnonymousIdentity(it) }
    credentials.password?.let { config.setPassword(it) }
    credentials.serverDomain?.takeIf { it.isNotBlank() }?.let { config.setDomainSuffixMatch(it) }
    credentials.tlsVersion?.let { version ->
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        config.setMinimumTlsVersion(when (version) {
          EapTlsVersion.TLS10 -> WifiEnterpriseConfig.TLS_V1_0
          EapTlsVersion.TLS11 -> WifiEnterpriseConfig.TLS_V1_1
          EapTlsVersion.TLS12 -> WifiEnterpriseConfig.TLS_V1_2
          EapTlsVersion.TLS13 -> WifiEnterpriseConfig.TLS_V1_3
        })
      }
    }
    credentials.caCertificates?.takeIf { it.isNotEmpty() }?.let { encoded ->
      config.setCaCertificates(encoded.map(::parseCertificate).toTypedArray())
    }
    credentials.clientCertificate?.takeIf { it.isNotBlank() }?.let { encoded ->
      val (key, chain) = parsePkcs12(encoded, credentials.clientCertificatePassword.orEmpty())
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        config.setClientKeyEntryWithCertificateChain(key, chain.toTypedArray())
      } else {
        config.setClientKeyEntry(key, chain.first())
      }
    }
    return config
  }

  @RequiresApi(Build.VERSION_CODES.R)
  private fun buildPasspointConfig(
    passpoint: PasspointConfig,
    eap: EnterpriseCredentials,
  ): PasspointConfiguration {
    val homeSp = HomeSp().apply {
      fqdn = passpoint.domainName
      friendlyName = passpoint.friendlyName ?: passpoint.domainName
      passpoint.roamingConsortiumOIs?.takeIf { it.isNotEmpty() }?.let { ois ->
        roamingConsortiumOis = ois.map { it.toLong(16) }.toLongArray()
      }
    }
    val credential = Credential().apply {
      realm = passpoint.realm ?: passpoint.domainName
      eap.caCertificates?.firstOrNull()?.let { caCertificate = parseCertificate(it) }
    }
    when (eap.method) {
      EapMethod.TTLS -> credential.userCredential = Credential.UserCredential().apply {
        username = eap.identity
          ?: throw IllegalArgumentException("munim-wifi: Passpoint TTLS requires an identity")
        // PasspointConfiguration stores user-credential passwords base64-encoded.
        password = Base64.encodeToString(
          (eap.password ?: throw IllegalArgumentException("munim-wifi: Passpoint TTLS requires a password"))
            .toByteArray(Charsets.UTF_8),
          Base64.NO_WRAP,
        )
        eapType = EAP_TYPE_TTLS
        nonEapInnerMethod = when (eap.phase2) {
          EapPhase2Method.PAP -> "PAP"
          EapPhase2Method.MSCHAP -> "MS-CHAP"
          null, EapPhase2Method.MSCHAPV2 -> "MS-CHAP-V2"
          else -> throw UnsupportedOperationException(
            "munim-wifi: Passpoint TTLS supports pap, mschap and mschapv2 inner methods"
          )
        }
      }
      EapMethod.TLS -> {
        val (key, chain) = parsePkcs12(
          eap.clientCertificate
            ?: throw IllegalArgumentException("munim-wifi: Passpoint TLS requires a client certificate"),
          eap.clientCertificatePassword.orEmpty(),
        )
        credential.certCredential = Credential.CertificateCredential().apply {
          certType = "x509v3"
          certSha256Fingerprint = MessageDigest.getInstance("SHA-256").digest(chain.first().encoded)
        }
        credential.clientCertificateChain = chain.toTypedArray()
        credential.clientPrivateKey = key
      }
      EapMethod.SIM, EapMethod.AKA, EapMethod.AKAPRIME ->
        credential.simCredential = Credential.SimCredential().apply {
          imsi = passpoint.mccAndMncs?.firstOrNull()?.let { "$it*" }
            ?: throw IllegalArgumentException("munim-wifi: SIM-based Passpoint requires mccAndMncs")
          eapType = when (eap.method) {
            EapMethod.SIM -> EAP_TYPE_SIM
            EapMethod.AKA -> EAP_TYPE_AKA
            else -> EAP_TYPE_AKA_PRIME
          }
        }
      else -> throw UnsupportedOperationException(
        "munim-wifi: Passpoint on Android supports ttls, tls, sim, aka and akaPrime"
      )
    }
    return PasspointConfiguration().apply {
      this.homeSp = homeSp
      this.credential = credential
    }
  }

  /** Base64 DER or a PEM block. */
  private fun decodeCertificateData(encoded: String): ByteArray {
    val body = if (encoded.contains("-----BEGIN")) {
      encoded.lines().filterNot { it.startsWith("-----") }.joinToString("")
    } else {
      encoded
    }
    return Base64.decode(body.filterNot(Char::isWhitespace), Base64.DEFAULT)
  }

  private fun parseCertificate(encoded: String): X509Certificate =
    CertificateFactory.getInstance("X.509")
      .generateCertificate(ByteArrayInputStream(decodeCertificateData(encoded))) as X509Certificate

  private fun parsePkcs12(encoded: String, password: String): Pair<PrivateKey, List<X509Certificate>> {
    val keyStore = KeyStore.getInstance("PKCS12")
    keyStore.load(ByteArrayInputStream(decodeCertificateData(encoded)), password.toCharArray())
    val alias = keyStore.aliases().toList().firstOrNull { keyStore.isKeyEntry(it) }
      ?: throw IllegalArgumentException("munim-wifi: the PKCS#12 client certificate has no private key")
    val key = keyStore.getKey(alias, password.toCharArray()) as PrivateKey
    val chain = keyStore.getCertificateChain(alias)?.map { it as X509Certificate }
      ?: throw IllegalArgumentException("munim-wifi: the PKCS#12 client certificate has no certificate chain")
    return key to chain
  }

  private fun validateIdentifier(ssid: String, securityType: WifiSecurityType) {
    if (securityType == WifiSecurityType.PASSPOINT) {
      require(ssid.isNotBlank() && '\u0000' !in ssid) {
        "munim-wifi: a non-empty identifier is required"
      }
      return
    }
    validateSsid(ssid)
  }

  private fun buildUserSavedNetworkIntent(options: NativeConnectionOptions?): Intent {
    if (options != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        val suggestion = buildSuggestion(
          ssid = options.ssid,
          securityType = options.securityType,
          passphrase = options.passphrase,
          enterprise = options.enterprise,
          passpoint = options.passpoint,
          bssid = options.bssid,
          hidden = options.hidden,
          appInteractionRequired = null,
        )
        return Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(
          Settings.EXTRA_WIFI_NETWORK_LIST,
          arrayListOf(suggestion),
        )
      } catch (_: UnsupportedOperationException) {
        // Fall through to the generic Wi-Fi panel.
      }
    }
    return Intent(Settings.Panel.ACTION_WIFI)
  }

  private fun suggestionStatusMessage(status: Int): String = when (status) {
    WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED ->
      "munim-wifi: the user has disallowed suggestions from this app"
    WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_EXCEEDS_MAX_PER_APP ->
      "munim-wifi: this app has reached the per-app suggestion limit"
    WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_NOT_ALLOWED ->
      "munim-wifi: this app is not allowed to add suggestions"
    WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_INVALID ->
      "munim-wifi: Android rejected the suggestion as invalid"
    WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_INTERNAL ->
      "munim-wifi: an internal Wi-Fi service error occurred"
    else -> "munim-wifi: the suggestion operation failed with status $status"
  }

  @Suppress("DEPRECATION")
  private fun describeHotspot(
    reservation: WifiManager.LocalOnlyHotspotReservation,
    reservationId: String,
  ): HotspotOutcome {
    var ssid: String? = null
    var passphrase: String? = null
    var securityType = WifiSecurityType.UNKNOWN
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val config = reservation.softApConfiguration
      ssid = config.ssid
      passphrase = config.passphrase
      securityType = when (config.securityType) {
        SoftApConfiguration.SECURITY_TYPE_OPEN -> WifiSecurityType.OPEN
        SoftApConfiguration.SECURITY_TYPE_WPA2_PSK -> WifiSecurityType.WPA2
        SoftApConfiguration.SECURITY_TYPE_WPA3_SAE,
        SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION,
        -> WifiSecurityType.WPA3
        else -> WifiSecurityType.UNKNOWN
      }
    } else {
      @Suppress("DEPRECATION")
      val config = reservation.wifiConfiguration
      ssid = config?.SSID?.removeSurrounding("\"")
      passphrase = config?.preSharedKey?.removeSurrounding("\"")
      securityType = if (passphrase.isNullOrEmpty()) WifiSecurityType.OPEN else WifiSecurityType.WPA2
    }
    return HotspotOutcome(
      status = HotspotStatus.STARTED,
      reservationId = reservationId,
      ssid = ssid,
      passphrase = passphrase,
      securityType = securityType,
      message = null,
    )
  }

  private fun availability(supported: Boolean): CapabilityAvailability =
    if (supported) CapabilityAvailability.SUPPORTED else CapabilityAvailability.UNSUPPORTED

  private fun permissionState(granted: Boolean): PermissionState =
    if (granted) PermissionState.GRANTED else PermissionState.DENIED

  /**
   * [capabilitiesOverride] / [linkPropertiesOverride] are what a network
   * callback just delivered; passing them saves re-querying ConnectivityManager.
   */
  private fun buildDiagnostics(
    networkOverride: Network?,
    stateOverride: NetworkState?,
    capabilitiesOverride: NetworkCapabilities? = null,
    linkPropertiesOverride: LinkProperties? = null,
  ): NetworkDiagnostics {
    val network = networkOverride ?: if (stateOverride == null) connectivityManager.activeNetwork else null
    val capabilities = capabilitiesOverride ?: network?.let { connectivityManager.getNetworkCapabilities(it) }
    val linkProperties = linkPropertiesOverride ?: network?.let { connectivityManager.getLinkProperties(it) }
    val state = stateOverride
      ?: if (network != null && capabilities != null) NetworkState.AVAILABLE else NetworkState.UNAVAILABLE
    val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    return NetworkDiagnostics(
      timestamp = System.currentTimeMillis().toDouble(),
      state = state,
      validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
      captivePortal = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
      metered = capabilities?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) },
      constrained = if (capabilities != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED)
      } else {
        null
      },
      currentNetwork = if (isWifi) {
        currentNetworkInfo(wifiInfoFrom(capabilities), linkProperties)
      } else {
        null
      },
      linkProperties = linkProperties?.let(::toNetworkLinkProperties),
      transports = capabilities?.let(::transportsOf),
      signalStrength = if (capabilities != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        capabilities.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED }?.toDouble()
      } else {
        null
      },
      downstreamBandwidthKbps = capabilities?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }?.toDouble(),
      upstreamBandwidthKbps = capabilities?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }?.toDouble(),
      bandwidthConstrained = if (capabilities != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)
      } else {
        null
      },
    )
  }

  private fun transportsOf(capabilities: NetworkCapabilities): Array<NetworkTransport> =
    TRANSPORTS.filter { capabilities.hasTransport(it.second) }.map { it.first }.toTypedArray()

  private fun toNetworkLinkProperties(linkProperties: LinkProperties): NetworkLinkProperties =
    NetworkLinkProperties(
      interfaceName = linkProperties.interfaceName,
      addresses = linkProperties.linkAddresses.mapNotNull { it.address?.hostAddress }.toTypedArray(),
      dnsServers = linkProperties.dnsServers.mapNotNull { it.hostAddress }.toTypedArray(),
      routes = linkProperties.routes.map { route ->
        route.gateway?.hostAddress?.let { gateway -> "${route.destination} via $gateway" }
          ?: route.destination.toString()
      }.toTypedArray(),
      mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && linkProperties.mtu > 0) {
        linkProperties.mtu.toDouble()
      } else {
        null
      },
    )

  private fun connectWithSpecifier(options: ConnectionOptions): Promise<Unit> {
    if (options.isWEP == true || options.security == WifiSecurityType.WEP) {
      return Promise.rejected(UnsupportedOperationException("munim-wifi: WEP is not supported on Android 10+"))
    }
    if (!hasNearbyPermission()) {
      return Promise.rejected(SecurityException("munim-wifi: Nearby Wi-Fi Devices permission is required"))
    }

    requestedNetworkCallback?.let {
      try {
        connectivityManager.unregisterNetworkCallback(it)
      } catch (_: IllegalArgumentException) {
        // Ignore stale callbacks.
      }
    }
    restoreSpecifierBinding()

    val builder = WifiNetworkSpecifier.Builder().setSsid(options.ssid)
    options.bssid?.takeIf { it.isNotBlank() }?.let { builder.setBssid(MacAddress.fromString(it)) }
    val password = options.password?.takeIf { it.isNotEmpty() }
    when (options.security) {
      WifiSecurityType.WPA3 -> password?.let(builder::setWpa3Passphrase)
      WifiSecurityType.OWE ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) builder.setIsEnhancedOpen(true)
      WifiSecurityType.OPEN -> Unit
      else -> password?.let(builder::setWpa2Passphrase)
    }
    val request = NetworkRequest.Builder()
      .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
      .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      .setNetworkSpecifier(builder.build())
      .build()

    val promise = Promise<Unit>()
    val settled = AtomicBoolean(false)
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        synchronized(this@HybridMunimWifi) {
          if (!specifierBoundProcess) {
            specifierPreviousBoundNetwork = connectivityManager.boundNetworkForProcess
          }
          connectivityManager.bindProcessToNetwork(network)
          specifierBoundProcess = true
        }
        if (settled.compareAndSet(false, true)) promise.resolve(Unit)
      }

      override fun onUnavailable() {
        requestedNetworkCallback = null
        if (settled.compareAndSet(false, true)) {
          promise.reject(IllegalStateException("munim-wifi: Wi-Fi connection was unavailable or denied"))
        }
      }

      override fun onLost(network: Network) {
        // Restore whatever the app had bound before, like the lease path does,
        // rather than unbinding the process entirely.
        restoreSpecifierBinding()
      }
    }
    requestedNetworkCallback = callback
    val timeoutMs = normalizedConnectionTimeout(options.timeout)
    connectivityManager.requestNetwork(request, callback, timeoutMs.toInt())
    return promise
  }

  private fun restoreSpecifierBinding() {
    synchronized(this) {
      if (!specifierBoundProcess) return
      connectivityManager.bindProcessToNetwork(specifierPreviousBoundNetwork)
      specifierPreviousBoundNetwork = null
      specifierBoundProcess = false
    }
  }

  @Suppress("DEPRECATION")
  private fun connectLegacy(options: ConnectionOptions): Promise<Unit> = Promise.parallel {
    val configuration = WifiConfiguration().apply {
      SSID = quote(options.ssid)
      if (options.password.isNullOrEmpty()) {
        allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
      } else if (options.isWEP == true) {
        wepKeys[0] = quote(options.password)
        wepTxKeyIndex = 0
        allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
        allowedGroupCiphers.set(WifiConfiguration.GroupCipher.WEP40)
      } else {
        preSharedKey = quote(options.password)
      }
    }
    val networkId = wifiManager.addNetwork(configuration)
    check(networkId >= 0) { "munim-wifi: Android rejected the Wi-Fi configuration" }
    try {
      check(wifiManager.disconnect()) { "munim-wifi: could not disconnect from the current network" }
      check(wifiManager.enableNetwork(networkId, true)) { "munim-wifi: could not enable the requested network" }
      check(wifiManager.reconnect()) { "munim-wifi: could not reconnect Wi-Fi" }
      if (options.joinOnce != false) {
        temporaryLegacyNetworkId = networkId
      }
    } catch (error: Throwable) {
      wifiManager.removeNetwork(networkId)
      throw error
    }
    Unit
  }

  private fun validateConnectionOptions(options: ConnectionOptions) {
    validateSsid(options.ssid)
    options.password?.let { password ->
      require(password.isNotEmpty() && '\u0000' !in password) {
        "munim-wifi: password must be non-empty and contain no null characters"
      }
      require(password.toByteArray(Charsets.UTF_8).size <= 64) {
        "munim-wifi: password must not exceed 64 UTF-8 bytes"
      }
    }
    normalizedConnectionTimeout(options.timeout)
  }

  private fun validateSsid(ssid: String) {
    require(ssid.isNotBlank() && '\u0000' !in ssid) {
      "munim-wifi: SSID must be non-empty and contain no null characters"
    }
    require(ssid.toByteArray(Charsets.UTF_8).size <= 32) {
      "munim-wifi: SSID must not exceed 32 UTF-8 bytes"
    }
  }

  private fun ensureCanScan() {
    check(wifiManager.isWifiEnabled) { "munim-wifi: Wi-Fi is disabled" }
    if (!hasWifiScanPermission()) {
      throw SecurityException(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          if (nearbyWifiIsNeverForLocation()) {
            "munim-wifi: the Nearby Wi-Fi Devices permission is required for Wi-Fi scans"
          } else {
            "munim-wifi: Nearby Wi-Fi Devices and precise location permissions are required for Wi-Fi scans " +
              "(the app declares NEARBY_WIFI_DEVICES without neverForLocation)"
          }
        } else {
          "munim-wifi: precise location permission is required for Wi-Fi scans"
        }
      )
    }
  }

  /**
   * Scan results and local-only hotspots: NEARBY_WIFI_DEVICES on Android 13+
   * (plus location when the app did not assert neverForLocation), location
   * below 13.
   */
  private fun hasWifiScanPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES) &&
        (nearbyWifiIsNeverForLocation() || hasLocationPermission())
    } else {
      hasLocationPermission()
    }

  /** SSID/BSSID of the connected network is redacted without location on every API level. */
  private fun hasLocationPermission(): Boolean =
    hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
      (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION))

  private fun hasNearbyPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES)

  private fun permissionsToRequest(): List<String> {
    val location = listOf(
      Manifest.permission.ACCESS_FINE_LOCATION,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return location
    val permissions = mutableListOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    // Location is only asked for on 13+ when the app declares it (for example to
    // read the connected SSID) or when scans still need it (no neverForLocation).
    if (!nearbyWifiIsNeverForLocation() || isDeclaredInManifest(Manifest.permission.ACCESS_FINE_LOCATION)) {
      permissions += location.filter(::isDeclaredInManifest)
    }
    // Android 17: local network access is in the same Nearby devices group, so
    // it shares the dialog with NEARBY_WIFI_DEVICES.
    if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK && isDeclaredInManifest(ACCESS_LOCAL_NETWORK)) {
      permissions += ACCESS_LOCAL_NETWORK
    }
    return permissions
  }

  /**
   * Android 17 enforces ACCESS_LOCAL_NETWORK only for apps targeting API 37+
   * (compat change RESTRICT_LOCAL_NETWORK).
   */
  private fun localNetworkPermissionEnforced(): Boolean =
    Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK &&
      context.applicationInfo.targetSdkVersion >= LOCAL_NETWORK_PERMISSION_SDK

  private fun hasLocalNetworkAccess(): Boolean =
    !localNetworkPermissionEnforced() || hasPermission(ACCESS_LOCAL_NETWORK)

  private fun localNetworkPermissionState(): PermissionState = when {
    Build.VERSION.SDK_INT < LOCAL_NETWORK_PERMISSION_SDK -> PermissionState.UNAVAILABLE
    hasPermission(ACCESS_LOCAL_NETWORK) -> PermissionState.GRANTED
    !localNetworkPermissionEnforced() -> PermissionState.UNAVAILABLE
    else -> PermissionState.DENIED
  }

  /**
   * The app's declared permissions cannot change while it runs, so the
   * PackageManager round trip (a binder call that copies every requested
   * permission) happens once instead of on every scan and permission check.
   */
  @Suppress("DEPRECATION")
  private fun requestedPermissionsInfo(): PackageInfo? {
    cachedPermissionsInfo?.let { return it }
    return try {
      context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        .also { cachedPermissionsInfo = it }
    } catch (_: Throwable) {
      null
    }
  }

  private fun isDeclaredInManifest(permission: String): Boolean =
    requestedPermissionsInfo()?.requestedPermissions?.contains(permission) == true

  private fun nearbyWifiIsNeverForLocation(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val info = requestedPermissionsInfo() ?: return false
    val names = info.requestedPermissions ?: return false
    val flags = info.requestedPermissionsFlags ?: return false
    val index = names.indexOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    return index >= 0 && index < flags.size &&
      (flags[index] and PackageInfo.REQUESTED_PERMISSION_NEVER_FOR_LOCATION) != 0
  }

  private fun hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  /** Scan-result receivers run on the worker thread, off the UI thread. */
  private fun registerReceiver(receiver: BroadcastReceiver) {
    val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(receiver, filter, null, workerHandler, Context.RECEIVER_NOT_EXPORTED)
    } else {
      context.registerReceiver(receiver, filter, null, workerHandler)
    }
  }

  /** WifiManager.startScan(), remembering accepted scans for getScanThrottleStatus(). */
  @Suppress("DEPRECATION")
  private fun startTrackedScan(): Boolean {
    val started = wifiManager.startScan()
    if (started) {
      val now = SystemClock.elapsedRealtime()
      synchronized(scanStartTimes) {
        pruneScanStartTimes(now)
        scanStartTimes.addLast(now)
      }
    }
    return started
  }

  /** Caller holds the scanStartTimes lock. */
  private fun pruneScanStartTimes(now: Long) {
    while (scanStartTimes.isNotEmpty() && now - scanStartTimes.first() >= SCAN_THROTTLE_WINDOW_MS) {
      scanStartTimes.removeFirst()
    }
  }

  /** Age of the newest cached scan result, or null when there is none or no permission. */
  private fun cachedResultsAgeMs(): Long? = try {
    if (!hasWifiScanPermission()) {
      null
    } else {
      val newest = wifiManager.scanResults.maxOfOrNull { it.timestamp } ?: 0L
      if (newest <= 0L) null else (SystemClock.elapsedRealtime() - newest / 1_000L).coerceAtLeast(0L)
    }
  } catch (_: Throwable) {
    null
  }

  private fun unregisterReceiverSafely(receiver: BroadcastReceiver) {
    try {
      context.unregisterReceiver(receiver)
    } catch (_: IllegalArgumentException) {
      // Receiver was already removed.
    }
  }

  private fun readNetworks(maxResults: Double?): Array<WifiNetwork> {
    ensureCanScan()
    val limit = normalizedMaxResults(maxResults)
    @Suppress("DEPRECATION")
    return wifiManager.scanResults
      .asSequence()
      .filter { it.SSID.isNotBlank() }
      .distinctBy { it.BSSID }
      .sortedByDescending { it.level }
      .take(limit)
      .map(::toWifiNetwork)
      .toList()
      .toTypedArray()
  }

  private fun toWifiNetwork(result: ScanResult): WifiNetwork {
    val capabilities = result.capabilities.orEmpty()
    val wifi7 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    return WifiNetwork(
      ssid = result.SSID.orEmpty(),
      bssid = result.BSSID.orEmpty(),
      rssi = result.level.toDouble(),
      frequency = result.frequency.toDouble(),
      channel = frequencyToChannel(result.frequency)?.toDouble(),
      capabilities = capabilities,
      isSecure = capabilities.contains("WEP", true) ||
        capabilities.contains("WPA", true) || capabilities.contains("EAP", true),
      securityType = classifySecurity(capabilities),
      timestamp = lastSeenWallClockMillis(result),
      bandGhz = frequencyToBandGhz(result.frequency),
      channelWidthMhz = channelWidthMhz(result.channelWidth),
      centerFrequency0 = result.centerFreq0.takeIf { it > 0 }?.toDouble(),
      centerFrequency1 = result.centerFreq1.takeIf { it > 0 }?.toDouble(),
      wifiStandard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        wifiStandard(result.wifiStandard)
      } else {
        null
      },
      rttResponder = result.is80211mcResponder(),
      rttNtbResponder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        result.is80211azNtbResponder()
      } else {
        null
      },
      apMldMacAddress = if (wifi7) result.apMldMacAddress?.toString() else null,
      mloLinks = if (wifi7) {
        result.affiliatedMloLinks.takeIf { it.isNotEmpty() }
          ?.map { toMloLink(it, associated = false) }?.toTypedArray()
      } else {
        null
      },
    )
  }

  @RequiresApi(Build.VERSION_CODES.TIRAMISU)
  private fun toMloLink(link: android.net.wifi.MloLink, associated: Boolean): MloLink = MloLink(
    linkId = link.linkId.toDouble(),
    bandGhz = when (link.band) {
      MLO_BAND_24_GHZ -> 2.4
      MLO_BAND_5_GHZ -> 5.0
      MLO_BAND_6_GHZ -> 6.0
      MLO_BAND_60_GHZ -> 60.0
      else -> null
    },
    channel = link.channel.takeIf { it > 0 }?.toDouble(),
    apMacAddress = link.apMacAddress?.toString(),
    state = if (associated) {
      when (link.state) {
        android.net.wifi.MloLink.MLO_LINK_STATE_ACTIVE -> MloLinkState.ACTIVE
        android.net.wifi.MloLink.MLO_LINK_STATE_IDLE -> MloLinkState.IDLE
        android.net.wifi.MloLink.MLO_LINK_STATE_UNASSOCIATED -> MloLinkState.UNASSOCIATED
        else -> MloLinkState.INVALID
      }
    } else {
      null
    },
    // The per-link signal and speed getters are one release newer than MloLink.
    rssi = if (associated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      link.rssi.takeIf { it > INVALID_RSSI && it < 0 }?.toDouble()
    } else {
      null
    },
    txLinkSpeedMbps = if (associated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      link.txLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
    } else {
      null
    },
    rxLinkSpeedMbps = if (associated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      link.rxLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
    } else {
      null
    },
  )

  private fun wifiStandard(standard: Int): WifiStandard = when (standard) {
    ScanResult.WIFI_STANDARD_LEGACY -> WifiStandard.LEGACY
    ScanResult.WIFI_STANDARD_11N -> WifiStandard.WIFI4
    ScanResult.WIFI_STANDARD_11AC -> WifiStandard.WIFI5
    ScanResult.WIFI_STANDARD_11AX -> WifiStandard.WIFI6
    ScanResult.WIFI_STANDARD_11AD -> WifiStandard.WIGIG
    WIFI_STANDARD_11BE -> WifiStandard.WIFI7
    else -> WifiStandard.UNKNOWN
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun scanResultBand(bandGhz: Double): Int = when {
    bandGhz < 3 -> ScanResult.WIFI_BAND_24_GHZ
    bandGhz < 6 -> ScanResult.WIFI_BAND_5_GHZ
    bandGhz < 10 -> ScanResult.WIFI_BAND_6_GHZ
    else -> ScanResult.WIFI_BAND_60_GHZ
  }

  private fun frequencyToBandGhz(frequency: Int): Double? = when {
    frequency in 2_400..2_500 -> 2.4
    frequency in 4_900..5_900 -> 5.0
    frequency in 5_925..7_125 -> 6.0
    frequency in 57_000..71_000 -> 60.0
    else -> null
  }

  /** Android 12+: the WifiInfo a location-aware network callback carries. */
  private fun wifiInfoFrom(capabilities: NetworkCapabilities?): WifiInfo? =
    if (capabilities != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      capabilities.transportInfo as? WifiInfo
    } else {
      null
    }

  /** ScanResult.timestamp is microseconds since boot; convert it to wall-clock time. */
  private fun lastSeenWallClockMillis(result: ScanResult): Double {
    val now = System.currentTimeMillis()
    if (result.timestamp <= 0L) return now.toDouble()
    val ageMs = SystemClock.elapsedRealtime() - result.timestamp / 1_000L
    return (now - ageMs.coerceAtLeast(0L)).toDouble()
  }

  private fun classifySecurity(capabilities: String): WifiSecurityType {
    val value = capabilities.uppercase()
    return when {
      "PASSPOINT" in value -> WifiSecurityType.PASSPOINT
      "EAP" in value -> WifiSecurityType.ENTERPRISE
      "SAE" in value || "WPA3" in value -> WifiSecurityType.WPA3
      "OWE" in value -> WifiSecurityType.OWE
      "WEP" in value -> WifiSecurityType.WEP
      "PSK" in value || "WPA" in value -> WifiSecurityType.WPA2
      else -> WifiSecurityType.OPEN
    }
  }

  private fun currentSecurityType(info: WifiInfo): WifiSecurityType {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return WifiSecurityType.UNKNOWN
    return when (info.currentSecurityType) {
      WifiInfo.SECURITY_TYPE_OPEN -> WifiSecurityType.OPEN
      WifiInfo.SECURITY_TYPE_OWE -> WifiSecurityType.OWE
      WifiInfo.SECURITY_TYPE_WEP -> WifiSecurityType.WEP
      WifiInfo.SECURITY_TYPE_PSK -> WifiSecurityType.WPA2
      WifiInfo.SECURITY_TYPE_SAE -> WifiSecurityType.WPA3
      WifiInfo.SECURITY_TYPE_EAP,
      WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
      -> WifiSecurityType.ENTERPRISE
      WifiInfo.SECURITY_TYPE_PASSPOINT_R1_R2,
      WifiInfo.SECURITY_TYPE_PASSPOINT_R3,
      -> WifiSecurityType.PASSPOINT
      else -> WifiSecurityType.UNKNOWN
    }
  }

  /** The Wi-Fi network: the active one when it is Wi-Fi, else any connected Wi-Fi network. */
  private fun wifiNetwork(): Network? {
    val active = connectivityManager.activeNetwork
    if (active != null &&
      connectivityManager.getNetworkCapabilities(active)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    ) {
      return active
    }
    @Suppress("DEPRECATION")
    return connectivityManager.allNetworks.firstOrNull {
      connectivityManager.getNetworkCapabilities(it)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
  }

  private fun wifiAddresses(): IPAddressInfo? {
    val network = wifiNetwork() ?: return null
    val linkProperties = connectivityManager.getLinkProperties(network) ?: return null
    return addressesOf(linkProperties)
  }

  private fun addressesOf(linkProperties: LinkProperties): IPAddressInfo {
    val addresses = linkProperties.linkAddresses.mapNotNull { it.address }
    val ipv4 = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
    val ipv6 = addresses.filterIsInstance<Inet6Address>()
      .sortedBy { address ->
        when {
          address.isLinkLocalAddress -> 2
          (address.address[0].toInt() and 0xfe) == 0xfc -> 1
          else -> 0
        }
      }
      .mapNotNull { address ->
        val host = address.hostAddress?.substringBefore('%') ?: return@mapNotNull null
        if (address.isLinkLocalAddress) "$host%${linkProperties.interfaceName}" else host
      }
    return IPAddressInfo(linkProperties.interfaceName, ipv4.toTypedArray(), ipv6.toTypedArray())
  }

  @Suppress("DEPRECATION")
  private fun legacyWifiIpv4(): String? = ipv4(wifiManager.connectionInfo?.ipAddress ?: 0)

  /**
   * The joined Wi-Fi network, or null without location permission (Android
   * redacts the SSID/BSSID then) or when not connected.
   *
   * [infoOverride] and [linkPropertiesOverride] come from a network callback;
   * without them WifiManager and ConnectivityManager are queried. Subnet,
   * gateway and DNS come from LinkProperties (IPv6-aware); the deprecated
   * DhcpInfo is only a fallback for devices that report nothing there.
   */
  @Suppress("DEPRECATION")
  private fun currentNetworkInfo(
    infoOverride: WifiInfo? = null,
    linkPropertiesOverride: LinkProperties? = null,
  ): CurrentNetworkInfo? {
    if (!hasLocationPermission()) return null
    val info: WifiInfo = infoOverride ?: wifiManager.connectionInfo ?: return null
    val ssid = info.ssid?.removeSurrounding("\"").orEmpty()
    if (ssid.isBlank() || ssid == WifiManager.UNKNOWN_SSID) return null
    val linkProperties = linkPropertiesOverride
      ?: wifiNetwork()?.let { connectivityManager.getLinkProperties(it) }
    val addresses = linkProperties?.let(::addressesOf)
    val ipv4LinkAddress = linkProperties?.linkAddresses?.firstOrNull { it.address is Inet4Address }
    val prefixLength = ipv4LinkAddress?.prefixLength?.takeIf { it in 1..32 }
    var gateway = linkProperties?.routes
      ?.firstOrNull { it.isDefaultRoute && (it.gateway as? Inet4Address)?.isAnyLocalAddress == false }
      ?.gateway?.hostAddress
    var dnsServers = linkProperties?.dnsServers?.mapNotNull { it.hostAddress?.substringBefore('%') }
      ?.takeIf { it.isNotEmpty() }
    var subnetMask = prefixLength?.let(::prefixToMask)
    if (gateway == null || dnsServers == null || subnetMask == null) {
      val dhcp = wifiManager.dhcpInfo
      gateway = gateway ?: ipv4(dhcp?.gateway ?: 0)
      dnsServers = dnsServers ?: listOfNotNull(ipv4(dhcp?.dns1 ?: 0), ipv4(dhcp?.dns2 ?: 0))
      subnetMask = subnetMask ?: ipv4(dhcp?.netmask ?: 0)
    }
    val frequency = info.frequency.takeIf { it > 0 }
    val wifi7 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    return CurrentNetworkInfo(
      ssid = ssid,
      bssid = info.bssid?.takeUnless { it == "02:00:00:00:00:00" }.orEmpty(),
      securityType = currentSecurityType(info),
      ipAddress = addresses?.ipv4?.firstOrNull() ?: ipv4(info.ipAddress),
      ipv6Addresses = addresses?.ipv6 ?: wifiAddresses()?.ipv6,
      subnetMask = subnetMask,
      subnetPrefixLength = prefixLength?.toDouble(),
      gateway = gateway,
      dnsServers = dnsServers?.toTypedArray(),
      rssi = info.rssi.takeIf { it > INVALID_RSSI && it < 0 }?.toDouble(),
      linkSpeedMbps = info.linkSpeed.takeIf { it > 0 }?.toDouble(),
      txLinkSpeedMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        info.txLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
      } else {
        null
      },
      rxLinkSpeedMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        info.rxLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
      } else {
        null
      },
      maxTxLinkSpeedMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        info.maxSupportedTxLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
      } else {
        null
      },
      maxRxLinkSpeedMbps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        info.maxSupportedRxLinkSpeedMbps.takeIf { it > 0 }?.toDouble()
      } else {
        null
      },
      frequency = frequency?.toDouble(),
      channel = frequency?.let(::frequencyToChannel)?.toDouble(),
      bandGhz = frequency?.let(::frequencyToBandGhz),
      wifiStandard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wifiStandard(info.wifiStandard) else null,
      hiddenSsid = info.hiddenSSID,
      apMldMacAddress = if (wifi7) info.apMldMacAddress?.toString() else null,
      mloLinks = if (wifi7) {
        // getAssociatedMloLinks() is API 34; Android 13 only lists the affiliated links.
        val links = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          info.associatedMloLinks
        } else {
          info.affiliatedMloLinks
        }
        links.takeIf { it.isNotEmpty() }?.map { toMloLink(it, associated = true) }?.toTypedArray()
      } else {
        null
      },
      apMloLinkId = if (wifi7) info.apMloLinkId.takeIf { it >= 0 }?.toDouble() else null,
      passpointFqdn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.passpointFqdn else null,
      passpointProviderName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        info.passpointProviderFriendlyName
      } else {
        null
      },
    )
  }

  private fun prefixToMask(prefixLength: Int): String {
    val mask = if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))
    return listOf(mask ushr 24 and 0xff, mask ushr 16 and 0xff, mask ushr 8 and 0xff, mask and 0xff)
      .joinToString(".")
  }

  private fun normalizedMaxResults(value: Double?): Int {
    if (value == null) return Int.MAX_VALUE
    require(value.isFinite() && value > 0 && value % 1.0 == 0.0) {
      "munim-wifi: maxResults must be a positive integer"
    }
    return value.coerceAtMost(10_000.0).toInt()
  }

  private fun normalizedTimeout(value: Double?): Long {
    val timeout = value ?: 10_000.0
    require(timeout.isFinite() && timeout in 250.0..30_000.0) {
      "munim-wifi: timeout must be between 250 and 30000 milliseconds"
    }
    return timeout.toLong()
  }

  private fun normalizedInterval(value: Double?): Long {
    val interval = value ?: 30_000.0
    require(interval.isFinite() && interval in 10_000.0..600_000.0) {
      "munim-wifi: interval must be between 10000 and 600000 milliseconds"
    }
    return interval.toLong()
  }

  private fun normalizedConnectionTimeout(value: Double?): Long {
    val timeout = value ?: 30_000.0
    require(timeout.isFinite() && timeout in 5_000.0..120_000.0) {
      "munim-wifi: connection timeout must be between 5000 and 120000 milliseconds"
    }
    return timeout.toLong()
  }

  private fun frequencyToChannel(frequency: Int): Int? = when {
    frequency == 2484 -> 14
    frequency in 2412..2472 -> (frequency - 2407) / 5
    frequency in 5170..5895 -> (frequency - 5000) / 5
    frequency == 5935 -> 2
    frequency in 5955..7115 -> (frequency - 5950) / 5
    frequency in 58_320..70_200 -> (frequency - 56_160) / 2_160
    else -> null
  }

  private fun ipv4(address: Int): String? {
    if (address == 0) return null
    return listOf(
      address and 0xff,
      address shr 8 and 0xff,
      address shr 16 and 0xff,
      address shr 24 and 0xff,
    ).joinToString(".")
  }

  private fun quote(value: String): String = "\"${value.replace("\"", "\\\"")}\""

  private companion object {
    /** NetworkCapabilities.TRANSPORT_*; unknown ones are simply never set on older devices. */
    val TRANSPORTS = listOf(
      NetworkTransport.CELLULAR to 0,
      NetworkTransport.WIFI to 1,
      NetworkTransport.BLUETOOTH to 2,
      NetworkTransport.ETHERNET to 3,
      NetworkTransport.VPN to 4,
      NetworkTransport.WIFIAWARE to 5,
      NetworkTransport.USB to 8,
      NetworkTransport.THREAD to 9,
      NetworkTransport.SATELLITE to 10,
    )
    /** ScanResult.WIFI_STANDARD_*: legacy, 11n, 11ac, 11ax, 11ad and 11be. */
    val STANDARDS = listOf(1, 4, 5, 6, 7, 8)
    /** How long a failed request waits for the reason, which arrives separately. */
    const val FAILURE_REASON_GRACE_MS = 250L
    /** Manifest.permission.ACCESS_LOCAL_NETWORK (API 37). */
    const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    /** Build.VERSION_CODES.CINNAMON_BUN (Android 17). */
    const val LOCAL_NETWORK_PERMISSION_SDK = 37
    /** Build.VERSION_CODES.BAKLAVA (Android 16). */
    const val WIFI_STATE_LISTENER_SDK = 36
    const val PERMISSION_ACTIVITY_RETRIES = 20
    const val PERMISSION_ACTIVITY_RETRY_DELAY_MS = 250L
    const val SCAN_THROTTLED_MESSAGE =
      "munim-wifi: Android declined to start a Wi-Fi scan (foreground apps are limited to 4 scans " +
        "every 2 minutes); results are cached"
    val SERVICE_TYPE_PATTERN = Regex("^_[A-Za-z0-9](?:[A-Za-z0-9-]{0,13}[A-Za-z0-9])?\\._(?:tcp|udp)$")
    const val EAP_TYPE_SIM = 18
    const val EAP_TYPE_TTLS = 21
    const val EAP_TYPE_AKA = 23
    const val EAP_TYPE_AKA_PRIME = 50
    /** Foreground apps may start 4 scans every 2 minutes (Android 9+). */
    const val SCAN_THROTTLE_MAX = 4
    const val SCAN_THROTTLE_WINDOW_MS = 120_000L
    /** Network callbacks that arrive within this window become one update. */
    const val OBSERVER_COALESCE_MS = 50L
    /** WifiInfo.INVALID_RSSI. */
    const val INVALID_RSSI = -127
    /** ScanResult.WIFI_STANDARD_11BE (API 33). */
    const val WIFI_STANDARD_11BE = 8
    /** WifiScanner.WIFI_BAND_* values MloLink.getBand() reports. */
    const val MLO_BAND_24_GHZ = 1
    const val MLO_BAND_5_GHZ = 2
    const val MLO_BAND_6_GHZ = 8
    const val MLO_BAND_60_GHZ = 16
    const val SCAN_FAILED_MESSAGE =
      "munim-wifi: the Wi-Fi scan did not complete; results are cached"
  }
}

/** Android 16 WifiManager.addWifiStateChangedListener, isolated so older ART never loads the type. */
@RequiresApi(36)
private object WifiStateListenerApi36 {
  fun add(wifiManager: WifiManager, handler: Handler, onChange: () -> Unit): Any {
    val listener = WifiManager.WifiStateChangedListener { onChange() }
    wifiManager.addWifiStateChangedListener({ command -> handler.post(command) }, listener)
    return listener
  }

  fun remove(wifiManager: WifiManager, listener: Any) {
    try {
      wifiManager.removeWifiStateChangedListener(listener as WifiManager.WifiStateChangedListener)
    } catch (_: Throwable) {
      // Already removed.
    }
  }
}

/** Android 14 reasons for failed local-only requests, isolated so older ART never loads the type. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class LocalOnlyFailureApi34 private constructor(private val wifiManager: WifiManager) {
  @Volatile var reason: ConnectionFailureReason? = null
    private set
  private var listener: WifiManager.LocalOnlyConnectionFailureListener? = null

  /** Stops listening and returns the reason seen so far. */
  fun stop(): ConnectionFailureReason? {
    listener?.let {
      try {
        wifiManager.removeLocalOnlyConnectionFailureListener(it)
      } catch (_: RuntimeException) {
        // Already removed.
      }
    }
    listener = null
    return reason
  }

  companion object {
    fun listen(
      wifiManager: WifiManager,
      handler: Handler,
      specifier: WifiNetworkSpecifier,
    ): LocalOnlyFailureApi34 {
      val failures = LocalOnlyFailureApi34(wifiManager)
      val listener = WifiManager.LocalOnlyConnectionFailureListener { failed, code ->
        if (failed != specifier) return@LocalOnlyConnectionFailureListener
        failures.reason = when (code) {
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_ASSOCIATION -> ConnectionFailureReason.ASSOCIATION
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_AUTHENTICATION -> ConnectionFailureReason.AUTHENTICATION
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_IP_PROVISIONING -> ConnectionFailureReason.IPPROVISIONING
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_NOT_FOUND -> ConnectionFailureReason.NOTFOUND
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_NO_RESPONSE -> ConnectionFailureReason.NORESPONSE
          WifiManager.STATUS_LOCAL_ONLY_CONNECTION_FAILURE_USER_REJECT -> ConnectionFailureReason.USERREJECTED
          else -> ConnectionFailureReason.UNKNOWN
        }
      }
      try {
        wifiManager.addLocalOnlyConnectionFailureListener({ command -> handler.post(command) }, listener)
        failures.listener = listener
      } catch (_: RuntimeException) {
        // Reasons need more access than the request itself; go without.
      }
      return failures
    }
  }
}

/** Android 16 SoftApConfiguration.Builder; the SSID and passphrase setters came with 36.1. */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
private object HotspotConfigurationApi36 {
  fun build(options: HotspotOptions): SoftApConfiguration {
    val builder = SoftApConfiguration.Builder()
    options.bandGhz?.let { bandGhz ->
      val band = when {
        bandGhz < 3 -> SoftApConfiguration.BAND_2GHZ
        bandGhz < 6 -> SoftApConfiguration.BAND_5GHZ
        bandGhz < 10 -> SoftApConfiguration.BAND_6GHZ
        else -> SoftApConfiguration.BAND_60GHZ
      }
      builder.setChannels(SparseIntArray(1).apply { put(band, options.channel?.toInt() ?: 0) })
    }
    if (options.ssid != null || options.passphrase != null || options.security != null) {
      if (!WifiSupport.isAtLeast(WifiSupport.API_36_1)) {
        throw UnsupportedOperationException("choosing the hotspot name or passphrase requires Android 16 QPR2 (API 36.1)")
      }
      setCredentials(builder, options)
    }
    return builder.build()
  }

  /** Called by name so apps on compile SDK 36.0 still build. */
  private fun setCredentials(builder: SoftApConfiguration.Builder, options: HotspotOptions) {
    try {
      options.ssid?.let { ssid ->
        builder.javaClass.getMethod("setWifiSsid", WifiSsid::class.java)
          .invoke(builder, WifiSsid.fromBytes(ssid.toByteArray(Charsets.UTF_8)))
      }
      val security = when (options.security) {
        WifiSecurityType.OPEN -> SoftApConfiguration.SECURITY_TYPE_OPEN
        WifiSecurityType.WPA3 -> SoftApConfiguration.SECURITY_TYPE_WPA3_SAE
        WifiSecurityType.WPA2 -> SoftApConfiguration.SECURITY_TYPE_WPA2_PSK
        null -> if (options.passphrase != null) SoftApConfiguration.SECURITY_TYPE_WPA2_PSK else return
        else -> throw UnsupportedOperationException("a hotspot can be open, wpa2 or wpa3")
      }
      builder.javaClass.getMethod("setPassphrase", String::class.java, Int::class.javaPrimitiveType)
        .invoke(builder, options.passphrase, security)
    } catch (error: InvocationTargetException) {
      throw error.targetException
    } catch (error: NoSuchMethodException) {
      throw UnsupportedOperationException("this device cannot set the hotspot name or passphrase")
    }
  }
}
