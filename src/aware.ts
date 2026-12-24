import { NitroModules } from 'react-native-nitro-modules'
import type { RttRangingOutcome } from './specs/munim-wifi.nitro'
import type {
  MunimWifiAware,
  NativeWifiAwareSessionOptions,
  WifiAwareBootstrappingMethod,
  WifiAwareConnectOptions,
  WifiAwareConnectionInfo,
  WifiAwareConnectionOutcome,
  WifiAwareEvent,
  WifiAwarePairedDevice,
  WifiAwarePairingOptions,
  WifiAwarePerformanceMode,
  WifiAwareRole,
  WifiAwareStatus,
  WifiOperationOutcome,
} from './specs/wifi-aware.nitro'
import {
  toBytes,
  validateAwareConnectOptions,
  validateAwarePairOptions,
  validateAwareRanging,
  validateAwareSessionOptions,
  validateId,
  type WifiBytes,
} from './p2p-validation'

let hybrid: MunimWifiAware | undefined

/** Created on first use, so apps that never touch Wi-Fi Aware never load it. */
function aware(): MunimWifiAware {
  hybrid ??= NitroModules.createHybridObject<MunimWifiAware>('MunimWifiAware')
  return hybrid
}

/** Turns a synchronous validation error into a rejected promise. */
function attempt<T>(operation: () => Promise<T>): Promise<T> {
  try {
    return operation()
  } catch (error) {
    return Promise.reject(error)
  }
}

interface WifiAwareSessionBaseOptions {
  /**
   * Service name, the same on both devices. iOS requires the form
   * "_name._tcp" or "_name._udp" and the name declared in Info.plist; Android
   * accepts any name, but use that form to reach iPhones.
   */
  serviceName: string
  /** Android: bytes (or UTF-8 text) advertised with the service. */
  serviceInfo?: WifiBytes
  /** Android: match filter entries, sent as UTF-8. */
  matchFilter?: string[]
  /** End the session after this many seconds. Runs until stopped by default. */
  ttlSeconds?: number
  /** Android 13+: faster discovery in this band (2.4 or 5), at a power cost. */
  instantCommunicationBandGhz?: number
  /** Android 14+: advertise pairing. */
  pairing?: WifiAwarePairingOptions
  /** iOS: must match on both devices. Android: 'realtime' disables Nagle. */
  performanceMode?: WifiAwarePerformanceMode
  /** iOS: limit the session to these paired devices. All of them by default. */
  pairedDeviceIds?: string[]
}

export interface WifiAwarePublishOptions extends WifiAwareSessionBaseOptions {
  /** Android: only answer active subscribers instead of broadcasting. */
  solicitedOnly?: boolean
  /** Android 9+: let subscribers measure their distance to this device. */
  rangingEnabled?: boolean
  /**
   * Let peers connect; every connection arrives as `connectionOpened`.
   * Android 12+, iOS 26+. Defaults to false.
   */
  acceptConnections?: boolean
  /**
   * Android: 8-63 character passphrase peers need to connect. Without one
   * anyone nearby can, and the data path is not encrypted. iOS connections are
   * always encrypted between paired devices.
   */
  passphrase?: string
  /** Android: TCP port to listen on. Chosen automatically with a passphrase. */
  port?: number
}

export interface WifiAwareSubscribeOptions extends WifiAwareSessionBaseOptions {
  /** Android: send queries, which finds `solicitedOnly` publishers. */
  active?: boolean
  /** Android 9+ with RTT: report peers at least this far away only. */
  minDistanceMeters?: number
  /** Android 9+ with RTT: report peers at most this far away only. */
  maxDistanceMeters?: number
}

export interface WifiAwarePairOptions {
  /** Name to remember the device by; removeWifiAwarePairedDevice() takes it. */
  alias: string
  /** Password agreed on by bootstrapping; omit for opportunistic pairing. */
  password?: string
  /** Use the 256-bit cipher suite. Defaults to false (128-bit). */
  strongCipher?: boolean
}

type EventHandler = (event: WifiAwareEvent) => void

function toNative(
  role: WifiAwareRole,
  options: WifiAwarePublishOptions | WifiAwareSubscribeOptions
): NativeWifiAwareSessionOptions {
  validateAwareSessionOptions(role, options)
  const { serviceInfo, ...rest } = options
  const native: NativeWifiAwareSessionOptions = { ...rest, role }
  if (serviceInfo !== undefined) native.serviceInfo = toBytes(serviceInfo)
  if ('solicitedOnly' in options) {
    delete (native as WifiAwarePublishOptions).solicitedOnly
    native.active = options.solicitedOnly
  }
  return native
}

function startSession(
  role: WifiAwareRole,
  options: WifiAwarePublishOptions | WifiAwareSubscribeOptions,
  onEvent: EventHandler
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    if (typeof onEvent !== 'function') {
      throw new TypeError('An event handler is required')
    }
    return aware().startSession(toNative(role, options), onEvent)
  })
}

/** Whether Wi-Fi Aware works on this device right now, and its limits. */
export function getWifiAwareStatus(): Promise<WifiAwareStatus> {
  return aware().getStatus()
}

/**
 * Android: be told when Wi-Fi Aware becomes usable or unusable; the current
 * state comes first. Replaces an earlier listener. Returns an unsubscribe
 * function, or null where the OS has no such event (iOS) or no Wi-Fi Aware.
 */
export function addWifiAwareAvailabilityListener(
  callback: (available: boolean) => void
): (() => void) | null {
  const module = aware()
  if (!module.startAvailabilityObserver(callback)) return null
  return () => module.stopAvailabilityObserver()
}

/**
 * Offer a service to nearby devices. Resolves with `status: 'success'` and the
 * session ID in `id` once the service is on the air.
 */
export function publishWifiAwareService(
  options: WifiAwarePublishOptions,
  onEvent: EventHandler
): Promise<WifiOperationOutcome> {
  return startSession('publish', options, onEvent)
}

/** Look for a service; peers arrive as `peerFound` events. */
export function subscribeToWifiAwareService(
  options: WifiAwareSubscribeOptions,
  onEvent: EventHandler
): Promise<WifiOperationOutcome> {
  return startSession('subscribe', options, onEvent)
}

/** Android: replace what a running publish session advertises. */
export function updateWifiAwarePublish(
  sessionId: string,
  options: WifiAwarePublishOptions
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    return aware().updateSession(sessionId, toNative('publish', options))
  })
}

/** Android: replace what a running subscribe session looks for. */
export function updateWifiAwareSubscribe(
  sessionId: string,
  options: WifiAwareSubscribeOptions
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    return aware().updateSession(sessionId, toNative('subscribe', options))
  })
}

/** End a session together with its connections. */
export function stopWifiAwareSession(
  sessionId: string
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    return aware().stopSession(sessionId)
  })
}

/**
 * Android: send a short message to a peer without opening a connection
 * (at most `maxServiceInfoLength` bytes, usually 255). Resolves once the peer
 * acknowledged it. A publisher can only answer peers that wrote first.
 */
export function sendWifiAwareMessage(
  sessionId: string,
  peerId: string,
  data: WifiBytes
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    validateId(peerId, 'peer')
    return aware().sendMessage(sessionId, peerId, toBytes(data))
  })
}

/**
 * Open a TCP connection to a peer over an encrypted (with `passphrase`, or on
 * iOS) Wi-Fi Aware data path. Subscribers call this for a peer they found; its
 * bytes arrive as `connectionData` events.
 *
 * Android 10-11 publishers cannot accept any peer, so both devices call it
 * there: the publisher after the peer sent it a message.
 */
export function connectWifiAwarePeer(
  sessionId: string,
  peerId: string,
  options: WifiAwareConnectOptions = {}
): Promise<WifiAwareConnectionOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    validateId(peerId, 'peer')
    validateAwareConnectOptions(options)
    return aware().connect(sessionId, peerId, options)
  })
}

/**
 * Send bytes (or UTF-8 text) over a connection. The connection is a stream:
 * the other side may receive them split up or merged with other sends.
 */
export function sendWifiAwareData(
  connectionId: string,
  data: WifiBytes
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(connectionId, 'connection')
    return aware().sendData(connectionId, toBytes(data))
  })
}

/** Address, radio and performance details of an open connection, or null. */
export function getWifiAwareConnectionInfo(
  connectionId: string
): Promise<WifiAwareConnectionInfo | null> {
  return attempt(() => {
    validateId(connectionId, 'connection')
    return aware().getConnectionInfo(connectionId)
  })
}

export function closeWifiAwareConnection(
  connectionId: string
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(connectionId, 'connection')
    return aware().closeConnection(connectionId)
  })
}

/**
 * Android 9+ with Wi-Fi RTT: measure the distance to discovered peers. They
 * must publish with `rangingEnabled`.
 */
export function rangeToWifiAwarePeers(
  sessionId: string,
  peerIds: string[],
  options: { timeout?: number } = {}
): Promise<RttRangingOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    validateAwareRanging(peerIds, options.timeout)
    return aware().rangeToPeers(sessionId, peerIds, options.timeout ?? 10000)
  })
}

/**
 * iOS 26+: show the system screen that pairs this device with another one. One
 * device opens it as 'publish', the other as 'subscribe', both with the same
 * declared service. Resolves with the new device's ID once the screen closes.
 */
export function presentWifiAwarePairing(
  serviceName: string,
  role: WifiAwareRole
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(serviceName, 'service')
    if (role !== 'publish' && role !== 'subscribe') {
      throw new TypeError("role must be 'publish' or 'subscribe'")
    }
    return aware().presentPairing(serviceName, role)
  })
}

/**
 * Android 14+: agree with a peer on how to exchange the pairing password. Both
 * devices get `bootstrappingSucceeded` or `bootstrappingFailed`.
 */
export function bootstrapWifiAwarePairing(
  sessionId: string,
  peerId: string,
  method: WifiAwareBootstrappingMethod
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    validateId(peerId, 'peer')
    return aware().bootstrapPairing(sessionId, peerId, method)
  })
}

/**
 * Android 14+: ask a peer to pair. It receives `pairingRequested`; both get
 * `pairingSucceeded` or `pairingFailed`.
 */
export function requestWifiAwarePairing(
  sessionId: string,
  peerId: string,
  options: WifiAwarePairOptions
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(sessionId, 'session')
    validateId(peerId, 'peer')
    validateAwarePairOptions(options)
    return aware().requestPairing(sessionId, peerId, options)
  })
}

/** Android 14+: answer a `pairingRequested` event; omit `options` to reject. */
export function respondToWifiAwarePairing(
  event: Pick<WifiAwareEvent, 'sessionId' | 'peerId' | 'requestId'>,
  options?: WifiAwarePairOptions
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(event.sessionId, 'session')
    validateId(event.peerId, 'peer')
    if (typeof event.requestId !== 'number') {
      throw new TypeError('The pairingRequested event carries the requestId')
    }
    if (options !== undefined) validateAwarePairOptions(options)
    return aware().respondToPairing(
      event.sessionId,
      event.peerId as string,
      event.requestId,
      options !== undefined,
      options ?? { alias: '' }
    )
  })
}

/** Devices paired with this app. Empty where pairing is unsupported. */
export function getWifiAwarePairedDevices(): Promise<WifiAwarePairedDevice[]> {
  return aware().getPairedDevices()
}

/** Android 14+: forget a paired device. iOS users do this in Settings. */
export function removeWifiAwarePairedDevice(
  id: string
): Promise<WifiOperationOutcome> {
  return attempt(() => {
    validateId(id, 'paired device')
    return aware().removePairedDevice(id)
  })
}
