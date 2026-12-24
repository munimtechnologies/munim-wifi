import { type HybridObject } from 'react-native-nitro-modules'
import type { WifiOperationOutcome } from './wifi-aware.nitro'

export type WifiDirectDeviceStatus =
  | 'connected'
  | 'invited'
  | 'failed'
  | 'available'
  | 'unavailable'

export interface WifiDirectDevice {
  /** MAC address; pass it to connectWifiDirect(). */
  address: string
  name: string
  status: WifiDirectDeviceStatus
  isGroupOwner: boolean
  /** WPS category and type, for example "10-0050F204-5" for a phone. */
  primaryDeviceType?: string
  supportsServiceDiscovery: boolean
  supportsPushButton: boolean
  supportsPinDisplay: boolean
  supportsPinKeypad: boolean
  /** Android 15+, connected clients of a group this device owns. */
  ipAddress?: string
}

export interface WifiDirectGroup {
  /** SSID ("DIRECT-xy..."). */
  networkName: string
  /** Known to the group owner; clients see it on some devices only. */
  passphrase?: string
  isGroupOwner: boolean
  interfaceName?: string
  owner?: WifiDirectDevice
  clients: WifiDirectDevice[]
  /** Android 10+. */
  frequencyMhz?: number
}

export interface WifiDirectConnection {
  groupFormed: boolean
  isGroupOwner: boolean
  /** IP address of the group owner; clients open their sockets to it. */
  groupOwnerAddress?: string
}

/** How the user confirms the connection (Wi-Fi Protected Setup). */
export type WifiDirectSetupMethod =
  | 'pushButton'
  | 'pinDisplay'
  | 'pinKeypad'
  | 'pinLabel'

export interface WifiDirectDiscoveryOptions {
  /** Android 13+: scan the social channels (1, 6, 11) only, which is faster. */
  socialChannelsOnly?: boolean
  /** Android 13+: scan one frequency in MHz only. */
  frequencyMhz?: number
}

export interface WifiDirectConnectOptions {
  deviceAddress: string
  /** Defaults to 'pushButton'. */
  setupMethod?: WifiDirectSetupMethod
  /** PIN shown by the peer ('pinKeypad' and 'pinLabel'). */
  pin?: string
  /** 0 (prefer client) to 15 (prefer group owner). */
  groupOwnerIntent?: number
}

/** A group with chosen credentials, to create or to join (Android 10+). */
export interface WifiDirectGroupOptions {
  /** Must match "DIRECT-xy..." where x and y are letters or digits. */
  networkName?: string
  /** 8-63 characters. */
  passphrase?: string
  /** 2.4, 5 or (Android 16+) 6. */
  bandGhz?: number
  /** Exact operating frequency in MHz instead of a band. */
  frequencyMhz?: number
  /** Keep the group so later connections need no confirmation. */
  persistent?: boolean
}

export interface WifiDirectServiceTxt {
  key: string
  value: string
}

export interface WifiDirectService {
  instanceName: string
  /** For example "_http._tcp". */
  serviceType: string
  txt: WifiDirectServiceTxt[]
  device: WifiDirectDevice
}

export type WifiDirectEventType =
  /** Wi-Fi Direct was turned on or off. */
  | 'stateChanged'
  | 'peersChanged'
  | 'discoveryChanged'
  | 'connectionChanged'
  | 'thisDeviceChanged'
  | 'serviceFound'
  /** The framework dropped this app's channel; it is reopened on the next call. */
  | 'channelDisconnected'

export interface WifiDirectEvent {
  type: WifiDirectEventType
  enabled?: boolean
  discovering?: boolean
  peers?: WifiDirectDevice[]
  connection?: WifiDirectConnection
  group?: WifiDirectGroup
  device?: WifiDirectDevice
  service?: WifiDirectService
}

export type WifiDirectEventCallback = (event: WifiDirectEvent) => void

/** Android only: Apple exposes no Wi-Fi Direct API. */
export interface MunimWifiDirect extends HybridObject<{ android: 'kotlin' }> {
  startListening(onEvent: WifiDirectEventCallback): WifiOperationOutcome
  stopListening(): void

  discoverPeers(
    options: WifiDirectDiscoveryOptions
  ): Promise<WifiOperationOutcome>
  stopPeerDiscovery(): Promise<WifiOperationOutcome>
  getPeers(): Promise<WifiDirectDevice[]>

  connect(options: WifiDirectConnectOptions): Promise<WifiOperationOutcome>
  cancelConnect(): Promise<WifiOperationOutcome>
  joinGroup(options: WifiDirectGroupOptions): Promise<WifiOperationOutcome>
  createGroup(options: WifiDirectGroupOptions): Promise<WifiOperationOutcome>
  removeGroup(): Promise<WifiOperationOutcome>
  removeClient(deviceAddress: string): Promise<WifiOperationOutcome>

  getGroup(): Promise<WifiDirectGroup | null>
  getConnection(): Promise<WifiDirectConnection>
  getThisDevice(): Promise<WifiDirectDevice | null>

  advertiseService(
    instanceName: string,
    serviceType: string,
    txt: WifiDirectServiceTxt[]
  ): Promise<WifiOperationOutcome>
  clearAdvertisedServices(): Promise<WifiOperationOutcome>
  /** An empty `serviceType` searches for every DNS-SD service. */
  discoverServices(serviceType: string): Promise<WifiOperationOutcome>
  stopServiceDiscovery(): Promise<WifiOperationOutcome>
}
