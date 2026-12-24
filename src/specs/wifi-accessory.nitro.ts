import { type HybridObject } from 'react-native-nitro-modules'
import type { WifiOperationOutcome } from './wifi-aware.nitro'

/** One kind of accessory the AccessorySetupKit picker looks for. */
export interface WifiAccessoryPickerItem {
  /** Product name shown in the picker. */
  name: string
  /** Exact SSID of the accessory's network. Set this or `ssidPrefix`. */
  ssid?: string
  /** Start of the accessory's SSID. Set this or `ssid`. */
  ssidPrefix?: string
  /**
   * Product image: base64 (with or without a data: prefix) or a file:// URI.
   * Defaults to a generic router symbol.
   */
  image?: string
  /** Let the user rename the accessory while setting it up. */
  allowRename?: boolean
}

export type WifiAccessoryState =
  | 'unauthorized'
  | 'awaitingAuthorization'
  | 'authorized'

export interface WifiAccessory {
  /** Stable for as long as the accessory stays set up in this app. */
  id: string
  name: string
  ssid?: string
  state: WifiAccessoryState
}

export type WifiAccessoryEventType =
  | 'added'
  | 'removed'
  | 'changed'
  | 'pickerPresented'
  | 'pickerDismissed'
  | 'setupFailed'
  | 'invalidated'

export interface WifiAccessoryEvent {
  type: WifiAccessoryEventType
  accessory?: WifiAccessory
  message?: string
}

export type WifiAccessoryEventCallback = (event: WifiAccessoryEvent) => void

/** iOS 18+ AccessorySetupKit. Android has no equivalent for apps. */
export interface MunimWifiAccessory extends HybridObject<{ ios: 'swift' }> {
  isSupported(): boolean
  startListening(onEvent: WifiAccessoryEventCallback): void
  stopListening(): void
  /** Resolves with the ID of the accessory the user picked. */
  showPicker(items: WifiAccessoryPickerItem[]): Promise<WifiOperationOutcome>
  getAccessories(): Promise<WifiAccessory[]>
  /** An empty passphrase joins an open network. */
  joinHotspot(
    accessoryId: string,
    passphrase: string
  ): Promise<WifiOperationOutcome>
  rename(accessoryId: string): Promise<WifiOperationOutcome>
  remove(accessoryId: string): Promise<WifiOperationOutcome>
}
