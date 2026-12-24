import Foundation
import NitroModules

/// What HybridMunimWifiAware needs from the iOS 26 engine. Kept free of
/// WiFiAware types so the package also compiles with older SDKs.
protocol WifiAwareBackend: AnyObject {
  func status() async -> WifiAwareStatus
  func startSession(
    _ options: NativeWifiAwareSessionOptions,
    emit: @escaping (WifiAwareEvent) -> Void
  ) async -> WifiOperationOutcome
  func stopSession(_ id: String) -> WifiOperationOutcome
  func connect(
    sessionId: String,
    peerId: String,
    options: WifiAwareConnectOptions
  ) async -> WifiAwareConnectionOutcome
  func send(connectionId: String, data: Data) -> Promise<WifiOperationOutcome>
  func connectionInfo(_ id: String) async -> WifiAwareConnectionInfo?
  func closeConnection(_ id: String) -> WifiOperationOutcome
  func presentPairing(serviceName: String, role: WifiAwareRole) async -> WifiOperationOutcome
  func pairedDevices() async throws -> [WifiAwarePairedDevice]
}

/// Wi-Fi Aware through Apple's WiFiAware framework (iOS 26+). Apps need the
/// com.apple.developer.wifi-aware entitlement and a WiFiAwareServices entry per
/// service; the config plugin's `ios.wifiAware` option adds both.
final class HybridMunimWifiAware: HybridMunimWifiAwareSpec {
  private let backend: WifiAwareBackend? = makeWifiAwareBackend()

  private static let unsupportedMessage =
    "munim-wifi: Wi-Fi Aware requires iOS 26+ (and an app built with Xcode 26+)"

  static func outcome(
    _ status: WifiOperationStatus,
    id: String? = nil,
    _ message: String? = nil
  ) -> WifiOperationOutcome {
    WifiOperationOutcome(status: status, id: id, message: message.map { "munim-wifi: \($0)" })
  }

  private func unsupported(_ message: String) -> Promise<WifiOperationOutcome> {
    Promise.resolved(withResult: Self.outcome(.unsupported, message))
  }

  private var noBackend: WifiOperationOutcome {
    WifiOperationOutcome(status: .unsupported, id: nil, message: Self.unsupportedMessage)
  }

  func getStatus() throws -> Promise<WifiAwareStatus> {
    guard let backend else {
      return Promise.resolved(withResult: WifiAwareStatus(
        supported: false,
        available: false,
        pairingSupported: false,
        offloadedBootstrappingMethods: [],
        cipherSuites: [],
        instantCommunicationSupported: nil,
        maxServiceNameLength: nil,
        maxServiceInfoLength: nil,
        maxMatchFilterLength: nil,
        maxPublishSessions: nil,
        maxSubscribeSessions: nil,
        maxConnections: nil,
        availablePublishSessions: nil,
        availableSubscribeSessions: nil,
        availableConnections: nil,
        declaredPublishServices: nil,
        declaredSubscribeServices: nil,
        message: Self.unsupportedMessage
      ))
    }
    return Promise.async { await backend.status() }
  }

  func startAvailabilityObserver(onChange: @escaping (_ available: Bool) -> Void) throws -> Bool {
    // The WiFiAware framework reports availability only through session errors.
    false
  }

  func stopAvailabilityObserver() throws {}

  func startSession(
    options: NativeWifiAwareSessionOptions,
    onEvent: @escaping (_ event: WifiAwareEvent) -> Void
  ) throws -> Promise<WifiOperationOutcome> {
    guard let backend else { return Promise.resolved(withResult: noBackend) }
    return Promise.async { await backend.startSession(options, emit: onEvent) }
  }

  func updateSession(
    sessionId: String,
    options: NativeWifiAwareSessionOptions
  ) throws -> Promise<WifiOperationOutcome> {
    unsupported("iOS cannot change a running Wi-Fi Aware session; stop it and start another")
  }

  func stopSession(sessionId: String) throws -> Promise<WifiOperationOutcome> {
    Promise.resolved(withResult: backend?.stopSession(sessionId) ?? noBackend)
  }

  func sendMessage(sessionId: String, peerId: String, data: ArrayBuffer) throws -> Promise<WifiOperationOutcome> {
    unsupported("iOS has no Wi-Fi Aware messages; open a connection with connectWifiAwarePeer()")
  }

  func connect(
    sessionId: String,
    peerId: String,
    options: WifiAwareConnectOptions
  ) throws -> Promise<WifiAwareConnectionOutcome> {
    guard let backend else {
      return Promise.resolved(withResult: WifiAwareConnectionOutcome(
        status: .unsupported,
        connectionId: nil,
        peerAddress: nil,
        peerPort: nil,
        message: Self.unsupportedMessage
      ))
    }
    return Promise.async { await backend.connect(sessionId: sessionId, peerId: peerId, options: options) }
  }

  func sendData(connectionId: String, data: ArrayBuffer) throws -> Promise<WifiOperationOutcome> {
    guard let backend else { return Promise.resolved(withResult: noBackend) }
    // The JS buffer may only be read on the calling thread.
    return backend.send(connectionId: connectionId, data: data.toData(copyIfNeeded: true))
  }

  func getConnectionInfo(connectionId: String) throws -> Promise<Variant_NullType_WifiAwareConnectionInfo> {
    guard let backend else { return Promise.resolved(withResult: .first(NullType.null)) }
    return Promise.async {
      guard let info = await backend.connectionInfo(connectionId) else { return .first(NullType.null) }
      return .second(info)
    }
  }

  func closeConnection(connectionId: String) throws -> Promise<WifiOperationOutcome> {
    Promise.resolved(withResult: backend?.closeConnection(connectionId) ?? noBackend)
  }

  func rangeToPeers(sessionId: String, peerIds: [String], timeoutMs: Double) throws -> Promise<RttRangingOutcome> {
    Promise.resolved(withResult: RttRangingOutcome(
      status: .unsupported,
      results: [],
      message: "munim-wifi: iOS has no public Wi-Fi RTT ranging API"
    ))
  }

  func presentPairing(serviceName: String, role: WifiAwareRole) throws -> Promise<WifiOperationOutcome> {
    guard let backend else { return Promise.resolved(withResult: noBackend) }
    return Promise.async { await backend.presentPairing(serviceName: serviceName, role: role) }
  }

  private static let systemPairingMessage =
    "iOS pairs Wi-Fi Aware devices in the system UI; call presentWifiAwarePairing()"

  func bootstrapPairing(
    sessionId: String,
    peerId: String,
    bootstrapping: WifiAwareBootstrappingMethod
  ) throws -> Promise<WifiOperationOutcome> {
    unsupported(Self.systemPairingMessage)
  }

  func requestPairing(
    sessionId: String,
    peerId: String,
    options: NativeWifiAwarePairOptions
  ) throws -> Promise<WifiOperationOutcome> {
    unsupported(Self.systemPairingMessage)
  }

  func respondToPairing(
    sessionId: String,
    peerId: String,
    requestId: Double,
    accept: Bool,
    options: NativeWifiAwarePairOptions
  ) throws -> Promise<WifiOperationOutcome> {
    unsupported(Self.systemPairingMessage)
  }

  func getPairedDevices() throws -> Promise<[WifiAwarePairedDevice]> {
    guard let backend else { return Promise.resolved(withResult: []) }
    return Promise.async { try await backend.pairedDevices() }
  }

  func removePairedDevice(id: String) throws -> Promise<WifiOperationOutcome> {
    unsupported("iOS apps cannot forget a paired device; the user removes it in Settings")
  }
}
