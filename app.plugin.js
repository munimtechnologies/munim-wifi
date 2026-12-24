const {
  withAndroidManifest,
  withEntitlementsPlist,
  withInfoPlist,
} = require('@expo/config-plugins')

const DEFAULT_LOCATION_MESSAGE =
  'Allow this app to access Wi-Fi network information and scan nearby networks.'

const DEFAULT_LOCAL_NETWORK_MESSAGE =
  'Allow this app to find and connect to devices on your local network.'

// Browsed by requestLocalNetworkPermission() to trigger the iOS prompt.
const PERMISSION_PROBE_SERVICE = '_munimwifi._tcp'

const TOOLS_NAMESPACE = 'http://schemas.android.com/tools'

/**
 * Adds (or updates) a <uses-permission> element on the app manifest.
 * `attributes` are merged onto the element's `$` map.
 */
function upsertPermission(manifest, name, attributes = {}) {
  const permissions = (manifest.manifest['uses-permission'] =
    manifest.manifest['uses-permission'] || [])
  let entry = permissions.find((item) => item.$ && item.$['android:name'] === name)
  if (!entry) {
    entry = { $: { 'android:name': name } }
    permissions.push(entry)
  }
  Object.assign(entry.$, attributes)
  return entry
}

const SERVICE_NAME = /^_(?!-)(?=[A-Za-z0-9-]*[A-Za-z])[A-Za-z0-9-]{1,15}(?<!-)\._(?:tcp|udp)$/

/**
 * Normalizes `ios.wifiAware`: `['_name._tcp']` (both roles), or
 * `{ publish: [...], subscribe: [...] }`. Returns null when not requested.
 */
function wifiAwareServices(option) {
  if (!option) return null
  const both = Array.isArray(option) ? option : []
  const publish = new Set([...both, ...(option.publish || [])])
  const subscribe = new Set([...both, ...(option.subscribe || [])])
  if (publish.size === 0 && subscribe.size === 0) {
    throw new Error('munim-wifi: ios.wifiAware must name at least one service')
  }
  for (const name of [...publish, ...subscribe]) {
    // iOS terminates apps that declare an invalid name, so refuse it here.
    if (!SERVICE_NAME.test(name)) {
      throw new Error(
        `munim-wifi: "${name}" is not a Wi-Fi Aware service name; use "_name._tcp" or "_name._udp" ` +
          'with 1-15 letters, digits or hyphens'
      )
    }
  }
  return { publish, subscribe }
}

function withMunimWifi(config, props = {}) {
  const locationMessage = props.locationPermission || DEFAULT_LOCATION_MESSAGE
  const android = props.android || {}
  // Location on Android 13+ is only needed to read the connected network's
  // SSID/BSSID (getCurrentNetwork) or to derive location from scans. Kept on by
  // default so existing apps keep that behaviour; set false to cap location at
  // API 32 (scans then only need NEARBY_WIFI_DEVICES).
  const locationOnAndroid13Plus = android.locationOnAndroid13Plus !== false
  // Set false only if the app derives physical location from Wi-Fi scans.
  const neverForLocation = android.neverForLocation !== false
  // Android 17 (API 37) ACCESS_LOCAL_NETWORK for service discovery and LAN
  // probes. Set false to strip it (for example when only showPicker discovery
  // is used).
  const localNetworkPermission = android.localNetworkPermission !== false
  const ios = props.ios || {}
  // Both are opt-in. Wi-Fi Aware adds an entitlement, so the App ID needs the
  // Wi-Fi Aware capability or signing fails.
  const aware = wifiAwareServices(ios.wifiAware)
  const accessorySetup = ios.accessorySetup === true

  config = withInfoPlist(config, (current) => {
    const plist = current.modResults
    plist.NSLocationWhenInUseUsageDescription = locationMessage
    if (props.localNetworkPermission || !plist.NSLocalNetworkUsageDescription) {
      plist.NSLocalNetworkUsageDescription =
        props.localNetworkPermission || DEFAULT_LOCAL_NETWORK_MESSAGE
    }
    // Service types for startServiceDiscovery() must be declared up front.
    const services = new Set(
      Array.isArray(plist.NSBonjourServices) ? plist.NSBonjourServices : []
    )
    for (const type of [PERMISSION_PROBE_SERVICE, ...(props.bonjourServices || [])]) {
      services.add(String(type).replace(/\.$/, ''))
    }
    plist.NSBonjourServices = Array.from(services)
    if (aware) {
      const declared = { ...plist.WiFiAwareServices }
      for (const name of aware.publish) {
        declared[name] = { ...declared[name], Publishable: {} }
      }
      for (const name of aware.subscribe) {
        declared[name] = { ...declared[name], Subscribable: {} }
      }
      plist.WiFiAwareServices = declared
    }
    if (accessorySetup) {
      plist.NSAccessorySetupKitSupports = Array.from(
        new Set([...(plist.NSAccessorySetupKitSupports || []), 'WiFi'])
      )
    }
    return current
  })

  config = withEntitlementsPlist(config, (current) => {
    current.modResults['com.apple.developer.networking.wifi-info'] = true
    current.modResults['com.apple.developer.networking.HotspotConfiguration'] = true
    if (aware) {
      const roles = new Set(current.modResults['com.apple.developer.wifi-aware'] || [])
      if (aware.publish.size > 0) roles.add('Publish')
      if (aware.subscribe.size > 0) roles.add('Subscribe')
      current.modResults['com.apple.developer.wifi-aware'] = Array.from(roles)
    }
    return current
  })

  return withAndroidManifest(config, (current) => {
    const manifest = current.modResults
    manifest.manifest.$ = manifest.manifest.$ || {}
    manifest.manifest.$['xmlns:tools'] = TOOLS_NAMESPACE

    for (const name of [
      'android.permission.ACCESS_WIFI_STATE',
      'android.permission.CHANGE_WIFI_STATE',
      'android.permission.ACCESS_NETWORK_STATE',
      'android.permission.CHANGE_NETWORK_STATE',
    ]) {
      upsertPermission(manifest, name)
    }

    for (const name of [
      'android.permission.ACCESS_FINE_LOCATION',
      'android.permission.ACCESS_COARSE_LOCATION',
    ]) {
      const entry = upsertPermission(manifest, name)
      if (locationOnAndroid13Plus) {
        // The library caps location at API 32; lift the cap for this app.
        delete entry.$['android:maxSdkVersion']
        entry.$['tools:remove'] = 'android:maxSdkVersion'
      } else {
        entry.$['android:maxSdkVersion'] = '32'
        delete entry.$['tools:remove']
      }
    }

    const nearby = upsertPermission(manifest, 'android.permission.NEARBY_WIFI_DEVICES')
    if (neverForLocation) {
      nearby.$['android:usesPermissionFlags'] = 'neverForLocation'
      delete nearby.$['tools:remove']
    } else {
      delete nearby.$['android:usesPermissionFlags']
      nearby.$['tools:remove'] = 'android:usesPermissionFlags'
    }
    nearby.$['tools:targetApi'] = 's'

    const localNetwork = upsertPermission(manifest, 'android.permission.ACCESS_LOCAL_NETWORK')
    if (localNetworkPermission) {
      delete localNetwork.$['tools:node']
    } else {
      // The library manifest declares it; remove it from the merged manifest.
      localNetwork.$['tools:node'] = 'remove'
    }

    return current
  })
}

module.exports = withMunimWifi
module.exports.default = withMunimWifi
