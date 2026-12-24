import { type HybridObject } from 'react-native-nitro-modules'
import type { RttRangingOutcome } from './munim-wifi.nitro'

/** Result of an operation that either works or explains why it did not. */
export type WifiOperationStatus =
  | 'success'
  | 'unsupported'
  | 'unavailable'
  | 'permissionDenied'
  | 'cancelled'
  | 'failed'

export interface WifiOperationOutcome {
  status: WifiOperationStatus
  /** Identifier of what was created or affected, where there is one. */
  id?: string
  message?: string
}

export type WifiAwareRole = 'publish' | 'subscribe'

/** How two Android devices agree on a pairing password before pairing. */
export type WifiAwareBootstrappingMethod =
  | 'opportunistic'
  | 'pinDisplay'
  | 'pinKeypad'
  | 'passphraseDisplay'
  | 'passphraseKeypad'
  | 'qrDisplay'
  | 'qrScan'
  | 'nfcTag'
  | 'nfcReader'

export type WifiAwareCipherSuite =
  | 'ncsSk128'
  | 'ncsSk256'
  | 'ncsPk128'
  | 'ncsPk256'
  | 'ncsPkPasn128'
  | 'ncsPkPasn256'

/** iOS and Android: favor throughput ('bulk') or latency ('realtime'). */
export type WifiAwarePerformanceMode = 'bulk' | 'realtime'

export interface WifiAwareStatus {
  /** The hardware and OS support Wi-Fi Aware. */
  supported: boolean
  /**
   * Wi-Fi Aware can be used right now. Android: false while Wi-Fi or location
   * is off, or another feature holds the radio. iOS: same as `supported`.
   */
  available: boolean
  pairingSupported: boolean
  /**
   * Android 17 QPR2 (API 37.2)+: bootstrapping methods the framework can run
   * on its own (`pairing.frameworkOffloaded`). Empty elsewhere.
   */
  offloadedBootstrappingMethods: WifiAwareBootstrappingMethod[]
  cipherSuites: WifiAwareCipherSuite[]
  /** Android 12+: faster discovery at a higher power cost. */
  instantCommunicationSupported?: boolean
  /** Android: longest service name, service info and match filter, in bytes. */
  maxServiceNameLength?: number
  maxServiceInfoLength?: number
  maxMatchFilterLength?: number
  /** Android 13+ and iOS 26+. */
  maxPublishSessions?: number
  maxSubscribeSessions?: number
  /** Android 13+: data paths; iOS 26+: devices connected at once. */
  maxConnections?: number
  /** Android 12+: what is left right now. */
  availablePublishSessions?: number
  availableSubscribeSessions?: number
  availableConnections?: number
  /** iOS 26+: services declared in WiFiAwareServices (Info.plist). */
  declaredPublishServices?: string[]
  declaredSubscribeServices?: string[]
  message?: string
}

/** Android 14+ pairing setup, advertised with the session. */
export interface WifiAwarePairingOptions {
  /** Accept new pairings. Defaults to true. */
  setup?: boolean
  /** Remember paired devices. Defaults to true. */
  cache?: boolean
  /** Re-verify devices paired earlier without asking again. Defaults to true. */
  verification?: boolean
  /** Bootstrapping methods this device offers. Defaults to ['opportunistic']. */
  bootstrappingMethods?: WifiAwareBootstrappingMethod[]
  /**
   * Android 17 QPR2 (API 37.2)+: let the framework run bootstrapping and
   * pairing. Ignored where the OS does not support it.
   */
  frameworkOffloaded?: boolean
}

export interface NativeWifiAwareSessionOptions {
  role: WifiAwareRole
  serviceName: string
  serviceInfo?: ArrayBuffer
  matchFilter?: string[]
  /** Publish: answer active subscribers only. Subscribe: send active queries. */
  active?: boolean
  ttlSeconds?: number
  rangingEnabled?: boolean
  minDistanceMeters?: number
  maxDistanceMeters?: number
  instantCommunicationBandGhz?: number
  pairing?: WifiAwarePairingOptions
  acceptConnections?: boolean
  passphrase?: string
  port?: number
  performanceMode?: WifiAwarePerformanceMode
  pairedDeviceIds?: string[]
}

export interface WifiAwareConnectOptions {
  /** Android: 8-63 character passphrase both peers share. iOS ignores it. */
  passphrase?: string
  /** Android: TCP port the peer listens on when the data path is open. */
  port?: number
  /** Timeout in ms (5000-120000, default 30000). */
  timeout?: number
  performanceMode?: WifiAwarePerformanceMode
}

export interface WifiAwareConnectionOutcome {
  status: WifiOperationStatus
  connectionId?: string
  /** Android: link-local IPv6 address of the peer. */
  peerAddress?: string
  peerPort?: number
  message?: string
}

export interface WifiAwareConnectionInfo {
  connectionId: string
  peerId?: string
  peerAddress?: string
  peerPort?: number
  interfaceName?: string
  /** Android 13+: channel frequencies of the data path in MHz. */
  frequenciesMhz?: number[]
  /** Android 13+: channel bandwidth of the data path in MHz. */
  bandwidthMhz?: number
  /** iOS: signal strength of the peer from 0 (weakest) to 1 (strongest). */
  signalStrength?: number
  /** iOS: best throughput the hardware of both devices allows, in Mbps. */
  throughputCeilingMbps?: number
  /** iOS: estimated throughput under current radio conditions, in Mbps. */
  throughputCapacityMbps?: number
  /** iOS: average transmit latency of best-effort traffic in ms. */
  transmitLatencyMs?: number
  /** Seconds since the connection opened. */
  activeSeconds: number
}

export interface WifiAwarePairedDevice {
  /** Android: the alias chosen at pairing. iOS: the paired device ID. */
  id: string
  name?: string
  /** iOS: names the device sent while pairing. */
  pairingName?: string
  vendorName?: string
  modelName?: string
}

export interface NativeWifiAwarePairOptions {
  /** Name to remember the device by. */
  alias: string
  /** Password from bootstrapping; absent for opportunistic pairing. */
  password?: string
  /** 256-bit PASN instead of 128-bit. */
  strongCipher?: boolean
}

export type WifiAwareEventType =
  /** A peer's service was discovered or updated. */
  | 'peerFound'
  | 'peerLost'
  /** Android: a message from a peer (sendWifiAwareMessage on the other side). */
  | 'message'
  /** A connection opened; for a publisher this is a peer connecting to it. */
  | 'connectionOpened'
  | 'connectionData'
  | 'connectionClosed'
  /** Android 14+ pairing. */
  | 'bootstrappingSucceeded'
  | 'bootstrappingFailed'
  | 'pairingRequested'
  | 'pairingSucceeded'
  | 'pairingFailed'
  | 'pairingVerified'
  | 'pairingVerificationFailed'
  /** Something went wrong, but the session goes on. */
  | 'warning'
  /** The session is over; its ID is no longer valid. */
  | 'sessionEnded'

export interface WifiAwareEvent {
  type: WifiAwareEventType
  sessionId: string
  peerId?: string
  /** Service info (peerFound), or the bytes of a message or connection. */
  data?: ArrayBuffer
  /** peerFound, Android: the peer's match filter, decoded as UTF-8. */
  matchFilter?: string[]
  /** peerFound, Android with ranging: distance to the peer. */
  distanceMeters?: number
  /** peerFound: the peer supports pairing or is already paired. */
  pairable?: boolean
  /** peerFound/pairing events: name the device was paired under. */
  alias?: string
  connectionId?: string
  /** pairingRequested: pass to respondToWifiAwarePairing(). */
  requestId?: number
  /** bootstrappingSucceeded: the method both devices agreed on. */
  bootstrappingMethod?: WifiAwareBootstrappingMethod
  /** connectionClosed: false when it ended with an error. */
  clean?: boolean
  message?: string
}

export type WifiAwareEventCallback = (event: WifiAwareEvent) => void
export type WifiAwareAvailabilityCallback = (available: boolean) => void

export interface MunimWifiAware
  extends HybridObject<{ ios: 'swift'; android: 'kotlin' }> {
  getStatus(): Promise<WifiAwareStatus>

  /** @returns false on iOS, which has no availability event. */
  startAvailabilityObserver(onChange: WifiAwareAvailabilityCallback): boolean
  stopAvailabilityObserver(): void

  startSession(
    options: NativeWifiAwareSessionOptions,
    onEvent: WifiAwareEventCallback
  ): Promise<WifiOperationOutcome>
  updateSession(
    sessionId: string,
    options: NativeWifiAwareSessionOptions
  ): Promise<WifiOperationOutcome>
  stopSession(sessionId: string): Promise<WifiOperationOutcome>

  sendMessage(
    sessionId: string,
    peerId: string,
    data: ArrayBuffer
  ): Promise<WifiOperationOutcome>

  connect(
    sessionId: string,
    peerId: string,
    options: WifiAwareConnectOptions
  ): Promise<WifiAwareConnectionOutcome>
  sendData(
    connectionId: string,
    data: ArrayBuffer
  ): Promise<WifiOperationOutcome>
  /** Resolves null when the connection is gone. */
  getConnectionInfo(
    connectionId: string
  ): Promise<WifiAwareConnectionInfo | null>
  closeConnection(connectionId: string): Promise<WifiOperationOutcome>

  rangeToPeers(
    sessionId: string,
    peerIds: string[],
    timeoutMs: number
  ): Promise<RttRangingOutcome>

  /** iOS 26+: the system pairing UI. Android pairs through a session. */
  presentPairing(
    serviceName: string,
    role: WifiAwareRole
  ): Promise<WifiOperationOutcome>
  bootstrapPairing(
    sessionId: string,
    peerId: string,
    // Not "method": nitrogen's JNI code has a local variable of that name.
    bootstrapping: WifiAwareBootstrappingMethod
  ): Promise<WifiOperationOutcome>
  requestPairing(
    sessionId: string,
    peerId: string,
    options: NativeWifiAwarePairOptions
  ): Promise<WifiOperationOutcome>
  /** `options.alias` is ignored when `accept` is false. */
  respondToPairing(
    sessionId: string,
    peerId: string,
    requestId: number,
    accept: boolean,
    options: NativeWifiAwarePairOptions
  ): Promise<WifiOperationOutcome>
  getPairedDevices(): Promise<WifiAwarePairedDevice[]>
  removePairedDevice(id: string): Promise<WifiOperationOutcome>
}
