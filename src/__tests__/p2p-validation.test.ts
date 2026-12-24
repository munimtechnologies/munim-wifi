import {
  toBytes,
  validateAccessoryItems,
  validateAwareConnectOptions,
  validateAwarePairOptions,
  validateAwareRanging,
  validateAwareSessionOptions,
  validateDirectConnectOptions,
  validateDirectGroupOptions,
  validateId,
  wifiBytesToString,
} from '../p2p-validation'

/** Node's encoder as the reference; the library's TypeScript setup has no Node types. */
declare const Buffer: { from(value: string | ArrayBuffer, encoding?: 'utf8'): Uint8Array }

const bytes = (...values: number[]) => new Uint8Array(values).buffer

describe('toBytes', () => {
  it('encodes text as UTF-8 like TextEncoder', () => {
    for (const text of ['hello', 'café', 'ワイファイ', '📶 ok', '']) {
      expect(Buffer.from(toBytes(text))).toEqual(Buffer.from(text, 'utf8'))
    }
  })

  it('replaces lone surrogates', () => {
    expect(Buffer.from(toBytes('a\ud800b'))).toEqual(Buffer.from('a\ufffdb', 'utf8'))
  })

  it('passes ArrayBuffers through and copies only the viewed bytes', () => {
    const buffer = bytes(1, 2, 3, 4)
    expect(toBytes(buffer)).toBe(buffer)
    expect([...new Uint8Array(toBytes(new Uint8Array(buffer, 1, 2)))]).toEqual([2, 3])
  })

  it('rejects anything else', () => {
    expect(() => toBytes(12 as unknown as string)).toThrow(TypeError)
  })
})

describe('wifiBytesToString', () => {
  it('round-trips text', () => {
    for (const text of ['hello', 'café', 'ワイファイ', '📶 ok', '']) {
      expect(wifiBytesToString(toBytes(text))).toBe(text)
    }
  })

  it('replaces invalid sequences instead of throwing', () => {
    expect(wifiBytesToString(bytes(0x61, 0xff, 0x62))).toBe('a\ufffdb')
    // Truncated, overlong and surrogate encodings.
    expect(wifiBytesToString(bytes(0xe3, 0x83))).toContain('\ufffd')
    expect(wifiBytesToString(bytes(0xc0, 0x80))).toBe('\ufffd\ufffd')
    expect(wifiBytesToString(bytes(0xe0, 0x80, 0x80))).toContain('\ufffd')
    expect(wifiBytesToString(bytes(0xed, 0xa0, 0x80))).toContain('\ufffd')
  })
})

describe('validateAwareSessionOptions', () => {
  const check = (options: object) => () =>
    validateAwareSessionOptions('publish', { serviceName: '_chat._tcp', ...options })

  it('accepts typical sessions', () => {
    expect(check({})).not.toThrow()
    expect(
      check({ passphrase: 'correct horse', port: 8080, ttlSeconds: 60, instantCommunicationBandGhz: 5 })
    ).not.toThrow()
    expect(check({ minDistanceMeters: 1, maxDistanceMeters: 5 })).not.toThrow()
  })

  it('rejects bad service names', () => {
    expect(check({ serviceName: '' })).toThrow(TypeError)
    expect(check({ serviceName: 'has space' })).toThrow(TypeError)
    expect(check({ serviceName: 'a'.repeat(256) })).toThrow(RangeError)
  })

  it('rejects bad values', () => {
    expect(check({ passphrase: 'short' })).toThrow(RangeError)
    expect(check({ port: 0 })).toThrow(RangeError)
    expect(check({ port: 1.5 })).toThrow(RangeError)
    expect(check({ ttlSeconds: -1 })).toThrow(RangeError)
    expect(check({ instantCommunicationBandGhz: 6 })).toThrow(RangeError)
    expect(check({ matchFilter: [1] })).toThrow(TypeError)
    expect(check({ minDistanceMeters: 5, maxDistanceMeters: 5 })).toThrow(RangeError)
  })
})

describe('Wi-Fi Aware calls', () => {
  it('validates connect options', () => {
    expect(() => validateAwareConnectOptions({})).not.toThrow()
    expect(() => validateAwareConnectOptions({ timeout: 100 })).toThrow(RangeError)
    expect(() => validateAwareConnectOptions({ passphrase: 'x' })).toThrow(RangeError)
  })

  it('validates ranging', () => {
    expect(() => validateAwareRanging(['peer-1'], undefined)).not.toThrow()
    expect(() => validateAwareRanging([], undefined)).toThrow(TypeError)
    expect(() => validateAwareRanging(['peer-1'], 10)).toThrow(RangeError)
  })

  it('needs an alias to pair', () => {
    expect(() => validateAwarePairOptions({ alias: 'Camera' })).not.toThrow()
    expect(() => validateAwarePairOptions({ alias: '' })).toThrow(TypeError)
  })

  it('validates identifiers', () => {
    expect(() => validateId('', 'session')).toThrow('session')
  })
})

describe('Wi-Fi Direct', () => {
  it('validates connect options', () => {
    const deviceAddress = '02:11:22:33:44:55'
    expect(() => validateDirectConnectOptions({ deviceAddress })).not.toThrow()
    expect(() => validateDirectConnectOptions({ deviceAddress: 'phone' })).toThrow(TypeError)
    expect(() => validateDirectConnectOptions({ deviceAddress, groupOwnerIntent: 16 })).toThrow(RangeError)
    expect(() => validateDirectConnectOptions({ deviceAddress, setupMethod: 'pinKeypad' })).toThrow(TypeError)
    expect(() =>
      validateDirectConnectOptions({ deviceAddress, setupMethod: 'pinKeypad', pin: '12345678' })
    ).not.toThrow()
  })

  it('lets the system configure a group', () => {
    expect(() => validateDirectGroupOptions({}, false)).not.toThrow()
    expect(() => validateDirectGroupOptions({}, true)).toThrow(TypeError)
    expect(() => validateDirectGroupOptions({ bandGhz: 5 }, false)).toThrow(TypeError)
  })

  it('validates chosen credentials', () => {
    const named = { networkName: 'DIRECT-ab-demo', passphrase: 'correct horse' }
    expect(() => validateDirectGroupOptions(named, true)).not.toThrow()
    expect(() => validateDirectGroupOptions({ networkName: named.networkName }, true)).toThrow(TypeError)
    expect(() => validateDirectGroupOptions({ ...named, networkName: 'demo' }, true)).toThrow(TypeError)
    expect(() => validateDirectGroupOptions({ ...named, bandGhz: 60 }, true)).toThrow(RangeError)
    expect(() => validateDirectGroupOptions({ ...named, bandGhz: 5, frequencyMhz: 5180 }, true)).toThrow(TypeError)
  })
})

describe('validateAccessoryItems', () => {
  it('needs a name and exactly one SSID rule', () => {
    expect(() => validateAccessoryItems([{ name: 'Cam', ssidPrefix: 'CAM-' }])).not.toThrow()
    expect(() => validateAccessoryItems([])).toThrow(TypeError)
    expect(() => validateAccessoryItems([{ name: 'Cam' }])).toThrow(TypeError)
    expect(() => validateAccessoryItems([{ name: 'Cam', ssid: 'a', ssidPrefix: 'b' }])).toThrow(TypeError)
    expect(() => validateAccessoryItems([{ name: '', ssid: 'a' }])).toThrow(TypeError)
  })
})
