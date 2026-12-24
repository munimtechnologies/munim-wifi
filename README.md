<!-- Banner Image -->

<p align="center">
  <a href="https://github.com/munimtechnologies/munim-wifi">
    <img alt="Munim Technologies Wi-Fi" height="128" src="./.github/resources/banner.png?v=3">
    <h1 align="center">munim-wifi</h1>
  </a>
</p>

<p align="center">
  <a aria-label="Package version" href="https://www.npmjs.com/package/munim-wifi" target="_blank">
    <img alt="Package version" src="https://img.shields.io/npm/v/munim-wifi.svg?style=flat-square&label=Version&labelColor=000000&color=0066CC" />
  </a>
  <a aria-label="Package is free to use" href="https://github.com/munimtechnologies/munim-wifi/blob/master/LICENSE" target="_blank">
    <img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache%202.0-success.svg?style=flat-square&color=33CC12" />
  </a>
  <a aria-label="Monthly downloads" href="https://www.npmtrends.com/munim-wifi" target="_blank">
    <img alt="Monthly downloads" src="https://img.shields.io/npm/dm/munim-wifi.svg?style=flat-square&labelColor=gray&color=33CC12&label=Downloads" />
  </a>
  <a aria-label="Total downloads" href="https://www.npmjs.com/package/munim-wifi" target="_blank">
    <img alt="Total downloads" src="https://img.shields.io/npm/dt/munim-wifi.svg?style=flat-square&labelColor=gray&color=0066CC&label=Total%20Downloads" />
  </a>
</p>

<p align="center">
  <img alt="React Native" src="https://img.shields.io/badge/React%20Native-0.76%2B-61DAFB?style=flat-square&logo=react&logoColor=white" />
  <img alt="Expo" src="https://img.shields.io/badge/Expo-development%20build-000020?style=flat-square&logo=expo&logoColor=white" />
  <img alt="iOS" src="https://img.shields.io/badge/iOS-13%2B-000000?style=flat-square&logo=apple&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API%2023%2B-3DDC84?style=flat-square&logo=android&logoColor=white" />
  <img alt="Nitro Modules" src="https://img.shields.io/badge/Nitro%20Modules-0.36%2B-7C3AED?style=flat-square" />
</p>

<p align="center">
  <a aria-label="Works with Expo" href="https://docs.expo.dev/"><b>Works with Expo</b></a>
  &ensp;•&ensp;
  <a aria-label="Documentation" href="https://github.com/munimtechnologies/munim-wifi#readme">Read the Documentation</a>
  &ensp;•&ensp;
  <a aria-label="Report issues" href="https://github.com/munimtechnologies/munim-wifi/issues">Report Issues</a>
</p>

<h6 align="center">Follow Munim Technologies</h6>
<p align="center">
  <a aria-label="Munim Technologies on GitHub" href="https://github.com/munimtechnologies" target="_blank">
    <img alt="Munim Technologies on GitHub" src="https://img.shields.io/badge/GitHub-222222?style=for-the-badge&logo=github&logoColor=white" />
  </a>&nbsp;
  <a aria-label="Munim Technologies on LinkedIn" href="https://linkedin.com/in/sheehanmunim" target="_blank">
    <img alt="Munim Technologies on LinkedIn" src="https://img.shields.io/badge/LinkedIn-0077B5?style=for-the-badge&logo=linkedin&logoColor=white" />
  </a>&nbsp;
  <a aria-label="Munim Technologies website" href="https://munimtech.com" target="_blank">
    <img alt="Munim Technologies website" src="https://img.shields.io/badge/Website-0066CC?style=for-the-badge&logo=globe&logoColor=white" />
  </a>
</p>

## Introduction

**munim-wifi** is a comprehensive React Native Wi-Fi library for nearby-network discovery, current-network information, connection flows, and Wi-Fi fingerprinting. It exposes SSIDs, BSSIDs, signal strength, frequencies, channels, security information, local IP data, and platform-native connect/disconnect behavior where the operating system permits it.

**Fully compatible with Expo!** It includes an Expo config plugin and a managed Expo example app. Because the package contains native code, Expo projects must use a development build rather than Expo Go.

**Built with React Native's Nitro Modules architecture** using Swift on iOS, Kotlin on Android, generated native bindings, and callback-based continuous results without a legacy React Native event bridge.

**Note:** Wi-Fi is heavily platform-gated. Android exposes nearby scans but throttles their frequency. Ordinary iOS apps cannot perform general Wi-Fi scans, so iOS returns the current network when Apple allows access. Unsupported data is returned as `null` instead of being fabricated.

## Table of contents

- [📚 Documentation](#-documentation)
- [🚀 Features](#-features)
- [Platform Support Matrix](#platform-support-matrix)
- [📦 Installation](#-installation)
- [Permissions and OS Behavior](#permissions-and-os-behavior)
- [⚡ Quick Start](#-quick-start)
- [🔧 API Reference](#-api-reference)
- [Wi-Fi Aware](#wi-fi-aware)
- [Wi-Fi Direct](#wi-fi-direct)
- [Wi-Fi accessories](#wi-fi-accessories-accessorysetupkit)
- [📖 Usage Examples](#-usage-examples)
- [🔍 Troubleshooting](#-troubleshooting)
- [👏 Contributing](#-contributing)
- [📄 License](#-license)

## 📚 Documentation

<p>Learn about building Wi-Fi-aware apps <a aria-label="Documentation" href="https://github.com/munimtechnologies/munim-wifi#readme">in our documentation!</a></p>

- [Getting Started](#-installation)
- [Platform Support](#platform-support-matrix)
- [API Reference](#-api-reference)
- [Usage Examples](#-usage-examples)
- [Troubleshooting](#-troubleshooting)

## 🚀 Features

### Wi-Fi Discovery

- 📡 **Nearby Network Scanning:** Retrieve Android scan results without blocking a native thread.
- 📶 **Signal Information:** Read RSSI, frequency, and calculated 2.4/5/6/60 GHz channel information on Android.
- 📐 **Channel and Generation:** Band, channel width (20–320 MHz), center frequencies and Wi-Fi generation (Wi-Fi 4–7) per scan result on Android.
- 7️⃣ **Wi-Fi 7 Multi-Link:** Access point MLD address and per-link band/channel/BSSID in scans, plus the associated links' RSSI and speeds for the joined network (Android 13+).
- 📏 **Wi-Fi RTT Ranging:** Measure the distance to 802.11mc access points (and one-sided RTT on Android 12+) with `rangeToAccessPoints()`.
- ⏱️ **Throttle-aware Scans:** `scanNetworks({ maxAge })` reuses fresh cached results, and `getScanThrottleStatus()` says when the next scan will be accepted.
- 🔐 **Security Details:** Read capabilities and an easy-to-use secure/open flag.
- 🔄 **Continuous Results:** Subscribe to result batches or individual networks through Nitro callbacks.
- 🧭 **Wi-Fi Fingerprinting:** Capture visible networks with a millisecond timestamp.

### Network Management

- 🔌 **Native Connection Flows:** Android `WifiNetworkSpecifier` and iOS `NEHotspotConfiguration`.
- 📱 **Current Network Information:** Read SSID, BSSID, IP address, gateway, DNS and subnet data, plus RSSI, link speeds, frequency/channel and Wi-Fi generation on Android.
- 🌐 **Local Routing:** Android 10+ binds the app process to the approved requested network until `disconnect()`, then restores the previous binding.
- 🏢 **Enterprise and Passpoint:** WPA2/WPA3-Enterprise (PEAP, TTLS, TLS, …) and Hotspot 2.0 on both platforms.
- 🔎 **SSID-prefix joins:** Join the first network whose SSID starts with a prefix (iOS 13+, Android 10+).
- 🛰️ **Service Discovery:** Browse Bonjour/mDNS services (`NsdManager` / `NWBrowser`) with resolved host, port and TXT records.
- 🌍 **Internet Reachability:** OS-validated reachability plus an optional HTTP probe.
- ✅ **Explicit Failures:** Invalid options, missing permissions, disabled Wi-Fi, timeouts, and unsupported WEP flows reject clearly.

### Device to Device

- 🤝 **Wi-Fi Aware (NAN):** Publish and find services, pair, message, measure distance and open byte connections without an access point: Android 8+ and iOS 26+.
- 🔀 **Wi-Fi Direct:** Discover devices and services, connect, and create or join groups on Android.
- 📷 **Wi-Fi accessories:** Set up and join gadgets that run their own network through AccessorySetupKit on iOS 18+.

### Additional Features

- 📱 **Cross-platform:** One TypeScript API with honest platform-specific results.
- 🎯 **TypeScript Support:** Full result, option, callback, and HybridObject types.
- ⚡ **High Performance:** Nitro Modules with generated Swift/Kotlin/C++ bindings.
- 🚀 **Expo Compatible:** Managed config plugin and Expo SDK 58 example project.
- 🧵 **Off the UI thread:** Android receivers, network callbacks, NSD and RTT run on a worker thread; the network observer coalesces callback bursts and drops duplicate updates.
- 🔐 **Permission Handling:** Android runtime permission requests and real iOS location authorization.
- 🧪 **Release Verification:** Package, example, iOS, and Android release-candidate checks.

## Platform Support Matrix

| Capability | iOS | Android | Notes |
| --- | --- | --- | --- |
| Nearby-network scan | ⚠️ Current network only | ✅ Full | Ordinary iOS apps cannot enumerate nearby Wi-Fi networks. |
| SSID and BSSID | ✅ | ✅ | iOS requires the Wi-Fi Information entitlement plus an Apple access criterion. |
| RSSI | ❌ | ✅ | Android returns dBm. |
| Frequency and channel | ❌ | ✅ | Android covers 2.4, 5, 6, and 60 GHz channel calculations. |
| Band, channel width, center frequencies | ❌ | ✅ | `bandGhz`, `channelWidthMhz`, `centerFrequency0/1` on scan results. |
| Wi-Fi generation (`wifiStandard`) | ❌ | ✅ Android 11+ | `legacy`, `wifi4`–`wifi7`, `wigig`; scan results and the joined network. |
| Wi-Fi 7 multi-link (MLO) | ❌ | ✅ Android 13+ | `apMldMacAddress` + `mloLinks` on scan results and `CurrentNetworkInfo`. |
| Joined network RSSI / link speed | ❌ | ✅ | `rssi`, `linkSpeedMbps`, `tx/rxLinkSpeedMbps` (10+), `maxTx/maxRxLinkSpeedMbps` (11+). |
| Subnet mask / prefix | ✅ | ✅ | `subnetMask`, `subnetPrefixLength`; gateway and DNS are Android-only. |
| Wi-Fi RTT ranging | ❌ `unsupported` | ✅ Android 9+ with RTT hardware | `rangeToAccessPoints()`; one-sided RTT on Android 12+. |
| Scan throttle status / cached scans | ❌ (no scan API) | ✅ | `getScanThrottleStatus()`, `scanNetworks({ maxAge })`. |
| Wi-Fi Aware: publish, subscribe, connections | ✅ iOS 26+ (entitlement) | ✅ Android 8+; connections 10+ | `publishWifiAwareService()`, `subscribeToWifiAwareService()`, `connectWifiAwarePeer()`. |
| Wi-Fi Aware: messages | ❌ `unsupported` | ✅ Android 8+ | `sendWifiAwareMessage()`; use a connection on iOS. |
| Wi-Fi Aware: pairing | ✅ System screen | ✅ Android 14+, in-app; framework-run on API 37.2+ | `presentWifiAwarePairing()` on iOS; `requestWifiAwarePairing()` on Android. |
| Wi-Fi Aware: ranging | ❌ `unsupported` | ✅ Android 9+ with RTT hardware | `rangeToWifiAwarePeers()`, `minDistanceMeters`/`maxDistanceMeters`. |
| Wi-Fi Direct | ❌ `unsupported` | ✅ | Apple offers no API. Peers, groups, DNS-SD services, connection events. |
| Wi-Fi accessories (AccessorySetupKit) | ✅ iOS 18+ | ❌ `unsupported` | `showWifiAccessoryPicker()`, `joinWifiAccessory()`. |
| Wi-Fi feature checks | ❌ (`available: false`) | ✅ | `getWifiFeatures()`: standards, bands, WPA3, concurrency. |
| Second internet network | ❌ `unsupported` | ✅ Android 13+ on capable devices | `requestMultiInternetNetwork()`. |
| Easy Connect (DPP) | ❌ `unsupported` | ✅ Android 10+ on capable devices | `provisionWithEasyConnect()` opens the system screen. |
| Capabilities/security | ⚠️ Security state only | ✅ | iOS does not expose Android-style capability strings. |
| Current network | ✅ | ✅ | Values can be hidden by permissions or OS privacy behavior. |
| Local IPv4/IPv6 addresses | ✅ | ✅ | `getIPAddress()` (IPv4) and `getIPAddresses()` (IPv4 + IPv6). |
| Connect | ✅ | ✅ | Both platforms use system-controlled user-consent flows. |
| Disconnect | ⚠️ Removes app configuration | ✅ | Resolves `false` when there was nothing this app could release. |
| Continuous scan | ⚠️ Current network every `interval` | ✅ | Throttled batches are flagged (`info.throttled`), never passed off as fresh. |
| Wi-Fi fingerprint | ⚠️ Current network only | ✅ | No location is inferred by the library. |
| Security type | ⚠️ Coarse (open/WEP/personal/enterprise) | ✅ Full | Android classifies WPA2/WPA3/OWE/EAP/Passpoint from scan capabilities. |
| Local network request | ✅ `joinOnce` configuration | ✅ Android 10+ specifier | Structured `ConnectionOutcome` on both platforms. |
| Persistent configuration | ✅ `NEHotspotConfiguration` | ⚠️ Via network suggestion | `configureNetwork()`. |
| Network suggestions | ❌ `unsupported` outcome | ✅ Android 10+ | `NEHotspotConfiguration` is the iOS analog. |
| Suggestion connection events | ❌ | ✅ Android 10+ | Post-connection broadcast; failures on Android 11+. |
| Suggestion approval events | ❌ | ✅ Android 12+ | `addSuggestionApprovalListener()`. |
| Hidden networks | ✅ iOS 13+ | ✅ Android 10+ | `hidden: true`. |
| WPA2/WPA3-Enterprise | ✅ PEAP/TTLS/TLS/FAST | ✅ PEAP/TTLS/TLS/PWD/SIM/AKA/AKA' | `security: { type: 'enterprise', eap }`. |
| Passpoint (Hotspot 2.0) | ✅ | ✅ Android 11+ (suggestions) | `security: { type: 'passpoint', passpoint, eap }`. |
| SSID-prefix join | ✅ iOS 13+ | ⚠️ `requestLocalNetwork` only | `ssidPrefix: true`. |
| Configured SSIDs | ✅ | ✅ (app suggestions) | `getConfiguredSSIDs()`. |
| Service discovery (DNS-SD) | ✅ `NWBrowser` | ✅ `NsdManager` | iOS needs `NSBonjourServices`; Android 17 needs `ACCESS_LOCAL_NETWORK` or `showPicker`. |
| Service picker | ❌ (normal browse) | ✅ Android 17+ | `startServiceDiscovery(type, handlers, { showPicker: true })`, no permission needed. |
| Local network permission | ✅ Prompt + result | ✅ Android 17+ `ACCESS_LOCAL_NETWORK` | `requestLocalNetworkPermission()`; granted with nothing to ask below Android 17. |
| Wi-Fi on/off events | ⚠️ Wi-Fi path usable | ✅ Android 16 listener, broadcast below | `addWifiStateListener()`. |
| Internet reachability | ✅ `NWPath` | ✅ `NET_CAPABILITY_VALIDATED` | Optional HTTP probe on both. |
| Wi-Fi settings intent | ❌ | ✅ Android 10+ | `requestUserSavedNetwork()` opens the system panel. |
| Local-only hotspot | ❌ | ✅ Android 8+ | Returns generated SSID/passphrase/security. Band/channel on Android 16+, name/passphrase on API 36.1+. |
| Network diagnostics | ⚠️ Path-level | ✅ Capability + link level | `validated`/`captivePortal`, signal and bandwidth estimates are Android-only. |
| Network observer | ✅ `NWPathMonitor` | ✅ Default network callback | Continuous `NetworkDiagnostics` updates. |
| Capability report | ✅ | ✅ | `getWifiCapabilityStatus()` includes permission states. |

Platform support can vary by OS version, hardware, permission state, foreground/background state, and device-management policy.

## 📦 Installation

### React Native CLI

```bash
npm install munim-wifi react-native-nitro-modules
# or
yarn add munim-wifi react-native-nitro-modules
```

### Expo

```bash
npx expo install munim-wifi react-native-nitro-modules
```

> **Important:** This package requires a native Expo development build and does not work in Expo Go. After installing, run `npx expo run:ios`, `npx expo run:android`, or create a development build with EAS.

Add the included config plugin to `app.json`:

```json
{
  "expo": {
    "plugins": [
      [
        "munim-wifi",
        {
          "locationPermission": "Allow this app to find nearby Wi-Fi networks."
        }
      ]
    ]
  }
}
```

The plugin adds the Android Wi-Fi, location, and Nearby Wi-Fi Devices permissions; the iOS location and local-network descriptions and `NSBonjourServices`; and the iOS Access Wi-Fi Information and Hotspot Configuration entitlements.

All plugin options:

```json
[
  "munim-wifi",
  {
    "locationPermission": "Allow this app to find nearby Wi-Fi networks.",
    "localNetworkPermission": "Allow this app to find devices on your local network.",
    "bonjourServices": ["_http._tcp", "_ipp._tcp"],
    "ios": {
      "wifiAware": ["_example._tcp"],
      "accessorySetup": true
    },
    "android": {
      "locationOnAndroid13Plus": true,
      "neverForLocation": true,
      "localNetworkPermission": true
    }
  }
]
```

- `locationPermission`: iOS `NSLocationWhenInUseUsageDescription`.
- `localNetworkPermission`: iOS `NSLocalNetworkUsageDescription`.
- `bonjourServices`: service types for `startServiceDiscovery()`, added to `NSBonjourServices` next to `_munimwifi._tcp` (used by `requestLocalNetworkPermission()`).
- `ios.wifiAware` (off by default): [Wi-Fi Aware](#wi-fi-aware) services. A list declares each service for both roles; `{ "publish": [...], "subscribe": [...] }` declares them separately. Adds `WiFiAwareServices` and the `com.apple.developer.wifi-aware` entitlement, so the app's App ID needs the Wi-Fi Aware capability. Leave it out and nothing about signing changes.
- `ios.accessorySetup` (off by default): adds `"WiFi"` to `NSAccessorySetupKitSupports` for [Wi-Fi accessories](#wi-fi-accessories-accessorysetupkit).
- `android.locationOnAndroid13Plus` (default `true`): keep `ACCESS_FINE_LOCATION` on Android 13+ so `getCurrentNetwork()` can read the connected SSID/BSSID. Set `false` to cap location at API 32; scanning then needs only Nearby Wi-Fi Devices.
- `android.neverForLocation` (default `true`): declare `NEARBY_WIFI_DEVICES` with `usesPermissionFlags="neverForLocation"`. Set `false` only if your app derives physical location from Wi-Fi scans (scans then also need location on Android 13+).
- `android.localNetworkPermission` (default `true`): keep Android 17's `ACCESS_LOCAL_NETWORK`. Set `false` to strip it from the merged manifest, for example when you only use `showPicker` discovery.

> **Xcode 27 / iOS 27:** apps built with Xcode 27 crash at launch on iOS 27 unless they adopt the UIScene lifecycle ([expo/expo#46664](https://github.com/expo/expo/issues/46664)). This is an app setting, not a munim-wifi change: Expo SDK 58 and newer adopt it for you (the example app is on SDK 58). On Expo 57 use `expo` 57.0.23 or newer, run `npx expo install expo-build-properties`, and add `["expo-build-properties", { "ios": { "enableSceneSupport": true } }]` to your plugins.

> **Nitro + Xcode 27 on iOS 17 and older:** Nitro modules built with Xcode 27 crashed at launch on iOS versions below 18 (`std::exception_ptr::__from_native_exception_pointer` missing; [margelo/nitro#1652](https://github.com/margelo/nitro/issues/1652)). `react-native-nitro-modules` 0.37.2 fixes it ([margelo/nitro#1824](https://github.com/margelo/nitro/pull/1824)); use 0.37.2 or newer if you build with Xcode 27 and support iOS 15–17.

> **Android build defaults:** the library compiles against `compileSdk` 37, targets 37 and supports `minSdk` 24 when your root project does not set them, and builds with Kotlin 2.2 and AGP 9.2 (React Native 0.88). Apps that still compile against API 36 (Expo SDK 57, React Native 0.86) build too; the Android 17 features then need an Android 17 device at runtime.

Generate or rebuild native projects after changing the plugin configuration:

```bash
npx expo prebuild
npx expo run:ios
# or
npx expo run:android
```

### iOS Setup

Bare React Native apps must enable these capabilities in Xcode:

- Access Wi-Fi Information
- Hotspot Configuration

Add a location usage message to `Info.plist`:

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>This app uses location permission to access Wi-Fi information.</string>
```

For Wi-Fi Aware (iOS 26+), also enable the Wi-Fi Aware capability with Publish, Subscribe or both, and declare every service. iOS ends apps that declare a malformed name or a service without a role:

```xml
<key>WiFiAwareServices</key>
<dict>
  <key>_example._tcp</key>
  <dict>
    <key>Publishable</key>
    <dict/>
    <key>Subscribable</key>
    <dict/>
  </dict>
</dict>
```

For Wi-Fi accessories (iOS 18+), add:

```xml
<key>NSAccessorySetupKitSupports</key>
<array>
  <string>WiFi</string>
</array>
```

### Android Setup

The library manifest already declares what it needs and is merged into your app:

```xml
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.NEARBY_WIFI_DEVICES"
    android:usesPermissionFlags="neverForLocation" />
<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
```

`ACCESS_LOCAL_NETWORK` is Android 17's (API 37) local network permission. Apps that target API 37 need it for NSD/mDNS service discovery and for TCP/UDP to LAN addresses; older Android versions ignore it. See [Android 17 local network permission](#android-17-local-network-permission).

Location is capped at API 32 because Android 13+ gates scans with `NEARBY_WIFI_DEVICES` instead. If your app reads the connected network's SSID/BSSID (`getCurrentNetwork()`, `getNetworkSuggestionStatus()`'s `active` state) or uses suggestion connection events on Android 13+, lift the cap in your app manifest (add `xmlns:tools="http://schemas.android.com/tools"` to `<manifest>`):

```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"
    tools:remove="android:maxSdkVersion" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"
    tools:remove="android:maxSdkVersion" />
```

If your app derives physical location from Wi-Fi scans, also drop the `neverForLocation` assertion (scans then need location as well as Nearby Wi-Fi Devices on 13+):

```xml
<uses-permission android:name="android.permission.NEARBY_WIFI_DEVICES"
    tools:remove="android:usesPermissionFlags" />
```

The Expo config plugin does this for you (see its `android` options above).

## Permissions and OS Behavior

### iOS current-network access

Apple's `NEHotspotNetwork.fetchCurrent()` returns a network only when the app has the Access Wi-Fi Information entitlement and meets at least one qualifying condition, such as precise-location authorization, a network configured by the app, an active VPN configuration, or an active DNS settings configuration. See [Apple's `fetchCurrent` documentation](https://developer.apple.com/documentation/networkextension/nehotspotnetwork/fetchcurrent(completionhandler:)).

`disconnect()` can remove only a Wi-Fi configuration created by the app. It cannot remove or force-disconnect a network configured by the user or another app.

### Which permission each API needs

`requestWifiPermission()` asks for what scanning needs on the running OS (Nearby Wi-Fi Devices on Android 13+, precise location below; plus location on 13+ when your manifest declares it). On Android 17+ it also asks for `ACCESS_LOCAL_NETWORK`, which shares the Nearby devices dialog. Everything else is checked at call time.

| API | Android 13+ (API 33+) | Android 10–12L (API 29–32) | Android 9 and below | iOS |
| --- | --- | --- | --- | --- |
| `scanNetworks`, `startScan`, `getSSIDs`, `getWifiFingerprint`, `getRSSI`, `getBSSID`, `getChannelInfo`, `getNetworkInfo` | `NEARBY_WIFI_DEVICES` (plus `ACCESS_FINE_LOCATION` if the app did not declare `neverForLocation`) | `ACCESS_FINE_LOCATION` | `ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION` | Access Wi-Fi Information entitlement + location (current network only) |
| `getCurrentNetwork`, `CurrentNetworkInfo` in diagnostics | `ACCESS_FINE_LOCATION` (the SSID/BSSID is redacted without it) | `ACCESS_FINE_LOCATION` | location | entitlement + location, or a network this app configured |
| `getIPAddress`, `getIPAddresses`, `getNetworkDiagnostics`, observer, `isInternetReachable` | none | none | none | none |
| `rangeToAccessPoints` | same as scanning | same as scanning | unsupported (Android 9+) | unsupported |
| `getScanThrottleStatus` | none (`cachedResultsAgeMs` needs scan permission) | none | none | none |
| `connectToNetwork`, `requestLocalNetwork` | `NEARBY_WIFI_DEVICES` | none | none (legacy `WifiManager`) | Hotspot Configuration entitlement |
| `configureNetwork`, suggestions | none (`CHANGE_WIFI_STATE`) | none | unsupported | Hotspot Configuration entitlement |
| Suggestion connection events | `ACCESS_FINE_LOCATION` | `ACCESS_FINE_LOCATION` | unsupported | unsupported |
| Wi-Fi Aware sessions, Wi-Fi Direct | `NEARBY_WIFI_DEVICES` | `ACCESS_FINE_LOCATION` | `ACCESS_FINE_LOCATION` | Aware: Wi-Fi Aware entitlement + `WiFiAwareServices`; no prompt besides pairing |
| Wi-Fi accessories | unsupported | unsupported | unsupported | `NSAccessorySetupKitSupports`; joining needs the Hotspot Configuration entitlement |
| `startLocalOnlyHotspot` | `NEARBY_WIFI_DEVICES` (plus location without `neverForLocation`) | `ACCESS_FINE_LOCATION` | `ACCESS_FINE_LOCATION` | unsupported |
| `startServiceDiscovery` | none (Android 17+, target API 37+: `ACCESS_LOCAL_NETWORK`, or `showPicker: true`) | none | none | Local Network permission + `NSBonjourServices` entry |
| `isInternetReachable({ probeUrl })` to a LAN address | none (Android 17+, target API 37+: `ACCESS_LOCAL_NETWORK`) | none | none | Local Network permission |

See [Android Wi-Fi permissions](https://developer.android.com/develop/connectivity/wifi/wifi-permissions).

### Android 17 local network permission

Android 17 (API 37) protects the local network: apps that target API 37 need the runtime `ACCESS_LOCAL_NETWORK` permission (Nearby devices group) for NSD/mDNS, multicast, and TCP/UDP to LAN addresses (DNS on port 53 is exempt). Blocked UDP fails with `EPERM` and blocked TCP connections time out, which looks like a dead device unless you know about it. munim-wifi:

- declares the permission in its manifest and requests it from `requestWifiPermission()` and `requestLocalNetworkPermission()` on Android 17+;
- reports it as `getWifiCapabilityStatus().localNetworkPermission` (`'unavailable'` below Android 17, or when your app targets API 36 or lower, because nothing needs to be granted);
- turns the failures into a clear error: service discovery calls `onError` and LAN `isInternetReachable({ probeUrl })` probes reject with a message containing `local network permission denied`. Test with `isLocalNetworkPermissionError(error)`, which also matches iOS Local Network denials;
- offers `showPicker: true` for `startServiceDiscovery()`: the system picker lists services and only the ones the user selects are reported, with no permission needed.

On Android 16 you can try the restriction early with `adb shell am compat enable RESTRICT_LOCAL_NETWORK <package>`. See [Android's local network permission guide](https://developer.android.com/privacy-and-security/local-network-permission).

### Android scan throttling

Android throttles `WifiManager.startScan()` (foreground apps: 4 scans every 2 minutes). When a continuous-scan request is refused, the cached batch is still delivered but flagged: `addNetworksFoundListener((networks, info) => …)` receives `info.throttled === true` and `info.fresh === false`, and `addScanThrottledListener` fires. `scanNetworks({ allowCached: false })` rejects instead of resolving with cached results. Each `WifiNetwork.timestamp` is when the radio last saw that network, so stale entries show their age.

To spend fewer scans, pass `maxAge`: `scanNetworks({ maxAge: 30_000 })` resolves with the cached results straight away when the newest one is at most 30 s old, and only scans otherwise. `getScanThrottleStatus()` reports how many scans this app started in the current 2-minute window, when the next one will be accepted (`nextScanAllowedAt`), whether the device throttles at all (`throttleEnabled`, Android 11+; developers can turn throttling off in Developer options) and how old the cached results are.

```typescript
const status = await getScanThrottleStatus()
const networks =
  status.nextScanAllowedAt > Date.now()
    ? await scanNetworks({ maxAge: Infinity }) // only cached results would come back anyway
    : await scanNetworks()
```

### Android process binding

Android 10+ connections use `WifiNetworkSpecifier`. The OS presents a system approval flow and may create a local-only connection. `connectToNetwork()` binds the app process to the approved network; when that network is lost or `disconnect()` is called, the binding the app had before is restored.



## ⚡ Quick Start

### Basic Usage - Scan Networks

```typescript
import {
  getCurrentNetwork,
  isWifiEnabled,
  requestWifiPermission,
  scanNetworks,
} from 'munim-wifi'

const enabled = await isWifiEnabled()
if (!enabled) throw new Error('Wi-Fi is unavailable')

const hasPermission = await requestWifiPermission()
if (!hasPermission) throw new Error('Wi-Fi permission was not granted')

const [current, networks] = await Promise.all([
  getCurrentNetwork(),
  scanNetworks({ maxResults: 30, timeout: 10_000 }),
])

console.log('Current network:', current)
networks.forEach((network) => {
  console.log(network.ssid, network.bssid, network.rssi, network.channel)
})
```

### Continuous Scanning

```typescript
import {
  addNetworksFoundListener,
  addScanErrorListener,
  startScan,
  stopScan,
} from 'munim-wifi'

const removeResults = addNetworksFoundListener((networks, info) => {
  // info.throttled: Android refused a new scan; these are cached results.
  console.log(info.fresh ? 'Fresh scan' : 'Cached results', networks)
})
const removeError = addScanErrorListener(console.warn)

startScan({ interval: 30_000, maxResults: 30 })

// Later:
stopScan()
removeResults()
removeError()
```

### Connect to a Network

```typescript
import { connectToNetwork, disconnect } from 'munim-wifi'

await connectToNetwork({
  ssid: 'Workshop Wi-Fi',
  password: 'correct-horse-battery-staple',
  timeout: 30_000,
})

// Release/remove the app-managed connection later.
const released = await disconnect() // false when nothing app-owned was removed
```

Android 10+ and iOS both show system-controlled approval UI. WEP is unsupported on Android 10+.

## 🔧 API Reference

### Discovery Functions

#### `isWifiEnabled()`

- Android: whether the Wi-Fi radio is on (`WifiManager.isWifiEnabled`).
- iOS: whether a Wi-Fi interface currently offers a usable path (`NWPathMonitor(requiredInterfaceType: .wifi)`). Apple has no public radio-state API, so Wi-Fi switched on but not joined to any network reports `false`. This does not need location permission.

**Returns:** `Promise<boolean>`

#### `requestWifiPermission()`

Prompts natively (no `PermissionsAndroid` needed):

- Android 13+: `NEARBY_WIFI_DEVICES`, plus location when the app manifest declares it for this API level.
- Android 12L and below: `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION`.
- iOS: When-In-Use location when it has not been determined.

**Returns:** `Promise<boolean>` — `true` when Wi-Fi scanning (Android) or current-network access (iOS) is permitted afterwards. Check `getWifiCapabilityStatus().locationPermission` for the location grant on Android 13+.

#### `scanNetworks(options?)`

Runs one Android scan or one iOS current-network lookup.

**Parameters:**

- `maxResults?` (`number`): Positive integer result limit.
- `timeout?` (`number`): Android timeout from 250 to 30,000 milliseconds.
- `allowCached?` (`boolean`): Android. When the OS refuses or fails a fresh scan, resolve with cached results (`true`, default) or reject (`false`).
- `maxAge?` (`number`): Android. Resolve with the cached results, without scanning, when the newest is at most this many milliseconds old.

**Returns:** `Promise<WifiNetwork[]>`. On Android each network also carries `bandGhz`, `channelWidthMhz`, `centerFrequency0/1`, `wifiStandard` (Android 11+), `rttResponder` / `rttNtbResponder` (Android 15+) and, for Wi-Fi 7 access points, `apMldMacAddress` and `mloLinks` (Android 13+).

#### `getScanThrottleStatus()`

Android: `{ throttleEnabled?, maxScans, windowMs, scansInWindow, nextScanAllowedAt, cachedResultsAgeMs? }` for the foreground scan limit (4 scans per 120 s). Only scans started through munim-wifi are counted. iOS has no scan API and reports `maxScans: 0`.

**Returns:** `Promise<ScanThrottleStatus>`

#### `rangeToAccessPoints(options?)`

Android 9+ on devices with Wi-Fi RTT hardware (`getWifiCapabilityStatus().wifiRtt === 'supported'`): measures the distance to access points with IEEE 802.11mc fine timing measurement. Targets come from the latest scan results, so scan first.

- `bssids?` (`string[]`): access points to range to. Defaults to every 802.11mc responder (`rttResponder: true`) in the latest scan, strongest first, up to the platform limit (usually 10).
- `includeOneSided?` (`boolean`): Android 12+. Also range to access points that are not responders, using one-sided RTT (less accurate; results have `oneSided: true`).
- `timeout?` (`number`): 1,000–30,000 ms, default 10,000.

Resolves `{ status, results, message? }` where `status` is `'completed' | 'unsupported' | 'unavailable' | 'permissionDenied' | 'noTargets' | 'failed'` and each result is `{ bssid, status: 'success' | 'failed' | 'responderUnsupported', distanceMeters?, distanceStdDevMeters?, rssi?, attemptedMeasurements?, successfulMeasurements?, oneSided, timestamp }`. iOS has no ranging API and resolves `'unsupported'`; it never rejects for platform reasons.

```typescript
await scanNetworks()
const { status, results } = await rangeToAccessPoints({ includeOneSided: true })
for (const result of results) {
  if (result.status === 'success') console.log(result.bssid, result.distanceMeters, '±', result.distanceStdDevMeters)
}
```

**Returns:** `Promise<RttRangingOutcome>`

#### `startScan(options?)`

Starts repeated Android scans. iOS has no scan API, so it emits the current network every `interval` instead.

**Parameters:**

- `maxResults?` (`number`): Positive integer result limit.
- `interval?` (`number`): 10,000 to 600,000 milliseconds. Defaults to 30,000.
- `timeout?` (`number`): Validation-compatible one-shot timeout value.

Use `addNetworksFoundListener()`, `addNetworkFoundListener()`, `addScanThrottledListener()`, or `addScanErrorListener()` before starting. Batch listeners receive `(networks, info: ScanResultInfo)` where `info` is `{ fresh, throttled, message? }`.

#### `stopScan()`

Stops continuous Android scanning and releases its broadcast receiver.

#### `getSSIDs()`

Returns visible SSIDs from the current scan information.

**Returns:** `Promise<string[]>`

#### `getWifiFingerprint()`

Returns visible/current networks and a millisecond timestamp.

**Returns:** `Promise<WifiFingerprint>`

### Network Information Functions

#### `getRSSI(ssid)`

Returns Android signal strength in dBm or `null`. iOS returns `null`.

#### `getBSSID(ssid)`

Returns the BSSID matching an SSID or `null`.

#### `getChannelInfo(ssid)`

Returns Android `{ channel, frequency }` data or `null`. iOS returns `null`.

#### `getNetworkInfo(ssid)`

Returns complete information for the first matching SSID or `null`.

#### `getCurrentNetwork()`

Returns `CurrentNetworkInfo` or `null`. Both platforms report SSID, BSSID, security, IPv4/IPv6 addresses, `subnetMask` and `subnetPrefixLength`. Android adds `gateway` and `dnsServers` (from `LinkProperties`, IPv6 included), `rssi`, `linkSpeedMbps`, `txLinkSpeedMbps`/`rxLinkSpeedMbps` (10+), `maxTxLinkSpeedMbps`/`maxRxLinkSpeedMbps` (11+), `frequency`, `channel`, `bandGhz`, `wifiStandard` (11+), `hiddenSsid` and, on a Wi-Fi 7 multi-link connection, `apMldMacAddress` plus the associated `mloLinks` with per-link state, RSSI and speeds (13+). iOS gives apps no signal strength or link speed for the joined network.

#### `getIPAddress()`

Returns the Wi-Fi interface's IPv4 address or `null`. Android reads it from the Wi-Fi network's `LinkProperties`, so no location permission is needed.

#### `getIPAddresses()`

Returns `{ interfaceName?, ipv4: string[], ipv6: string[] }` for the Wi-Fi interface, or `null`. IPv6 lists global and unique-local addresses first and link-local (`fe80::…%en0`) last, so IPv6-only networks are covered. `CurrentNetworkInfo.ipv6Addresses` carries the same IPv6 list.

### Connection Functions

#### `connectToNetwork(options)`

Starts the native connection flow.

**Parameters:**

- `ssid` (`string`): Required network name, limited to 32 UTF-8 bytes.
- `password?` (`string`): WPA/WPA2 or WEP password, limited to 64 UTF-8 bytes.
- `isWEP?` (`boolean`): Legacy WEP mode; unsupported on Android 10+.
- `security?` (`WifiSecurityType`): Optional explicit security type. When omitted, security is inferred from `password`/`isWEP` (open without a password, WPA2 with one). Pass `'wpa3'` to allow short SAE passphrases and use `setWpa3Passphrase` on Android.
- `bssid?` (`string`): Optional Android 10+ BSSID constraint.
- `joinOnce?` (`boolean`): Temporary connection behavior. Defaults to `true`; set explicitly to `false` to retain a saved configuration where supported.
- `timeout?` (`number`): Connection timeout from 5,000 to 120,000 milliseconds on iOS and Android.

**Returns:** `Promise<void>`

iOS settles each attempt once, verifies the resulting SSID when public APIs
expose it, and removes only a newly created persistent configuration after a
failed or timed-out attempt. Existing saved configurations are preserved.

#### `disconnect()`

Android releases the requested network and restores the previous process binding. iOS removes the app-created configuration for the current SSID (or the SSID this app last joined when the current network cannot be read).

**Returns:** `Promise<boolean>` — `true` when something owned by this app was released; `false` when there was nothing to remove (for example on iOS when the current network was configured by the user).

### Structured Connection Functions

These functions never reject on ordinary platform limitations — they resolve
with a structured outcome whose `status` explains what happened
(`'connected' | 'configured' | 'presented' | 'released' | 'unsupported' | 'cancelled' | 'failed'`).

#### `requestLocalNetwork(options)`

Requests a temporary, app-scoped connection to a nearby network.

- Android 10+: `WifiNetworkSpecifier` + `ConnectivityManager.requestNetwork`. Set `bindProcess: true` to route this process's traffic through the network. The returned `leaseId` releases the request later.
- iOS: `NEHotspotConfiguration` with `joinOnce: true`. The returned `leaseId` is the SSID.

**Parameters:** `{ ssid, security, bssid?, timeout?, bindProcess?, ssidPrefix?, hidden?, bandGhz?, preferredFrequenciesMhz? }` where `security` is one of
`{ type: 'open' } | { type: 'owe' } | { type: 'wep', passphrase } | { type: 'wpa2', passphrase } | { type: 'wpa3', passphrase } | { type: 'enterprise', eap } | { type: 'passpoint', passpoint, eap }`.

- `ssidPrefix: true` joins the first network whose SSID starts with `ssid` (iOS 13+ `NEHotspotConfiguration(ssidPrefix:)` for open/WEP/WPA personal; Android `setSsidPattern` with `PATTERN_PREFIX`).
- `hidden: true` finds networks that do not broadcast their SSID (iOS 13+, Android 10+).
- `bandGhz` (Android 12+) limits the request to 2.4, 5, 6 or 60 GHz. `preferredFrequenciesMhz` (Android 14+) are scanned first, which connects faster.
- Enterprise works on both platforms (Android through `setWpa2EnterpriseConfig`/`setWpa3Enterprise…`); Passpoint is `unsupported` for Android local requests (use suggestions).

```typescript
await requestLocalNetwork({
  ssid: 'Corp',
  security: {
    type: 'enterprise',
    eap: {
      method: 'peap',
      phase2: 'mschapv2',
      identity: 'alice@example.com',
      password: 'secret',
      serverDomain: 'radius.example.com',
      caCertificates: [caPemOrBase64Der],
    },
  },
})
```

`EnterpriseCredentials`: `method` (`'peap' | 'ttls' | 'tls' | 'fast' | 'pwd' | 'sim' | 'aka' | 'akaPrime'`), `phase2?` (`'none' | 'pap' | 'chap' | 'mschap' | 'mschapv2' | 'gtc' | 'eap'`), `identity?`, `anonymousIdentity?`, `password?`, `serverDomain?` (Android `domainSuffixMatch`, iOS trusted server name), `trustedServerNames?` (iOS), `caCertificates?` (base64 DER or PEM), `clientCertificate?` (base64 PKCS#12, required for TLS) + `clientCertificatePassword?`, `wpa3?` (Android), `tlsVersion?` (`'tls10' | 'tls11' | 'tls12' | 'tls13'`: the minimum version on Android 14+, the preferred one up to 1.2 on iOS). iOS supports peap/ttls/tls/fast and imports certificates/identities into the app keychain (as `NEHotspotEAPSettings` requires). Android supports peap/ttls/tls/pwd/sim/aka/akaPrime; Android 11+ rejects enterprise suggestions without server validation (`caCertificates` + `serverDomain`).

`PasspointConfig`: `domainName`, `friendlyName?`, `realm?`, `naiRealmNames?`, `roamingConsortiumOIs?` (hex), `mccAndMncs?`, `roamingEnabled?` (iOS). For Passpoint the `ssid` is only an identifier; the configuration ID is the domain name. Android Passpoint credentials: TTLS (username/password), TLS (PKCS#12) or SIM/AKA (`mccAndMncs` required).

**Returns:** `Promise<ConnectionOutcome>` — `status: 'connected'` on success with `mode: 'localNetwork'`. Failures carry `failureReason` where the OS gives one: Android 14+ (`'association' | 'authentication' | 'ipProvisioning' | 'notFound' | 'noResponse' | 'userRejected' | 'unknown'`) and iOS (`'userRejected' | 'invalidConfiguration' | 'unknown'`).

#### `configureNetwork(options)`

Persists a network configuration.

- iOS: persistent `NEHotspotConfiguration` (`configurationId` is the SSID, or the domain for Passpoint). Supports `ssidPrefix`, `hidden`, enterprise and Passpoint. `lifetimeDays` (1–365) makes iOS drop the configuration after that many days.
- Android 10+: routed through a network suggestion, since Android has no direct managed-configuration equivalent. `ssidPrefix` resolves `unsupported`.

**Returns:** `Promise<ConnectionOutcome>` — `status: 'configured'` with `mode: 'managedConfiguration'`.

#### `requestUserSavedNetwork(options?)`

- Android 10+: opens the system Wi-Fi panel (or the Android 11+ "add networks" flow when options are given) and resolves `status: 'presented'`.
- iOS: resolves `status: 'unsupported'`.

#### `releaseConnection(leaseOrConfigurationId)`

Releases a `requestLocalNetwork` lease (Android unregisters the callback and restores the previous process binding) or removes a configuration (iOS `removeConfiguration(forSSID:)` and, for Passpoint, `removeConfiguration(forHS20DomainName:)`). Resolves `status: 'released'`.

#### `getConfiguredSSIDs()`

iOS: `NEHotspotConfigurationManager.getConfiguredSSIDs()` (configurations this app created). Android: SSIDs (or Passpoint domains) of this app's network suggestions.

**Returns:** `Promise<string[]>`

#### `addNetworkSuggestion(options)` / `removeNetworkSuggestion(options)` / `getNetworkSuggestionStatus(options)`

Android 10+ `WifiManager` network suggestions with `open`, `owe`, `wpa2`, `wpa3`, `enterprise` and (Android 11+) `passpoint` support plus `hidden` and `appInteractionRequired` flags. Further options: `priority` and `metered` (Android 10+), `autojoin` and `shareCredentialsWithUser` (11+), `priorityGroup` and `nonPersistentMac` (12+), `wifi7Enabled` (15+); older versions ignore the ones they lack. Status values include `'added' | 'alreadyExists' | 'removed' | 'notFound' | 'active' | 'inactive'`. On iOS these resolve `status: 'unsupported'` — `NEHotspotConfiguration` (`configureNetwork`) is the closest analog.

**Returns:** `Promise<SuggestionOutcome>`

#### `addSuggestionConnectionListener(callback)`

Android 10+: `callback({ type, ssid?, failureReason?, message? })` for
`'postConnection'` (`ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION`; only for suggestions added with `appInteractionRequired: true`) and, on Android 11+, `'connectionFailure'` with `failureReason` `'association' | 'authentication' | 'ipProvisioning' | 'unknown'` (`addSuggestionConnectionStatusListener`). Both need `ACCESS_FINE_LOCATION`; an `'error'` event says so when it is missing.

**Returns:** an unsubscribe function, or `null` on iOS and Android 9 and below.

#### `addSuggestionApprovalListener(callback)`

Android 12+: `callback(status)` with `'pending' | 'approvedByUser' | 'rejectedByUser' | 'approvedByCarrierPrivilege' | 'unknown'`, first the current status and then every change. Suggestions of an app the user rejected are never used.

**Returns:** an unsubscribe function, or `null` on iOS and Android 11 and below.

#### `requestMultiInternetNetwork(options)`

Android 13+ on devices that can hold two internet Wi-Fi networks at once (`getWifiFeatures().multiInternet`): connects to a second network, on the band in `{ bandGhz, bindProcess?, timeout? }`. The device picks it among the networks it already knows, saved or suggested. Resolves `'connected'` with a `leaseId` for `releaseConnection()`, `'unsupported'` elsewhere.

**Returns:** `Promise<ConnectionOutcome>` with `mode: 'multiInternet'`.

#### `provisionWithEasyConnect(uri)`

Android 10+ with Wi-Fi Easy Connect: pass the `DPP:` URI from a gadget's QR code. The system screen lets the user pick a saved network and sends it to the gadget; your app never sees the password. Resolves `'presented'`.

**Returns:** `Promise<ConnectionOutcome>` with `mode: 'easyConnect'`.

#### `startLocalOnlyHotspot(options?)` / `stopLocalOnlyHotspot(reservationId)`

Android 8+ local-only hotspot (requires Nearby Wi-Fi Devices on Android 13+, location below). The outcome carries the `ssid`, `passphrase`, and `securityType`. `options` choose `bandGhz` and `channel` on Android 16+ and `ssid`, `passphrase` and `security` (`'open' | 'wpa2' | 'wpa3'`) on API 36.1+; where the OS cannot apply them the call resolves `'unsupported'` instead of starting something else. iOS resolves `status: 'unsupported'`.

**Returns:** `Promise<HotspotOutcome>`

### Capability and Diagnostics Functions

#### `getWifiCapabilityStatus()`

Reports per-capability availability (`scan`, `localNetworkRequest`, `managedConfiguration`, `networkSuggestions`, `userSavedNetworkIntent`, `localOnlyHotspot`, `wifiDirect`, `wifiAware`, `wifiRtt`) and permission states (`locationPermission`, `nearbyWifiPermission`, `wifiInformationPermission`, `localNetworkPermission`) for the current OS version.

`localNetworkPermission` is Android 17's `ACCESS_LOCAL_NETWORK` (`'unavailable'` when the OS does not gate local network access for the app). iOS cannot query Local Network access, so it is the last outcome seen in this launch (`requestLocalNetworkPermission()`, a Bonjour browse, or a LAN probe), or `'notDetermined'` before any.

**Returns:** `Promise<WifiCapabilityStatus>`

#### `getWifiFeatures()`

Android: what the hardware and OS support: `supportedStandards`, `supportedBandsGhz`, WPA3 variants, Enhanced Open, Passpoint, Easy Connect, TLS 1.3, and concurrency (`stationAndHotspot`, `localOnlyConcurrency`, `multiInternet`, `dualBandSimultaneous`, …). A field is absent where the Android version cannot answer. iOS has no such query and resolves `available: false` with empty lists.

**Returns:** `Promise<WifiFeatures>`

#### `getNetworkDiagnostics()`

One-shot snapshot of the default network.

- Android: `NetworkCapabilities` (`validated`, `captivePortal`, `metered`, `constrained`) plus `LinkProperties` (interface, addresses, DNS servers, routes, MTU).
- iOS: `NWPathMonitor` (`metered` from `isExpensive`, `constrained` from `isConstrained`); `validated`/`captivePortal` are not detectable and stay unset.
- Both: `transports` (`'wifi'`, `'cellular'`, `'ethernet'`, `'vpn'`, …) and `bandwidthConstrained` for very limited links such as satellite (Android 16+, iOS 26+). Android adds `signalStrength` (10+) and the OS estimates `downstreamBandwidthKbps`/`upstreamBandwidthKbps`.

**Returns:** `Promise<NetworkDiagnostics>`

#### `isInternetReachable(options?)`

- Android: the default network has `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` and is not a captive portal.
- iOS: the default `NWPath` is satisfied.
- With `{ probeUrl, timeout? }` the answer is an HTTP GET over that network instead (redirects are not followed, only 2xx counts, so captive portals report `false`). Use an https endpoint that returns 204, such as `https://www.google.com/generate_204`; Android blocks cleartext `http` unless your network security config allows it.
- A probe to a LAN address that local network protection blocks (Android 17 without `ACCESS_LOCAL_NETWORK`, or iOS with Local Network access off) rejects with a `local network permission denied` error instead of resolving `false`.

**Returns:** `Promise<boolean>`

#### `startNetworkObserver(callback)` / `stopNetworkObserver()` / `addNetworkObserverListener(callback)`

Continuous `NetworkDiagnostics` updates as the default network appears, changes capabilities, or is lost (`state: 'available' | 'lost' | 'unavailable'`). `addNetworkObserverListener` multiplexes many JS listeners over one native observer and returns a cleanup function.

On Android the observer is event-driven (no polling): it reuses the capabilities and link properties each callback delivers, merges the burst Android sends for one change into a single update (50 ms window) and skips updates that are identical to the previous one apart from `timestamp`. On Android 12+ it reads the joined network's details from the callback itself, so `currentNetwork.rssi` and link speeds update live when the app holds location permission.

#### `addWifiStateListener(callback)` / `startWifiStateObserver(callback)` / `stopWifiStateObserver()`

Wi-Fi on/off events: `{ enabled, state, timestamp }`, where `state` is `'enabled' | 'enabling' | 'disabled' | 'disabling' | 'unknown'`. The current state arrives first, then each change.

```typescript
const unsubscribe = addWifiStateListener(({ enabled, state }) => console.log('Wi-Fi', state, enabled))
```

- Android 16+: `WifiManager.addWifiStateChangedListener`; Android 15 and below: the `WIFI_STATE_CHANGED_ACTION` broadcast.
- iOS has no radio-state API, so this follows whether a Wi-Fi path is usable (`NWPathMonitor`), the same signal as `isWifiEnabled()`: only `'enabled'`/`'disabled'`, and Wi-Fi that is on but not joined reports `'disabled'`.
- `addWifiStateListener` multiplexes JS listeners over one native observer (late subscribers get the last state) and returns a cleanup function.

### Local Network Functions

#### `startServiceDiscovery(type, handlers, options?)`

Browses for DNS-SD (Bonjour/mDNS) services such as `'_http._tcp'`.

```typescript
const discovery = startServiceDiscovery('_http._tcp', {
  onFound: (service) => console.log(service.name, service.host, service.port, txtRecordToObject(service.txt)),
  onLost: (service) => console.log('gone', service.id),
  onError: console.warn,
})
// Later:
discovery.stop() // or stopServiceDiscovery(discovery.id)
```

- `options`: `domain?` (default `'local.'`), `resolve?` (default `true`), `resolveTimeout?` (1,000–30,000 ms, default 5,000), `showPicker?` (default `false`; Android 17+ opens the system service picker via `DiscoveryRequest.FLAG_SHOW_PICKER`, needs no local network permission, and reports only the services the user selects; ignored on iOS and older Android).
- `DiscoveredService`: `id` (`name.type.domain`, the same for found/lost), `name`, `type`, `domain`, `host?`, `port?`, `addresses`, `txt` (`{ key, value? }[]`), `interfaceName?`, `resolved`. A service is re-reported through `onFound` when its TXT record changes.
- Android: `NsdManager`; services are resolved one at a time with a timeout. On Android 17+ apps targeting API 37 need `ACCESS_LOCAL_NETWORK` (or `showPicker`); otherwise `onError` gets a `local network permission denied` message.
- iOS: `NWBrowser`; TXT comes from the browse result, host/port from a short-lived `NWConnection` to the service (opened and cancelled immediately). The type must be listed in `NSBonjourServices` and `NSLocalNetworkUsageDescription` must be set (config plugin: `bonjourServices`, `localNetworkPermission`), otherwise `onError` reports a policy denial.

#### `requestLocalNetworkPermission(timeoutMs?)`

iOS has no API to read the Local Network permission. This publishes and browses a private `_munimwifi._tcp` service (declared by the config plugin; bare apps add it to `NSBonjourServices`), which shows the prompt the first time. Resolves `'granted'` when the browse sees the service, `'denied'` when access is refused (judged after the alert is dismissed), or `'notDetermined'` if nothing is decided within `timeoutMs` (default 30,000).

Android 17+ (apps targeting API 37+): requests `ACCESS_LOCAL_NETWORK` and resolves `'granted'` or `'denied'`. Older Android versions, and apps targeting API 36 or lower, need no permission and resolve `'granted'`.

#### `isLocalNetworkPermissionError(error)`

`true` when an error (or an `onError` message string) means local network access is blocked: Android 17 without `ACCESS_LOCAL_NETWORK`, or iOS Local Network privacy off. Matches the `LOCAL_NETWORK_PERMISSION_DENIED` phrase (`'local network permission denied'`).

**Returns:** `Promise<PermissionState>`

### Wi-Fi Aware

Wi-Fi Aware (Neighbor Awareness Networking) lets nearby devices find each other and exchange data directly, with no access point. One device **publishes** a service, others **subscribe** to it.

```typescript
import {
  connectWifiAwarePeer,
  publishWifiAwareService,
  sendWifiAwareData,
  subscribeToWifiAwareService,
  wifiBytesToString,
} from 'munim-wifi'

// Device A
await publishWifiAwareService(
  { serviceName: '_example._tcp', acceptConnections: true, passphrase: 'correct horse battery' },
  (event) => {
    if (event.type === 'connectionData') console.log(wifiBytesToString(event.data!))
  }
)

// Device B
const session = await subscribeToWifiAwareService({ serviceName: '_example._tcp' }, async (event) => {
  if (event.type !== 'peerFound') return
  const connection = await connectWifiAwarePeer(event.sessionId, event.peerId!, {
    passphrase: 'correct horse battery',
  })
  if (connection.status === 'success') await sendWifiAwareData(connection.connectionId!, 'hello')
})
if (session.status !== 'success') console.warn(session.message)
```

Operations resolve `{ status, id?, message? }` with `status` `'success' | 'unsupported' | 'unavailable' | 'permissionDenied' | 'cancelled' | 'failed'`; they reject only for invalid arguments. Data can be a string (sent as UTF-8), an `ArrayBuffer` or a typed array, and arrives as an `ArrayBuffer`.

**How the platforms differ**

- **iOS 26+** (iPhone 12 and later, recent iPads) talks only to **paired** devices. Open `presentWifiAwarePairing(service, 'publish')` on one device and `(service, 'subscribe')` on the other; the user confirms a PIN once. Services must be declared (config plugin `ios.wifiAware`). Connections are encrypted by the pairing, so `passphrase` is ignored. Publishing, subscribing and connections work; messages, service info, match filters and ranging do not exist.
- **Android 8+** devices with the hardware find everyone who offers the service. `passphrase` encrypts the connection; **without one anybody nearby can connect and read along**. Connections need Android 10+, and accepting any peer (`acceptConnections`) Android 12+. On Android 10–11 the publisher calls `connectWifiAwarePeer()` too, after the subscriber sent it a message.
- Both platforms use plain TCP over the Wi-Fi Aware link. Connections between an iPhone and an Android phone have not been tested.
- Wi-Fi Aware shares the radio. Expect `'unavailable'` while Wi-Fi is off (Android) or other features hold it.

#### `getWifiAwareStatus()` / `addWifiAwareAvailabilityListener(callback)`

`WifiAwareStatus`: `supported`, `available`, `pairingSupported`, `cipherSuites`, limits (`maxPublishSessions`, `maxConnections`, `maxServiceInfoLength`, …), what is still free on Android 12+ (`availableConnections`, …), and on iOS the services found in Info.plist (`declaredPublishServices`, `declaredSubscribeServices`). The listener is Android-only and returns `null` on iOS.

#### `publishWifiAwareService(options, onEvent)` / `subscribeToWifiAwareService(options, onEvent)`

Resolve with the session ID in `id`. Common options: `serviceName` (use `_name._tcp`), `ttlSeconds`, `performanceMode` (`'bulk' | 'realtime'`, the same on both devices), `pairedDeviceIds` (iOS), and on Android `serviceInfo`, `matchFilter`, `instantCommunicationBandGhz` (13+), `pairing` (14+).

- Publish: `acceptConnections`, `passphrase`, `port`, `solicitedOnly`, `rangingEnabled`.
- Subscribe: `active`, `minDistanceMeters`, `maxDistanceMeters`.

`updateWifiAwarePublish()` and `updateWifiAwareSubscribe()` change a running Android session. `stopWifiAwareSession(id)` ends a session and its connections.

| `event.type` | Fields | Platform |
| --- | --- | --- |
| `peerFound`, `peerLost` | `peerId`, `data` (service info), `matchFilter`, `distanceMeters`, `pairable`, `alias` | both |
| `message` | `peerId`, `data` | Android |
| `connectionOpened` | `connectionId`, `peerId` when known | both |
| `connectionData` | `connectionId`, `data` | both |
| `connectionClosed` | `connectionId`, `clean`, `message` | both |
| `bootstrappingSucceeded`, `bootstrappingFailed` | `peerId`, `bootstrappingMethod` | Android 14+ |
| `pairingRequested` | `peerId`, `requestId` | Android 14+ |
| `pairingSucceeded`, `pairingFailed`, `pairingVerified`, `pairingVerificationFailed` | `peerId`, `alias` | Android 14+ |
| `warning` | `message`; the session goes on | Android |
| `sessionEnded` | `message` when the system ended it | both |

#### `sendWifiAwareMessage(sessionId, peerId, data)`

Android: a short message (usually up to 255 bytes) without a connection. Resolves once the peer acknowledged it.

#### `connectWifiAwarePeer(sessionId, peerId, options?)`

Opens a connection to a peer a subscriber found; `options`: `passphrase`, `port`, `timeout` (5,000–120,000 ms, default 30,000), `performanceMode`. `sendWifiAwareData(connectionId, data)` writes to it and `closeWifiAwareConnection(connectionId)` ends it. A connection is a byte stream: add your own framing if message boundaries matter. `getWifiAwareConnectionInfo(connectionId)` returns the peer address, on Android 13+ the channel, and on iOS signal strength, throughput and latency.

#### `rangeToWifiAwarePeers(sessionId, peerIds, options?)`

Android 9+ with RTT: distances like `rangeToAccessPoints()`, with `peerId` in each result. The peers publish with `rangingEnabled: true`.

#### Pairing

- iOS: `presentWifiAwarePairing(serviceName, role)` shows the system screen and resolves with the new device's ID, or `'cancelled'`.
- Android 14+ on capable devices: publish and subscribe with `pairing: { bootstrappingMethods: ['pinDisplay'] }`, call `bootstrapWifiAwarePairing(sessionId, peerId, 'pinKeypad')`, then `requestWifiAwarePairing(sessionId, peerId, { alias, password })`. The other device answers `pairingRequested` with `respondToWifiAwarePairing(event, { alias, password })`, or without options to refuse.
- Android 17 QPR2 (API 37.2)+: `pairing: { frameworkOffloaded: true }` lets the system pair by itself, with its own PIN screen, before a connection starts. Give `connectWifiAwarePeer()` a longer `timeout`. `getWifiAwareStatus().offloadedBootstrappingMethods` lists what it can do.
- `getWifiAwarePairedDevices()` lists paired devices; `removeWifiAwarePairedDevice(id)` forgets one on Android. On iOS the user does that in Settings.

### Wi-Fi Direct

Android connects two devices, or a small group, with one of them acting as access point. Every call resolves `{ status, id?, message? }`; on iOS, and on Android devices without it, `'unsupported'`.

```typescript
const unsubscribe = addWifiDirectListener((event) => {
  if (event.type === 'peersChanged') console.log(event.peers)
  if (event.type === 'connectionChanged' && event.connection?.groupFormed) {
    // Clients open their sockets to the owner, with any TCP or HTTP library.
    console.log('owner at', event.connection.groupOwnerAddress)
  }
})
await discoverWifiDirectPeers()
await connectWifiDirect({ deviceAddress: peer.address })
```

- `addWifiDirectListener(callback)`: `stateChanged`, `peersChanged`, `discoveryChanged`, `connectionChanged` (with `connection` and `group`), `thisDeviceChanged`, `serviceFound` and `channelDisconnected`. Returns an unsubscribe function, or `null` without Wi-Fi Direct.
- `discoverWifiDirectPeers({ socialChannelsOnly?, frequencyMhz? })` (the options need Android 13+), `stopWifiDirectPeerDiscovery()`, `getWifiDirectPeers()`.
- `connectWifiDirect({ deviceAddress, setupMethod?, pin?, groupOwnerIntent? })` invites a device, and its user confirms. `success` means the invitation went out; wait for `connectionChanged`. `cancelWifiDirectConnect()` withdraws it.
- `createWifiDirectGroup({ networkName?, passphrase?, bandGhz?, frequencyMhz?, persistent? })` and `joinWifiDirectGroup(...)`: with a `DIRECT-xy…` name and passphrase (Android 10+), devices join without a dialog. Phones without Wi-Fi Direct can join the group like any Wi-Fi network, for example with `requestLocalNetwork()`.
- `removeWifiDirectGroup()`, `removeWifiDirectClient(address)` (Android 13+), `getWifiDirectGroup()`, `getWifiDirectConnection()`, `getWifiDirectDevice()` (Android 10+).
- Services before connecting: `advertiseWifiDirectService(name, type, txt?)`, `clearWifiDirectServices()`, `discoverWifiDirectServices(type?)`, `stopWifiDirectServiceDiscovery()`.

### Wi-Fi accessories (AccessorySetupKit)

iOS 18+: for gadgets that open their own Wi-Fi network, such as cameras. The system picker finds them by SSID, and the app joins without location access and without the "wants to join" alert. Android resolves `'unsupported'`; use `requestLocalNetwork()` there. Set `ios.accessorySetup` in the config plugin.

```typescript
const picked = await showWifiAccessoryPicker([
  { name: 'Example Cam', ssidPrefix: 'EXAMPLE-CAM-', image: base64Png },
])
if (picked.status === 'success') await joinWifiAccessory(picked.id!, 'passphrase')
```

- `showWifiAccessoryPicker(items)`: each item has a `name`, either `ssid` or `ssidPrefix`, an optional `image` (base64 or `file://`) and `allowRename`. Resolves with the accessory ID, or `'cancelled'`.
- `getWifiAccessories()`, `joinWifiAccessory(id, passphrase?)`, `renameWifiAccessory(id)`, `removeWifiAccessory(id)`, `addWifiAccessoryListener(callback)`, `isWifiAccessorySetupSupported()`.

> **Not included:** Apple's hotspot evaluation and authentication providers (`NEHotspotManager`, iOS 26+) run in app extensions and need an entitlement Apple grants on request, so they cannot be offered as calls from JavaScript.

### Events

| API/event | Payload | Notes |
| --- | --- | --- |
| `addNetworkFoundListener(callback)` | `WifiNetwork` | Called once for every network in a result batch. |
| `addNetworksFoundListener(callback)` | `WifiNetwork[]`, `ScanResultInfo` | Called once per continuous result batch; `info.fresh`/`info.throttled` say whether the batch is new. |
| `addScanThrottledListener(callback)` | `ScanResultInfo` | Android refused a scan request; the cached batch follows. |
| `addScanErrorListener(callback)` | `string` | Continuous-scan error message. |
| `addEventListener('networkFound', callback)` | `WifiNetwork` | Generic listener alias. |
| `addEventListener('networksFound', callback)` | `WifiNetwork[]` | Generic listener alias. |
| `addEventListener('scanError', callback)` | `string` | Generic listener alias. |
| `addEventListener('scanThrottled', callback)` | `ScanResultInfo` | Generic listener alias. |
| `addWifiStateListener(callback)` | `WifiStateEvent` | Wi-Fi turned on/off; current state first. |

Each listener function returns a cleanup function. `addListener()` and `removeListeners()` remain deprecated compatibility shims.

### Types

```typescript
type WifiSecurityType =
  | 'open'
  | 'owe'
  | 'wep'
  | 'wpa2'
  | 'wpa3'
  | 'enterprise'
  | 'passpoint'
  | 'unknown'

type WifiStandard = 'legacy' | 'wifi4' | 'wifi5' | 'wifi6' | 'wifi7' | 'wigig' | 'unknown'

interface MloLink {
  linkId: number
  bandGhz?: number
  channel?: number
  apMacAddress?: string
  // associated links (CurrentNetworkInfo.mloLinks) only:
  state?: 'invalid' | 'unassociated' | 'idle' | 'active'
  rssi?: number
  txLinkSpeedMbps?: number
  rxLinkSpeedMbps?: number
}

interface WifiNetwork {
  ssid: string
  bssid: string
  rssi?: number
  frequency?: number
  channel?: number
  capabilities?: string
  isSecure?: boolean
  securityType: WifiSecurityType
  timestamp?: number // when the radio last saw it (Android ScanResult.timestamp)
  bandGhz?: number // 2.4, 5, 6 or 60
  channelWidthMhz?: number // 20, 40, 80, 160 (also 80+80) or 320
  centerFrequency0?: number
  centerFrequency1?: number
  wifiStandard?: WifiStandard // Android 11+
  rttResponder?: boolean // 802.11mc responder
  rttNtbResponder?: boolean // 802.11az, Android 15+
  apMldMacAddress?: string // Wi-Fi 7, Android 13+
  mloLinks?: MloLink[] // Wi-Fi 7, Android 13+
}

interface ScanThrottleStatus {
  throttleEnabled?: boolean
  maxScans: number
  windowMs: number
  scansInWindow: number
  nextScanAllowedAt: number
  cachedResultsAgeMs?: number
}

interface ScanResultInfo {
  fresh: boolean
  throttled: boolean
  message?: string
}

interface IPAddressInfo {
  interfaceName?: string
  ipv4: string[]
  ipv6: string[]
}

interface CurrentNetworkInfo {
  ssid: string
  bssid: string
  securityType: WifiSecurityType
  ipAddress?: string
  ipv6Addresses?: string[]
  subnetMask?: string
  subnetPrefixLength?: number
  gateway?: string // Android
  dnsServers?: string[] // Android
  // Android only:
  rssi?: number
  linkSpeedMbps?: number
  txLinkSpeedMbps?: number
  rxLinkSpeedMbps?: number
  maxTxLinkSpeedMbps?: number
  maxRxLinkSpeedMbps?: number
  frequency?: number
  channel?: number
  bandGhz?: number
  wifiStandard?: WifiStandard
  hiddenSsid?: boolean
  apMldMacAddress?: string
  mloLinks?: MloLink[]
}

interface WifiFingerprint {
  networks: WifiNetwork[]
  timestamp: number
  location?: { latitude?: number; longitude?: number }
}

interface ConnectionOutcome {
  status: ConnectionStatus // 'connected' | 'configured' | 'presented' | 'released' | 'unsupported' | 'cancelled' | 'failed'
  mode: ConnectionMode // 'localNetwork' | 'managedConfiguration' | 'userSavedNetwork'
  ssid?: string
  leaseId?: string
  configurationId?: string
  boundProcess: boolean
  message?: string
}

interface SuggestionOutcome {
  status: SuggestionStatus
  suggestionId?: string
  message?: string
}

interface HotspotOutcome {
  status: HotspotStatus // 'started' | 'stopped' | 'unsupported' | 'failed'
  reservationId?: string
  ssid?: string
  passphrase?: string
  securityType: WifiSecurityType
  message?: string
}

interface NetworkDiagnostics {
  timestamp: number
  state: NetworkState // 'available' | 'lost' | 'unavailable'
  validated?: boolean
  captivePortal?: boolean
  metered?: boolean
  constrained?: boolean
  currentNetwork?: CurrentNetworkInfo
  linkProperties?: NetworkLinkProperties
}
```

All public result, option, callback, and HybridObject types are exported from the package.

## 📖 Usage Examples

### Wi-Fi Fingerprint

```typescript
import { getWifiFingerprint, requestWifiPermission } from 'munim-wifi'

if (await requestWifiPermission()) {
  const fingerprint = await getWifiFingerprint()
  console.log('Captured at', new Date(fingerprint.timestamp))
  fingerprint.networks.forEach(({ ssid, bssid, rssi }) => {
    console.log(ssid, bssid, rssi)
  })
}
```

### React Network Scanner

```tsx
import { useEffect, useState } from 'react'
import { Button, FlatList, Text, View } from 'react-native'
import {
  requestWifiPermission,
  scanNetworks,
  type WifiNetwork,
} from 'munim-wifi'

export function NetworkScanner() {
  const [networks, setNetworks] = useState<WifiNetwork[]>([])
  const [message, setMessage] = useState('Ready')

  const scan = async () => {
    try {
      if (!(await requestWifiPermission())) {
        setMessage('Permission denied')
        return
      }
      setNetworks(await scanNetworks({ maxResults: 50, timeout: 10_000 }))
      setMessage('Scan complete')
    } catch (error) {
      setMessage(error instanceof Error ? error.message : String(error))
    }
  }

  useEffect(() => () => setNetworks([]), [])

  return (
    <View>
      <Button title="Scan Wi-Fi" onPress={scan} />
      <Text>{message}</Text>
      <FlatList
        data={networks}
        keyExtractor={(network) => network.bssid || network.ssid}
        renderItem={({ item }) => (
          <Text>{item.ssid}: {item.rssi ?? '—'} dBm</Text>
        )}
      />
    </View>
  )
}
```

## 🔍 Troubleshooting

### Common Issues

- **The scan returns no Android networks:** Confirm Wi-Fi is enabled and `requestWifiPermission()` resolved `true` (Nearby Wi-Fi Devices on 13+, precise location and device Location Services below). Android also throttles repeated scans — check `info.throttled`.
- **Android 13+ connection throws a permission error:** Request Nearby Wi-Fi Devices permission with `requestWifiPermission()` before connecting.
- **`getCurrentNetwork()` is `null` on Android 13+:** reading the connected SSID still needs `ACCESS_FINE_LOCATION`; keep it declared without the API-32 cap (see Android Setup).
- **Android 17 service discovery fails or LAN devices time out:** apps targeting API 37 need `ACCESS_LOCAL_NETWORK`. Call `requestLocalNetworkPermission()` (or `requestWifiPermission()`), or browse with `showPicker: true`. `isLocalNetworkPermissionError(error)` identifies these failures.
- **iOS service discovery reports a policy denial:** add the type to `NSBonjourServices`, set `NSLocalNetworkUsageDescription`, and allow Local Network access (Settings › Privacy & Security › Local Network).
- **iOS returns `null` for the current network:** Verify the Access Wi-Fi Information entitlement, precise-location authorization, and Apple's `fetchCurrent()` eligibility conditions.
- **iOS returns no RSSI/channel/frequency:** Those values are not exposed to ordinary iOS apps. This is expected.
- **The Android connection cannot reach a local device:** Keep the connection active and do not call `disconnect()` until local traffic is finished; the package binds the app process to the approved network.
- **iOS Wi-Fi Aware says a service is not declared:** add it to `ios.wifiAware` in the config plugin (or `WiFiAwareServices` in Info.plist) and rebuild.
- **iOS signing fails after adding `ios.wifiAware`:** enable the Wi-Fi Aware capability for the App ID and refresh the provisioning profile.
- **iOS Wi-Fi Aware finds nobody:** both devices must have been paired with `presentWifiAwarePairing()` first.
- **WEP fails on modern Android:** `WifiNetworkSpecifier` does not support WEP. Use WPA2/WPA3 or an open network.

### Expo-Specific Issues

- This package does not work in Expo Go; create a development build.
- Run `npx expo prebuild --clean` after changing plugin options or upgrading the package.
- If iOS capabilities are missing, inspect the generated `.entitlements` file after prebuild.
- If Android permissions are missing, inspect the merged application manifest rather than only the library manifest.

### Debug Mode

The example app in [`example/`](./example) requests permission, displays current-network information, scans, and renders native result fields. Run it with:

```bash
npm install
npm --workspace munim-wifi-example run prebuild
npm --workspace munim-wifi-example run ios
# or
npm --workspace munim-wifi-example run android
```

## 👏 Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md) for contribution guidelines. Before opening a pull request, run:

```bash
npm install
npm run codegen
npm run build
npm run typecheck:example
npm pack --dry-run
```

Do not edit files in `nitrogen/generated` directly. Change `src/specs/munim-wifi.nitro.ts` and rerun `npm run codegen`.

### Local release (maintainers)

Releases run locally and do not require GitHub Actions. On the configured maintainer Mac, `npm run release:local` reads the npm publishing token from macOS Keychain and the GitHub token from the authenticated GitHub CLI session, then runs semantic-release. The credentials are never stored in this repository.

Use `npm run release:local -- --dry-run` to verify the next release without publishing it.

## 📄 License

This project is licensed under the Apache License 2.0 - see the [LICENSE](LICENSE) file for details.
