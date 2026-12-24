import { NitroModules } from 'react-native-nitro-modules'
import type {
  CapabilityAvailability,
  ChannelInfo,
  ConnectionFailureReason,
  ConnectionMode,
  ConnectionOutcome,
  ConnectionOptions,
  ConnectionStatus,
  CurrentNetworkInfo,
  DiscoveredService,
  EapMethod,
  EapPhase2Method,
  EapTlsVersion,
  EnterpriseCredentials,
  HotspotOptions,
  HotspotOutcome,
  HotspotStatus,
  IPAddressInfo,
  Location,
  MloLink,
  MloLinkState,
  MultiInternetMode,
  MultiInternetOptions,
  MunimWifi as MunimWifiSpec,
  NativeConnectionOptions,
  NativeNetworkSuggestionOptions,
  NetworkDiagnostics,
  NetworkLinkProperties,
  NetworkState,
  NetworkTransport,
  PasspointConfig,
  PermissionState,
  ReachabilityOptions,
  RttRangingOptions,
  RttRangingOutcome,
  RttRangingResult,
  RttRangingStatus,
  RttResultStatus,
  ScanOptions,
  ScanResultInfo,
  ScanThrottleStatus,
  ServiceDiscoveryOptions,
  ServiceTxtEntry,
  SuggestionApprovalStatus,
  SuggestionConnectionEvent,
  SuggestionConnectionEventType,
  SuggestionFailureReason,
  SuggestionOutcome,
  SuggestionStatus,
  WifiCapabilityStatus,
  WifiFeatures,
  WifiFingerprint,
  WifiNetwork,
  WifiPlatform,
  WifiRadioState,
  WifiSecurityType,
  WifiStandard,
  WifiStateEvent,
} from './specs/munim-wifi.nitro'
import {
  validateBandGhz,
  validateBSSID,
  validateEasyConnectUri,
  validateHotspotOptions,
  validateNativeConnectionOptions,
  validateReachabilityOptions,
  validateResolveTimeout,
  validateRttRangingOptions,
  validateScanOptions,
  validateSecurity,
  validateServiceType,
  validateSSID,
  validateSuggestionOptions,
  validateTimeout,
} from './validation'
import {
  isLocalNetworkPermissionError,
  LOCAL_NETWORK_PERMISSION_DENIED,
} from './errors'

import {
  addWifiAwareAvailabilityListener,
  bootstrapWifiAwarePairing,
  closeWifiAwareConnection,
  connectWifiAwarePeer,
  getWifiAwareConnectionInfo,
  getWifiAwarePairedDevices,
  getWifiAwareStatus,
  presentWifiAwarePairing,
  publishWifiAwareService,
  rangeToWifiAwarePeers,
  removeWifiAwarePairedDevice,
  requestWifiAwarePairing,
  respondToWifiAwarePairing,
  sendWifiAwareData,
  sendWifiAwareMessage,
  stopWifiAwareSession,
  subscribeToWifiAwareService,
  updateWifiAwarePublish,
  updateWifiAwareSubscribe,
} from './aware'
import {
  addWifiDirectListener,
  advertiseWifiDirectService,
  cancelWifiDirectConnect,
  clearWifiDirectServices,
  connectWifiDirect,
  createWifiDirectGroup,
  discoverWifiDirectPeers,
  discoverWifiDirectServices,
  getWifiDirectConnection,
  getWifiDirectDevice,
  getWifiDirectGroup,
  getWifiDirectPeers,
  joinWifiDirectGroup,
  removeWifiDirectClient,
  removeWifiDirectGroup,
  stopWifiDirectPeerDiscovery,
  stopWifiDirectServiceDiscovery,
} from './direct'
import {
  addWifiAccessoryListener,
  getWifiAccessories,
  isWifiAccessorySetupSupported,
  joinWifiAccessory,
  removeWifiAccessory,
  renameWifiAccessory,
  showWifiAccessoryPicker,
} from './accessory'
import { wifiBytesToString } from './p2p-validation'

export { isLocalNetworkPermissionError, LOCAL_NETWORK_PERMISSION_DENIED }
export {
  getWifiAwareStatus,
  addWifiAwareAvailabilityListener,
  publishWifiAwareService,
  subscribeToWifiAwareService,
  updateWifiAwarePublish,
  updateWifiAwareSubscribe,
  stopWifiAwareSession,
  sendWifiAwareMessage,
  connectWifiAwarePeer,
  sendWifiAwareData,
  getWifiAwareConnectionInfo,
  closeWifiAwareConnection,
  rangeToWifiAwarePeers,
  presentWifiAwarePairing,
  bootstrapWifiAwarePairing,
  requestWifiAwarePairing,
  respondToWifiAwarePairing,
  getWifiAwarePairedDevices,
  removeWifiAwarePairedDevice,
  addWifiDirectListener,
  discoverWifiDirectPeers,
  stopWifiDirectPeerDiscovery,
  getWifiDirectPeers,
  connectWifiDirect,
  cancelWifiDirectConnect,
  joinWifiDirectGroup,
  createWifiDirectGroup,
  removeWifiDirectGroup,
  removeWifiDirectClient,
  getWifiDirectGroup,
  getWifiDirectConnection,
  getWifiDirectDevice,
  advertiseWifiDirectService,
  clearWifiDirectServices,
  discoverWifiDirectServices,
  stopWifiDirectServiceDiscovery,
  isWifiAccessorySetupSupported,
  addWifiAccessoryListener,
  showWifiAccessoryPicker,
  getWifiAccessories,
  joinWifiAccessory,
  renameWifiAccessory,
  removeWifiAccessory,
  wifiBytesToString,
}
export type { WifiBytes } from './p2p-validation'
export type {
  WifiAwarePairOptions,
  WifiAwarePublishOptions,
  WifiAwareSubscribeOptions,
} from './aware'
export type {
  WifiAwareBootstrappingMethod,
  WifiAwareCipherSuite,
  WifiAwareConnectionInfo,
  WifiAwareConnectionOutcome,
  WifiAwareConnectOptions,
  WifiAwareEvent,
  WifiAwareEventType,
  WifiAwarePairedDevice,
  WifiAwarePairingOptions,
  WifiAwarePerformanceMode,
  WifiAwareRole,
  WifiAwareStatus,
  WifiOperationOutcome,
  WifiOperationStatus,
} from './specs/wifi-aware.nitro'
export type {
  WifiDirectConnection,
  WifiDirectConnectOptions,
  WifiDirectDevice,
  WifiDirectDeviceStatus,
  WifiDirectDiscoveryOptions,
  WifiDirectEvent,
  WifiDirectEventType,
  WifiDirectGroup,
  WifiDirectGroupOptions,
  WifiDirectService,
  WifiDirectServiceTxt,
  WifiDirectSetupMethod,
} from './specs/wifi-direct.nitro'
export type {
  WifiAccessory,
  WifiAccessoryEvent,
  WifiAccessoryEventType,
  WifiAccessoryPickerItem,
  WifiAccessoryState,
} from './specs/wifi-accessory.nitro'

export const MunimWifi =
  NitroModules.createHybridObject<MunimWifiSpec>('MunimWifi')

type NetworkListener = (network: WifiNetwork) => void
type NetworksListener = (networks: WifiNetwork[], info: ScanResultInfo) => void
type ThrottledListener = (info: ScanResultInfo) => void
type ErrorListener = (message: string) => void

function validateConnectionOptions(options: ConnectionOptions): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError('Connection options must be an object')
  }
  validateSSID(options.ssid)
  validateBSSID(options.bssid)
  validateSecurity(
    options.security ??
      (options.isWEP
        ? 'wep'
        : options.password === undefined
          ? 'open'
          : 'wpa2'),
    options.password
  )
  if (options.joinOnce !== undefined && typeof options.joinOnce !== 'boolean') {
    throw new TypeError('joinOnce must be a boolean when provided')
  }
  validateTimeout(options.timeout)
}

interface BaseNetworkOptions {
  ssid: string
  bssid?: string
}

export type WifiSecurityOptions =
  | { type: 'open' }
  | { type: 'owe' }
  | { type: 'wep'; passphrase: string }
  | { type: 'wpa2'; passphrase: string }
  | { type: 'wpa3'; passphrase: string }
  | { type: 'enterprise'; eap: EnterpriseCredentials }
  | { type: 'passpoint'; passpoint: PasspointConfig; eap: EnterpriseCredentials }

function securityFields(security: WifiSecurityOptions): {
  passphrase?: string
  enterprise?: EnterpriseCredentials
  passpoint?: PasspointConfig
} {
  return {
    passphrase: 'passphrase' in security ? security.passphrase : undefined,
    enterprise: 'eap' in security ? security.eap : undefined,
    passpoint: 'passpoint' in security ? security.passpoint : undefined,
  }
}

export interface LocalNetworkRequestOptions extends BaseNetworkOptions {
  security: WifiSecurityOptions
  timeout?: number
  /**
   * Treat `ssid` as a prefix and join the first network whose SSID starts with
   * it (iOS 13+ personal/open networks, Android 10+).
   */
  ssidPrefix?: boolean
  /**
   * Route all process traffic through the requested Android network.
   * Defaults to false and has no effect on iOS.
   */
  bindProcess?: boolean
  /** The network does not broadcast its SSID (iOS 13+, Android 10+). */
  hidden?: boolean
  /** Android 12+: only join the network on this band (2.4, 5, 6 or 60). */
  bandGhz?: number
  /** Android 14+: frequencies in MHz to scan first, for a faster connection. */
  preferredFrequenciesMhz?: number[]
}

export interface NetworkConfigurationOptions extends BaseNetworkOptions {
  security: WifiSecurityOptions
  timeout?: number
  /** iOS only: configure every network whose SSID starts with `ssid`. */
  ssidPrefix?: boolean
  /** The network does not broadcast its SSID (iOS 13+, Android 10+). */
  hidden?: boolean
  /** iOS: remove the configuration after this many days (1-365). */
  lifetimeDays?: number
}

export interface NetworkSuggestionOptions extends BaseNetworkOptions {
  security: WifiSecurityOptions
  hidden?: boolean
  appInteractionRequired?: boolean
  /** Rank among this app's suggestions; higher wins. */
  priority?: number
  /** Android 12+: group of suggestions ranked together; higher groups win. */
  priorityGroup?: number
  /** Whether the network counts as metered. Detected by default. */
  metered?: boolean
  /** Android 11+: join automatically at first. Defaults to true. */
  autojoin?: boolean
  /** Android 11+: let the user see and share the credentials in Settings. */
  shareCredentialsWithUser?: boolean
  /** Android 12+: use a new random MAC address for each connection. */
  nonPersistentMac?: boolean
  /** Android 15+: allow (default) or forbid Wi-Fi 7 on this network. */
  wifi7Enabled?: boolean
}

function toNativeConnectionOptions(
  options: LocalNetworkRequestOptions | NetworkConfigurationOptions
): NativeConnectionOptions {
  const nativeOptions: NativeConnectionOptions = {
    ssid: options.ssid,
    bssid: options.bssid,
    securityType: options.security.type,
    ...securityFields(options.security),
    timeout: options.timeout,
    bindProcess:
      'bindProcess' in options ? options.bindProcess ?? false : false,
    ssidPrefix: options.ssidPrefix,
    hidden: options.hidden,
    lifetimeDays: 'lifetimeDays' in options ? options.lifetimeDays : undefined,
    bandGhz: 'bandGhz' in options ? options.bandGhz : undefined,
    preferredFrequenciesMhz:
      'preferredFrequenciesMhz' in options
        ? options.preferredFrequenciesMhz
        : undefined,
  }
  validateNativeConnectionOptions(nativeOptions)
  return nativeOptions
}

function toNativeSuggestionOptions(
  options: NetworkSuggestionOptions
): NativeNetworkSuggestionOptions {
  const nativeOptions: NativeNetworkSuggestionOptions = {
    ssid: options.ssid,
    bssid: options.bssid,
    securityType: options.security.type,
    ...securityFields(options.security),
    hidden: options.hidden,
    appInteractionRequired: options.appInteractionRequired,
    priority: options.priority,
    priorityGroup: options.priorityGroup,
    metered: options.metered,
    autojoin: options.autojoin,
    shareCredentialsWithUser: options.shareCredentialsWithUser,
    nonPersistentMac: options.nonPersistentMac,
    wifi7Enabled: options.wifi7Enabled,
  }
  validateSuggestionOptions(nativeOptions)
  return nativeOptions
}

function validateLookupSSID<T>(ssid: string, operation: () => Promise<T>): Promise<T> {
  try {
    validateSSID(ssid)
    return operation()
  } catch (error) {
    return Promise.reject(error)
  }
}

const networkListeners = new Set<NetworkListener>()
const networksListeners = new Set<NetworksListener>()
const errorListeners = new Set<ErrorListener>()
const throttledListeners = new Set<ThrottledListener>()
const diagnosticsListeners = new Set<(diagnostics: NetworkDiagnostics) => void>()
const wifiStateListeners = new Set<(event: WifiStateEvent) => void>()
let lastWifiState: WifiStateEvent | null = null


export function isWifiEnabled(): Promise<boolean> {
  return MunimWifi.isWifiEnabled()
}

/**
 * Prompts for the permissions Wi-Fi scanning needs and resolves true when
 * scanning is allowed afterwards.
 *
 * - Android 13+: NEARBY_WIFI_DEVICES, plus location when the app declares it
 *   (needed to read the connected network's SSID/BSSID).
 * - Android 17+: also ACCESS_LOCAL_NETWORK (same Nearby devices dialog), so
 *   service discovery and LAN probes work afterwards. The result still only
 *   reflects scanning; check `getWifiCapabilityStatus().localNetworkPermission`.
 * - Android 12L and below: precise location.
 * - iOS: When-In-Use location, which gates the current network's SSID/BSSID.
 */
export function requestWifiPermission(): Promise<boolean> {
  return MunimWifi.requestWifiPermission()
}

/**
 * Scans for nearby networks (Android) or reads the joined network (iOS).
 *
 * Android allows a foreground app 4 scans every 2 minutes. Pass `maxAge` to
 * reuse results that are recent enough instead of spending a scan, and see
 * getScanThrottleStatus() for when the next scan will be accepted.
 */
export function scanNetworks(options?: ScanOptions): Promise<WifiNetwork[]> {
  try {
    validateScanOptions(options)
    return MunimWifi.scanNetworks(options ?? {})
  } catch (error) {
    return Promise.reject(error)
  }
}

export function startScan(options?: ScanOptions): void {
  validateScanOptions(options)
  MunimWifi.startScan(
    options ?? {},
    (networks, info) => {
      if (info.throttled) {
        throttledListeners.forEach((listener) => listener(info))
      }
      networksListeners.forEach((listener) => listener(networks, info))
      if (networkListeners.size === 0) return
      for (const network of networks) {
        networkListeners.forEach((listener) => listener(network))
      }
    },
    (message) => errorListeners.forEach((listener) => listener(message))
  )
}

export function stopScan(): void {
  MunimWifi.stopScan()
}

export function getSSIDs(): Promise<string[]> {
  return MunimWifi.getSSIDs()
}

export function getWifiFingerprint(): Promise<WifiFingerprint> {
  return MunimWifi.getWifiFingerprint()
}

export function getRSSI(ssid: string): Promise<number | null> {
  return validateLookupSSID(ssid, () => MunimWifi.getRSSI(ssid))
}

export function getBSSID(ssid: string): Promise<string | null> {
  return validateLookupSSID(ssid, () => MunimWifi.getBSSID(ssid))
}

export function getChannelInfo(ssid: string): Promise<ChannelInfo | null> {
  return validateLookupSSID(ssid, () => MunimWifi.getChannelInfo(ssid))
}

export function getNetworkInfo(ssid: string): Promise<WifiNetwork | null> {
  return validateLookupSSID(ssid, () => MunimWifi.getNetworkInfo(ssid))
}

export function getCurrentNetwork(): Promise<CurrentNetworkInfo | null> {
  return MunimWifi.getCurrentNetwork()
}

export function connectToNetwork(options: ConnectionOptions): Promise<void> {
  try {
    validateConnectionOptions(options)
    return MunimWifi.connectToNetwork({
      ...options,
      joinOnce: options.joinOnce ?? true,
    })
  } catch (error) {
    return Promise.reject(error)
  }
}

export function requestLocalNetwork(
  options: LocalNetworkRequestOptions
): Promise<ConnectionOutcome> {
  try {
    return MunimWifi.requestLocalNetwork(toNativeConnectionOptions(options))
  } catch (error) {
    return Promise.reject(error)
  }
}

export function configureNetwork(
  options: NetworkConfigurationOptions
): Promise<ConnectionOutcome> {
  try {
    return MunimWifi.configureNetwork(toNativeConnectionOptions(options))
  } catch (error) {
    return Promise.reject(error)
  }
}

export function requestUserSavedNetwork(
  options?: NetworkConfigurationOptions
): Promise<ConnectionOutcome> {
  try {
    // Nitro cannot pass an optional struct safely in iOS Release builds
    // (margelo/nitro#1319), so "no network" is a placeholder plus a flag.
    return options === undefined
      ? MunimWifi.requestUserSavedNetwork(
          { ssid: '', securityType: 'open' },
          false
        )
      : MunimWifi.requestUserSavedNetwork(
          toNativeConnectionOptions(options),
          true
        )
  } catch (error) {
    return Promise.reject(error)
  }
}

export function releaseConnection(
  leaseOrConfigurationId: string
): Promise<ConnectionOutcome> {
  if (
    typeof leaseOrConfigurationId !== 'string' ||
    leaseOrConfigurationId.length === 0
  ) {
    return Promise.reject(
      new TypeError('A non-empty lease or configuration ID is required')
    )
  }
  return MunimWifi.releaseConnection(leaseOrConfigurationId)
}

/** Networks this app configured (iOS hotspot configurations, Android suggestions). */
export function getConfiguredSSIDs(): Promise<string[]> {
  return MunimWifi.getConfiguredSSIDs()
}

export function addNetworkSuggestion(
  options: NetworkSuggestionOptions
): Promise<SuggestionOutcome> {
  try {
    return MunimWifi.addNetworkSuggestion(toNativeSuggestionOptions(options))
  } catch (error) {
    return Promise.reject(error)
  }
}

export function removeNetworkSuggestion(
  options: NetworkSuggestionOptions
): Promise<SuggestionOutcome> {
  try {
    return MunimWifi.removeNetworkSuggestion(toNativeSuggestionOptions(options))
  } catch (error) {
    return Promise.reject(error)
  }
}

export function getNetworkSuggestionStatus(
  options: NetworkSuggestionOptions
): Promise<SuggestionOutcome> {
  try {
    return MunimWifi.getNetworkSuggestionStatus(
      toNativeSuggestionOptions(options)
    )
  } catch (error) {
    return Promise.reject(error)
  }
}

/**
 * Android 10+: be told when the device connects to one of this app's network
 * suggestions, and (Android 11+) when connecting to one fails. Returns an
 * unsubscribe function, or null where unsupported (iOS, Android 9-).
 */
export function addSuggestionConnectionListener(
  callback: (event: SuggestionConnectionEvent) => void
): (() => void) | null {
  const supported = MunimWifi.startSuggestionConnectionListener(callback)
  if (!supported) return null
  return () => MunimWifi.stopSuggestionConnectionListener()
}

/**
 * Android 12+: be told whether the user lets this app suggest networks; the
 * current status comes first. Replaces an earlier listener. Returns an
 * unsubscribe function, or null where unsupported.
 */
export function addSuggestionApprovalListener(
  callback: (status: SuggestionApprovalStatus) => void
): (() => void) | null {
  if (!MunimWifi.startSuggestionApprovalListener(callback)) return null
  return () => MunimWifi.stopSuggestionApprovalListener()
}

/**
 * Android 13+ on capable devices (`getWifiFeatures().multiInternet`): connect
 * to a second Wi-Fi network that provides internet access, on another band.
 * Only networks the device already knows (saved or suggested) qualify. End it
 * with `releaseConnection(leaseId)`.
 */
export function requestMultiInternetNetwork(
  options: MultiInternetOptions
): Promise<ConnectionOutcome> {
  try {
    if (!options || typeof options !== 'object') {
      throw new TypeError('Multi-internet options must be an object')
    }
    validateBandGhz(options.bandGhz, [2.4, 5, 6])
    validateTimeout(options.timeout)
    return MunimWifi.requestMultiInternetNetwork(options)
  } catch (error) {
    return Promise.reject(error)
  }
}

/**
 * Android 10+ with Easy Connect (DPP): open the system screen that sends one of
 * the device's saved networks to the gadget whose `DPP:` QR code was scanned.
 */
export function provisionWithEasyConnect(uri: string): Promise<ConnectionOutcome> {
  try {
    validateEasyConnectUri(uri)
    return MunimWifi.provisionWithEasyConnect(uri)
  } catch (error) {
    return Promise.reject(error)
  }
}

/**
 * Android 8+: start a hotspot without internet access. Android 16+ accepts
 * `options` to choose the band and channel, and API 36.1+ the name and
 * passphrase; older versions resolve `unsupported` when options are given.
 */
export function startLocalOnlyHotspot(
  options?: HotspotOptions
): Promise<HotspotOutcome> {
  if (options === undefined) return MunimWifi.startLocalOnlyHotspot()
  try {
    validateHotspotOptions(options)
    return MunimWifi.startConfiguredHotspot(options)
  } catch (error) {
    return Promise.reject(error)
  }
}

export function stopLocalOnlyHotspot(
  reservationId: string
): Promise<HotspotOutcome> {
  if (typeof reservationId !== 'string' || reservationId.length === 0) {
    return Promise.reject(new TypeError('A non-empty reservation ID is required'))
  }
  return MunimWifi.stopLocalOnlyHotspot(reservationId)
}

/**
 * Resolves true when a connection or configuration created by this app was
 * released, false when there was nothing this app could remove.
 */
export function disconnect(): Promise<boolean> {
  return MunimWifi.disconnect()
}

export function getIPAddress(): Promise<string | null> {
  return MunimWifi.getIPAddress()
}

/** IPv4 and IPv6 addresses of the Wi-Fi interface, or null when it has none. */
export function getIPAddresses(): Promise<IPAddressInfo | null> {
  return MunimWifi.getIPAddresses()
}

export function getWifiCapabilityStatus(): Promise<WifiCapabilityStatus> {
  return MunimWifi.getWifiCapabilityStatus()
}

/**
 * Android: standards, bands, security modes and concurrency the device
 * supports. iOS cannot tell and resolves `available: false`.
 */
export function getWifiFeatures(): Promise<WifiFeatures> {
  return MunimWifi.getWifiFeatures()
}

/**
 * Android: where the app stands against the Wi-Fi scan throttle (4 scans per
 * 2 minutes in the foreground) and how old the cached results are. iOS has no
 * scan API and reports `maxScans: 0`.
 */
export function getScanThrottleStatus(): Promise<ScanThrottleStatus> {
  return MunimWifi.getScanThrottleStatus()
}

/**
 * Android 9+ with Wi-Fi RTT hardware: measures the distance to access points
 * (IEEE 802.11mc fine timing measurement, plus one-sided RTT on Android 12+
 * with `includeOneSided`). Scan first: targets come from the latest scan
 * results. Resolves `status: 'unsupported'` on iOS and on devices without
 * RTT; never rejects for platform reasons.
 */
export function rangeToAccessPoints(
  options?: RttRangingOptions
): Promise<RttRangingOutcome> {
  try {
    validateRttRangingOptions(options)
    return MunimWifi.rangeToAccessPoints(options ?? {})
  } catch (error) {
    return Promise.reject(error)
  }
}

export function getNetworkDiagnostics(): Promise<NetworkDiagnostics> {
  return MunimWifi.getNetworkDiagnostics()
}

/**
 * Whether the default network reaches the internet (Android: validated by the
 * OS; iOS: satisfied path). Pass `probeUrl` for an end-to-end HTTP check.
 */
export function isInternetReachable(
  options?: ReachabilityOptions
): Promise<boolean> {
  try {
    validateReachabilityOptions(options)
    return MunimWifi.isInternetReachable(options ?? {})
  } catch (error) {
    return Promise.reject(error)
  }
}

export function startNetworkObserver(
  callback: (diagnostics: NetworkDiagnostics) => void
): void {
  MunimWifi.startNetworkObserver(callback)
}

export function stopNetworkObserver(): void {
  MunimWifi.stopNetworkObserver()
}

export function addNetworkObserverListener(
  callback: (diagnostics: NetworkDiagnostics) => void
): () => void {
  diagnosticsListeners.add(callback)
  if (diagnosticsListeners.size === 1) {
    MunimWifi.startNetworkObserver((diagnostics) => {
      diagnosticsListeners.forEach((listener) => listener(diagnostics))
    })
  }
  return () => {
    diagnosticsListeners.delete(callback)
    if (diagnosticsListeners.size === 0) {
      MunimWifi.stopNetworkObserver()
    }
  }
}

/**
 * Observe the Wi-Fi radio turning on or off; the current state arrives first.
 * Replaces any previous native observer — prefer addWifiStateListener() when
 * several parts of an app listen.
 *
 * Android 16+: WifiManager.addWifiStateChangedListener; older Android: the
 * WIFI_STATE_CHANGED_ACTION broadcast. iOS has no radio-state API, so it
 * reports whether a Wi-Fi path is usable (like isWifiEnabled()).
 */
export function startWifiStateObserver(
  callback: (event: WifiStateEvent) => void
): void {
  MunimWifi.startWifiStateObserver(callback)
}

export function stopWifiStateObserver(): void {
  MunimWifi.stopWifiStateObserver()
}

/**
 * Subscribe to Wi-Fi on/off changes. Late subscribers get the last known
 * state immediately. Returns an unsubscribe function.
 */
export function addWifiStateListener(
  callback: (event: WifiStateEvent) => void
): () => void {
  wifiStateListeners.add(callback)
  if (wifiStateListeners.size === 1) {
    lastWifiState = null
    MunimWifi.startWifiStateObserver((event) => {
      lastWifiState = event
      wifiStateListeners.forEach((listener) => listener(event))
    })
  } else if (lastWifiState) {
    callback(lastWifiState)
  }
  return () => {
    if (!wifiStateListeners.delete(callback)) return
    if (wifiStateListeners.size === 0) {
      lastWifiState = null
      MunimWifi.stopWifiStateObserver()
    }
  }
}

export function addNetworkFoundListener(callback: NetworkListener): () => void {
  networkListeners.add(callback)
  return () => networkListeners.delete(callback)
}

export function addNetworksFoundListener(callback: NetworksListener): () => void {
  networksListeners.add(callback)
  return () => networksListeners.delete(callback)
}

export function addScanErrorListener(callback: ErrorListener): () => void {
  errorListeners.add(callback)
  return () => errorListeners.delete(callback)
}

/**
 * Called when Android declines a continuous-scan request (throttling). The
 * cached batch is still delivered to `networksFound` listeners with
 * `info.fresh === false`.
 */
export function addScanThrottledListener(
  callback: ThrottledListener
): () => void {
  throttledListeners.add(callback)
  return () => throttledListeners.delete(callback)
}

export function addEventListener(
  eventName: 'networkFound' | 'networksFound' | 'scanError' | 'scanThrottled',
  callback: NetworkListener | NetworksListener | ErrorListener | ThrottledListener
): () => void {
  if (eventName === 'scanThrottled') {
    return addScanThrottledListener(callback as ThrottledListener)
  }
  if (eventName === 'networkFound') {
    return addNetworkFoundListener(callback as NetworkListener)
  }
  if (eventName === 'networksFound') {
    return addNetworksFoundListener(callback as NetworksListener)
  }
  return addScanErrorListener(callback as ErrorListener)
}

export interface ServiceDiscoveryHandlers {
  onFound: (service: DiscoveredService) => void
  onLost: (service: DiscoveredService) => void
  onError?: (message: string) => void
}

export interface ServiceDiscoveryHandle {
  id: string
  stop(): void
}

/**
 * Browse the local network for DNS-SD (Bonjour/mDNS) services such as
 * "_http._tcp". iOS apps must list the type in NSBonjourServices and set
 * NSLocalNetworkUsageDescription (the config plugin's `bonjourServices`).
 *
 * Android 17+ apps targeting API 37 need ACCESS_LOCAL_NETWORK (see
 * requestLocalNetworkPermission()) or `showPicker: true`, which lets the user
 * pick services in a system dialog without any permission. Permission
 * failures reach `onError` with a message matched by
 * isLocalNetworkPermissionError().
 */
export function startServiceDiscovery(
  type: string,
  handlers: ServiceDiscoveryHandlers,
  options?: ServiceDiscoveryOptions
): ServiceDiscoveryHandle {
  validateServiceType(type)
  validateResolveTimeout(options?.resolveTimeout)
  if (options?.showPicker !== undefined && typeof options.showPicker !== 'boolean') {
    throw new TypeError('showPicker must be a boolean when provided')
  }
  if (!handlers || typeof handlers.onFound !== 'function' || typeof handlers.onLost !== 'function') {
    throw new TypeError('onFound and onLost handlers are required')
  }
  const id = MunimWifi.startServiceDiscovery(
    type.replace(/\.$/, ''),
    options ?? {},
    handlers.onFound,
    handlers.onLost,
    handlers.onError
  )
  return { id, stop: () => MunimWifi.stopServiceDiscovery(id) }
}

export function stopServiceDiscovery(discoveryId: string): void {
  MunimWifi.stopServiceDiscovery(discoveryId)
}

/** Converts a service's TXT entries to a plain object. */
export function txtRecordToObject(
  txt: ServiceTxtEntry[]
): Record<string, string | undefined> {
  const record: Record<string, string | undefined> = {}
  for (const entry of txt) record[entry.key] = entry.value
  return record
}

/**
 * iOS: triggers the Local Network privacy prompt (requires
 * NSLocalNetworkUsageDescription and "_munimwifi._tcp" in NSBonjourServices,
 * both added by the config plugin).
 * Android 17+ (apps targeting API 37+): requests ACCESS_LOCAL_NETWORK and
 * resolves 'granted' or 'denied'. Older Android: 'granted' (no permission).
 */
export function requestLocalNetworkPermission(
  timeoutMs?: number
): Promise<PermissionState> {
  if (
    timeoutMs !== undefined &&
    (!Number.isInteger(timeoutMs) || timeoutMs < 1000 || timeoutMs > 120000)
  ) {
    return Promise.reject(new RangeError('timeoutMs must be 1000-120000'))
  }
  return MunimWifi.requestLocalNetworkPermission(timeoutMs)
}

/** @deprecated Subscribe with addNetworkFoundListener instead. */
export function addListener(eventName: string): void {
  MunimWifi.addListener(eventName)
}

/** @deprecated Remove the function returned by addNetworkFoundListener instead. */
export function removeListeners(count: number): void {
  MunimWifi.removeListeners(count)
}

export type {
  CapabilityAvailability,
  ChannelInfo,
  ConnectionFailureReason,
  ConnectionMode,
  ConnectionOutcome,
  ConnectionOptions,
  ConnectionStatus,
  CurrentNetworkInfo,
  DiscoveredService,
  EapMethod,
  EapPhase2Method,
  EapTlsVersion,
  EnterpriseCredentials,
  HotspotOptions,
  HotspotOutcome,
  HotspotStatus,
  IPAddressInfo,
  Location,
  MloLink,
  MloLinkState,
  MultiInternetMode,
  MultiInternetOptions,
  MunimWifiSpec,
  NativeConnectionOptions,
  NativeNetworkSuggestionOptions,
  NetworkDiagnostics,
  NetworkLinkProperties,
  NetworkState,
  NetworkTransport,
  PasspointConfig,
  PermissionState,
  ReachabilityOptions,
  RttRangingOptions,
  RttRangingOutcome,
  RttRangingResult,
  RttRangingStatus,
  RttResultStatus,
  ScanOptions,
  ScanResultInfo,
  ScanThrottleStatus,
  ServiceDiscoveryOptions,
  ServiceTxtEntry,
  SuggestionApprovalStatus,
  SuggestionConnectionEvent,
  SuggestionConnectionEventType,
  SuggestionFailureReason,
  SuggestionOutcome,
  SuggestionStatus,
  WifiCapabilityStatus,
  WifiFeatures,
  WifiFingerprint,
  WifiNetwork,
  WifiPlatform,
  WifiRadioState,
  WifiSecurityType,
  WifiStandard,
  WifiStateEvent,
}

export default {
  isWifiEnabled,
  requestWifiPermission,
  scanNetworks,
  startScan,
  stopScan,
  getSSIDs,
  getWifiFingerprint,
  getRSSI,
  getBSSID,
  getChannelInfo,
  getNetworkInfo,
  getCurrentNetwork,
  connectToNetwork,
  requestLocalNetwork,
  configureNetwork,
  requestUserSavedNetwork,
  releaseConnection,
  getConfiguredSSIDs,
  addNetworkSuggestion,
  removeNetworkSuggestion,
  getNetworkSuggestionStatus,
  addSuggestionConnectionListener,
  addSuggestionApprovalListener,
  requestMultiInternetNetwork,
  provisionWithEasyConnect,
  startLocalOnlyHotspot,
  stopLocalOnlyHotspot,
  disconnect,
  getIPAddress,
  getIPAddresses,
  getWifiCapabilityStatus,
  getWifiFeatures,
  getScanThrottleStatus,
  rangeToAccessPoints,
  getNetworkDiagnostics,
  isInternetReachable,
  startNetworkObserver,
  stopNetworkObserver,
  addNetworkObserverListener,
  startWifiStateObserver,
  stopWifiStateObserver,
  addWifiStateListener,
  addNetworkFoundListener,
  addNetworksFoundListener,
  addScanErrorListener,
  addScanThrottledListener,
  addEventListener,
  startServiceDiscovery,
  stopServiceDiscovery,
  txtRecordToObject,
  requestLocalNetworkPermission,
  isLocalNetworkPermissionError,
  getWifiAwareStatus,
  addWifiAwareAvailabilityListener,
  publishWifiAwareService,
  subscribeToWifiAwareService,
  updateWifiAwarePublish,
  updateWifiAwareSubscribe,
  stopWifiAwareSession,
  sendWifiAwareMessage,
  connectWifiAwarePeer,
  sendWifiAwareData,
  getWifiAwareConnectionInfo,
  closeWifiAwareConnection,
  rangeToWifiAwarePeers,
  presentWifiAwarePairing,
  bootstrapWifiAwarePairing,
  requestWifiAwarePairing,
  respondToWifiAwarePairing,
  getWifiAwarePairedDevices,
  removeWifiAwarePairedDevice,
  addWifiDirectListener,
  discoverWifiDirectPeers,
  stopWifiDirectPeerDiscovery,
  getWifiDirectPeers,
  connectWifiDirect,
  cancelWifiDirectConnect,
  joinWifiDirectGroup,
  createWifiDirectGroup,
  removeWifiDirectGroup,
  removeWifiDirectClient,
  getWifiDirectGroup,
  getWifiDirectConnection,
  getWifiDirectDevice,
  advertiseWifiDirectService,
  clearWifiDirectServices,
  discoverWifiDirectServices,
  stopWifiDirectServiceDiscovery,
  isWifiAccessorySetupSupported,
  addWifiAccessoryListener,
  showWifiAccessoryPicker,
  getWifiAccessories,
  joinWifiAccessory,
  renameWifiAccessory,
  removeWifiAccessory,
  wifiBytesToString,
  addListener,
  removeListeners,
}
