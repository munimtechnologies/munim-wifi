import type { WifiAccessoryPickerItem } from './specs/wifi-accessory.nitro'
import type {
  WifiAwareConnectOptions,
  WifiAwareRole,
} from './specs/wifi-aware.nitro'
import type {
  WifiDirectConnectOptions,
  WifiDirectGroupOptions,
} from './specs/wifi-direct.nitro'
import { utf8ByteLength, validateSSID, validateTimeout } from './validation'

/** Binary data, or text that is sent as UTF-8. */
export type WifiBytes = ArrayBuffer | ArrayBufferView | string

/** Written out because Hermes only gained TextEncoder recently. */
function encodeUtf8(value: string): ArrayBuffer {
  const bytes = new Uint8Array(utf8ByteLength(value))
  let offset = 0
  for (const character of value) {
    // Lone surrogates cannot be encoded; they become the replacement character.
    const raw = character.codePointAt(0)!
    const code = raw >= 0xd800 && raw <= 0xdfff ? 0xfffd : raw
    if (code <= 0x7f) {
      bytes[offset++] = code
    } else if (code <= 0x7ff) {
      bytes[offset++] = 0xc0 | (code >> 6)
      bytes[offset++] = 0x80 | (code & 0x3f)
    } else if (code <= 0xffff) {
      bytes[offset++] = 0xe0 | (code >> 12)
      bytes[offset++] = 0x80 | ((code >> 6) & 0x3f)
      bytes[offset++] = 0x80 | (code & 0x3f)
    } else {
      bytes[offset++] = 0xf0 | (code >> 18)
      bytes[offset++] = 0x80 | ((code >> 12) & 0x3f)
      bytes[offset++] = 0x80 | ((code >> 6) & 0x3f)
      bytes[offset++] = 0x80 | (code & 0x3f)
    }
  }
  return bytes.buffer
}

export function toBytes(data: WifiBytes): ArrayBuffer {
  if (typeof data === 'string') return encodeUtf8(data)
  if (data instanceof ArrayBuffer) return data
  if (ArrayBuffer.isView(data)) {
    // Copy only the viewed part of the buffer.
    return new Uint8Array(data.buffer, data.byteOffset, data.byteLength).slice()
      .buffer as ArrayBuffer
  }
  throw new TypeError('Data must be a string, an ArrayBuffer or a typed array')
}

/** Decodes the UTF-8 `data` of an event; invalid bytes become U+FFFD. */
export function wifiBytesToString(data: ArrayBuffer): string {
  const bytes = new Uint8Array(data)
  let text = ''
  let index = 0
  while (index < bytes.length) {
    const first = bytes[index++]!
    if (first < 0x80) {
      text += String.fromCharCode(first)
      continue
    }
    const extra = first >= 0xf0 ? 3 : first >= 0xe0 ? 2 : first >= 0xc2 ? 1 : 0
    let code = extra === 0 || first > 0xf4 ? -1 : first & (0x3f >> extra)
    const start = index
    for (let step = 0; code >= 0 && step < extra; step++) {
      const next = bytes[index]
      if (next === undefined || (next & 0xc0) !== 0x80) {
        code = -1
        break
      }
      code = (code << 6) | (next & 0x3f)
      index++
    }
    const smallest = extra === 3 ? 0x10000 : extra === 2 ? 0x800 : 0x80
    if (code < smallest || code > 0x10ffff || (code >= 0xd800 && code <= 0xdfff)) {
      text += '\ufffd'
      index = start
    } else {
      text += String.fromCodePoint(code)
    }
  }
  return text
}

export function validateId(id: unknown, what: string): asserts id is string {
  if (typeof id !== 'string' || id.length === 0) {
    throw new TypeError(`A non-empty ${what} ID or name is required`)
  }
}

function validateNumber(
  value: number | undefined,
  name: string,
  minimum: number,
  maximum: number
): void {
  if (value === undefined) return
  if (!Number.isFinite(value) || value < minimum || value > maximum) {
    throw new RangeError(`${name} must be from ${minimum} through ${maximum}`)
  }
}

function validateInteger(
  value: number | undefined,
  name: string,
  minimum: number,
  maximum: number
): void {
  validateNumber(value, name, minimum, maximum)
  if (value !== undefined && !Number.isInteger(value)) {
    throw new RangeError(`${name} must be an integer`)
  }
}

function validatePassphrase(value: string | undefined, name: string): void {
  if (value === undefined) return
  if (typeof value !== 'string' || !/^[\x20-\x7e]{8,63}$/.test(value)) {
    throw new RangeError(`${name} must be 8-63 printable ASCII characters`)
  }
}

export function validateAwareSessionOptions(
  role: WifiAwareRole,
  options: {
    serviceName: string
    matchFilter?: string[]
    ttlSeconds?: number
    instantCommunicationBandGhz?: number
    passphrase?: string
    port?: number
    minDistanceMeters?: number
    maxDistanceMeters?: number
  }
): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError(`Wi-Fi Aware ${role} options must be an object`)
  }
  const { serviceName } = options
  if (typeof serviceName !== 'string' || !/^[A-Za-z0-9._-]+$/.test(serviceName)) {
    throw new TypeError(
      'serviceName must consist of letters, digits, ".", "_" and "-"'
    )
  }
  if (utf8ByteLength(serviceName) > 255) {
    throw new RangeError('serviceName must not exceed 255 bytes')
  }
  if (
    options.matchFilter !== undefined &&
    (!Array.isArray(options.matchFilter) ||
      options.matchFilter.some((entry) => typeof entry !== 'string'))
  ) {
    throw new TypeError('matchFilter must be an array of strings')
  }
  validateInteger(options.ttlSeconds, 'ttlSeconds', 0, 86400)
  if (
    options.instantCommunicationBandGhz !== undefined &&
    options.instantCommunicationBandGhz !== 2.4 &&
    options.instantCommunicationBandGhz !== 5
  ) {
    throw new RangeError('instantCommunicationBandGhz must be 2.4 or 5')
  }
  validatePassphrase(options.passphrase, 'passphrase')
  validateInteger(options.port, 'port', 1, 65535)
  validateNumber(options.minDistanceMeters, 'minDistanceMeters', 0, 1000)
  validateNumber(options.maxDistanceMeters, 'maxDistanceMeters', 0, 1000)
  if (
    options.minDistanceMeters !== undefined &&
    options.maxDistanceMeters !== undefined &&
    options.minDistanceMeters >= options.maxDistanceMeters
  ) {
    throw new RangeError('minDistanceMeters must be below maxDistanceMeters')
  }
}

export function validateAwareConnectOptions(
  options: WifiAwareConnectOptions
): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError('Connect options must be an object')
  }
  validatePassphrase(options.passphrase, 'passphrase')
  validateInteger(options.port, 'port', 1, 65535)
  validateTimeout(options.timeout)
}

export function validateAwareRanging(
  peerIds: string[],
  timeout: number | undefined
): void {
  if (!Array.isArray(peerIds) || peerIds.length === 0) {
    throw new TypeError('peerIds must be a non-empty array')
  }
  peerIds.forEach((peerId) => validateId(peerId, 'peer'))
  validateInteger(timeout, 'timeout', 1000, 30000)
}

export function validateAwarePairOptions(options: {
  alias: string
  password?: string
}): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError('Pairing options must be an object')
  }
  validateId(options.alias, 'alias')
  if (options.password !== undefined && typeof options.password !== 'string') {
    throw new TypeError('password must be a string when provided')
  }
}

const MAC_PATTERN = /^(?:[0-9a-f]{2}:){5}[0-9a-f]{2}$/i

export function validateMacAddress(value: string, name: string): void {
  if (typeof value !== 'string' || !MAC_PATTERN.test(value)) {
    throw new TypeError(`${name} must use XX:XX:XX:XX:XX:XX notation`)
  }
}

export function validateDirectConnectOptions(
  options: WifiDirectConnectOptions
): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError('Wi-Fi Direct connect options must be an object')
  }
  validateMacAddress(options.deviceAddress, 'deviceAddress')
  validateInteger(options.groupOwnerIntent, 'groupOwnerIntent', 0, 15)
  if (options.pin !== undefined && !/^(?:\d{4}|\d{8})$/.test(options.pin)) {
    throw new TypeError('pin must be 4 or 8 digits')
  }
  if (
    (options.setupMethod === 'pinKeypad' || options.setupMethod === 'pinLabel') &&
    options.pin === undefined
  ) {
    throw new TypeError(`${options.setupMethod} setup needs the peer's pin`)
  }
}

/** Android's rule for WifiP2pConfig.Builder.setNetworkName(). */
const GROUP_NAME_PATTERN = /^DIRECT-[A-Za-z0-9]{2}/

export function validateDirectGroupOptions(
  options: WifiDirectGroupOptions,
  required: boolean
): void {
  if (!options || typeof options !== 'object') {
    throw new TypeError('Wi-Fi Direct group options must be an object')
  }
  const { networkName, passphrase } = options
  if ((networkName === undefined) !== (passphrase === undefined)) {
    throw new TypeError('networkName and passphrase belong together')
  }
  if (networkName === undefined) {
    if (required) throw new TypeError('networkName and passphrase are required')
    if (
      options.bandGhz !== undefined ||
      options.frequencyMhz !== undefined ||
      options.persistent !== undefined
    ) {
      throw new TypeError(
        'bandGhz, frequencyMhz and persistent need a networkName and passphrase'
      )
    }
    return
  }
  validateSSID(networkName)
  if (!GROUP_NAME_PATTERN.test(networkName)) {
    throw new TypeError(
      'networkName must start with "DIRECT-" and two letters or digits'
    )
  }
  validatePassphrase(passphrase, 'passphrase')
  if (options.bandGhz !== undefined && options.frequencyMhz !== undefined) {
    throw new TypeError('Set bandGhz or frequencyMhz, not both')
  }
  if (options.bandGhz !== undefined && ![2.4, 5, 6].includes(options.bandGhz)) {
    throw new RangeError('bandGhz must be 2.4, 5 or 6')
  }
  validateInteger(options.frequencyMhz, 'frequencyMhz', 2400, 7125)
}

export function validateAccessoryItems(items: WifiAccessoryPickerItem[]): void {
  if (!Array.isArray(items) || items.length === 0) {
    throw new TypeError('At least one picker item is required')
  }
  for (const item of items) {
    if (!item || typeof item.name !== 'string' || item.name.trim() === '') {
      throw new TypeError('Every picker item needs a name')
    }
    if ((item.ssid === undefined) === (item.ssidPrefix === undefined)) {
      throw new TypeError(`"${item.name}" needs either ssid or ssidPrefix`)
    }
    validateSSID((item.ssid ?? item.ssidPrefix) as string)
  }
}
