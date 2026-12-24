import Foundation
import NitroModules

/// What HybridMunimWifiAccessory needs from AccessorySetupKit, free of its types.
protocol WifiAccessoryBackend: AnyObject {
  var emit: ((WifiAccessoryEvent) -> Void)? { get set }
  func showPicker(_ items: [WifiAccessoryPickerItem]) -> Promise<WifiOperationOutcome>
  func accessories() -> Promise<[WifiAccessory]>
  func join(_ id: String, passphrase: String) -> Promise<WifiOperationOutcome>
  func rename(_ id: String) -> Promise<WifiOperationOutcome>
  func remove(_ id: String) -> Promise<WifiOperationOutcome>
}

/// Wi-Fi accessories through AccessorySetupKit (iOS 18+). Apps declare "WiFi"
/// in NSAccessorySetupKitSupports; the config plugin's `ios.accessorySetup` adds it.
final class HybridMunimWifiAccessory: HybridMunimWifiAccessorySpec {
  /// Created on first use: activating a session without the Info.plist key fails.
  private lazy var backend: WifiAccessoryBackend? = Self.isDeclared ? makeWifiAccessoryBackend() : nil

  private static var isDeclared: Bool {
    let kinds = ["NSAccessorySetupKitSupports", "NSAccessorySetupSupports"].flatMap {
      Bundle.main.object(forInfoDictionaryKey: $0) as? [String] ?? []
    }
    return kinds.contains { $0.caseInsensitiveCompare("WiFi") == .orderedSame }
  }

  private var unsupported: Promise<WifiOperationOutcome> {
    let message: String
    if #available(iOS 18.0, *) {
      message = Self.isDeclared
        ? "AccessorySetupKit is unavailable in this build"
        : "add \"WiFi\" to NSAccessorySetupKitSupports in Info.plist (config plugin option ios.accessorySetup)"
    } else {
      message = "AccessorySetupKit requires iOS 18+"
    }
    return Promise.resolved(withResult: HybridMunimWifiAware.outcome(.unsupported, message))
  }

  func isSupported() throws -> Bool { backend != nil }

  func startListening(onEvent: @escaping (_ event: WifiAccessoryEvent) -> Void) throws {
    backend?.emit = onEvent
  }

  func stopListening() throws { backend?.emit = nil }

  func showPicker(items: [WifiAccessoryPickerItem]) throws -> Promise<WifiOperationOutcome> {
    backend?.showPicker(items) ?? unsupported
  }

  func getAccessories() throws -> Promise<[WifiAccessory]> {
    backend?.accessories() ?? Promise.resolved(withResult: [])
  }

  func joinHotspot(accessoryId: String, passphrase: String) throws -> Promise<WifiOperationOutcome> {
    backend?.join(accessoryId, passphrase: passphrase) ?? unsupported
  }

  func rename(accessoryId: String) throws -> Promise<WifiOperationOutcome> {
    backend?.rename(accessoryId) ?? unsupported
  }

  func remove(accessoryId: String) throws -> Promise<WifiOperationOutcome> {
    backend?.remove(accessoryId) ?? unsupported
  }
}
