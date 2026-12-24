import Foundation
import NitroModules

#if compiler(>=6.0) && canImport(AccessorySetupKit) && os(iOS) && !targetEnvironment(macCatalyst)
import AccessorySetupKit
import NetworkExtension
import UIKit

func makeWifiAccessoryBackend() -> WifiAccessoryBackend? {
  if #available(iOS 18.0, *) { return WifiAccessoryEngine() }
  return nil
}

/// Wraps one ASAccessorySession. Everything runs on the main queue.
@available(iOS 18.0, *)
private final class WifiAccessoryEngine: WifiAccessoryBackend, @unchecked Sendable {
  private var session: ASAccessorySession?
  private var isActivated = false
  private var whenActivated: [() -> Void] = []
  private var picked: ASAccessory?

  private let emitLock = NSLock()
  private var currentEmit: ((WifiAccessoryEvent) -> Void)?
  var emit: ((WifiAccessoryEvent) -> Void)? {
    get { emitLock.lock(); defer { emitLock.unlock() }; return currentEmit }
    set {
      emitLock.lock()
      currentEmit = newValue
      emitLock.unlock()
      // Events for accessories set up earlier arrive once the session is active.
      if newValue != nil { onSession { _ in } }
    }
  }

  // MARK: - Session

  /// Runs `body` on the main queue once the session is active, activating it if
  /// needed. `body` gets nil when the system refused the session.
  private func onSession(_ body: @escaping (ASAccessorySession?) -> Void) {
    DispatchQueue.main.async {
      if self.isActivated {
        body(self.session)
        return
      }
      self.whenActivated.append { [weak self] in body(self?.session) }
      guard self.session == nil else { return }
      let session = ASAccessorySession()
      self.session = session
      session.activate(on: .main) { [weak self] event in self?.handle(event) }
    }
  }

  private func handle(_ event: ASAccessoryEvent) {
    switch event.eventType {
    case .activated:
      isActivated = true
      runWaiting()
    case .invalidated:
      session = nil
      isActivated = false
      runWaiting()
      send(.invalidated, event)
    case .accessoryAdded:
      picked = event.accessory
      send(.added, event)
    case .accessoryRemoved:
      send(.removed, event)
    case .accessoryChanged:
      send(.changed, event)
    case .pickerDidPresent:
      send(.pickerpresented, event)
    case .pickerDidDismiss:
      send(.pickerdismissed, event)
    case .pickerSetupFailed:
      send(.setupfailed, event)
    default:
      break
    }
  }

  private func runWaiting() {
    let waiting = whenActivated
    whenActivated = []
    waiting.forEach { $0() }
  }

  private static let noSession = HybridMunimWifiAware.outcome(.unavailable, "iOS ended the AccessorySetupKit session")

  private func send(_ type: WifiAccessoryEventType, _ event: ASAccessoryEvent) {
    emit?(WifiAccessoryEvent(
      type: type,
      accessory: event.accessory.map(Self.describe),
      message: event.error.map { "munim-wifi: \($0.localizedDescription)" }
    ))
  }

  // MARK: - Accessories

  /// Wi-Fi accessories have no identifier of their own; the SSID is unique per app.
  private static func identifier(_ accessory: ASAccessory) -> String {
    accessory.ssid ?? accessory.bluetoothIdentifier?.uuidString ?? accessory.displayName
  }

  private static func describe(_ accessory: ASAccessory) -> WifiAccessory {
    let state: WifiAccessoryState
    switch accessory.state {
    case .authorized: state = .authorized
    case .awaitingAuthorization: state = .awaitingauthorization
    default: state = .unauthorized
    }
    return WifiAccessory(
      id: identifier(accessory),
      name: accessory.displayName,
      ssid: accessory.ssid,
      state: state
    )
  }

  /// ASErrorCode values, as numbers on purpose: ASError refers to ASErrorDomain,
  /// which carries no availability, so using it would link AccessorySetupKit
  /// strongly and keep apps from launching below iOS 18.
  private static func outcome(for error: Error, id: String?) -> WifiOperationOutcome {
    let nsError = error as NSError
    let status: WifiOperationStatus
    if nsError.domain == NEHotspotConfigurationErrorDomain {
      status = nsError.code == NEHotspotConfigurationError.userDenied.rawValue ? .cancelled : .failed
    } else {
      switch nsError.code {
      case 700: status = .cancelled // userCancelled
      case 750: status = .permissiondenied // userRestricted
      case 200, 500, 550: status = .unavailable // discoveryTimeout, pickerAlreadyActive, pickerRestricted
      default: status = .failed
      }
    }
    return WifiOperationOutcome(status: status, id: id, message: "munim-wifi: \(error.localizedDescription)")
  }

  func accessories() -> Promise<[WifiAccessory]> {
    let promise = Promise<[WifiAccessory]>()
    onSession { promise.resolve(withResult: $0?.accessories.map(Self.describe) ?? []) }
    return promise
  }

  /// Runs `body` for one accessory; its completion settles the promise.
  private func onAccessory(
    _ id: String,
    _ body: @escaping (ASAccessorySession, ASAccessory, @escaping (Error?) -> Void) -> Void
  ) -> Promise<WifiOperationOutcome> {
    let promise = Promise<WifiOperationOutcome>()
    onSession { session in
      guard let session else {
        promise.resolve(withResult: Self.noSession)
        return
      }
      guard let accessory = session.accessories.first(where: { Self.identifier($0) == id }) else {
        promise.resolve(withResult: HybridMunimWifiAware.outcome(.failed, "no accessory matches \"\(id)\""))
        return
      }
      body(session, accessory) { error in
        promise.resolve(withResult: error.map { Self.outcome(for: $0, id: id) }
          ?? HybridMunimWifiAware.outcome(.success, id: id))
      }
    }
    return promise
  }

  func rename(_ id: String) -> Promise<WifiOperationOutcome> {
    onAccessory(id) { $0.renameAccessory($1, options: .ssid, completionHandler: $2) }
  }

  func remove(_ id: String) -> Promise<WifiOperationOutcome> {
    onAccessory(id) { $0.removeAccessory($1, completionHandler: $2) }
  }

  func join(_ id: String, passphrase: String) -> Promise<WifiOperationOutcome> {
    onAccessory(id) { _, accessory, done in
      let manager = NEHotspotConfigurationManager.shared
      let finish: (Error?) -> Void = { error in
        // Already being on the accessory's network is what the caller wants.
        let nsError = error as NSError?
        let joined = nsError?.domain == NEHotspotConfigurationErrorDomain &&
          nsError?.code == NEHotspotConfigurationError.alreadyAssociated.rawValue
        done(joined ? nil : error)
      }
      if passphrase.isEmpty {
        manager.joinAccessoryHotspotWithoutSecurity(accessory, completionHandler: finish)
      } else {
        manager.joinAccessoryHotspot(accessory, passphrase: passphrase, completionHandler: finish)
      }
    }
  }

  // MARK: - Picker

  func showPicker(_ items: [WifiAccessoryPickerItem]) -> Promise<WifiOperationOutcome> {
    let promise = Promise<WifiOperationOutcome>()
    onSession { session in
      guard let session else {
        promise.resolve(withResult: Self.noSession)
        return
      }
      var displayItems: [ASPickerDisplayItem] = []
      for item in items {
        let descriptor = ASDiscoveryDescriptor()
        if let ssid = item.ssid { descriptor.ssid = ssid } else { descriptor.ssidPrefix = item.ssidPrefix }
        guard let image = Self.image(item.image) else {
          promise.resolve(withResult: HybridMunimWifiAware.outcome(
            .failed,
            "the image of \"\(item.name)\" is neither base64 image data nor a readable file:// URI"
          ))
          return
        }
        let displayItem = ASPickerDisplayItem(name: item.name, productImage: image, descriptor: descriptor)
        if item.allowRename == true {
          displayItem.setupOptions = .rename
          displayItem.renameOptions = .ssid
        }
        displayItems.append(displayItem)
      }
      self.picked = nil
      session.showPicker(for: displayItems) { error in
        DispatchQueue.main.async {
          if let error {
            promise.resolve(withResult: Self.outcome(for: error, id: nil))
          } else if let picked = self.picked {
            promise.resolve(withResult: HybridMunimWifiAware.outcome(.success, id: Self.identifier(picked)))
          } else {
            promise.resolve(withResult: HybridMunimWifiAware.outcome(.cancelled, "no accessory was picked"))
          }
        }
      }
    }
    return promise
  }

  private static func image(_ source: String?) -> UIImage? {
    guard let source, !source.isEmpty else {
      return UIImage(systemName: "wifi.router", withConfiguration: UIImage.SymbolConfiguration(pointSize: 120))
    }
    if source.hasPrefix("file://") {
      return URL(string: source).flatMap { UIImage(contentsOfFile: $0.path) }
    }
    let encoded = source.hasPrefix("data:") ? String(source[(source.firstIndex(of: ",") ?? source.startIndex)...].dropFirst()) : source
    return Data(base64Encoded: encoded, options: .ignoreUnknownCharacters).flatMap(UIImage.init(data:))
  }
}
#else
func makeWifiAccessoryBackend() -> WifiAccessoryBackend? { nil }
#endif
