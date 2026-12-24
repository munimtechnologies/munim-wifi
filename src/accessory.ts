import { Platform } from 'react-native'
import { NitroModules } from 'react-native-nitro-modules'
import type { WifiOperationOutcome } from './specs/wifi-aware.nitro'
import type {
  MunimWifiAccessory,
  WifiAccessory,
  WifiAccessoryEvent,
  WifiAccessoryPickerItem,
} from './specs/wifi-accessory.nitro'
import { validateAccessoryItems, validateId } from './p2p-validation'
import { validateSecurity } from './validation'

let hybrid: MunimWifiAccessory | undefined

/** Null on Android, where the native module does not exist. */
function accessory(): MunimWifiAccessory | null {
  if (Platform.OS !== 'ios') return null
  hybrid ??=
    NitroModules.createHybridObject<MunimWifiAccessory>('MunimWifiAccessory')
  return hybrid
}

const UNSUPPORTED: WifiOperationOutcome = {
  status: 'unsupported',
  message:
    'munim-wifi: AccessorySetupKit is an iOS API; on Android use requestLocalNetwork()',
}

function run(
  operation: (module: MunimWifiAccessory) => Promise<WifiOperationOutcome>
): Promise<WifiOperationOutcome> {
  try {
    const module = accessory()
    return module ? operation(module) : Promise.resolve({ ...UNSUPPORTED })
  } catch (error) {
    return Promise.reject(error)
  }
}

/**
 * True on iOS 18+ when the app declares Wi-Fi accessories in Info.plist (the
 * config plugin's `ios.accessorySetup` option).
 */
export function isWifiAccessorySetupSupported(): boolean {
  return accessory()?.isSupported() ?? false
}

const listeners = new Set<(event: WifiAccessoryEvent) => void>()

/**
 * iOS 18+: follow accessories being added, removed or changed, and the picker
 * opening and closing. Returns an unsubscribe function, or null where
 * AccessorySetupKit is unavailable.
 */
export function addWifiAccessoryListener(
  callback: (event: WifiAccessoryEvent) => void
): (() => void) | null {
  const module = accessory()
  if (!module?.isSupported()) return null
  listeners.add(callback)
  if (listeners.size === 1) {
    module.startListening((event) =>
      listeners.forEach((listener) => listener(event))
    )
  }
  return () => {
    if (listeners.delete(callback) && listeners.size === 0) {
      module.stopListening()
    }
  }
}

/**
 * iOS 18+: show the system picker for accessories that run their own Wi-Fi
 * network. Resolves with the picked accessory's ID; no location or local
 * network permission is involved.
 */
export function showWifiAccessoryPicker(
  items: WifiAccessoryPickerItem[]
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateAccessoryItems(items)
    return module.showPicker(items)
  })
}

/** Accessories the user set up in this app. */
export function getWifiAccessories(): Promise<WifiAccessory[]> {
  return accessory()?.getAccessories() ?? Promise.resolve([])
}

/**
 * iOS 18+: join the network of a set-up accessory without the "Join network?"
 * alert. Omit `passphrase` for an open network. Needs the Hotspot
 * Configuration entitlement, which the config plugin adds.
 */
export function joinWifiAccessory(
  accessoryId: string,
  passphrase?: string
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateId(accessoryId, 'accessory')
    if (passphrase !== undefined) validateSecurity('wpa2', passphrase)
    return module.joinHotspot(accessoryId, passphrase ?? '')
  })
}

/** iOS 18+: let the user change the accessory's network name in a system sheet. */
export function renameWifiAccessory(
  accessoryId: string
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateId(accessoryId, 'accessory')
    return module.rename(accessoryId)
  })
}

/** iOS 18+: forget an accessory. */
export function removeWifiAccessory(
  accessoryId: string
): Promise<WifiOperationOutcome> {
  return run((module) => {
    validateId(accessoryId, 'accessory')
    return module.remove(accessoryId)
  })
}
