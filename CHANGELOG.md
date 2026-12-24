## [0.8.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.7.1...v0.8.0) (2026-12-24)

### ✨ Features

* **android:** Wi-Fi Direct peers, groups, DNS-SD services and events ([8c1f1f3](https://github.com/munimtechnologies/munim-wifi/commit/8c1f1f38715dfe1554645d336d5ef3e1119e8e43))
* **ios:** Wi-Fi accessories through AccessorySetupKit on iOS 18+ ([847ce7a](https://github.com/munimtechnologies/munim-wifi/commit/847ce7a8c075536690539cafb318fd6db5ad0d04))
* Wi-Fi Aware on Android 8+ and iOS 26+ ([d65e77d](https://github.com/munimtechnologies/munim-wifi/commit/d65e77d19cb3f25ed59ec8358819fa8f0c8e08f4))
* Wi-Fi feature checks, hidden networks, hotspot configuration, multi-internet, Easy Connect and richer diagnostics ([491eb26](https://github.com/munimtechnologies/munim-wifi/commit/491eb265e7d4cbfd48aa7c2cfb007ff4aa054ef8))

### 🐛 Bug Fixes

* **android:** getCurrentNetwork no longer crashes on Android 13 while reading Wi-Fi 7 links ([45b8fc7](https://github.com/munimtechnologies/munim-wifi/commit/45b8fc740c124320a569def862842dfb20850fa6))

### 📚 Documentation

* Wi-Fi Aware, Wi-Fi Direct and accessories, with example screens and self-test checks ([984b365](https://github.com/munimtechnologies/munim-wifi/commit/984b3657635deaedeccf0d5785c81dc4d443e9dc))

### 🛠️ Other changes

* **deps:** Expo SDK 58.1.5, React Native 0.88.2, semantic-release 26.0.3; clear every open advisory ([94cd4af](https://github.com/munimtechnologies/munim-wifi/commit/94cd4af4be09ae93acdd5a73bf06882ac84fd65d))

## [0.7.1](https://github.com/munimtechnologies/munim-wifi/compare/v0.7.0...v0.7.1) (2026-11-17)

### 🛠️ Other changes

* **deps:** patch vulnerable dev dependencies (undici, shell-quote) ([#33](https://github.com/munimtechnologies/munim-wifi/issues/33)) ([4d86848](https://github.com/munimtechnologies/munim-wifi/commit/4d8684898f621da4246cdc4fc12f0405b7526dfd))

## [0.7.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.6.1...v0.7.0) (2026-11-16)

### ✨ Features

* spec for Wi-Fi 7/link details, scan throttle status and Wi-Fi RTT ranging ([d1be11f](https://github.com/munimtechnologies/munim-wifi/commit/d1be11f61f80e02bb515d9d3848bdffab4d3a23c))
* Wi-Fi 7/link details, scan cache + throttle status, Wi-Fi RTT ranging; worker-thread callbacks ([2225d90](https://github.com/munimtechnologies/munim-wifi/commit/2225d900713256261d5f36ff47b9b7e03c2ca82f))

### 🐛 Bug Fixes

* **android:** a maxAge cache read that throws now rejects instead of hanging ([c991a80](https://github.com/munimtechnologies/munim-wifi/commit/c991a8023f16d14ddce96d22c7ddb73ad541a6fa))
* run the Swift codegen patch on Windows too ([4a42582](https://github.com/munimtechnologies/munim-wifi/commit/4a42582744126f23ee57d91a9c681eafc0fc9d54))

### 📚 Documentation

* Wi-Fi 7, link details, RTT ranging and throttle-aware scans; ship without unit tests ([5e9132e](https://github.com/munimtechnologies/munim-wifi/commit/5e9132e2b9ded48ec4482f2c028cc43adb935009))

### 🛠️ Other changes

* **deps:** lockfile with expo-build-properties for the example ([22243e2](https://github.com/munimtechnologies/munim-wifi/commit/22243e214413e62f5a033269f0baae4cd9d62945))
* **deps:** React Native 0.88.1, Nitro 0.37.2, Expo SDK 58.0.25, semantic-release 26, ESLint 10 ([660d4d3](https://github.com/munimtechnologies/munim-wifi/commit/660d4d3b0cb39339954f7f47582c56f6cf66a28f))
* keep unit tests out of the library typecheck and published types ([788aaf4](https://github.com/munimtechnologies/munim-wifi/commit/788aaf4a624ff9e2735addf47a68f373be84aae4))
* regenerate nitrogen 0.37.2 bindings and lockfile ([97b7239](https://github.com/munimtechnologies/munim-wifi/commit/97b7239349d9d71ad88bda2b45c500277986a0de))
* regenerate nitrogen 0.37.2 bindings and lockfile ([9ac0eb9](https://github.com/munimtechnologies/munim-wifi/commit/9ac0eb9fa49d9063e3f8023f4c0293babb857fe6))
* TypeScript 6 config (bundler resolution, explicit jest types) and lint fixes ([83b42b1](https://github.com/munimtechnologies/munim-wifi/commit/83b42b13f6ce1b34530d746bd408eec40b07426d))

## [0.6.1](https://github.com/munimtechnologies/munim-wifi/compare/v0.6.0...v0.6.1) (2026-10-17)

### 🐛 Bug Fixes

* accept react-native-nitro-modules 0.36.5 again ([cce77da](https://github.com/munimtechnologies/munim-wifi/commit/cce77da1ab103d88d2dc2e396818611a1bd16868)), closes [margelo/nitro#1573](https://github.com/margelo/nitro/issues/1573)

## [0.6.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.5.0...v0.6.0) (2026-10-17)

### ✨ Features

* React Native 0.88, Nitro Modules 0.37.1 and Expo SDK 58 ([#31](https://github.com/munimtechnologies/munim-wifi/issues/31)) ([4322a9e](https://github.com/munimtechnologies/munim-wifi/commit/4322a9edcc2cc836cd1ccca71213e2ce53838754))

### 🐛 Bug Fixes

* **android:** scanNetworks no longer crashes or hangs on bad maxResults ([#30](https://github.com/munimtechnologies/munim-wifi/issues/30)) ([aca7291](https://github.com/munimtechnologies/munim-wifi/commit/aca72915aa5eecadf5483378705a3bd3959b9fdf))

## [0.5.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.4.1...v0.5.0) (2026-10-03)

### ✨ Features

* Android 17 local network permission, NSD picker discovery and Wi-Fi state events ([#29](https://github.com/munimtechnologies/munim-wifi/issues/29)) ([02ab745](https://github.com/munimtechnologies/munim-wifi/commit/02ab7454c64a455a34a53abd67100f86a6284222))

## [0.4.1](https://github.com/munimtechnologies/munim-wifi/compare/v0.4.0...v0.4.1) (2026-09-19)

### 🐛 Bug Fixes

* **ios:** stop optional option objects arriving as garbage in Release builds ([5580c96](https://github.com/munimtechnologies/munim-wifi/commit/5580c966984e6107c751901f0095183a705b8b61)), closes [margelo/nitro#1319](https://github.com/margelo/nitro/issues/1319) [swiftlang/swift#84848](https://github.com/swiftlang/swift/issues/84848)

## [0.4.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.3.3...v0.4.0) (2026-09-19)

### ✨ Features

* add DNS-SD service discovery and the iOS local network permission request ([a6fa4e2](https://github.com/munimtechnologies/munim-wifi/commit/a6fa4e29121c55049ba4d5f0d7ae89b5a6191e52))
* add isInternetReachable with an optional HTTP probe ([b10f1eb](https://github.com/munimtechnologies/munim-wifi/commit/b10f1ebbcb719608bbf827a3013bf45024095430))
* **android:** report network-suggestion connections and connection failures ([df03717](https://github.com/munimtechnologies/munim-wifi/commit/df037178e9a732548e08803ad351cfaa8e6f9e7b))
* join networks by SSID prefix and list configured SSIDs ([0a8c423](https://github.com/munimtechnologies/munim-wifi/commit/0a8c42302992cd014c3e6e7ba9ba6cafe782f9ba))
* return IPv6 addresses for the Wi-Fi interface ([5360042](https://github.com/munimtechnologies/munim-wifi/commit/536004270d14d97e95a478704b8992ff174fa2ad))
* support WPA2/WPA3-Enterprise and Passpoint networks ([5980fc6](https://github.com/munimtechnologies/munim-wifi/commit/5980fc6b4ca40c61eca8ec71d2bc4caeef08d4bd)), closes [PKCS#12](https://github.com/munimtechnologies/PKCS/issues/12)

### 🐛 Bug Fixes

* **android:** report scan throttling instead of passing cached results off as fresh ([e3805fc](https://github.com/munimtechnologies/munim-wifi/commit/e3805fc2e79910e07d59c126bfa1ae328957fac1))
* **android:** request Wi-Fi permissions natively and stop requiring location on 13+ ([24e208b](https://github.com/munimtechnologies/munim-wifi/commit/24e208b07a4596b26d49b72a3869f8c055552cbe))
* **android:** restore the previous process binding when a connectToNetwork network is lost ([660cf3b](https://github.com/munimtechnologies/munim-wifi/commit/660cf3b3cd6bbb1e2c4757b3c6dd6d3e0569feb3))
* **ios:** fix path-monitor leak, truthful isWifiEnabled, accurate disconnect result ([880a292](https://github.com/munimtechnologies/munim-wifi/commit/880a292b346c6eb1f7467127f9cc3170f45f2a76))

### 📚 Documentation

* document per-API permissions, throttling flags and the new Wi-Fi APIs ([0184dbf](https://github.com/munimtechnologies/munim-wifi/commit/0184dbfc6ae33bbd41d8df43e61900100115389e))

### 🛠️ Other changes

* **deps:** bump expo 57.0.24, react-native 0.86.3, jest 30, builder-bob 0.43 ([739a7d1](https://github.com/munimtechnologies/munim-wifi/commit/739a7d1005c944b606c8fecec2e9dadd586e5294))
* **example:** adopt the UIScene lifecycle for Xcode 27 / iOS 27 ([8326eb3](https://github.com/munimtechnologies/munim-wifi/commit/8326eb382030a9ee3c434b70007ffda11ddfdbd1)), closes [expo/expo#46664](https://github.com/expo/expo/issues/46664)
* **example:** sign the example with the Lackin LLC team under a unique bundle id ([2bfdc41](https://github.com/munimtechnologies/munim-wifi/commit/2bfdc4145e9dfeac0c529ab7cf96a044f5c36a68))

## [0.3.3](https://github.com/munimtechnologies/munim-wifi/compare/v0.3.2...v0.3.3) (2026-09-14)

### 🛠️ Other changes

* **deps:** override js-yaml to 3.15.2/4.3.2 for GHSA-2883-xcg3-v3hh ([11455f3](https://github.com/munimtechnologies/munim-wifi/commit/11455f31a06d32b971bce37a2afc51193ed58cdc))

## [0.3.2](https://github.com/munimtechnologies/munim-wifi/compare/v0.3.1...v0.3.2) (2026-09-05)

### 🐛 Bug Fixes

* **android:** reject WEP networks in the Android 10+ specifier path ([86235d7](https://github.com/munimtechnologies/munim-wifi/commit/86235d7f978559d090b81059049ae73fd4e0c483))
* **deps:** override transitive uuid to 11.1.1 (GHSA buffer bounds check) ([8fdbc1f](https://github.com/munimtechnologies/munim-wifi/commit/8fdbc1f32626838769066578aa241d3ef56a35d1))

### 🛠️ Other changes

* regenerate Nitro bindings and refresh dependencies ([5a47cb6](https://github.com/munimtechnologies/munim-wifi/commit/5a47cb63bee9c3e2a8d2fef83f4c7199601a7e18)), closes [margelo/nitro#1573](https://github.com/margelo/nitro/issues/1573)

## [0.3.1](https://github.com/munimtechnologies/munim-wifi/compare/v0.3.0...v0.3.1) (2026-08-12)

### 🐛 Bug Fixes

* **android:** declare CHANGE_NETWORK_STATE + ACCESS_NETWORK_STATE for requestLocalNetwork ([fd92080](https://github.com/munimtechnologies/munim-wifi/commit/fd92080f6e67b9ae2d30a35f1a89f563f6cb68f8))

### 🛠️ Other changes

* restore GitHub Actions workflows ([e8d58f6](https://github.com/munimtechnologies/munim-wifi/commit/e8d58f6a103b209c6d048c54cbb1b48e3da89806))

## [0.3.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.2.1...v0.3.0) (2026-08-12)

### ✨ Features

* connection API v2 - typed security, structured outcomes, network suggestions, local-only hotspot, diagnostics, and network observer ([d7437de](https://github.com/munimtechnologies/munim-wifi/commit/d7437deed96e432a40f2a0ea77778eabd2ed9182))

### 🐛 Bug Fixes

* release from main branch ([ba032a7](https://github.com/munimtechnologies/munim-wifi/commit/ba032a726bc600fcbd45883b9eafd83676f51434))

### 🛠️ Other changes

* drop GitHub Actions; release locally via release:local ([d4ce09d](https://github.com/munimtechnologies/munim-wifi/commit/d4ce09d8020e986745c79bbfaa3dfdea75751b5d))

## [0.2.1](https://github.com/munimtechnologies/munim-wifi/compare/v0.2.0...v0.2.1) (2026-08-08)

### 🐛 Bug Fixes

* isolate local npm publishing credentials ([9f73a2f](https://github.com/munimtechnologies/munim-wifi/commit/9f73a2fd7ca54114e074f9acae1a53e1fa9e2cbc))
* use Apache-2.0 license ([50e2b76](https://github.com/munimtechnologies/munim-wifi/commit/50e2b761acb35d396f53fd89beb25117f519725c))

## [0.2.0](https://github.com/munimtechnologies/munim-wifi/compare/v0.1.11...v0.2.0) (2026-08-06)

### ✨ Features

* modernize Expo Wi-Fi Nitro module ([0a7e29e](https://github.com/munimtechnologies/munim-wifi/commit/0a7e29e5e7c71a48700dca4f17d2526627f65254))

### 🐛 Bug Fixes

* update package names to reflect correct project naming ([3d86a9a](https://github.com/munimtechnologies/munim-wifi/commit/3d86a9ae5fbde56cd00ba0e97f647d00f9543044))

### 📚 Documentation

* polish README branding and platform badges ([51eb235](https://github.com/munimtechnologies/munim-wifi/commit/51eb235f68eead3110ad0b89e0913ed2be7c9c87))

### 🛠️ Other changes

* add Keychain-backed local releases ([b25be87](https://github.com/munimtechnologies/munim-wifi/commit/b25be870cbb5e232b993926b2feefb9f9735db46))
* **release:** 0.2.0 [skip ci] ([2736938](https://github.com/munimtechnologies/munim-wifi/commit/27369382134af96ce7824db09b38f5910016133c))

# Changelog

All notable changes to this project are documented in this file. Releases are generated from Conventional Commits.

## Next

- Upgrade the Nitro toolchain to 0.36.5.
- Add a managed Expo 57 example and automatic configuration plugin.
- Implement the complete Android connection/current-network API.
- Replace blocking Android scans with broadcast-driven asynchronous scans.
- Replace the unused native event emitter with Nitro callbacks.
- Update Android 13+ Nearby Wi-Fi permission handling.
- Make iOS Wi-Fi calls asynchronous and add real location authorization requests.
- Add package, example, iOS, and Android CI coverage.
