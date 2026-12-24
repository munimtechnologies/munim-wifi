/** The Wi-Fi Aware, Wi-Fi Direct and accessory wrappers against fake native modules. */
const native = {
  MunimWifiAware: {
    startSession: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success', id: 's1' })),
    startAvailabilityObserver: jest.fn<boolean, unknown[]>(() => false),
    stopAvailabilityObserver: jest.fn(),
    sendData: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success' })),
    respondToPairing: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success' })),
    rangeToPeers: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'completed', results: [] })),
  },
  MunimWifiDirect: {
    startListening: jest.fn<object, unknown[]>(() => ({ status: 'success' })),
    stopListening: jest.fn(),
    discoverServices: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success' })),
    advertiseService: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success' })),
  },
  MunimWifiAccessory: {
    isSupported: jest.fn(() => true),
    startListening: jest.fn<void, unknown[]>(),
    stopListening: jest.fn(),
    joinHotspot: jest.fn<Promise<object>, unknown[]>(async () => ({ status: 'success' })),
  },
}
const createHybridObject = jest.fn((name: keyof typeof native) => native[name])
const platform = { OS: 'android' }

jest.mock('react-native', () => ({ Platform: platform }), { virtual: true })
jest.mock('react-native-nitro-modules', () => ({
  NitroModules: { createHybridObject },
}))

import * as accessory from '../accessory'
import * as aware from '../aware'
import * as direct from '../direct'
import { wifiBytesToString } from '../p2p-validation'

beforeEach(() => {
  jest.clearAllMocks()
  platform.OS = 'android'
})

describe('Wi-Fi Aware', () => {
  it('maps publish options to the native session', async () => {
    const onEvent = jest.fn()
    const outcome = await aware.publishWifiAwareService(
      { serviceName: '_chat._tcp', solicitedOnly: true, serviceInfo: 'hi' },
      onEvent
    )
    expect(outcome).toEqual({ status: 'success', id: 's1' })
    const [options, handler] = native.MunimWifiAware.startSession.mock.calls[0] as [
      Record<string, unknown>,
      unknown,
    ]
    expect(options).toMatchObject({ role: 'publish', serviceName: '_chat._tcp', active: true })
    expect(options).not.toHaveProperty('solicitedOnly')
    expect(wifiBytesToString(options.serviceInfo as ArrayBuffer)).toBe('hi')
    expect(handler).toBe(onEvent)
  })

  it('rejects bad input instead of throwing', async () => {
    await expect(aware.subscribeToWifiAwareService({ serviceName: '' }, jest.fn())).rejects.toThrow(TypeError)
    await expect(
      aware.subscribeToWifiAwareService({ serviceName: '_chat._tcp' }, undefined as never)
    ).rejects.toThrow(TypeError)
    await expect(aware.sendWifiAwareData('', 'x')).rejects.toThrow(TypeError)
    expect(native.MunimWifiAware.startSession).not.toHaveBeenCalled()
  })

  it('returns null without an availability event', () => {
    expect(aware.addWifiAwareAvailabilityListener(jest.fn())).toBeNull()
  })

  it('rejects a pairing request when no options are given', async () => {
    const event = { sessionId: 's1', peerId: 'peer-1', requestId: 7 }
    await aware.respondToWifiAwarePairing(event)
    expect(native.MunimWifiAware.respondToPairing).toHaveBeenLastCalledWith('s1', 'peer-1', 7, false, { alias: '' })
    await aware.respondToWifiAwarePairing(event, { alias: 'Cam' })
    expect(native.MunimWifiAware.respondToPairing).toHaveBeenLastCalledWith('s1', 'peer-1', 7, true, { alias: 'Cam' })
  })

  it('defaults the ranging timeout', async () => {
    await aware.rangeToWifiAwarePeers('s1', ['peer-1'])
    expect(native.MunimWifiAware.rangeToPeers).toHaveBeenCalledWith('s1', ['peer-1'], 10000)
  })
})

describe('Wi-Fi Direct', () => {
  it('is unsupported on iOS without touching the native module', async () => {
    platform.OS = 'ios'
    await expect(direct.discoverWifiDirectPeers()).resolves.toMatchObject({ status: 'unsupported' })
    await expect(direct.getWifiDirectPeers()).resolves.toEqual([])
    await expect(direct.getWifiDirectGroup()).resolves.toBeNull()
    await expect(direct.getWifiDirectConnection()).resolves.toMatchObject({ groupFormed: false })
    expect(direct.addWifiDirectListener(jest.fn())).toBeNull()
    expect(createHybridObject).not.toHaveBeenCalledWith('MunimWifiDirect')
  })

  it('shares one native listener between subscribers', () => {
    const first = jest.fn()
    const second = jest.fn()
    const stopFirst = direct.addWifiDirectListener(first)
    const stopSecond = direct.addWifiDirectListener(second)
    expect(native.MunimWifiDirect.startListening).toHaveBeenCalledTimes(1)
    const emit = native.MunimWifiDirect.startListening.mock.calls[0]![0] as (event: object) => void
    emit({ type: 'stateChanged', enabled: true })
    expect(first).toHaveBeenCalledWith({ type: 'stateChanged', enabled: true })
    stopFirst?.()
    emit({ type: 'stateChanged', enabled: false })
    expect(first).toHaveBeenCalledTimes(1)
    expect(second).toHaveBeenCalledTimes(2)
    expect(native.MunimWifiDirect.stopListening).not.toHaveBeenCalled()
    stopSecond?.()
    stopSecond?.()
    expect(native.MunimWifiDirect.stopListening).toHaveBeenCalledTimes(1)
  })

  it('returns null when the device lacks Wi-Fi Direct', () => {
    native.MunimWifiDirect.startListening.mockReturnValueOnce({ status: 'unsupported' })
    expect(direct.addWifiDirectListener(jest.fn())).toBeNull()
  })

  it('normalizes service types and TXT records', async () => {
    await direct.discoverWifiDirectServices()
    expect(native.MunimWifiDirect.discoverServices).toHaveBeenLastCalledWith('')
    await direct.discoverWifiDirectServices('_http._tcp.')
    expect(native.MunimWifiDirect.discoverServices).toHaveBeenLastCalledWith('_http._tcp')
    await direct.advertiseWifiDirectService('Demo', '_http._tcp', { path: '/' })
    expect(native.MunimWifiDirect.advertiseService).toHaveBeenCalledWith('Demo', '_http._tcp', [
      { key: 'path', value: '/' },
    ])
    await expect(direct.discoverWifiDirectServices('http')).rejects.toThrow(TypeError)
  })
})

describe('Wi-Fi accessories', () => {
  it('is unsupported on Android', async () => {
    await expect(accessory.showWifiAccessoryPicker([{ name: 'Cam', ssid: 'Cam' }])).resolves.toMatchObject({
      status: 'unsupported',
    })
    expect(accessory.isWifiAccessorySetupSupported()).toBe(false)
    expect(accessory.addWifiAccessoryListener(jest.fn())).toBeNull()
    await expect(accessory.getWifiAccessories()).resolves.toEqual([])
  })

  it('joins open and protected accessories on iOS', async () => {
    platform.OS = 'ios'
    await accessory.joinWifiAccessory('Cam')
    expect(native.MunimWifiAccessory.joinHotspot).toHaveBeenLastCalledWith('Cam', '')
    await accessory.joinWifiAccessory('Cam', 'correct horse')
    expect(native.MunimWifiAccessory.joinHotspot).toHaveBeenLastCalledWith('Cam', 'correct horse')
    await expect(accessory.joinWifiAccessory('Cam', 'short')).rejects.toThrow(RangeError)
  })
})
