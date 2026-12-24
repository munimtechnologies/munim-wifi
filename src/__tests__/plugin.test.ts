/** The config plugin with its mods applied to plain objects. */
const state: { plist: Record<string, unknown>; entitlements: Record<string, unknown> } = {
  plist: {},
  entitlements: {},
}
type Mod = (current: { modResults: unknown }) => { modResults: unknown }

jest.mock('@expo/config-plugins', () => ({
  withInfoPlist: (config: unknown, mod: Mod) => {
    mod({ modResults: state.plist })
    return config
  },
  withEntitlementsPlist: (config: unknown, mod: Mod) => {
    mod({ modResults: state.entitlements })
    return config
  },
  withAndroidManifest: (config: unknown, mod: Mod) => {
    mod({ modResults: { manifest: {} } })
    return config
  },
}))

// eslint-disable-next-line @typescript-eslint/no-require-imports
const plugin = require('../../app.plugin.js') as (config: object, props?: object) => object

const AWARE = 'com.apple.developer.wifi-aware'

beforeEach(() => {
  state.plist = {}
  state.entitlements = {}
})

it('adds neither Wi-Fi Aware nor AccessorySetupKit by default', () => {
  plugin({})
  expect(state.entitlements).not.toHaveProperty([AWARE])
  expect(state.plist).not.toHaveProperty('WiFiAwareServices')
  expect(state.plist).not.toHaveProperty('NSAccessorySetupKitSupports')
})

it('declares services for both roles from a list', () => {
  plugin({}, { ios: { wifiAware: ['_chat._tcp'] } })
  expect(state.entitlements[AWARE]).toEqual(['Publish', 'Subscribe'])
  expect(state.plist.WiFiAwareServices).toEqual({ '_chat._tcp': { Publishable: {}, Subscribable: {} } })
})

it('declares each role on its own and keeps existing entries', () => {
  state.plist.WiFiAwareServices = { '_old._udp': { Subscribable: {} } }
  plugin({}, { ios: { wifiAware: { subscribe: ['_chat._tcp'] } } })
  expect(state.entitlements[AWARE]).toEqual(['Subscribe'])
  expect(state.plist.WiFiAwareServices).toEqual({
    '_old._udp': { Subscribable: {} },
    '_chat._tcp': { Subscribable: {} },
  })
})

it.each(['chat', '_chat', '_has space._tcp', '_-chat._tcp', '_chat-._tcp', '_123._tcp', '_waytoolongservice._tcp'])(
  'refuses %s, which iOS would crash on',
  (name) => {
    expect(() => plugin({}, { ios: { wifiAware: [name] } })).toThrow('Wi-Fi Aware service name')
  }
)

it('refuses an empty Wi-Fi Aware option', () => {
  expect(() => plugin({}, { ios: { wifiAware: {} } })).toThrow('at least one service')
})

it('declares Wi-Fi accessories once', () => {
  state.plist.NSAccessorySetupKitSupports = ['Bluetooth', 'WiFi']
  plugin({}, { ios: { accessorySetup: true } })
  expect(state.plist.NSAccessorySetupKitSupports).toEqual(['Bluetooth', 'WiFi'])
})
