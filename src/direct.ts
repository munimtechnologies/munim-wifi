import { Platform } from 'react-native'
import { NitroModules } from 'react-native-nitro-modules'
import type { WifiOperationOutcome } from './specs/wifi-aware.nitro'
import type {
  MunimWifiDirect,
  WifiDirectConnection,
  WifiDirectConnectOptions,
  WifiDirectDevice,
  WifiDirectDiscoveryOptions,
  WifiDirectEvent,
  WifiDirectGroup,
  WifiDirectGroupOptions,
} from './specs/wifi-direct.nitro'
import {
  validateDirectConnectOptions,
  validateDirectGroupOptions,
  validateMacAddress,
} from './p2p-validation'
import { validateServiceType } from './validation'

let hybrid: MunimWifiDirect | undefined

/** Null on iOS, where the native module does not exist. */
function direct(): MunimWifiDirect | null {
  if (Platform.OS !== 'android') return null
  hybrid ??= NitroModules.createHybridObject<MunimWifiDirect>('MunimWifiDirect')
  return hybrid
}

const UNSUPPORTED: WifiOperationOutcome = {
  status: 'unsupported',
  message: 'munim-wifi: iOS has no Wi-Fi Direct API; use Wi-Fi Aware instead',
}

function run(
  operation: (module: MunimWifiDirect) => Promise<WifiOperationOutcome>
): Promise<WifiOperationOutcome> {
  try {
    const module = direct()
    return module ? operation(module) : Promise.resolve({ ...UNSUPPORTED })
  } catch (error) {
    return Promise.reject(error)
  }
}

const listeners = new Set<(event: WifiDirectEvent) => void>()

/**
 * Subscribe to Wi-Fi Direct events: `stateChanged`, `peersChanged`,
 * `discoveryChanged`, `connectionChanged`, `thisDeviceChanged`, `serviceFound`
 * and `channelDisconnected`. Returns an unsubscribe function, or null without
 * Wi-Fi Direct (iOS, or an Android device that lacks it).
 */
export function addWifiDirectListener(
  callback: (event: WifiDirectEvent) => void
): (() => void) | null {
  const module = direct()
  if (!module) return null
  if (listeners.size === 0) {
    const outcome = module.startListening((event) =>
      listeners.forEach((listener) => listener(event))
    )
    if (outcome.status !== 'success') return null
  }
  listeners.add(callback)
  return () => {
    if (listeners.delete(callback) && listeners.size === 0) {
      module.stopListening()
    }
  }
}

/**
 * Look for nearby Wi-Fi Direct devices; they arrive as `peersChanged` events.
 * Discovery stops by itself after about two minutes or when a group forms.
 */
export function discoverWifiDirectPeers(
  options: WifiDirectDiscoveryOptions = {}
): Promise<WifiOperationOutcome> {
  return run((module) => module.discoverPeers(options))
}

export function stopWifiDirectPeerDiscovery(): Promise<WifiOperationOutcome> {
  return run((module) => module.stopPeerDiscovery())
}

/** The devices found by the current or last discovery. */
export function getWifiDirectPeers(): Promise<WifiDirectDevice[]> {
  return direct()?.getPeers() ?? Promise.resolve([])
}

/**
 * Invite a device. `success` means the invitation was sent; the group is up
 * when a `connectionChanged` event has `connection.groupFormed`.
 */
export function connectWifiDirect(
  options: WifiDirectConnectOptions
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateDirectConnectOptions(options)
    return module.connect(options)
  })
}

/** Withdraw an invitation that has not been accepted yet. */
export function cancelWifiDirectConnect(): Promise<WifiOperationOutcome> {
  return run((module) => module.cancelConnect())
}

/** Android 10+: join a group by its name and passphrase, without a dialog. */
export function joinWifiDirectGroup(
  options: WifiDirectGroupOptions
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateDirectGroupOptions(options, true)
    return module.joinGroup(options)
  })
}

/**
 * Become a group owner that other devices, including ones without Wi-Fi
 * Direct, can join like an access point. Name, passphrase, band and frequency
 * can be chosen on Android 10+; without `networkName` the system picks them.
 */
export function createWifiDirectGroup(
  options: WifiDirectGroupOptions = {}
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateDirectGroupOptions(options, false)
    return module.createGroup(options)
  })
}

/** Leave the current group; an owner ends it for everybody. */
export function removeWifiDirectGroup(): Promise<WifiOperationOutcome> {
  return run((module) => module.removeGroup())
}

/** Android 13+: group owners disconnect one client. */
export function removeWifiDirectClient(
  deviceAddress: string
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateMacAddress(deviceAddress, 'deviceAddress')
    return module.removeClient(deviceAddress)
  })
}

/** The current group with its members and credentials, or null. */
export function getWifiDirectGroup(): Promise<WifiDirectGroup | null> {
  return direct()?.getGroup() ?? Promise.resolve(null)
}

/**
 * Whether a group is up and the owner's IP address, which clients open their
 * sockets to (any TCP, HTTP or WebSocket library works over the group).
 */
export function getWifiDirectConnection(): Promise<WifiDirectConnection> {
  return (
    direct()?.getConnection() ??
    Promise.resolve({ groupFormed: false, isGroupOwner: false })
  )
}

/** Android 10+: this device as others see it, or null. */
export function getWifiDirectDevice(): Promise<WifiDirectDevice | null> {
  return direct()?.getThisDevice() ?? Promise.resolve(null)
}

/** Advertise a DNS-SD service to devices that are not connected yet. */
export function advertiseWifiDirectService(
  instanceName: string,
  serviceType: string,
  txt: Record<string, string> = {}
): Promise<WifiOperationOutcome> {
  return run((module) => {
    if (typeof instanceName !== 'string' || instanceName.trim().length === 0) {
      throw new TypeError('instanceName must be a non-empty string')
    }
    validateServiceType(serviceType)
    return module.advertiseService(
      instanceName,
      serviceType.replace(/\.$/, ''),
      Object.entries(txt).map(([key, value]) => ({ key, value: String(value) }))
    )
  })
}

export function clearWifiDirectServices(): Promise<WifiOperationOutcome> {
  return run((module) => module.clearAdvertisedServices())
}

/**
 * Look for DNS-SD services on nearby Wi-Fi Direct devices, all of them or one
 * type. They arrive as `serviceFound` events, again when a TXT record follows.
 */
export function discoverWifiDirectServices(
  serviceType?: string
): Promise<WifiOperationOutcome> {
  return run((module) => {
    if (serviceType !== undefined) validateServiceType(serviceType)
    return module.discoverServices(serviceType?.replace(/\.$/, '') ?? '')
  })
}

export function stopWifiDirectServiceDiscovery(): Promise<WifiOperationOutcome> {
  return run((module) => module.stopServiceDiscovery())
}
